import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';
import ts from 'typescript';
import {
  NoiseSuppressor,
  STRENGTH_PRESETS,
  DENOISE_PROCESSOR_NAME,
} from '../src/services/voice/denoiseWorklet.js';

/**
 * 实验性底噪抑制的两块验证：
 * 1. DSP 本身（`denoiseWorklet.js` 里的 `NoiseSuppressor`）——直接跑合成信号，量化
 *    「稳态噪声压了多少」「语音损失多少」「分块方式是否影响输出」；
 * 2. 开关模块（`noiseSuppression.ts`）——默认关闭、持久化、以及「三个条件同时满足」
 *    才生效的判定。
 *
 * 链路插入位置与实时参数下发在 tests/native-microphone.test.mjs 里验证。
 */

const SR = 48000;

function rms(buffer, from = 0, to = buffer.length) {
  let sum = 0;
  for (let i = from; i < to; i++) sum += buffer[i] * buffer[i];
  return Math.sqrt(sum / Math.max(1, to - from));
}

/** 可复现的伪随机白噪声（不用 Math.random，测试必须稳定）。 */
function whiteNoise(length, amplitude, seed = 1) {
  const out = new Float32Array(length);
  let state = seed;
  for (let i = 0; i < length; i++) {
    state = (state * 1664525 + 1013904223) % 4294967296;
    out[i] = ((state / 4294967296) * 2 - 1) * amplitude;
  }
  return out;
}

/** 类语音信号：谐波堆 + 音节包络，用来量化「语音被保留了多少」。 */
function speechLike(length) {
  const out = new Float32Array(length);
  const partials = [
    [180, 0.4],
    [360, 0.25],
    [540, 0.15],
    [720, 0.1],
    [900, 0.07],
  ];
  for (let i = 0; i < length; i++) {
    const t = i / SR;
    const envelope = 0.5 + 0.5 * Math.sin(2 * Math.PI * 2.5 * t);
    let value = 0;
    for (const [frequency, amplitude] of partials) {
      value += amplitude * Math.sin(2 * Math.PI * frequency * t);
    }
    out[i] = value * envelope * 0.6;
  }
  return out;
}

function run(signal, strength = 'medium') {
  const suppressor = new NoiseSuppressor({ sampleRate: SR, strength });
  const output = new Float32Array(signal.length);
  suppressor.process(signal, output);
  return output;
}

/** 分块处理同一段信号，用来验证输出与 AudioWorklet 的 128 样本渲染块无关。 */
function runChunked(signal, chunk, strength = 'medium') {
  const suppressor = new NoiseSuppressor({ sampleRate: SR, strength });
  const output = new Float32Array(signal.length);
  for (let offset = 0; offset < signal.length; offset += chunk) {
    const length = Math.min(chunk, signal.length - offset);
    const block = new Float32Array(length);
    suppressor.process(signal.subarray(offset, offset + length), block);
    output.set(block, offset);
  }
  return output;
}

function attenuationDb(strength) {
  const input = whiteNoise(SR * 3, 0.05, 7);
  const output = run(input, strength);
  // 前 0.5 s 是噪声底收敛期，只量后面稳定的 2.5 s。
  const before = rms(input, SR / 2, input.length);
  const after = rms(output, SR / 2, output.length);
  return 20 * Math.log10(after / before);
}

test('稳态底噪被明显压低（风扇/空调/键盘这类非语音噪声）', () => {
  const db = attenuationDb('medium');
  assert.ok(db < -10, `中档强度至少应压掉 10 dB 稳态噪声，实测 ${db.toFixed(1)} dB`);
});

test('强度三档单调：强 > 中 > 轻', () => {
  const light = attenuationDb('light');
  const medium = attenuationDb('medium');
  const strong = attenuationDb('strong');
  assert.ok(
    strong < medium,
    `强档应比中档压得更狠：${strong.toFixed(1)} vs ${medium.toFixed(1)} dB`
  );
  assert.ok(medium < light, `中档应比轻档压得更狠：${medium.toFixed(1)} vs ${light.toFixed(1)} dB`);
  // 预置表本身也要保持单调，否则「调强反而更吵」这种 bug 会被文案掩盖。
  assert.ok(STRENGTH_PRESETS.strong.floorGain < STRENGTH_PRESETS.medium.floorGain);
  assert.ok(STRENGTH_PRESETS.medium.floorGain < STRENGTH_PRESETS.light.floorGain);
});

test('语音本身不被削掉：最响的语音段至少保留 60%', () => {
  const clean = speechLike(SR * 3);
  const noise = whiteNoise(SR * 3, 0.03, 13);
  const noisy = Float32Array.from(clean, (value, index) => value + noise[index]);
  const output = run(noisy, 'medium');

  // 取能量最集中的 100 ms 块比较：这是用户最在意的地方（说话时不能被压闷）。
  const block = Math.round(SR * 0.1);
  let peakClean = 0;
  let peakRatio = 0;
  for (let offset = 0; offset + block <= clean.length; offset += block) {
    const cleanRms = rms(clean, offset, offset + block);
    if (cleanRms <= peakClean) continue;
    peakClean = cleanRms;
    peakRatio = rms(output, offset, offset + block) / cleanRms;
  }
  assert.ok(peakRatio > 0.6, `语音应基本保留，实测最响段只剩 ${(peakRatio * 100).toFixed(0)}%`);
});

test('输出与分块方式无关（128 样本渲染块 = 整段处理）', () => {
  const signal = whiteNoise(SR, 0.08, 21);
  const whole = run(signal, 'medium');
  const chunked = runChunked(signal, 128, 'medium');
  let maxDiff = 0;
  for (let i = 0; i < whole.length; i++)
    maxDiff = Math.max(maxDiff, Math.abs(whole[i] - chunked[i]));
  assert.ok(maxDiff < 1e-6, `分块处理必须等价，实测最大偏差 ${maxDiff}`);
});

test('输出有限、有界，算法延迟不超过一个 FFT 帧', () => {
  const signal = whiteNoise(SR, 0.5, 31);
  const output = run(signal, 'strong');
  for (let i = 0; i < output.length; i++) {
    assert.ok(Number.isFinite(output[i]), `第 ${i} 个样本不是有限值`);
    assert.ok(Math.abs(output[i]) <= 2, `第 ${i} 个样本超出正常范围: ${output[i]}`);
  }
  // 前 256 个样本必须还是 0：缓冲区要攒够一帧才会吐出第一段输出。
  for (let i = 0; i < 256; i++) assert.equal(output[i], 0, `延迟区内第 ${i} 个样本应为 0`);
  // 延迟不超过一个 FFT 帧（512 样本 ≈ 10.7 ms）。
  let firstNonZero = 0;
  while (firstNonZero < output.length && output[firstNonZero] === 0) firstNonZero++;
  assert.ok(firstNonZero <= 512, `算法延迟应与一帧同量级，实测 ${firstNonZero} 样本`);
});

test('priming passthrough reconstructs samples without hop-rate modulation', () => {
  // Stay within the 25-frame priming period, when all spectral gains are unity.
  const input = Float32Array.from(
    { length: 4096 },
    (_, i) => 0.1 * Math.sin((2 * Math.PI * 1000 * i) / SR)
  );
  const output = run(input);
  for (let i = 1024; i < output.length; i++) {
    assert.ok(
      Math.abs(output[i] - input[i - 512]) < 1e-6,
      `sample ${i} must reconstruct the delayed input without amplitude modulation`
    );
  }
});

test('静音输入保持静音，且不会把参数 NaN 化', () => {
  const silence = new Float32Array(SR / 2);
  const output = run(silence, 'medium');
  for (const sample of output) assert.equal(sample, 0);
});

test('降噪器名字与 worklet 注册名一致', () => {
  assert.equal(DENOISE_PROCESSOR_NAME, 'mctier-denoise');
  // 开关模块里那份常量是给 TypeScript 用的（worklet 是纯 JS，没有类型），
  // 两边一旦不同步，建链时就会「找不到处理器」并静默退回纯增益链路。
  const { api } = loadSettings();
  assert.equal(api.DENOISE_PROCESSOR_NAME, DENOISE_PROCESSOR_NAME);
  assert.equal(api.DENOISE_HIGHPASS_HZ, 85);
});

/* ---------------------------------------------------------------- 开关模块 */

function loadSettings({ platform = 'MacIntel', headphoneMode = false, stored = {} } = {}) {
  const platformCode = ts.transpileModule(fs.readFileSync('src/utils/platform.ts', 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
  }).outputText;
  const platformContext = vm.createContext({ exports: {}, navigator: { platform } });
  vm.runInContext(platformCode, platformContext);

  const code = ts.transpileModule(
    fs.readFileSync('src/services/voice/noiseSuppression.ts', 'utf8'),
    {
      compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 },
    }
  ).outputText;

  const store = new Map(Object.entries(stored));
  const localStorage = {
    getItem: (key) => (store.has(key) ? store.get(key) : null),
    setItem: (key, value) => store.set(key, String(value)),
    removeItem: (key) => store.delete(key),
  };
  const context = vm.createContext({
    exports: {},
    console,
    localStorage,
    require: (path) =>
      path.includes('macEchoMode')
        ? { macHeadphoneMode: () => headphoneMode }
        : path.includes('platform')
          ? platformContext.exports
          : {},
  });
  vm.runInContext(code, context);
  return { api: context.exports, store };
}

test('底噪抑制默认关闭：实验性功能不替用户做决定', () => {
  const { api } = loadSettings();
  assert.equal(api.denoiseEnabled(), false);
  assert.equal(api.DENOISE_IS_EXPERIMENTAL, true, '实证通过前必须保留实验性标记');
  assert.equal(api.noiseSuppressionActive(), false);
});

test('三个条件同时满足才真正生效（macOS + 耳机低延迟模式 + 用户开启）', () => {
  const enabled = { mctier_macos_denoise_enabled: 'on' };
  assert.equal(
    loadSettings({ stored: enabled, headphoneMode: false }).api.noiseSuppressionActive(),
    false,
    '非耳机模式不该叠降噪（平台 NS 已在工作）'
  );
  assert.equal(
    loadSettings({ stored: enabled, headphoneMode: true }).api.noiseSuppressionActive(),
    true
  );
  assert.equal(
    loadSettings({
      platform: 'Win32',
      stored: enabled,
      headphoneMode: true,
    }).api.noiseSuppressionActive(),
    false,
    '非 macOS 不走这条链路'
  );
});

test('开关与强度持久化，非法强度回落到中档', () => {
  const { api, store } = loadSettings();
  const seen = [];
  const unsubscribe = api.subscribeDenoiseSettings((settings) => seen.push(settings));
  api.setDenoiseEnabled(true);
  api.setDenoiseStrength('strong');
  assert.equal(store.get('mctier_macos_denoise_enabled'), 'on');
  assert.equal(store.get('mctier_macos_denoise_strength'), 'strong');
  // 跨 realm 的对象原型不同，逐字段比较而不是 deepEqual。
  assert.equal(seen.at(-1).enabled, true, '变化应通知活动链路的订阅者');
  assert.equal(seen.at(-1).strength, 'strong');
  api.setDenoiseStrength('乱写的值');
  assert.equal(api.denoiseStrength(), 'medium', '非法强度必须回落到中档而不是让链路崩掉');
  unsubscribe();
  api.setDenoiseEnabled(false);
  assert.equal(store.has('mctier_macos_denoise_enabled'), false);
  assert.equal(seen.length, 3, '退订后不应再收到通知');
});
