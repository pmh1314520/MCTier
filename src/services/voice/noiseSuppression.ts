/**
 * macOS 实验性底噪抑制开关（仅耳机低延迟模式下生效）。
 *
 * # 为什么需要它
 *
 * 耳机低延迟模式关掉了 `echoCancellation` / `noiseSuppression` / `autoGainControl`
 * 三项平台处理（否则会把采集拽进 Apple 的 VPIO 全双工单元，双向通话卡顿）。代价是
 * 同时失去了平台的降噪，房间底噪、风扇、键盘会原样传给对方。这里用应用层降噪补回：
 * 只处理麦克风信号、与播放侧零耦合，不会重新引入那个卡顿。
 *
 * # 它是实验性功能
 *
 * 谱减类算法对人声干扰（室友说话）几乎无效，只对稳态噪声有效。所以界面上标了
 * 「实验性」，并且默认关闭、由用户主动打开。实地验证满意后把
 * {@link DENOISE_IS_EXPERIMENTAL} 置 `false` 即可去掉角标，其余逻辑不用动。
 *
 * # 生效条件（三个同时满足）
 *
 * 1. macOS；
 * 2. 耳机低延迟模式开启（只有这时才走本项目的软件处理链）；
 * 3. 用户打开了本开关。
 *
 * 不做会话级自动复位：降噪本身没有「忘了关就会出事」的风险（不像低延迟模式会让人
 * 听到回声），所以跨启动保留用户选择。
 */

import { isMacOSPlatform } from '../../utils/platform';
import { macHeadphoneMode } from './macEchoMode';

/** 三档强度，与 `denoiseWorklet.js` 里的 `STRENGTH_PRESETS` 对应。 */
export type DenoiseStrength = 'light' | 'medium' | 'strong';

export const DENOISE_STRENGTHS: DenoiseStrength[] = ['light', 'medium', 'strong'];

/**
 * 实验性标记：实地验证通过后改成 `false`，界面上的「实验性」角标会一起消失。
 * 保留这个常量而不是直接删文案，是为了让「什么时候从实验转正」这件事在代码里有据可查。
 */
export const DENOISE_IS_EXPERIMENTAL = true;

/** 高通截止频率：切掉 85 Hz 以下的风噪、桌面震动和直流漂移，人声基频不受影响。 */
export const DENOISE_HIGHPASS_HZ = 85;

/**
 * worklet 处理器名字。必须与 `denoiseWorklet.js` 里 `registerProcessor` 的名字一致，
 * 否则建链时 `new AudioWorkletNode(...)` 会抛错并静默退回纯增益链路。
 * `tests/noise-suppression.test.mjs` 里有一条测试专门盯这个一致性。
 */
export const DENOISE_PROCESSOR_NAME = 'mctier-denoise';

const ENABLED_KEY = 'mctier_macos_denoise_enabled';
const STRENGTH_KEY = 'mctier_macos_denoise_strength';

const DEFAULT_STRENGTH: DenoiseStrength = 'medium';

function readBoolean(key: string): boolean {
  try {
    return localStorage.getItem(key) === 'on';
  } catch {
    return false;
  }
}

function readStrength(): DenoiseStrength {
  try {
    const raw = localStorage.getItem(STRENGTH_KEY);
    return DENOISE_STRENGTHS.includes(raw as DenoiseStrength)
      ? (raw as DenoiseStrength)
      : DEFAULT_STRENGTH;
  } catch {
    return DEFAULT_STRENGTH;
  }
}

/** 用户是否打开了底噪抑制（默认关闭：实验性功能不主动替用户做决定）。 */
export function denoiseEnabled(): boolean {
  return readBoolean(ENABLED_KEY);
}

export function denoiseStrength(): DenoiseStrength {
  return readStrength();
}

/**
 * 现在是否应当在这条麦克风链路上插入降噪。
 *
 * 只在「耳机低延迟模式 + 用户开启」时成立：非耳机模式下平台自带的 NS 已经在工作，
 * 再叠一层只会让声音发闷。
 */
export function noiseSuppressionActive(): boolean {
  return isMacOSPlatform && macHeadphoneMode() && denoiseEnabled();
}

type DenoiseSettings = { enabled: boolean; strength: DenoiseStrength };

const LISTENERS = new Set<(settings: DenoiseSettings) => void>();

function notify(): void {
  const settings = { enabled: denoiseEnabled(), strength: denoiseStrength() };
  LISTENERS.forEach(listener => {
    try {
      listener(settings);
    } catch {
      /* 单个监听器异常不能影响其它监听器与调用方 */
    }
  });
}

/** 订阅设置变化：活动中的 worklet 用它实时改强度，无需重建麦克风流。 */
export function subscribeDenoiseSettings(
  listener: (settings: DenoiseSettings) => void,
): () => void {
  LISTENERS.add(listener);
  return () => LISTENERS.delete(listener);
}

export function setDenoiseEnabled(enabled: boolean): void {
  try {
    if (enabled) localStorage.setItem(ENABLED_KEY, 'on');
    else localStorage.removeItem(ENABLED_KEY);
  } catch {
    /* 存储不可用不影响本次会话的读取结果之外的行为 */
  }
  notify();
}

export function setDenoiseStrength(strength: DenoiseStrength): void {
  const next = DENOISE_STRENGTHS.includes(strength) ? strength : DEFAULT_STRENGTH;
  try {
    localStorage.setItem(STRENGTH_KEY, next);
  } catch {
    /* ignore */
  }
  notify();
}
