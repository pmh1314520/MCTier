import denoiseWorkletUrl from '../denoiseWorklet.js?url&no-inline';
import denoiseWorkletSource from '../denoiseWorklet.js?raw';
import {
  DENOISE_PROCESSOR_NAME,
  denoiseStrength,
  noiseSuppressionActive,
  reportDenoiseRuntime,
  subscribeDenoiseSettings,
} from '../noiseSuppression';
import type { StageContext, StageDefinition, ProcessingStage } from './types';

/** 等处理器回报 ready 的上限。超过即认为这一级起不来。 */
const READY_TIMEOUT_MS = 800;

/**
 * 把 worklet 源码装进 AudioContext。
 *
 * 优先用 blob URL（源码以 `?raw` 内联进 bundle）：打包后的应用前端资源走自定义协议，
 * 部分 WebKit 版本对 `addModule(自定义协议 URL)` 支持不完整——可能 resolve 了却从不
 * 执行处理器。blob: 属于同源脚本，行为稳定；blob 失败再退回资源 URL 兜底。
 */
async function addModule(ctx: AudioContext, diagnostic: StageContext['diagnostic']): Promise<void> {
  const url = URL.createObjectURL(
    new Blob([denoiseWorkletSource], { type: 'application/javascript' })
  );
  try {
    await ctx.audioWorklet.addModule(url);
    return;
  } catch (error) {
    diagnostic('denoise-module', `blob addModule 失败: ${String(error)}`);
  } finally {
    URL.revokeObjectURL(url);
  }
  await ctx.audioWorklet.addModule(denoiseWorkletUrl);
}

/** 处理器构造时会发 `{type:'ready'}`；收不到就说明它没被执行。 */
function waitForReady(node: AudioWorkletNode): Promise<boolean> {
  return new Promise((resolve) => {
    let settled = false;
    let timer: ReturnType<typeof setTimeout> | undefined;
    const finish = (ready: boolean) => {
      if (settled) return;
      settled = true;
      if (timer) clearTimeout(timer);
      resolve(ready);
    };
    timer = setTimeout(() => finish(false), READY_TIMEOUT_MS);
    node.port.onmessage = (event: MessageEvent) => {
      const data = event?.data;
      if (data && typeof data === 'object' && data.type === 'ready') finish(true);
    };
    try {
      node.port.start?.();
    } catch {
      /* ignore */
    }
  });
}

/**
 * 实验性底噪抑制（谱减 + 宽带噪声门）。
 *
 * 只在耳机低延迟模式下启用：那是唯一关掉平台音频处理、需要我们补降噪的链路。
 * 放在软件增益之前——先放大再降噪等于把噪声一起放大，limiter 还会压出泵感。
 */
export const denoiseStage: StageDefinition = {
  id: 'denoise',
  enabled: noiseSuppressionActive,
  async create(context): Promise<ProcessingStage> {
    const { ctx } = context;
    await addModule(ctx, context.diagnostic);
    const node = new AudioWorkletNode(ctx, DENOISE_PROCESSOR_NAME, {
      numberOfInputs: 1,
      numberOfOutputs: 1,
      outputChannelCount: [1],
      channelCount: 1,
      channelCountMode: 'explicit',
      processorOptions: { strength: denoiseStrength() },
    });
    let unsubscribe: (() => void) | undefined;
    let active = false;
    return {
      id: 'denoise',
      input: node,
      output: node,
      async verify(): Promise<boolean> {
        const ready = await waitForReady(node);
        if (!ready) {
          context.diagnostic('denoise-error', 'worklet 处理器未启动，回退纯增益链路');
          reportDenoiseRuntime('failed', '降噪处理器未启动');
          return false;
        }
        active = true;
        reportDenoiseRuntime('active');
        context.diagnostic('denoise', `已生效, strength=${denoiseStrength()}`);
        // 拖动强度滑杆只改 worklet 参数，不重建音频图。
        unsubscribe = subscribeDenoiseSettings(({ strength }) => {
          try {
            node.port.postMessage({ type: 'strength', value: strength });
          } catch {
            /* 端口已关闭时忽略 */
          }
        });
        return true;
      },
      setParam(name, value): void {
        if (name !== 'strength') return;
        try {
          node.port.postMessage({ type: 'strength', value });
        } catch {
          /* ignore */
        }
      },
      dispose(): void {
        unsubscribe?.();
        unsubscribe = undefined;
        try {
          node.port.close();
        } catch {
          /* ignore */
        }
        try {
          node.disconnect();
        } catch {
          /* ignore */
        }
        // 只有真的生效过才回到 idle；失败时保留 failed，界面才不会显示成「没在跑但也没报错」。
        if (active) reportDenoiseRuntime('idle');
      },
    };
  },
};
