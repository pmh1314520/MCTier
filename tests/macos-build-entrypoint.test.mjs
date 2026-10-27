import test from 'node:test';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { chmodSync, existsSync, mkdirSync, mkdtempSync, readdirSync, readFileSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

/**
 * macOS 一键构建脚本的依赖安装策略。
 *
 * 这里守的是一个会把用户环境搞坏的场景：`npm ci` 会先删掉 node_modules 再下载，
 * 一旦 registry 不可达（离线 / 镜像挂了 / 被拦），旧脚本会把可用依赖删空后失败退出，
 * 仓库直接变成「连 npm run build 都跑不起来」。所以：
 * - 依赖已与 lockfile 一致时**跳过**安装；
 * - 真要装时先备份 node_modules，失败自动还原；
 * - 判定逻辑本身（check-node-modules.mjs）单独可测。
 */

const repoRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const scriptsDir = path.join(repoRoot, 'MCTier-macOS/scripts');
const checker = path.join(scriptsDir, 'check-node-modules.mjs');
const nodeDeps = path.join(scriptsDir, 'node-deps.sh');

/** 造一个最小项目目录：package-lock.json + node_modules/.package-lock.json。 */
function makeProject({ lock = { 'node_modules/left-pad': '1.0.0' }, installed = lock, withModules = true } = {}) {
  const dir = mkdtempSync(path.join(tmpdir(), 'mctier-node-modules-'));
  const toPackages = (deps) =>
    Object.fromEntries(Object.entries(deps).map(([name, version]) => [name, { version }]));
  writeFileSync(
    path.join(dir, 'package-lock.json'),
    JSON.stringify({ name: 'x', lockfileVersion: 3, packages: { '': { name: 'x' }, ...toPackages(lock) } })
  );
  if (withModules) {
    mkdirSync(path.join(dir, 'node_modules'), { recursive: true });
    if (installed) {
      writeFileSync(
        path.join(dir, 'node_modules/.package-lock.json'),
        JSON.stringify({ lockfileVersion: 3, packages: toPackages(installed) })
      );
    }
  }
  return dir;
}

function runChecker(dir) {
  return spawnSync(process.execPath, [checker, dir], { encoding: 'utf8' });
}

test('依赖与 lockfile 一致时可以跳过安装', () => {
  const result = runChecker(makeProject());
  assert.equal(result.status, 0, result.stdout + result.stderr);
});

test('版本不一致 / 缺包 / 缺 node_modules 都必须要求安装', () => {
  const mismatched = runChecker(makeProject({ installed: { 'node_modules/left-pad': '0.9.0' } }));
  assert.equal(mismatched.status, 1);
  assert.match(mismatched.stdout, /left-pad/, '原因里要点名缺失的包，方便对照');

  const partial = runChecker(makeProject({ installed: {} }));
  assert.equal(partial.status, 1);

  const noModules = runChecker(makeProject({ withModules: false }));
  assert.equal(noModules.status, 1);
  assert.match(noModules.stdout, /node_modules/);

  const deleted = runChecker(makeProject({ installed: null }));
  assert.equal(deleted.status, 1, 'npm ci 清理后中断（没有 .package-lock.json）必须判定为需要安装');
});

test('workspace 与软链条目不参与比对（避免误判为缺依赖）', () => {
  const dir = mkdtempSync(path.join(tmpdir(), 'mctier-node-modules-'));
  writeFileSync(
    path.join(dir, 'package-lock.json'),
    JSON.stringify({
      lockfileVersion: 3,
      packages: {
        '': { name: 'root' },
        'crates/foo': { version: '1.0.0' },
        'node_modules/left-pad': { version: '1.0.0' },
        'node_modules/linked': { link: true, resolved: '../linked' },
      },
    })
  );
  mkdirSync(path.join(dir, 'node_modules'), { recursive: true });
  writeFileSync(
    path.join(dir, 'node_modules/.package-lock.json'),
    JSON.stringify({ lockfileVersion: 3, packages: { 'node_modules/left-pad': { version: '1.0.0' } } })
  );
  const result = runChecker(dir);
  assert.equal(result.status, 0, result.stdout + result.stderr);
});

/**
 * 用一个装了假 `node` / `npm` 的 PATH 跑 `node-deps.sh` 里的真实函数。
 * `node` 决定「依赖是否就绪」，`npm` 决定「在线/离线安装是否成功」，
 * 并且像真 npm ci 一样会先删掉 node_modules。
 */
function runEnsureNodeDependencies({ ready, installResults, skipInstall = false }) {
  const root = mkdtempSync(path.join(tmpdir(), 'mctier-node-deps-'));
  const scriptDir = path.join(root, 'scripts');
  const binDir = path.join(root, 'bin');
  mkdirSync(scriptDir, { recursive: true });
  mkdirSync(binDir, { recursive: true });
  // 现有依赖：装失败时必须能原样还原。
  mkdirSync(path.join(root, 'node_modules'), { recursive: true });
  writeFileSync(path.join(root, 'node_modules/existing-marker'), 'keep-me');

  const log = path.join(root, 'npm.log');
  writeFileSync(log, '');

  writeFileSync(path.join(binDir, 'node'), `#!/bin/sh\nexit ${ready ? 0 : 1}\n`);
  // 每次调用都记录参数；成功则留下一个「已安装」标记，失败则删掉 node_modules（模拟 npm ci）。
  writeFileSync(
    path.join(binDir, 'npm'),
    [
      '#!/bin/sh',
      `printf '%s\\n' "$*" >> ${JSON.stringify(log)}`,
      `INDEX=$(wc -l < ${JSON.stringify(log)} | tr -d ' ')`,
      `SUCCESS=$(printf '%s' ${JSON.stringify(installResults.join(','))} | cut -d, -f"$INDEX")`,
      'if [ "$SUCCESS" = "1" ]; then',
      `  mkdir -p ${JSON.stringify(path.join(root, 'node_modules'))}`,
      `  printf 'from-npm' > ${JSON.stringify(path.join(root, 'node_modules/installed-by-npm'))}`,
      '  exit 0',
      'fi',
      `rm -rf ${JSON.stringify(path.join(root, 'node_modules'))}`,
      'exit 1',
      '',
    ].join('\n')
  );
  chmodSync(path.join(binDir, 'node'), 0o755);
  chmodSync(path.join(binDir, 'npm'), 0o755);

  const runner = path.join(root, 'runner.sh');
  writeFileSync(
    runner,
    [
      '#!/bin/bash',
      `ROOT=${JSON.stringify(root)}`,
      `SCRIPT_DIR=${JSON.stringify(scriptDir)}`,
      'export ROOT SCRIPT_DIR',
      // 让函数里的 `node` 调用走假二进制；check-node-modules.mjs 不存在也无所谓。
      `source ${JSON.stringify(nodeDeps)}`,
      'ensure_node_dependencies',
      'status=$?',
      'echo "STATUS=$status"',
      'exit $status',
      '',
    ].join('\n')
  );

  const result = spawnSync('bash', [runner], {
    encoding: 'utf8',
    env: {
      ...process.env,
      PATH: `${binDir}:${process.env.PATH}`,
      ...(skipInstall ? { MCTIER_SKIP_NPM_INSTALL: '1' } : {}),
    },
  });

  return {
    root,
    result,
    npmCalls: readFileSync(log, 'utf8').split('\n').filter(Boolean),
    leftovers: readdirSync(root).filter((name) => name.startsWith('node_modules.mctier-backup')),
    markerExists: existsSync(path.join(root, 'node_modules/existing-marker')),
    installedByNpm: existsSync(path.join(root, 'node_modules/installed-by-npm')),
  };
}

test('依赖已就绪时完全不调用 npm（构建不再依赖网络）', () => {
  const run = runEnsureNodeDependencies({ ready: true, installResults: [1] });
  assert.equal(run.result.status, 0, run.result.stderr);
  assert.deepEqual(run.npmCalls, [], '不该跑 npm ci');
  assert.ok(run.markerExists, '原有 node_modules 不应被动过');
});

test('需要安装且在线成功时：调用一次 npm ci，并清掉备份目录', () => {
  const run = runEnsureNodeDependencies({ ready: false, installResults: [1] });
  assert.equal(run.result.status, 0, run.result.stderr);
  assert.equal(run.npmCalls.length, 1);
  assert.match(run.npmCalls[0], /^ci /);
  assert.ok(run.installedByNpm, '应完成安装');
  assert.deepEqual(run.leftovers, [], '成功后不应留下 node_modules.mctier-backup.*');
});

test('在线失败时会再试一次离线安装', () => {
  const run = runEnsureNodeDependencies({ ready: false, installResults: [0, 1] });
  assert.equal(run.result.status, 0, run.result.stderr);
  assert.equal(run.npmCalls.length, 2);
  assert.match(run.npmCalls[1], /--offline/, '第二次应走缓存离线安装');
  assert.ok(run.installedByNpm);
});

test('两次安装都失败时：还原原有依赖，绝不留残局', () => {
  const run = runEnsureNodeDependencies({ ready: false, installResults: [0, 0] });
  assert.notEqual(run.result.status, 0, '必须让构建失败，而不是带着坏依赖继续');
  assert.equal(run.npmCalls.length, 2);
  assert.ok(run.markerExists, '原来的 node_modules 必须被还原');
  assert.equal(run.installedByNpm, false);
  assert.deepEqual(run.leftovers, [], '还原后不应留下备份目录');
  assert.match(run.result.stderr, /registry/, '错误信息要给出换镜像等可执行的修复路径');
  assert.match(run.result.stderr, /MCTIER_SKIP_NPM_INSTALL=1/, '要提示显式跳过开关');
});

test('也可以用 MCTIER_SKIP_NPM_INSTALL=1 显式跳过安装', () => {
  const ready = runEnsureNodeDependencies({ ready: true, installResults: [1], skipInstall: true });
  assert.equal(ready.result.status, 0);
  assert.deepEqual(ready.npmCalls, [], '显式跳过时不该跑 npm ci');

  // 跳过安装但依赖其实不一致时必须报错，不能带着坏依赖继续构建。
  const broken = runEnsureNodeDependencies({ ready: false, installResults: [0], skipInstall: true });
  assert.notEqual(broken.result.status, 0);
  assert.match(broken.result.stderr, /package-lock\.json|依赖/);
  assert.deepEqual(broken.npmCalls, [], '跳过模式下同样不调用 npm');
});

test('build.sh 走可测试的 node-deps.sh，且不再有无条件的裸 npm ci', () => {
  const build = readFileSync(path.join(scriptsDir, 'build.sh'), 'utf8');
  assert.match(build, /source "\$\{SCRIPT_DIR\}\/node-deps\.sh"/, 'build.sh 应 source 依赖策略脚本');
  assert.match(build, /^ensure_node_dependencies$/m, 'build.sh 应调用统一的依赖安装入口');
  assert.doesNotMatch(
    build,
    /^\s*npm ci\s*$/m,
    '不允许再出现裸 npm ci：它会先删 node_modules，失败就毁掉环境'
  );
  // 依赖处理必须早于前端构建，否则 npm run build 会先失败。
  // 注意要匹配「可执行的那一行」，注释里也会出现 npm run build 字样。
  const installAt = build.search(/^ensure_node_dependencies$/m);
  const buildAt = build.search(/^npm run build$/m);
  assert.ok(installAt > 0 && buildAt > 0, 'build.sh 里应同时存在依赖安装与前端构建两行');
  assert.ok(installAt < buildAt, '依赖安装必须在 npm run build 之前');
});

test('node-deps.sh 在安装前备份、失败后还原', () => {
  const source = readFileSync(nodeDeps, 'utf8');
  assert.match(source, /node_modules\.mctier-backup\.\$\$/, '安装前应把 node_modules 挪到备份目录');
  assert.match(source, /mv "\$\{backup\}" "\$\{root\}\/node_modules"/, '失败时应还原备份');
  assert.match(source, /npm ci --offline/, '应提供纯缓存离线重试');
});

test('package-lock.json 里的 registry 主机必须是官方域名', () => {
  // npm 12 默认 `allow-remote=none`：lockfile 里 resolved 指向**非配置 registry** 的
  // 直链时，npm 会把它当成 remote 包并直接拒绝安装（EALLOWREMOTE）。这条守住
  // 「不要再把镜像域名写回 lockfile」，否则 npm ci 会在任何机器上直接失败。
  // 用镜像的人不需要改 lockfile：npm 的 replace-registry-host 会把官方域名换成
  // 本机配置的 registry。
  const lock = JSON.parse(readFileSync(path.join(repoRoot, 'package-lock.json'), 'utf8'));
  const foreign = [];
  for (const [name, entry] of Object.entries(lock.packages ?? {})) {
    const resolved = entry?.resolved;
    if (typeof resolved !== 'string' || !resolved.startsWith('https://')) continue;
    let host;
    try {
      host = new URL(resolved).host;
    } catch {
      continue;
    }
    if (host.startsWith('registry.') && host !== 'registry.npmjs.org') {
      foreign.push(`${name} → ${host}`);
    }
  }
  assert.deepEqual(
    foreign.slice(0, 5),
    [],
    `lockfile 里残留了非官方 registry 主机（前 5 条）——npm 12 会以 EALLOWREMOTE 拒绝安装`
  );
});

test('可选的、以及平台不匹配的包允许缺席（否则跳过安装永远失效）', () => {
  const dir = mkdtempSync(path.join(tmpdir(), 'mctier-node-modules-'));
  writeFileSync(
    path.join(dir, 'package-lock.json'),
    JSON.stringify({
      lockfileVersion: 3,
      packages: {
        '': { name: 'root' },
        'node_modules/left-pad': { version: '1.0.0' },
        // esbuild 那类平台专用二进制：本机只会装其中一个。
        'node_modules/@esbuild/aix-ppc64': {
          version: '0.28.2',
          optional: true,
          os: ['aix'],
          cpu: ['ppc64'],
        },
        'node_modules/fsevents': { version: '2.3.3', optional: true, os: ['darwin'] },
      },
    })
  );
  mkdirSync(path.join(dir, 'node_modules'), { recursive: true });
  writeFileSync(
    path.join(dir, 'node_modules/.package-lock.json'),
    JSON.stringify({
      lockfileVersion: 3,
      packages: { 'node_modules/left-pad': { version: '1.0.0' } },
    })
  );
  const result = runChecker(dir);
  assert.equal(result.status, 0, `可选/跨平台条目不该被当成缺依赖: ${result.stdout}`);
});

test('离线恢复路径：checker 能识别「被 npm ci 清理后中断」的目录', () => {
  // 这正是当前仓库踩到过的状态：node_modules 还在，但只剩空壳。
  const dir = makeProject({ installed: null });
  const result = runChecker(dir);
  assert.equal(result.status, 1);
  assert.match(result.stdout, /\.package-lock\.json/, '原因要指向被中断的安装');
});
