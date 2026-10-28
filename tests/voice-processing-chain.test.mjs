import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';
import ts from 'typescript';

/**
 * 处理链本身的行为测试（纯逻辑，不需要浏览器）。
 *
 * 这一层要保证的是「接线正确且不会重复接线」：降噪、以后的人声门控/TSE 都挂在同一条
 * 链上，一旦重复 connect，信号会被叠加两次（音量翻倍、降噪做两遍），而且很难从听感
 * 上判断出来。
 */

const source = fs.readFileSync('src/services/voice/processing/chain.ts', 'utf8');
const code = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
}).outputText;

/** 造一个只记录连线的假 AudioNode。 */
function fakeNode(tag) {
  return {
    tag,
    targets: [],
    connect(target) {
      this.targets.push(target.tag);
    },
    disconnect(target) {
      if (!target) this.targets.length = 0;
      else this.targets = this.targets.filter((candidate) => candidate !== target.tag);
    },
  };
}

function loadChain(diagnostics = []) {
  const context = vm.createContext({
    exports: {},
    console,
    require: () => ({}),
  });
  vm.runInContext(code, context);
  const { ProcessingChain } = context.exports;
  const stageContext = {
    ctx: {},
    diagnostic: (stage, detail) => diagnostics.push(`${stage}: ${detail}`),
  };
  return { ProcessingChain, stageContext };
}

function makeStage(id, options = {}) {
  const input = fakeNode(`${id}.in`);
  const output = fakeNode(`${id}.out`);
  return {
    id,
    input,
    output,
    disposed: false,
    params: {},
    verify: options.verify,
    setParam(name, value) {
      this.params[name] = value;
    },
    dispose() {
      this.disposed = true;
    },
  };
}

test('没有启用任何 stage 时，source 直连 target', async () => {
  const { ProcessingChain, stageContext } = loadChain();
  const chain = await ProcessingChain.build([], stageContext);
  const sourceNode = fakeNode('source');
  const target = fakeNode('target');
  chain.wire(sourceNode, target);
  assert.deepEqual(sourceNode.targets, ['target']);
  assert.equal(chain.order.length, 0);
});

test('stage 按定义顺序串起来', async () => {
  const { ProcessingChain, stageContext } = loadChain();
  const first = makeStage('first');
  const second = makeStage('second');
  const chain = await ProcessingChain.build(
    [
      { id: 'first', enabled: () => true, create: async () => first },
      { id: 'second', enabled: () => true, create: async () => second },
    ],
    stageContext
  );
  const sourceNode = fakeNode('source');
  const target = fakeNode('target');
  chain.wire(sourceNode, target);

  assert.equal(chain.order.join(','), 'first,second');
  assert.deepEqual(sourceNode.targets, ['first.in']);
  assert.deepEqual(first.output.targets, ['second.in']);
  assert.deepEqual(second.output.targets, ['target']);
});

test('重新接线不会重复连接（否则信号会被叠加两次）', async () => {
  const { ProcessingChain, stageContext } = loadChain();
  const stage = makeStage('denoise');
  const chain = await ProcessingChain.build(
    [{ id: 'denoise', enabled: () => true, create: async () => stage }],
    stageContext
  );
  const sourceNode = fakeNode('source');
  const target = fakeNode('target');
  chain.wire(sourceNode, target);
  chain.wire(sourceNode, target);
  chain.wire(sourceNode, target);
  assert.deepEqual(sourceNode.targets, ['denoise.in'], 'source 只能有一个下游');
  assert.deepEqual(stage.output.targets, ['target']);
});

test('自检失败的 stage 会被摘掉、销毁并重新连线', async () => {
  const { ProcessingChain, stageContext } = loadChain();
  const broken = makeStage('broken', { verify: async () => false });
  const healthy = makeStage('healthy', { verify: async () => true });
  const chain = await ProcessingChain.build(
    [
      { id: 'broken', enabled: () => true, create: async () => broken },
      { id: 'healthy', enabled: () => true, create: async () => healthy },
    ],
    stageContext
  );
  const sourceNode = fakeNode('source');
  const target = fakeNode('target');
  chain.wire(sourceNode, target);
  await chain.verifyAll();

  assert.equal(chain.order.join(','), 'healthy', '起不来的那级应被移除');
  assert.ok(broken.disposed, '被移除的 stage 必须销毁（关端口、退订）');
  assert.deepEqual(sourceNode.targets, ['healthy.in'], '链路必须重新接到存活的那级上');
  assert.deepEqual(healthy.output.targets, ['target'], '信号不能断在已移除的节点上');
});

test('自检抛错的 stage 同样按失败处理', async () => {
  const { ProcessingChain, stageContext } = loadChain();
  const throwing = makeStage('throwing', {
    verify: async () => {
      throw new Error('boom');
    },
  });
  const chain = await ProcessingChain.build(
    [{ id: 'throwing', enabled: () => true, create: async () => throwing }],
    stageContext
  );
  const sourceNode = fakeNode('source');
  const target = fakeNode('target');
  chain.wire(sourceNode, target);
  await chain.verifyAll();
  assert.equal(chain.order.length, 0);
  assert.deepEqual(sourceNode.targets, ['target'], '没有可用 stage 时必须直连');
});

test('enabled 抛错或 create 抛错只影响那一级', async () => {
  const diagnostics = [];
  const { ProcessingChain, stageContext } = loadChain(diagnostics);
  const healthy = makeStage('healthy');
  const chain = await ProcessingChain.build(
    [
      {
        id: 'boom-enabled',
        enabled: () => {
          throw new Error('nope');
        },
        create: async () => makeStage('boom-enabled'),
      },
      { id: 'boom-create', enabled: () => true, create: async () => { throw new Error('nope'); } },
      { id: 'healthy', enabled: () => true, create: async () => healthy },
    ],
    stageContext
  );
  assert.equal(chain.order.join(','), 'healthy');
  assert.ok(
    diagnostics.some((line) => line.startsWith('boom-enabled')),
    '启用判定失败要留诊断日志'
  );
  assert.ok(
    diagnostics.some((line) => line.startsWith('boom-create')),
    '创建失败要留诊断日志'
  );
});

test('setParam 只发给对应的 stage，未知 id 静默忽略', async () => {
  const { ProcessingChain, stageContext } = loadChain();
  const stage = makeStage('denoise');
  const chain = await ProcessingChain.build(
    [{ id: 'denoise', enabled: () => true, create: async () => stage }],
    stageContext
  );
  chain.setParam('denoise', 'strength', 'strong');
  chain.setParam('nobody', 'strength', 'light');
  assert.deepEqual(stage.params, { strength: 'strong' });
});

test('dispose 会断开连线并销毁所有 stage', async () => {
  const { ProcessingChain, stageContext } = loadChain();
  const stage = makeStage('denoise');
  const chain = await ProcessingChain.build(
    [{ id: 'denoise', enabled: () => true, create: async () => stage }],
    stageContext
  );
  const sourceNode = fakeNode('source');
  const target = fakeNode('target');
  chain.wire(sourceNode, target);
  chain.dispose();
  assert.ok(stage.disposed);
  assert.deepEqual(sourceNode.targets, []);
  assert.deepEqual(stage.output.targets, []);
  assert.equal(chain.order.length, 0);
});
