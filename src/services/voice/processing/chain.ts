import type { ProcessingStage, StageContext, StageDefinition } from './types';

type Link = { from: AudioNode; to: AudioNode };

/**
 * 可插拔的麦克风处理链。
 *
 * 负责三件事，且只负责这三件事：
 * 1. 按定义顺序创建启用的 stage；
 * 2. 把它们串成 `source → stage₁ → stage₂ → … → target`（重新连线时先断开旧连接，
 *    避免同一个节点被连两次导致增益翻倍）；
 * 3. 在图连好、上下文 running 之后做一次 `verifyAll()`，把起不来的 stage 摘掉并重连。
 *
 * 它不知道降噪、门控、TSE 分别是什么，也不知道界面怎么显示——这些都在各自的
 * stage 定义里。这样换算法就是「换一个 stage」，不是「改一遍采集代码」。
 */
export class ProcessingChain {
  private readonly stages: ProcessingStage[] = [];
  private readonly links: Link[] = [];
  private source?: AudioNode;
  private target?: AudioNode;

  private constructor(
    private readonly context: StageContext,
    stages: ProcessingStage[]
  ) {
    this.stages = stages;
  }

  /** 按定义创建所有启用的 stage。单个 stage 创建失败不影响其它 stage。 */
  static async build(
    definitions: StageDefinition[],
    context: StageContext
  ): Promise<ProcessingChain> {
    const stages: ProcessingStage[] = [];
    for (const definition of definitions) {
      let enabled = false;
      try {
        enabled = definition.enabled();
      } catch (error) {
        context.diagnostic(`${definition.id}-error`, `启用判定抛错: ${String(error)}`);
        continue;
      }
      if (!enabled) continue;
      try {
        stages.push(await definition.create(context));
      } catch (error) {
        context.diagnostic(`${definition.id}-error`, `创建失败，已跳过: ${String(error)}`);
      }
    }
    return new ProcessingChain(context, stages);
  }

  /** 当前实际生效的 stage 顺序（测试与日志用）。 */
  get order(): string[] {
    return this.stages.map((stage) => stage.id);
  }

  has(stageId: string): boolean {
    return this.stages.some((stage) => stage.id === stageId);
  }

  /** 接线：`source → [stages] → target`。可以重复调用（内部先清旧连接）。 */
  wire(source: AudioNode | null, target: AudioNode): void {
    this.source = source ?? undefined;
    this.target = target;
    this.relink();
  }

  /**
   * 等每一级自检。返回 false 的级会被销毁并从这里摘掉，随后整条链重新连线——
   * 不重连的话信号会断在一个永远不会执行的节点上（听起来就是「麦克风没声」）。
   */
  async verifyAll(): Promise<void> {
    if (!this.stages.some((stage) => stage.verify)) return;
    const survivors: ProcessingStage[] = [];
    let removed = false;
    for (const stage of this.stages) {
      let ok = true;
      if (stage.verify) {
        try {
          ok = await stage.verify();
        } catch (error) {
          this.context.diagnostic(`${stage.id}-error`, `自检抛错: ${String(error)}`);
          ok = false;
        }
      }
      if (ok) {
        survivors.push(stage);
      } else {
        removed = true;
        try {
          stage.dispose();
        } catch {
          /* ignore */
        }
      }
    }
    if (removed) {
      this.stages.length = 0;
      this.stages.push(...survivors);
      this.relink();
    }
  }

  /** 运行期改参数，不重建音频图。 */
  setParam(stageId: string, name: string, value: unknown): void {
    const stage = this.stages.find((candidate) => candidate.id === stageId);
    try {
      stage?.setParam?.(name, value);
    } catch (error) {
      this.context.diagnostic(`${stageId}-error`, `设置参数 ${name} 失败: ${String(error)}`);
    }
  }

  dispose(): void {
    this.clearLinks();
    for (const stage of this.stages) {
      try {
        stage.dispose();
      } catch {
        /* ignore */
      }
    }
    this.stages.length = 0;
  }

  private clearLinks(): void {
    for (const link of this.links) {
      try {
        link.from.disconnect(link.to);
      } catch {
        /* 节点可能已经被别处断开，忽略 */
      }
    }
    this.links.length = 0;
  }

  private relink(): void {
    this.clearLinks();
    if (!this.target) return;
    let previous = this.source;
    for (const stage of this.stages) {
      if (previous) this.connect(previous, stage.input);
      previous = stage.output;
    }
    if (previous) this.connect(previous, this.target);
  }

  private connect(from: AudioNode, to: AudioNode): void {
    from.connect(to);
    this.links.push({ from, to });
  }
}
