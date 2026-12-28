import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';
import test from 'node:test';
import ts from 'typescript';
import { build } from 'esbuild';
import { fileURLToPath } from 'node:url';

// Run the real polling effect without a Tauri process. Hold IPC replies until
// after manual refreshes or a re-registration to exercise stale completions.
const file = new URL('../src/components/MiniWindow/MiniWindow.tsx', import.meta.url);
const source = ts.createSourceFile('MiniWindow.tsx', fs.readFileSync(file, 'utf8'), ts.ScriptTarget.Latest, true, ts.ScriptKind.TSX);
const body = source.statements.flatMap(s => ts.isVariableStatement(s) ? [...s.declarationList.declarations] : [])
  .find(d => d.name.getText(source) === 'MiniWindow').initializer.body;
const key = body.statements.flatMap(s => ts.isVariableStatement(s) ? [...s.declarationList.declarations] : [])
  .find(d => d.name.getText(source) === 'playerRosterKey').initializer;
const effect = body.statements.find(s => ts.isExpressionStatement(s) && ts.isCallExpression(s.expression) &&
  s.expression.expression.getText(source) === 'useEffect' && s.getText(source).includes("'measure_peers_latency'"));
const compile = node => ts.transpileModule(`(${node.getText(source)})`, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.None },
}).outputText;
const bundle = await build({ entryPoints: [fileURLToPath(new URL('../src/services/lobby/peerQuality.ts', import.meta.url))],
  bundle: true, format: 'esm', write: false });
const { peerQuality } = await import(`data:text/javascript,${encodeURIComponent(bundle.outputFiles[0].text)}`);
const ip = '10.126.126.8';
const flush = () => new Promise(resolve => setImmediate(resolve));

test('manual diagnostics share the lobby round, and a previous session cannot overwrite a recovery', async () => {
  const players = [{ id: 'phone', virtualIp: ip, sessionGeneration: '7' }];
  const rosterKey = () => vm.runInNewContext(compile(key), { players });
  const before = rosterKey();
  const pending = [], timers = new Set();
  const refreshQuality = {}, qualitySnapshot = {};
  let measured, busy;
  const start = () => vm.runInNewContext(compile(effect.expression.arguments[0]), {
    players, currentPlayerId: 'pc', lobby: {}, qualitySnapshot, refreshQuality, peerQuality, performance,
    invoke: command => new Promise(resolve => pending.push({ command, resolve })),
    window: { setTimeout(fn) { timers.add(fn); return fn; }, clearTimeout(fn) { timers.delete(fn); } },
    setMeasuring: value => { busy = value; }, setPeerConnTypes() {}, setPeerLatencies: value => { measured = value; },
  })();
  async function answer(round, rtt) {
    assert.deepEqual(round.map(x => x.command), ['measure_peers_latency', 'get_peer_connection_types']);
    round[0].resolve([{ ip, latencyMs: null, lossRate: 100 }]);
    round[1].resolve(rtt ? [{ ip, latencyMs: rtt }] : []);
    await flush();
  }
  const stop = start();
  refreshQuality.current();
  assert.equal(busy, true);
  await answer(pending.splice(0));
  assert.equal(measured[ip].status, 'checking');
  for (const status of ['checking', 'unreachable']) {
    refreshQuality.current();
    assert.equal(timers.size, 0);
    await answer(pending.splice(0));
    assert.equal(measured[ip].status, status);
    assert.equal(timers.size, 1);
  }
  refreshQuality.current();
  const stale = pending.splice(0);
  stop();
  players[0].sessionGeneration = '8';
  assert.notEqual(rosterKey(), before);
  const stopNext = start();
  await answer(pending.splice(0));
  assert.equal(measured[ip].failures, 1);
  refreshQuality.current();
  await answer(pending.splice(0), 12);
  await answer(stale);
  assert.equal(measured[ip].latencyMs, 12);
  assert.equal(qualitySnapshot.current, measured);
  assert.equal(busy, false);
  stopNext();
  assert.equal(timers.size, 0);
  assert.equal(refreshQuality.current, null);
});

test('relay path cost never overrides a measured round trip or masquerades as measured latency', () => {
  // Two unmeasured hops in 2.7.2 can report 2 × 500 ms while the route warms up.
  const route = { ip, connType: 'relay', latencyMs: 1000, lossRate: 0 };
  const failed = { ip, latencyMs: null, lossRate: 100 };
  for (const latencyMs of [0, 12, 1000, 1400]) {
    const result = peerQuality(route, { ip, latencyMs, lossRate: 0 }, 2);
    assert.equal(result.latencyMs, latencyMs);
    assert.equal(result.estimated, false);
    assert.equal(result.failures, 0);
  }
  for (const probe of [failed, undefined, { ip, latencyMs: NaN }]) {
    const estimate = peerQuality(route, probe, 2);
    assert.equal(estimate.estimated, true);
    assert.equal(estimate.status, 'online');
    assert.equal(estimate.lossRate, 0);
    assert.equal(estimate.latencyMs, 1000);
  }
  const direct = peerQuality({ ...route, connType: 'p2p' }, { ip, latencyMs: 5 });
  assert.equal(direct.latencyMs, 1000);
  assert.equal(direct.estimated, false);
  assert.equal(peerQuality({ ...route, lossRate: 100 }, failed, 2).status, 'unreachable');
});
