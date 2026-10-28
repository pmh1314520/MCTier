import { denoiseStage } from './denoiseStage';
import type { StageDefinition } from './types';

/**
 * macOS 耳机低延迟模式下的软件处理链。**顺序即信号顺序**。
 *
 * 现在只有一节「实验性底噪抑制」。之所以做成表，是因为下一步要加的东西都符合
 * 同一个接口，加进来只需要在这里插一行，不用碰采集、轨道与 WebRTC 那边：
 *
 * - **人声门控**：按本机说话状态给整条链做软门限（快速开、慢速关 + 淡入淡出），
 *   解决「我不说话时房间底噪一直在传」；
 * - **更強的降噪**：RNNoise / DeepFilterNet 这类模型替换 `denoiseStage`，
 *   接口不变（`input/output/verify/setParam`）；
 * - **目标说话人提取**：需要声纹注册，成本高，单独评估后再决定是否上线。
 *
 * 顺序上要注意的死规矩：降噪必须在增益之前（先放大再降噪等于把噪声一起放大），
 * 门控放在最后一级（它要看到降噪后的信号再决定开合）。
 */
export function macVoiceProcessingStages(): StageDefinition[] {
  return [denoiseStage];
}
