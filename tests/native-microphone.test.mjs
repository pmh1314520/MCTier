import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import ts from 'typescript';

const code = ts.transpileModule(fs.readFileSync('src/services/voice/nativeMicrophone.ts', 'utf8'), {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
}).outputText;
// 平台判定在模块作用域读取 navigator.platform，必须按用例注入，否则 macOS 分支永远走不到。
const platformCode = ts.transpileModule(fs.readFileSync('src/utils/platform.ts', 'utf8'), {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
}).outputText;
const flush = async () => {
  for (let i = 0; i < 40; i++) await Promise.resolve();
};
const levelContext = vm.createContext({ exports: {} });
vm.runInContext(
  ts.transpileModule(fs.readFileSync('src/services/voice/microphoneLevel.ts', 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
  }).outputText,
  levelContext
);
function setup({
  native = true,
  moduleFailure = false,
  startFailure = null,
  resumeMode = 'running',
  platform = 'Linux x86_64',
  headphoneMode = false,
  micGain = 3,
  denoise = false,
  denoiseLevel = 'medium',
  readyFailure = false,
  timers = { setTimeout, clearTimeout },
} = {}) {
  const calls = [],
    reads = [],
    nodes = [],
    contexts = [],
    browser = [];
  // 记录软件增益图里创建了哪些节点，用于断言耳机模式确实补了增益级。
  const graph = {
    sources: 0,
    gains: [],
    compressors: 0,
    highpass: [],
    workletModules: [],
    denoiseNodes: [],
    // 记录 connect 关系，用于验证「握手失败后图被改回纯增益链路」。
    connections: [],
  };
  const window = new EventTarget();
  class Track extends EventTarget {
    readyState = 'live';
    stop() {
      this.readyState = 'ended';
    }
    getSettings() {
      return {};
    }
  }
  const track = new Track();
  const stream = { getAudioTracks: () => [track], getTracks: () => [track] };
  class Context {
    sampleRate = 48000;
    state = 'suspended';
    constructor() {
      contexts.push(this);
    }
    audioWorklet = {
      addModule: async (url) => {
        graph.workletModules.push(url);
        if (moduleFailure) throw new Error('worklet');
      },
    };
    createMediaStreamDestination() {
      return { stream };
    }
    // 软件增益级（macOS 耳机低延迟模式）所需的节点。
    createMediaStreamSource() {
      graph.sources++;
      const node = {
        tag: 'source',
        connect: (target) => graph.connections.push(`source->${target?.tag}`),
        disconnect() {},
      };
      return node;
    }
    createGain() {
      const node = {
        tag: 'gain',
        gain: { value: 1 },
        connect: (target) => graph.connections.push(`gain->${target?.tag}`),
        disconnect() {},
      };
      graph.gains.push(node);
      return node;
    }
    // 底噪抑制链路里最先插入的高通滤波器。
    createBiquadFilter() {
      const node = {
        tag: 'highpass',
        type: 'lowpass',
        frequency: { value: 0 },
        Q: { value: 0 },
        connect: (target) => graph.connections.push(`highpass->${target?.tag}`),
        disconnect() {},
      };
      graph.highpass.push(node);
      return node;
    }
    createDynamicsCompressor() {
      graph.compressors++;
      return {
        tag: 'compressor',
        threshold: { value: 0 },
        knee: { value: 0 },
        ratio: { value: 0 },
        attack: { value: 0 },
        release: { value: 0 },
        connect: (target) => graph.connections.push(`compressor->${target?.tag}`),
        disconnect() {},
      };
    }
    async resume() {
      if (resumeMode === 'reject') throw new Error('resume denied');
      if (resumeMode === 'hang') return new Promise(() => {});
      if (resumeMode === 'running') this.state = 'running';
    }
    async close() {
      this.state = 'closed';
    }
  }
  class Worklet {
    port = {
      messages: [],
      postMessage: (bytes) => this.port.messages.push(bytes),
      close: () => {
        this.closed = true;
      },
      // 真实 AudioWorkletProcessor 在构造时就端口上报 ready；主线程 start() 之后才投递，
      // 这里用同一语义模拟：start 时才把 ready 交给 onmessage。
      start: () => {
        this.port.started = true;
        if (readyFailure) return;
        if (this.port.onmessage) this.port.onmessage({ data: { type: 'ready' } });
      },
    };
    constructor(_context, name, options) {
      this.name = name;
      this.tag = name;
      this.options = options;
      nodes.push(this);
      if (name === 'mctier-denoise') graph.denoiseNodes.push(this);
    }
    connect(target) {
      graph.connections.push(`${this.tag}->${target?.tag}`);
    }
    disconnect() {
      graph.connections.push(`${this.tag}->(disconnect)`);
    }
  }
  const api = {
    isTauri: () => true,
    invoke: async (command, args) => {
      calls.push([command, args]);
      if (command === 'native_microphone_supported') return native;
      if (command === 'native_microphone_devices')
        return [{ deviceId: 'wasapi:mic', kind: 'audioinput', label: 'Mic' }];
      if (command === 'native_microphone_start' || command === 'recording_system_audio_start') {
        if (startFailure) throw startFailure;
        return { id: 'capture', deviceId: 'wasapi:mic', sampleRate: 48000 };
      }
      if (command === 'native_microphone_read')
        return new Promise((resolve, reject) => reads.push({ resolve, reject }));
    },
  };
  const platformContext = vm.createContext({ exports: {}, navigator: { platform } });
  vm.runInContext(platformCode, platformContext);
  const gainListeners = new Set();
  const denoiseListeners = new Set();
  const denoiseStatuses = [];
  // 底噪抑制模块的真实逻辑在 tests/noise-suppression.test.mjs 里覆盖；这里只需要
  // 一个能反映「是否启用 / 当前强度 / 实际是否生效」的桩，用来验证链路插在哪。
  const noiseSuppressionStub = {
    DENOISE_HIGHPASS_HZ: 85,
    DENOISE_PROCESSOR_NAME: 'mctier-denoise',
    denoiseStrength: () => denoiseLevel,
    noiseSuppressionActive: () => denoise,
    reportDenoiseRuntime: (status, detail = '') => denoiseStatuses.push({ status, detail }),
    subscribeDenoiseSettings: (fn) => {
      denoiseListeners.add(fn);
      return () => denoiseListeners.delete(fn);
    },
  };
  // 处理链（processing/chain、processing/registry、processing/denoiseStage）是真实的
  // TS 源码：这里用一个极小的按需转译加载器把它们跑起来，而不是用假实现顶掉——
  // 否则「降噪串在高通和增益之间」「握手失败要改回纯增益」这些断言就失去意义。
  const entryFile = path.resolve('src/services/voice/nativeMicrophone.ts');
  const moduleCache = new Map();
  const resolveRequire = (spec, fromFile) => {
    if (spec.includes('microphoneLevel')) return levelContext.exports;
    if (spec.includes('macEchoMode')) {
      return {
        macHeadphoneMode: () => headphoneMode,
        macMicGain: () => micGain,
        subscribeMacMicGain: (fn) => {
          gainListeners.add(fn);
          return () => gainListeners.delete(fn);
        },
      };
    }
    if (spec.includes('noiseSuppression')) return noiseSuppressionStub;
    if (spec.includes('platform')) return platformContext.exports;
    // `?url` / `?raw` 资源导入：值本身无关紧要（blob URL 由 URL.createObjectURL 造）。
    if (spec.includes('?url') || spec.includes('?raw')) return { default: 'worklet.js' };
    if (spec.includes('worklet') || spec.includes('Worklet')) return { default: 'worklet.js' };
    if (!spec.startsWith('.')) return api;
    const target = path.resolve(path.dirname(fromFile), spec);
    return loadTsModule(target.endsWith('.ts') ? target : `${target}.ts`);
  };
  function loadTsModule(fullPath) {
    if (moduleCache.has(fullPath)) return moduleCache.get(fullPath).exports;
    const js = ts.transpileModule(fs.readFileSync(fullPath, 'utf8'), {
      compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
    }).outputText;
    const module = { exports: {} };
    moduleCache.set(fullPath, module);
    const moduleContext = vm.createContext({
      exports: module.exports,
      module,
      require: (spec) => resolveRequire(spec, fullPath),
      AudioContext: Context,
      AudioWorkletNode: Worklet,
      ArrayBuffer,
      Blob,
      URL,
      DOMException,
      Event,
      window,
      console,
      ...timers,
      navigator: { platform },
    });
    vm.runInContext(js, moduleContext);
    return module.exports;
  }

  const context = vm.createContext({
    exports: {},
    require: (spec) => resolveRequire(spec, entryFile),
    AudioContext: Context,
    AudioWorkletNode: Worklet,
    ArrayBuffer,
    DOMException,
    Event,
    window,
    console,
    ...timers,
    // worklet 源码以 ?raw 内联、再用 blob URL 装进 AudioContext，需要这两个全局。
    URL,
    Blob,
    navigator: {
      platform,
      mediaDevices: {
        getUserMedia: async (options) => {
          browser.push(options);
          return stream;
        },
      },
    },
  });
  vm.runInContext(code, context);
  return {
    api: context.exports,
    calls,
    reads,
    nodes,
    contexts,
    browser,
    graph,
    gainListeners,
    denoiseListeners,
    denoiseLevel,
    denoiseStatuses,
    track,
    window,
  };
}
test('native enumeration never starts recording; Windows capture never asks the browser', async () => {
  const f = setup();
  const devices = await f.api.microphoneDevices();
  assert.equal(devices[0].deviceId, 'wasapi:mic');
  assert.ok(!f.calls.some(([name]) => name === 'native_microphone_start'));
  const stream = await f.api.openMicrophone('wasapi:mic', false);
  assert.equal(f.browser.length, 0);
  assert.equal(
    f.calls.find(([name]) => name === 'native_microphone_start')[1].systemProcessing,
    false
  );
  assert.equal(stream.getAudioTracks()[0].getSettings().sampleRate, 48000);
  stream.getTracks()[0].stop();
  stream.getTracks()[0].stop();
  await flush();
  assert.equal(f.calls.filter(([name]) => name === 'native_microphone_stop').length, 1);
  assert.equal(f.contexts[0].state, 'closed');
  assert.equal(f.nodes[0].closed, true);
});
test('device failure allows a fresh later attempt without browser fallback', async () => {
  const f = setup({ startFailure: 'Windows privacy blocked' });
  await assert.rejects(f.api.openMicrophone(), /Windows privacy blocked/);
  await assert.rejects(f.api.openMicrophone(), /Windows privacy blocked/);
  assert.equal(f.calls.filter(([name]) => name === 'native_microphone_start').length, 2);
  assert.equal(f.browser.length, 0);
});

test('native test meter reports quiet PCM without a second audio graph, and clears on stop', async () => {
  const f = setup();
  const stream = await f.api.openMicrophone();
  assert.equal(f.api.nativeMicrophoneLevel(stream), 0);
  const quiet = new Float32Array(960).fill(0.0013);
  // Previous linear display rounded this genuine signal to zero.
  assert.equal(Math.round(0.0013 * 300), 0);
  f.reads[0].resolve(quiet.buffer);
  await flush();
  assert.ok(f.api.nativeMicrophoneLevel(stream) > 0.0012);
  assert.ok(levelContext.exports.microphoneLevelPercent(f.api.nativeMicrophoneLevel(stream)) >= 3);
  f.reads[1].resolve(new Float32Array(960).fill(0.1).buffer);
  await flush();
  assert.ok(levelContext.exports.microphoneLevelPercent(f.api.nativeMicrophoneLevel(stream)) >= 66);
  stream.getTracks()[0].stop();
  assert.equal(f.api.nativeMicrophoneLevel(stream), 0);
  assert.equal(f.contexts.length, 1);
  const { pcmRms, microphoneLevelPercent } = levelContext.exports;
  assert.equal(microphoneLevelPercent(pcmRms(new Float32Array(960))), 0);
  assert.equal(microphoneLevelPercent(NaN), 0);
  assert.equal(microphoneLevelPercent(5), 100);
});
test('worklet initialization failure releases the native device', async () => {
  const f = setup({ moduleFailure: true });
  await assert.rejects(f.api.openMicrophone(), /worklet/);
  assert.equal(f.calls.filter(([name]) => name === 'native_microphone_stop').length, 1);
  assert.equal(f.contexts[0].state, 'closed');
});

test('suspended, rejected and timed out audio engines release capture instead of returning a silent stream', async () => {
  for (const resumeMode of ['suspended', 'reject', 'hang']) {
    const callbacks = new Map();
    let next = 0;
    const f = setup({
      resumeMode,
      timers: {
        setTimeout(callback) {
          callbacks.set(++next, callback);
          return next;
        },
        clearTimeout(id) {
          callbacks.delete(id);
        },
      },
    });
    const pending = assert.rejects(f.api.openMicrophone(), /音频引擎|resume denied/);
    await flush();
    if (resumeMode === 'hang') for (const callback of callbacks.values()) callback();
    await pending;
    assert.equal(f.contexts[0].state, 'closed');
    assert.equal(f.calls.filter(([name]) => name === 'native_microphone_stop').length, 1);
    assert.equal(f.reads.length, 0);
    assert.equal(callbacks.size, 0);
  }
});
test('queued PCM stays bounded until the audio thread consumes it', async () => {
  const f = setup();
  await f.api.openMicrophone();
  for (let i = 0; i < 6; i++) {
    f.reads[i].resolve(new ArrayBuffer(3840));
    await flush();
  }
  assert.equal(f.reads.length, 6);
  assert.equal(f.nodes[0].port.messages.length, 6);
  f.nodes[0].port.onmessage();
  await flush();
  assert.equal(f.reads.length, 7);
  f.window.dispatchEvent(new Event('beforeunload'));
  await flush();
  f.reads[6].resolve(new ArrayBuffer(3840));
  await flush();
  assert.equal(f.nodes[0].port.messages.length, 6);
  assert.equal(f.track.readyState, 'ended');
});
test('malformed packets or unplugging ends the track once and releases capture', async () => {
  for (const malformed of [false, true]) {
    const f = setup();
    await f.api.openMicrophone();
    let ended = 0;
    f.track.addEventListener('ended', () => ended++);
    if (malformed) f.reads[0].resolve(new ArrayBuffer(7));
    else f.reads[0].reject(new Error('unplugged'));
    await flush();
    assert.equal(ended, 1);
    assert.equal(f.track.readyState, 'ended');
    assert.equal(f.calls.filter(([name]) => name === 'native_microphone_stop').length, 1);
  }
});
test('other desktop backends retain their browser media path', async () => {
  const f = setup({ native: false });
  await f.api.openMicrophone('linux-mic');
  assert.equal(f.browser[0].audio.deviceId.ideal, 'linux-mic');
  assert.ok(!f.calls.some(([name]) => name === 'native_microphone_start'));
});

test('macOS uses the browser path for microphone capture, bypassing the native unit', async () => {
  // 未签名/ad-hoc 打包版里原生 AUHAL 输入回调不触发（coreaudiod 不认 TCC 授权），
  // 所以 macOS 麦克风直接走 WKWebView getUserMedia，根本不碰原生单元。
  // startFailure 即使设了也无所谓——原生路径不会被调用。
  const f = setup({ platform: 'MacIntel', startFailure: new Error('不应触发：原生路径已跳过') });
  const stream = await f.api.openMicrophone('coreaudio:BuiltInMicrophoneDevice', true);
  assert.equal(f.browser.length, 1, 'macOS 麦克风应直接走浏览器采集');
  assert.ok(!f.calls.some(([name]) => name === 'native_microphone_start'), '不应调用原生采集');
  // coreaudio: 前缀是 CoreAudio 的 UID，浏览器不认识，回退时置空用系统默认设备。
  assert.equal(f.browser[0].audio.deviceId, undefined);
  assert.equal(stream.getAudioTracks()[0].readyState, 'live');
});

test('macOS never falls back for system audio, which only the native path can capture', async () => {
  const f = setup({
    platform: 'MacIntel',
    startFailure: new Error('需要虚拟音频设备（如 BlackHole）'),
  });
  await assert.rejects(f.api.openMicrophone('', true, true, true), /BlackHole/);
  assert.equal(f.browser.length, 0);
});

test('macOS never opens the native microphone unit even when it would succeed', async () => {
  // 契约变更：macOS 不再走原生采集单元，一律用浏览器 getUserMedia。
  const f = setup({ platform: 'MacIntel' });
  const stream = await f.api.openMicrophone('coreaudio:BuiltInMicrophoneDevice');
  assert.equal(f.browser.length, 1, 'macOS 应直接用浏览器采集');
  assert.ok(!f.calls.some(([name]) => name === 'native_microphone_start'), '不应调用原生采集');
  assert.equal(stream.getAudioTracks()[0].readyState, 'live');
});

test('Windows never falls back to the browser on a native failure', async () => {
  const f = setup({ platform: 'Win32', startFailure: 'Windows privacy blocked' });
  await assert.rejects(f.api.openMicrophone(), /Windows privacy blocked/);
  assert.equal(f.browser.length, 0);
});

test('recording accepts batched PCM and backpressures by audio duration, not IPC count', async () => {
  const f = setup();
  const stream = await f.api.openMicrophone('', true, false, true);
  assert.equal(f.calls.find(([name]) => name === 'native_microphone_start')[1].recording, true);
  for (let i = 0; i < 2; i++) {
    f.reads[i].resolve(new ArrayBuffer(38400));
    await flush();
  }
  assert.equal(f.reads.length, 2);
  assert.equal(f.nodes[0].port.messages.length, 2);
  f.nodes[0].port.onmessage({ data: { underrun: 0, buffered: 9600 } });
  await flush();
  assert.equal(f.reads.length, 2, 'diagnostic messages must not acknowledge PCM');
  f.nodes[0].port.onmessage({ data: 'consumed' });
  await flush();
  assert.equal(f.reads.length, 3);
  stream.getTracks()[0].stop();
  await flush();
});

test('recording worklet absorbs batched delivery jitter without dropping samples', () => {
  let Processor;
  const messages = [];
  class Base {
    port = { postMessage: (message) => messages.push(message) };
  }
  const context = vm.createContext({
    AudioWorkletProcessor: Base,
    Float32Array,
    ArrayBuffer,
    registerProcessor: (_, type) => {
      Processor = type;
    },
  });
  vm.runInContext(
    fs.readFileSync('src/services/voice/nativeMicrophoneWorklet.js', 'utf8'),
    context
  );
  const p = new Processor({ processorOptions: { recording: true } });
  const output = new Float32Array(128);
  p.port.onmessage({ data: new Float32Array(9600).fill(0.25).buffer });
  p.process([], [[output]]);
  assert.ok(
    output.every((value) => value === 0),
    'wait for the initial jitter buffer'
  );
  p.port.onmessage({ data: new Float32Array(4800).fill(0.25).buffer });
  for (let i = 0; i < 1500; i++) {
    // 200 ms arrives in one IPC response, despite the audio renderer's 128-sample blocks.
    if (i > 0 && i % 75 === 0) p.port.onmessage({ data: new Float32Array(9600).fill(0.25).buffer });
    p.process([], [[output]]);
    assert.ok(
      output.every((value) => value === 0.25),
      `PCM gap at render quantum ${i}`
    );
  }
  assert.ok(messages.filter((m) => typeof m === 'object').every((m) => m.underrun === 0));
  assert.equal(messages.filter((m) => m === 'consumed').length, 200);
  assert.equal(p.buffer.length, 28800);
});

test('audio worklet renders PCM, sanitizes invalid samples, bounds latency and emits silence on underrun', () => {
  let Processor;
  class Base {
    port = { postMessage() {} };
  }
  const context = vm.createContext({
    AudioWorkletProcessor: Base,
    Float32Array,
    ArrayBuffer,
    registerProcessor: (_, type) => {
      Processor = type;
    },
  });
  vm.runInContext(
    fs.readFileSync('src/services/voice/nativeMicrophoneWorklet.js', 'utf8'),
    context
  );
  const p = new Processor();
  const samples = new Float32Array(960).fill(0.25);
  samples[0] = NaN;
  samples[1] = 2;
  p.port.onmessage({ data: samples.buffer });
  const output = new Float32Array(960);
  p.process([], [[output]]);
  assert.ok(output.every((value) => value === 0));
  p.port.onmessage({ data: new Float32Array(1920).fill(0.25).buffer });
  p.process([], [[output]]);
  assert.equal(output[0], 0);
  assert.equal(output[1], 1);
  assert.equal(output[2], 0.25);
  p.process([], [[output]]);
  p.process([], [[output]]);
  p.process([], [[output]]);
  assert.ok(output.every((value) => value === 0));
  p.port.onmessage({ data: samples.buffer });
  p.process([], [[output]]);
  assert.ok(
    output.every((value) => value === 0),
    'rebuffer after a stall rather than chop every arriving packet'
  );
  for (let i = 0; i < 20; i++) p.port.onmessage({ data: samples.buffer });
  assert.equal(p.length, 9600);
});

test('voice accepts catch-up batches while bounding all queued PCM by duration', async () => {
  const f = setup();
  const stream = await f.api.openMicrophone();
  try {
    f.reads[0].resolve(new ArrayBuffer(19200));
    await flush();
    f.reads[1].resolve(new ArrayBuffer(19200));
    await flush();
    assert.equal(f.nodes[0].port.messages.length, 2);
    assert.equal(f.reads.length, 2);
    for (let i = 0; i < 4; i++) f.nodes[0].port.onmessage({ data: 'consumed' });
    await flush();
    assert.equal(f.reads.length, 2);
    f.nodes[0].port.onmessage({ data: { underrun: 0, buffered: 5760 } });
    await flush();
    assert.equal(f.reads.length, 2);
    f.nodes[0].port.onmessage({ data: 'consumed' });
    await flush();
    assert.equal(f.reads.length, 3);
    assert.equal(f.track.readyState, 'live');
  } finally {
    stream.getTracks()[0].stop();
  }
});

test('voice PCM remains continuous under 40 ms screen-sharing IPC stalls', () => {
  let Processor;
  const messages = [];
  class Base {
    port = { postMessage: (message) => messages.push(message) };
  }
  const context = vm.createContext({
    AudioWorkletProcessor: Base,
    Float32Array,
    ArrayBuffer,
    registerProcessor: (_, type) => {
      Processor = type;
    },
  });
  vm.runInContext(
    fs.readFileSync('src/services/voice/nativeMicrophoneWorklet.js', 'utf8'),
    context
  );
  const p = new Processor();
  const source = Float32Array.from(
    { length: 2880 + 128 * 1500 },
    (_, i) => Math.sin((i * 2 * Math.PI * 440) / 48000) * 0.4
  );
  let sent = 2880;
  p.port.onmessage({ data: source.slice(0, sent).buffer });
  const output = new Float32Array(128);
  for (let quantum = 0; quantum < 1500; quantum++) {
    if (quantum > 0 && quantum % 15 === 0) {
      // Main-thread IPC returns two 20 ms packets together after each 40 ms stall.
      p.port.onmessage({ data: source.slice(sent, sent + 1920).buffer });
      sent += 1920;
    }
    p.process([], [[output]]);
    assert.deepEqual(
      output,
      source.slice(quantum * 128, (quantum + 1) * 128),
      `audio discontinuity at quantum ${quantum}`
    );
  }
  assert.ok(messages.filter((m) => typeof m === 'object').every((m) => m.underrun === 0));
  assert.equal(messages.filter((m) => m === 'consumed').length, 200);
});

test('macOS headphone mode disables every platform audio unit (VPIO) and restores level in software', async () => {
  // 平台处理只要有一项为 true，WebKit 就可能启用 VPIO 全双工单元 → 双向卡顿。
  // 因此耳机模式三项全关，改用我们自己的软件增益级补回音量（平台 AGC 也随之失去）。
  const f = setup({ platform: 'MacIntel', headphoneMode: true, micGain: 4 });
  await f.api.openMicrophone('', true);
  assert.equal(f.browser.length, 1);
  const { audio } = f.browser[0];
  assert.equal(audio.echoCancellation, false, '耳机模式必须关 AEC 以解除 VPIO 全双工瓶颈');
  assert.equal(audio.autoGainControl, false, '平台 AGC 与 AEC 同属 VPIO，一并关闭');
  assert.equal(audio.noiseSuppression, false, '平台降噪同属 VPIO，一并关闭');
  // 音量由软件增益级补回：必须有增益节点与限幅压缩器，且增益等于用户设定值。
  assert.equal(f.graph.sources, 1, '应把原始采集接入软件增益图');
  assert.equal(f.graph.gains.length, 1, '应创建一个增益节点');
  assert.equal(f.graph.gains[0].gain.value, 4, '增益应等于用户设定的麦克风音量');
  assert.equal(f.graph.compressors, 1, '应有限幅压缩器防止增益后削顶');
  // 实时拖动滑杆：订阅器直接更新活动 GainNode，无需重建麦克风流。
  assert.equal(f.gainListeners.size, 1, '应注册实时增益监听器');
  for (const fn of f.gainListeners) fn(6.5);
  assert.equal(f.graph.gains[0].gain.value, 6.5, '拖动滑杆应实时更新 GainNode.gain.value');
});

test('experimental denoise sits between the high-pass filter and the software gain', async () => {
  // 降噪必须在增益之前：增益默认 ×3，先放大再降噪等于把噪声一起放大，limiter 还会压出泵感。
  const f = setup({
    platform: 'MacIntel',
    headphoneMode: true,
    denoise: true,
    denoiseLevel: 'strong',
  });
  const stream = await f.api.openMicrophone('', true);
  assert.equal(f.graph.highpass.length, 1, '应插入高通滤波器切掉 85 Hz 以下的风噪');
  assert.equal(f.graph.highpass[0].type, 'highpass');
  assert.equal(f.graph.highpass[0].frequency.value, 85);
  assert.equal(f.graph.denoiseNodes.length, 1, '开启降噪时应插入一个 worklet 节点');
  assert.equal(f.graph.denoiseNodes[0].name, 'mctier-denoise');
  assert.equal(
    f.graph.denoiseNodes[0].options?.processorOptions?.strength,
    'strong',
    '初始强度应随建链一起传给 worklet'
  );
  assert.ok(
    f.graph.workletModules.some((url) => url.startsWith('blob:')),
    '应把降噪 worklet 以 blob URL 装进 AudioContext（自定义协议下 addModule 不可靠）'
  );
  // 处理器握手：只有确认它在跑才算「已生效」。
  assert.equal(f.graph.denoiseNodes[0].port.started, true, '应等待 worklet 端口就绪');
  assert.deepEqual(
    f.denoiseStatuses.map((entry) => entry.status),
    ['active'],
    '握手成功后应回报 active'
  );
  assert.ok(
    f.graph.connections.includes('highpass->mctier-denoise') &&
      f.graph.connections.includes('mctier-denoise->gain'),
    '降噪节点应串在高通与增益之间'
  );
  // 强度变化要能实时下发：拖动滑杆不应重建麦克风流。
  assert.equal(f.denoiseListeners.size, 1, '应注册强度监听器');
  for (const fn of f.denoiseListeners) fn({ enabled: true, strength: 'light' });
  const last = f.graph.denoiseNodes[0].port.messages.at(-1);
  // sandbox 里创建的对象原型与测试文件不同，逐字段比较。
  assert.equal(last.type, 'strength', '强度变化应以消息下发给 worklet');
  assert.equal(last.value, 'light');
  // 关麦时要一并注销订阅并关闭端口，否则反复开关麦克风会累积监听器。
  stream.getAudioTracks()[0].stop();
  assert.equal(f.denoiseListeners.size, 0, '停止麦克风后应注销强度监听器');
  assert.ok(f.graph.denoiseNodes[0].closed, '停止麦克风后应关闭 worklet 端口');
});

test('denoise stays out of the graph when it is off, keeping AEC-free capture untouched', async () => {
  const f = setup({ platform: 'MacIntel', headphoneMode: true, denoise: false });
  await f.api.openMicrophone('', true);
  assert.equal(f.graph.denoiseNodes.length, 0, '未开启降噪时不应插入 worklet');
  assert.equal(f.graph.highpass.length, 1, '高通始终保留：它是零成本且只切掉无用人声以下频段');
  assert.equal(f.graph.gains.length, 1, '纯增益链路仍然要补回音量');
});

test('denoise worklet failure falls back to the gain-only chain instead of muting the mic', async () => {
  // worklet 装不上（例如 CSP/资源缺失）时必须退回纯增益链路：有底噪也好过没有声音。
  const f = setup({
    platform: 'MacIntel',
    headphoneMode: true,
    denoise: true,
    moduleFailure: true,
  });
  const stream = await f.api.openMicrophone('', true);
  assert.ok(stream.getAudioTracks().length > 0, '仍应返回可用轨道');
  assert.equal(f.graph.denoiseNodes.length, 0, '加载失败不应保留半连接的处理节点');
  assert.equal(f.graph.gains.length, 1, '应退回纯增益链路');
});

test('denoise reports failure and rewires the graph when the processor never starts', async () => {
  // 打包后前端资源走自定义协议，addModule 可能 resolve 但处理器从不执行。
  // 这种情况必须：改回纯增益链路 + 明确回报 failed，而不是静默当成「开着」。
  const f = setup({
    platform: 'MacIntel',
    headphoneMode: true,
    denoise: true,
    readyFailure: true,
  });
  const stream = await f.api.openMicrophone('', true);
  assert.ok(stream.getAudioTracks().length > 0, '仍应返回可用轨道');
  assert.equal(f.graph.denoiseNodes[0].closed, true, '未启动的 worklet 端口应关闭');
  assert.deepEqual(
    f.denoiseStatuses.map((entry) => entry.status),
    ['failed'],
    '必须回报 failed，界面才能提示「未生效」'
  );
  // 图必须被改回 highpass → gain，否则信号会断在未执行的节点上。
  const highpassTargets = f.graph.connections
    .filter((pair) => pair.startsWith('highpass->'))
    .map((pair) => pair.split('->')[1]);
  assert.equal(
    highpassTargets.at(-1),
    'gain',
    `握手失败后高通必须直连增益，实际链路: ${highpassTargets.join(' → ')}`
  );
  assert.equal(f.graph.gains.length, 1);
});

test('macOS headphone mode releases the raw track when the processing context fails', async () => {
  // addModule/resume 失败时 applyMacMicrophoneGain 会抛出，调用方随后回退原始流；
  // 但失败的处理图不能继续持有麦克风，否则每次重试都会叠加一个活跃采集轨道。
  const f = setup({ platform: 'MacIntel', headphoneMode: true, resumeMode: 'reject' });
  const stream = await f.api.openMicrophone('', true);
  assert.equal(
    stream.getAudioTracks()[0].readyState,
    'live',
    '处理图失败时必须回退到仍可用的原始轨道'
  );
  assert.equal(f.contexts[0].state, 'closed', '失败处理图的 AudioContext 必须关闭');
});

test('macOS headphone mode preserves the raw stream deviceId and releases capture on stop', async () => {
  // 上层会用 getSettings().deviceId 比对设备；软件增益后的轨道必须沿用原始设备 id，
  // 否则会被误判为“设备没生效”而反复重开麦克风。stop() 也必须连带释放底层采集。
  const f = setup({ platform: 'MacIntel', headphoneMode: true });
  const stream = await f.api.openMicrophone('', true);
  const track = stream.getAudioTracks()[0];
  assert.equal(track.getSettings().deviceId, '', '原始 mock 轨道无 deviceId，应透传空值而非编造');
  track.stop();
  assert.equal(f.gainListeners.size, 0, '停止后应注销增益监听器');
  assert.equal(f.track.readyState, 'ended', '停止处理后轨道必须同时停止原始采集');
  assert.equal(f.contexts[0].state, 'closed', '停止后应关闭软件增益的 AudioContext');
});

test('macOS speaker (default) mode keeps full platform processing so speakers do not echo', async () => {
  const f = setup({ platform: 'MacIntel', headphoneMode: false });
  await f.api.openMicrophone('', true);
  const { audio } = f.browser[0];
  assert.equal(audio.echoCancellation, true, '外放需要 AEC');
  assert.equal(audio.autoGainControl, true);
  assert.equal(audio.noiseSuppression, true);
  assert.equal(f.graph.gains.length, 0, '非耳机模式不应插入软件增益级');
});

test('headphone mode is macOS-only: other platforms ignore the switch and keep full processing', async () => {
  // 非 macOS 平台不读这个开关，也不插入软件增益级，行为完全不变。
  const f = setup({ platform: 'Win32', headphoneMode: true, native: false });
  await f.api.openMicrophone('win-mic', true);
  const { audio } = f.browser[0];
  assert.equal(audio.echoCancellation, true);
  assert.equal(audio.autoGainControl, true);
  assert.equal(f.graph.gains.length, 0, '非 macOS 不应插入软件增益级');
});

test('voice meter still jumps while the software-gained headphone path captures quiet PCM', () => {
  // 仿真「电平条有跳动但声音很小」：电平由 AnalyserNode 读采集幅度，只要有信号就跳；
  // 音量大小是另一回事（增益）。两者可同时成立，正是用户观察到的现象。
  const { pcmRms, microphoneLevelPercent } = levelContext.exports;
  const quietSignal = new Float32Array(960).fill(0.004);
  const quietLevel = microphoneLevelPercent(pcmRms(quietSignal));
  assert.ok(quietLevel > 0, '小幅度信号仍让电平条跳动（用户看到的现象）');
  const normalSignal = new Float32Array(960).fill(0.08);
  const normalLevel = microphoneLevelPercent(pcmRms(normalSignal));
  assert.ok(normalLevel - quietLevel >= 20, '增益带来的提升应显著抬升可听音量/电平');
});

test('headphone mode never persists across an app restart (forgetting to turn it off self-heals)', () => {
  // 旧版本把开关写进 localStorage，用户忘了关会永久生效。现在读取只看内存态，
  // 启动时还主动清除残留值，所以重开软件一定回到安全默认。
  const fs2 = fs.readFileSync('src/services/voice/macEchoMode.ts', 'utf8');
  assert.match(fs2, /let sessionEnabled = false/, '开关状态必须以内存变量为准');
  assert.match(fs2, /export function resetMacHeadphoneModeOnStartup/, '必须提供启动重置入口');
  assert.match(fs2, /localStorage\.removeItem\(KEY\)/, '启动重置必须清掉旧的持久化值');
  // 读取路径不能直接读 localStorage，否则重启后残留值会复活。
  const reader = fs2.slice(
    fs2.indexOf('export function macHeadphoneMode'),
    fs2.indexOf('export function setMacHeadphoneMode')
  );
  assert.ok(!reader.includes('localStorage.getItem'), 'macHeadphoneMode 不得读取 localStorage');
  // App 启动时必须调用重置。
  const app = fs.readFileSync('src/App.tsx', 'utf8');
  assert.match(app, /resetMacHeadphoneModeOnStartup\(\)/, 'App 启动时必须重置低延迟模式');
});

test('speaker output is detected so low-latency mode auto-reverts instead of echoing', async () => {
  // 防呆：外放扬声器下不允许开低延迟（会回声）。检测逻辑以设备名判定，认不出时按耳机处理。
  const moduleCode = ts.transpileModule(
    fs.readFileSync('src/services/voice/macEchoMode.ts', 'utf8'),
    {
      compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
    }
  ).outputText;
  const store = new Map();
  const make = (label) =>
    vm.createContext({
      exports: {},
      console,
      localStorage: {
        getItem: (k) => store.get(k) ?? null,
        setItem: (k, v) => store.set(k, v),
        removeItem: (k) => store.delete(k),
      },
      navigator: {
        mediaDevices: {
          enumerateDevices: async () => [
            {
              kind: 'audiooutput',
              deviceId: 'default',
              groupId: 'g1',
              label: label ? `Default - ${label}` : '',
            },
            { kind: 'audiooutput', deviceId: 'real', groupId: 'g1', label },
          ],
        },
      },
    });
  const cases = [
    ['MacBook Pro 扬声器', true],
    ['Built-in Speaker', true],
    ['External Speakers', true],
    ['AirPods Pro', false],
    ['WH-1000XM4', false],
    ['Headphones', false],
    ['', false],
  ];
  for (const [label, expected] of cases) {
    const ctx = make(label);
    vm.runInContext(moduleCode, ctx);
    assert.equal(
      await ctx.exports.macOutputIsSpeaker(),
      expected,
      `label=${JSON.stringify(label)}`
    );
  }
});
