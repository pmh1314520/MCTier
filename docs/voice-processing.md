# 语音处理：方向与结构

本文说明 MCTier 麦克风侧（发送方向）音频处理的现状、明确承诺与不承诺的能力，以及
后续扩展的接口约定。修改音频算法前请先读这一页。

## 一、能力边界（先讲清楚不做什么）

| 干扰类型 | 例子 | 现在的处理 | 效果 |
|---|---|---|---|
| 稳态噪声 | 风扇、空调、机箱共振 | 高通 + 谱减 + 宽带噪声门 | 明显（合成白噪声实测 −27 dB @ 中档） |
| 瞬态噪声 | 键盘、椅子、桌面碰撞 | 宽带噪声门（说话间隙压下去） | 中等，说话时仍可能透出 |
| **他人语音** | 室友说话、电视、外放音乐 | **不处理** | **不会消除** |

第三行是硬限制：谱减/噪声门都是「语音 vs 非语音」的模型，室友说话属于语音，会被当作
内容保留。要真正去掉它只有三条路：

1. **近场拾音**（耳机自带麦，物理上就低 10–20 dB）——最有效、零成本；
2. **系统级语音隔离**（macOS 14+ 控制中心 → 麦克风模式）——若对 WKWebView 生效则白赚；
3. **目标说话人提取（TSE）**：录声纹 + 模型分离。成本高（模型 20–60 MB、CPU 5–8%、
   加 20–40 ms 延迟），同性别 + 混响环境下收益会明显缩水，需先做离线评估再决定。

因此界面上这类功能一律叫「底噪抑制」而不是「降噪/人声消除」，避免用户按错误预期评价。

## 二、为什么 macOS 上必须自己做

macOS 的 `echoCancellation` / `noiseSuppression` / `autoGainControl` 三项约束都会把采集
交给 Apple 的 **VPIO 全双工单元**。它把采集与播放耦合进同一个处理周期，双向同时通话时
成为瓶颈 → 卡顿；同时它会重采样并压低输入电平 → 「声音小」。所以「耳机低延迟模式」
三项全关，降噪/增益改由应用层实现，与播放侧零耦合。

## 三、结构

```
nativeMicrophone.ts              采集与轨道生命周期（getUserMedia / 原生采集）
  └─ applyMacMicrophoneGain      只有耳机低延迟模式走这里
       source → highpass(85Hz) → [ processing chain ] → gain(×3) → limiter → destination

processing/
  types.ts          StageDefinition / ProcessingStage：input、output、verify、setParam、dispose
  chain.ts          ProcessingChain：按序建、串、重连、自检、销毁
  registry.ts       macVoiceProcessingStages()：**顺序即信号顺序**，加功能只在这里插一行
  denoiseStage.ts   实验性底噪抑制（worklet + 握手 + 强度热更新 + 状态回报）
```

### 三条硬约定

1. **降噪必须在增益之前。** 增益默认 ×3，先放大再降噪等于把噪声一起放大，limiter 还会
   压出泵感。门控/更重的模型同理，都要在增益前。
2. **每一级都要能自检。** `verify()` 在图连好、`AudioContext` 进入 running 之后调用，
   返回 false 就把这一级摘掉并重新连线。原因：打包后的应用前端资源走自定义协议，
   AudioWorklet「模块装上了但处理器从不执行」是真实存在的失败模式；不校验就会出现
   「开关是绿的、其实什么都没做」——这正是此前的实际反馈。
3. **运行期改参数不重建音频图。** 强度滑杆通过 `setParam` / port 消息下发；只有开关
   变化才重建（`refreshMicrophoneProcessing`）。

### 接线为什么单独成类

AudioNode 的 `connect` 是**累加**的：同一条连线接两次，信号会被叠加两遍（音量翻倍、
降噪做两遍），听感上很难判断。`ProcessingChain` 集中管理连线并在重连前先断开，
`tests/voice-processing-chain.test.mjs` 专门守这一点。

## 四、Roadmap（按性价比排序）

1. **人声门控**（下一项）：按本机说话状态做软门限——快速开、慢速关、8–20 ms 淡入淡出，
   解决「我不说话时房间底噪一直在传」。放在链尾（它要看降噪后的信号）。
   注意：纯能量 VAD 无法区分「我」和「室友」，所以它只能压住**你不说话时**的底噪，
   室友大声说话时仍会通过——文案不能承诺更多。
2. **换更强的降噪模型**：RNNoise（wasm，48 kHz、10 ms 帧、CPU 1–2%）或 DeepFilterNet3
   （更准，CPU 5–15%）。替换 `denoiseStage` 即可，接口不变。
3. **目标说话人提取**：需要声纹注册与离线评估，单独立项。

## 五、怎么验证

```bash
# 合成信号回归（衰减量、三档单调、语音保留、分块等价、延迟）
node --test tests/noise-suppression.test.mjs

# 真实录音离线评估：输出噪声段/语音段 dB 变化与 RTF，并写出 A/B 用的 wav
node scripts/eval-denoise.mjs ~/Desktop/你的录音.wav medium
```

装机自检：设置 → 语音设备 → 开「耳机低延迟模式」→ 开「底噪抑制」→ 打开麦克风试音，
开关下面那行状态会显示 **已生效 / 未生效**；未生效时应用日志里有
`[AudioPipeline] denoise-error: …`，据此定位是加载失败还是处理器没启动。
