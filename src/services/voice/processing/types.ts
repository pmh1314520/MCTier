/**
 * 语音处理链的公共类型。
 *
 * 设计意图：把「对麦克风信号做了什么」变成可插拔的一级一级，而不是写死在
 * `applyMacMicrophoneGain` 里。这样后面换更强的算法（RNNoise、DeepFilterNet、
 * 甚至目标说话人提取）只需要新增一个 stage，不必碰采集/轨道/WebRTC 那边的代码。
 *
 * 每一级都必须能被**验证**：`verify()` 在图连好、AudioContext 进入 running 之后调用，
 * 返回 false 就把这一级摘掉并重新连线。打包后的应用前端资源走自定义协议，
 * AudioWorklet「装上了但不执行」是真实存在的失败模式，没有这一层校验就会出现
 * 「开关打开、其实什么都没做」。
 */

export type StageStatus = 'active' | 'failed' | 'idle';

export interface StageContext {
  ctx: AudioContext;
  /**
   * 写进 `report_audio_diagnostic`，落在应用日志里，便于事后排查。
   * 「是否生效」的对外状态由各 stage 自己回报（不同功能挂在不同的界面位置上）。
   */
  diagnostic(stage: string, detail: string): void;
}

export interface ProcessingStage {
  readonly id: string;
  /** 上游接这里。 */
  readonly input: AudioNode;
  /** 下游从这里接。 */
  readonly output: AudioNode;
  /** 图连好且上下文 running 之后调用；false = 这一级不可用，链路会把它摘掉。 */
  verify?(): Promise<boolean>;
  /** 运行期改参数（例如降噪强度），不应重建音频图。 */
  setParam?(name: string, value: unknown): void;
  dispose(): void;
}

export interface StageDefinition {
  readonly id: string;
  /** 由平台能力与用户设置共同决定；false 时这一级根本不会被创建。 */
  enabled(): boolean;
  create(context: StageContext): Promise<ProcessingStage>;
}
