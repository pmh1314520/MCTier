/**
 * macOS 实验性底噪抑制（AudioWorklet 实现）。
 *
 * # 它做什么 / 不做什么
 *
 * 做：抑制**稳态**噪声 —— 风扇、空调、机箱共振、键盘、椅子、街道底噪，以及说话间隙
 * 里残留的嘶声。做法是逐帧估计每个频点的噪声底（只在判定为「无语音」的帧上更新滑动
 * 平均，语音帧几乎冻结，因此噪声底不会把自己的声音学进去），再用 Wiener 型增益压掉
 * 明显低于噪声底的频点，最后叠一层宽带噪声门把「没说话的时刻」压下去。
 *
 * 不做：**它不分离人声**。宿舍里室友说话属于「语音」，而这类算法把语音当作要保留的
 * 内容，所以室友的声音照样会传出去（可能只轻几 dB）。真正的「只保留我的声音」需要
 * 目标说话人提取（声纹注册 + TSE 模型），那是另一套东西，不在本文件范围内。
 *
 * # 为什么不用平台的 noiseSuppression
 *
 * macOS 上 WebKit 的 `echoCancellation` / `noiseSuppression` / `autoGainControl` 都会把
 * 采集交给 Apple 的 VPIO 全双工单元，那正是「戴耳机 + 双向通话卡顿」的根因。所以耳机
 * 低延迟模式关掉了三项平台处理，降噪改由这里在 WebView 音频线程里自己做，与播放侧
 * 完全解耦。
 *
 * # 链路上的位置
 *
 * `source → highpass(85 Hz) → [本 worklet] → gain → limiter → destination`
 *
 * 必须在软件增益**之前**：增益默认 ×3，先放大再降噪等于把噪声一起放大，而且 limiter
 * 会把噪声压出泵感。
 *
 * # 设计取舍
 *
 * - 512 点 FFT、50% 重叠（hop 256），48 kHz 下每帧 10.7 ms，算法延迟约 1 帧；
 * - 只做前向 + 反向 FFT，不做跨帧频域矩阵，单核开销在 1% 量级；
 * - 所有缓冲在构造时一次性分配，`process` 内零分配，避免音频线程 GC 抖动；
 * - 前 25 帧（约 0.13 s）直通，让噪声底先收敛，避免开麦瞬间被自己的语音当成噪声。
 */

/** FFT 点数。48 kHz 下 512 点 = 10.67 ms。 */
const FFT_SIZE = 512;
/** 帧移，50% 重叠。 */
const HOP_SIZE = FFT_SIZE >> 1;
/** 噪声底估计：判定为「无语音」帧时向当前功率靠拢的系数（约 30 帧 / 160 ms 收敛）。 */
const NOISE_TRACK_NOISE_FRAME = 0.1;
/** 判定为「有语音」帧时几乎冻结噪声底，避免把自己的声音学成噪声。 */
const NOISE_TRACK_SPEECH_FRAME = 0.0005;
/** 宽带能量比低于此值即认为这一帧是纯噪声（语音一般远高于此）。 */
const NOISE_FRAME_RATIO = 2;
/** 噪声底偏置：略微高估比低估安全（低估会把自己的声音削掉）。 */
const NOISE_BIAS = 1.15;
/** 直通帧数：噪声底收敛期不做任何压制。 */
const PRIME_FRAMES = 25;
/** 增益上升（放开）系数：语音起始要快，否则字头会被吞掉。 */
const GAIN_ATTACK = 0.35;

/** 三档强度。`oversubtraction` 越大压得越狠，`floorGain` 决定残留底噪。 */
export const STRENGTH_PRESETS = {
  light: {
    oversubtraction: 1.1,
    floorGain: 0.2,
    gateRatio: 1.4,
    gateFloor: 0.45,
    release: 0.72,
  },
  medium: {
    oversubtraction: 1.7,
    floorGain: 0.12,
    gateRatio: 1.8,
    gateFloor: 0.22,
    release: 0.8,
  },
  strong: {
    oversubtraction: 2.5,
    floorGain: 0.06,
    gateRatio: 2.6,
    gateFloor: 0.1,
    release: 0.86,
  },
};

export const DENOISE_PROCESSOR_NAME = 'mctier-denoise';

/** 迭代基 2 复 FFT，构造时算好位反转表与旋转因子。 */
class Radix2Fft {
  constructor(size) {
    this.size = size;
    this.reversed = new Uint16Array(size);
    const bits = Math.log2(size);
    for (let i = 0; i < size; i++) {
      let value = 0;
      for (let bit = 0; bit < bits; bit++) value |= ((i >> bit) & 1) << (bits - 1 - bit);
      this.reversed[i] = value;
    }
    const half = size >> 1;
    this.cos = new Float64Array(half);
    this.sin = new Float64Array(half);
    for (let i = 0; i < half; i++) {
      const angle = (-2 * Math.PI * i) / size;
      this.cos[i] = Math.cos(angle);
      this.sin[i] = Math.sin(angle);
    }
  }

  transform(re, im, inverse = false) {
    const n = this.size;
    const reversed = this.reversed;
    for (let i = 0; i < n; i++) {
      const j = reversed[i];
      if (j > i) {
        const tr = re[i];
        re[i] = re[j];
        re[j] = tr;
        const ti = im[i];
        im[i] = im[j];
        im[j] = ti;
      }
    }
    for (let size = 2; size <= n; size <<= 1) {
      const half = size >> 1;
      const step = n / size;
      for (let start = 0; start < n; start += size) {
        for (let j = 0, k = 0; j < half; j++, k += step) {
          const c = this.cos[k];
          const s = inverse ? -this.sin[k] : this.sin[k];
          const a = start + j;
          const b = a + half;
          const xr = re[b] * c - im[b] * s;
          const xi = re[b] * s + im[b] * c;
          re[b] = re[a] - xr;
          im[b] = im[a] - xi;
          re[a] += xr;
          im[a] += xi;
        }
      }
    }
    if (inverse) {
      for (let i = 0; i < n; i++) {
        re[i] /= n;
        im[i] /= n;
      }
    }
  }
}

/**
 * 谱减 + 噪声门降噪器。
 *
 * 与宿主无关（不依赖 AudioWorklet 全局），可以直接在 Node 里跑，测试与离线评估共用
 * 同一份代码 —— 这样「测出来的效果」和「线上跑的效果」不会是两套实现。
 */
export class NoiseSuppressor {
  constructor({ sampleRate = 48000, strength = 'medium' } = {}) {
    this.sampleRate = sampleRate;
    this.frame = FFT_SIZE;
    this.hop = HOP_SIZE;
    const bins = (FFT_SIZE >> 1) + 1;

    this.window = new Float32Array(FFT_SIZE);
    for (let i = 0; i < FFT_SIZE; i++) {
      this.window[i] = 0.5 - 0.5 * Math.cos((2 * Math.PI * i) / FFT_SIZE);
    }
    // Hann 窗在分析与合成时各乘一次；50% 重叠的平方窗和不是常数。
    // 按 hop 内的位置归一化，否则即使增益为 1 也会产生周期性幅度调制。
    this.olaNorm = new Float32Array(HOP_SIZE);
    for (let i = 0; i < HOP_SIZE; i++) {
      this.olaNorm[i] = 1 / (
        this.window[i] * this.window[i] +
        this.window[i + HOP_SIZE] * this.window[i + HOP_SIZE]
      );
    }

    this.fft = new Radix2Fft(FFT_SIZE);
    this.re = new Float32Array(FFT_SIZE);
    this.im = new Float32Array(FFT_SIZE);
    this.power = new Float32Array(bins);
    this.noise = new Float32Array(bins).fill(1e6);
    this.rawGain = new Float32Array(bins).fill(1);
    this.smoothGain = new Float32Array(bins).fill(1);
    this.gain = new Float32Array(bins).fill(1);
    this.analysis = new Float32Array(FFT_SIZE);
    this.ola = new Float32Array(FFT_SIZE);
    this.pending = new Float32Array(HOP_SIZE);
    this.pendingLength = 0;
    this.ring = new Float32Array(FFT_SIZE * 2);
    this.ringRead = 0;
    this.ringLength = 0;
    this.gate = 1;
    this.frames = 0;
    this.setStrength(strength);
  }

  /** 切换强度。参数即时生效，不重置已收敛的噪声底（否则切换时会有一次「重新变吵」）。 */
  setStrength(strength) {
    const preset = STRENGTH_PRESETS[strength];
    this.preset = preset || STRENGTH_PRESETS.medium;
    this.strength = preset ? strength : 'medium';
  }

  reset() {
    this.power.fill(0);
    this.noise.fill(1e6);
    this.rawGain.fill(1);
    this.smoothGain.fill(1);
    this.gain.fill(1);
    this.analysis.fill(0);
    this.ola.fill(0);
    this.pending.fill(0);
    this.pendingLength = 0;
    this.ring.fill(0);
    this.ringRead = 0;
    this.ringLength = 0;
    this.gate = 1;
    this.frames = 0;
  }

  /**
   * 处理一段 PCM。`input` 与 `output` 等长，可任意长度（128 的渲染块和整段离线评估
   * 都走这里），输出与分块方式无关 —— 测试里固定了这一点。
   *
   * 前约一个 FFT 帧的输入会输出 0（算法延迟），之后 1:1 对齐。
   */
  process(input, output) {
    const length = Math.min(input.length, output.length);
    for (let i = 0; i < length; i++) {
      let value = 0;
      if (this.ringLength > 0) {
        value = this.ring[this.ringRead];
        this.ring[this.ringRead] = 0;
        this.ringRead = (this.ringRead + 1) % this.ring.length;
        this.ringLength--;
      }
      output[i] = value;
      this.pending[this.pendingLength++] = input[i];
      if (this.pendingLength === this.hop) {
        this._renderFrame();
        this.pendingLength = 0;
      }
    }
  }

  _renderFrame() {
    const frame = this.frame;
    const hop = this.hop;
    const bins = frame >> 1;
    const { re, im, window } = this;

    this.analysis.copyWithin(0, hop);
    this.analysis.set(this.pending, frame - hop);

    for (let i = 0; i < frame; i++) {
      re[i] = this.analysis[i] * window[i];
      im[i] = 0;
    }
    this.fft.transform(re, im, false);

    let frameEnergy = 0;
    for (let k = 0; k <= bins; k++) {
      const value = re[k] * re[k] + im[k] * im[k];
      this.power[k] = value;
      frameEnergy += value;
    }

    // 噪声底估计：用「宽带能量比」判断这一帧里有没有人说话。
    // - 纯噪声帧 → 噪声底按 0.1 的系数向当前功率靠拢（约 160 ms 收敛到稳态值）；
    // - 语音帧   → 几乎冻结，避免把自己的声音学成噪声。
    //
    // 这里**不用**最小值统计：随机噪声的最小值会随观测时长无界下降，实测纯白噪声跑
    // 3 秒就能把噪声底低估 400 倍，于是 posterior 极大、增益恒为 1，等于完全没有降噪。
    // 用「只在噪声帧上更新」的滑动平均，估计的是噪声均值本身，不会漂。
    if (this.frames === 0) {
      for (let k = 0; k <= bins; k++) this.noise[k] = this.power[k] > 1e-12 ? this.power[k] : 1e-12;
    }
    let noiseEnergy = 0;
    for (let k = 0; k <= bins; k++) noiseEnergy += this.noise[k];
    const speechFrame = frameEnergy > noiseEnergy * NOISE_FRAME_RATIO;
    const trackCoefficient = speechFrame ? NOISE_TRACK_SPEECH_FRAME : NOISE_TRACK_NOISE_FRAME;
    noiseEnergy = 0;
    for (let k = 0; k <= bins; k++) {
      const next = this.noise[k] + (this.power[k] - this.noise[k]) * trackCoefficient;
      this.noise[k] = next > 1e-12 ? next : 1e-12;
      noiseEnergy += this.noise[k];
    }

    const preset = this.preset;
    const active = this.frames >= PRIME_FRAMES;
    const raw = this.rawGain;

    for (let k = 0; k <= bins; k++) {
      const noisePower = this.noise[k] * NOISE_BIAS + 1e-12;
      const posterior = this.power[k] / noisePower;
      // Wiener 型增益：比硬谱减更平滑，音乐噪声（musical noise）明显更少。
      const subtracted = Math.max(posterior - preset.oversubtraction, 0);
      raw[k] = active ? subtracted / (subtracted + 1) : 1;
    }

    // 频域三点平滑，抹掉单频点的突变。
    const smooth = this.smoothGain;
    smooth[0] = raw[0] * 0.5 + raw[1] * 0.5;
    for (let k = 1; k < bins; k++) {
      smooth[k] = raw[k - 1] * 0.25 + raw[k] * 0.5 + raw[k + 1] * 0.25;
    }
    smooth[bins] = raw[bins] * 0.5 + raw[bins - 1] * 0.5;

    // 宽带门：整帧能量都贴着噪声底 → 没人在说话，多压一档。
    let gateTarget = 1;
    if (active) {
      const ratio = frameEnergy / (noiseEnergy + 1e-12);
      gateTarget = ratio < preset.gateRatio ? preset.gateFloor : 1;
    }
    // 开门快（不吞字头）、关门慢（不留缝隙咔哒声）。
    this.gate =
      gateTarget > this.gate
        ? this.gate * 0.5 + gateTarget * 0.5
        : this.gate * 0.85 + gateTarget * 0.15;
    const gate = this.gate;

    for (let k = 0; k <= bins; k++) {
      const target = Math.max(smooth[k], preset.floorGain) * gate;
      const previous = this.gain[k];
      const coefficient = target > previous ? GAIN_ATTACK : preset.release;
      const value = previous * coefficient + target * (1 - coefficient);
      this.gain[k] = value;
      re[k] *= value;
      im[k] *= value;
      if (k > 0 && k < bins) {
        re[frame - k] = re[k];
        im[frame - k] = -im[k];
      }
    }

    this.fft.transform(re, im, true);
    for (let i = 0; i < frame; i++) this.ola[i] += re[i] * window[i];

    const ring = this.ring;
    for (let i = 0; i < hop; i++) {
      const at = (this.ringRead + this.ringLength) % ring.length;
      ring[at] = this.ola[i] * this.olaNorm[i];
      this.ringLength++;
    }
    this.ola.copyWithin(0, hop);
    this.ola.fill(0, frame - hop);
    this.frames++;
  }
}

// AudioWorklet 宿主里注册处理器；Node（测试/离线评估）里只有上面的纯 DSP 可用。
// 这样一份实现同时服务线上与测试，不需要构建期内联。
if (typeof AudioWorkletProcessor === 'function' && typeof registerProcessor === 'function') {
  class DenoiseProcessor extends AudioWorkletProcessor {
    constructor(options) {
      super();
      const strength = options?.processorOptions?.strength || 'medium';
      this.suppressor = new NoiseSuppressor({ sampleRate, strength });
      this.port.onmessage = event => {
        const data = event?.data;
        if (data && typeof data === 'object' && data.type === 'strength') {
          this.suppressor.setStrength(data.value);
        }
        if (data && typeof data === 'object' && data.type === 'reset') {
          this.suppressor.reset();
        }
      };
      // 告诉主线程「处理器真的被调起来了」。打包后的应用走自定义协议，addModule
      // 有可能 resolve 但处理器从不执行；没有这个握手，降噪会静默失效而界面毫无提示。
      this.port.postMessage({ type: 'ready', strength: this.suppressor.strength });
    }

    process(inputs, outputs) {
      const input = inputs[0]?.[0];
      const output = outputs[0]?.[0];
      if (!output) return true;
      if (!input) {
        output.fill(0);
        return true;
      }
      this.suppressor.process(input, output);
      return true;
    }
  }
  registerProcessor(DENOISE_PROCESSOR_NAME, DenoiseProcessor);
}
