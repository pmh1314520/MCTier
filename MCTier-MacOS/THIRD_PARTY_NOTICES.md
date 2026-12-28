# 第三方组件声明 / Third-Party Notices

本文件说明 MCTier 发布版本中包含的第三方组件、其许可证、来源、版本与修改状态。

This file documents the third-party components distributed with MCTier, together with
their licenses, upstream sources, versions and modification status.

最后更新 / Last updated: 2026-12-27（对应 MCTier 3.11.0）

---

## 1. 组件总览 / Component Summary

图片发送使用两端共用的 `shared/image-optimizer`：oxipng 10.2.1、turbojpeg 1.5.1 / libjpeg-turbo、webp 0.3.1 / libwebp、weezl 0.2.1、image 0.25.9 及 libdeflate。源码版本由该目录和桌面端的 Cargo.lock 固定，均未修改上游库；完整许可证随包分发于 `licenses/image-optimizer.txt`（Android assets 中为 `image-optimizer.txt`）。This software is based in part on the work of the Independent JPEG Group.

| 组件 | 来源 | 版本 | Commit | 许可证 | 是否修改 |
| --- | --- | --- | --- | --- | --- |
| EasyTier (Windows / Linux / macOS `easytier-core` / `easytier-cli`) | https://github.com/EasyTier/EasyTier | v2.7.2 | `2d5d1c9ee8538dbed4e3111f4f19e73a279a7d3c` | LGPL-3.0 | 是 / Yes（UDP 代理重连补丁；Windows 另关闭 faketcp，见 §4、§8） |
| EasyTier (Android `libeasytier_ffi.so` / `libeasytier_android_jni.so`) | https://github.com/EasyTier/EasyTier | v2.7.2 | `2d5d1c9ee8538dbed4e3111f4f19e73a279a7d3c` | LGPL-3.0 | 是 / Yes（同一 UDP 代理重连补丁，见 §5） |
| Wintun (`wintun.dll`) | https://www.wintun.net | 0.14.1 | — | Wintun Prebuilt Binaries License | 否 / No（见 §7） |
| WinDivert (`WinDivert64.sys`) | https://reqrypt.org/windivert.html | 2.2.2 | — | LGPL-3.0（双许可中所选分支） | 否 / No（见 §7） |
| LocalVQE (`liblocalvqe.so`，仅 Android 端) | https://github.com/localai-org/LocalVQE | 见 §9 | — | Apache-2.0 | 否 / No（见 §9） |
| GGML（内嵌于 LocalVQE） | https://github.com/ggerganov/ggml | 见 §9 | — | MIT | 否 / No（见 §9） |
| GTCRN 模型权重 (`*.gguf`，仅 Android 端) | https://huggingface.co/LocalAI-io/LocalVQE | pi-v1-49k-f32 | — | 训练数据含 CC BY 4.0 素材 | 否 / No（见 §9） |
| WebRTC | https://webrtc.googlesource.com/src | 见 §10 | — | BSD-3-Clause | 否 / No |

> 说明：本表覆盖 MCTier 分发物中所有**内嵌或随包分发**的第三方二进制与模型。
> 应用级依赖（npm / crate / Gradle）见 §10。

---

## 2. EasyTier 版权与许可证声明 / EasyTier Copyright and License

```
本软件使用 EasyTier 项目。
EasyTier Copyright (c) EasyTier contributors.
EasyTier is licensed under the GNU Lesser General Public License version 3.0 (LGPL-3.0).
Source: https://github.com/EasyTier/EasyTier
```

EasyTier 上游项目在其仓库根目录以 LGPL-3.0 授权（`LICENSE`，即 GNU LGPL-3.0 全文），
其 `easytier/Cargo.toml` 中 `authors = ["kkrainbow"]`、`license-file = "LICENSE"`。
MCTier 不对 EasyTier 的版权主体作任何额外主张。

许可证全文见本仓库：

- `LICENSE-LGPL-3.0.txt` — GNU Lesser General Public License v3.0 全文
- `LICENSE-GPL-3.0.txt` — GNU General Public License v3.0 全文（LGPL-3.0 以引用方式并入该许可证）
- `LGPL_LICENSE.txt` — 历史保留文件，内容同 LGPL-3.0 全文

---

## 3. 许可证边界 / License Boundary

- MCTier 自有代码使用 MCTier 自定义**源码可得（source-available）非商业**许可（见 `LICENSE`）。
- **本表及下文列出的全部第三方组件**（EasyTier、Wintun、WinDivert、
  LocalVQE、GGML、模型权重、WebRTC 及各应用级依赖），连同 MCTier 对它们所作的任何
  衍生或修改部分，**均不适用** MCTier 自定义许可，而继续按各自许可证授权。
- MCTier 自定义许可中的“禁止商业用途”“二次开发必须以相同协议开源”等条款
  **不适用于**上述任何第三方组件，也**不得**被解释为限制其许可证
  （LGPL-3.0、GPL-2.0、Apache-2.0、MIT、BSD-3-Clause、CC BY 4.0 等）
  赋予使用者的任何权利。
- 各组件许可证全文集中存放于 `licenses/`。

详细条款见 `LICENSE` 中的“第三方组件与许可证边界”一节。

### 3.1 许可证文本如何随发行版交付 / How License Texts Are Delivered

LGPL-3.0 要求许可证文本随发行版一同提供，因此两端均**不依赖联网**即可读到全文：

- **Windows 桌面端**：`src-tauri/tauri.conf.json` 的 `bundle.resources` 将 `LICENSE`、
  `THIRD_PARTY_NOTICES.md`、`licenses/*`（含 LGPL-3.0 与 GPL-3.0 全文）一并打进安装包的 `licenses/` 目录；应用「关于」窗口另有第三方组件声明区块。
- **Android 端**：`MCTier-Android/app/build.gradle.kts` 的 `syncLicenseAssets` 任务在构建时
  从仓库根目录复制 `LICENSE`（打包为 `LICENSE.txt`）、`LICENSE-LGPL-3.0.txt`、
  `LICENSE-GPL-3.0.txt`、`THIRD_PARTY_NOTICES.md` 进 APK 的 `assets/`；
  「关于 → 开源许可与第三方组件」可直接在应用内查看这些全文。
  这些文件由构建任务从**单一来源**同步，不存在与仓库根目录不一致的副本；
  `isShrinkResources` 不会移除 `assets/` 下的文件（已在 release 产物中核验）。

---

## 4. 桌面端 EasyTier 集成 / Desktop Integration

MCTier 启动独立的 `easytier-core` 进程，通过 `easytier-cli` 和回环 RPC 接口读取状态。
Windows 版使用下列自行构建的文件（见 §8），**不是**上游 ZIP 中的同名程序。
Linux 与 macOS 在目标架构从同一份已修补的源码构建，由各自的构建脚本记录校验值。以下 Windows 校验值对应本地候选包。

2026-12-27，MCTier 贡献者修改了 `easytier-core/src/gateway/proxy/udp_proxy_engine.rs`：UDP 代理的返回路径按来源节点 ID、来源和目标地址及端口区分。补丁和测试沿用 EasyTier 的 LGPL-3.0 许可。
All platforms include the MCTier UDP proxy reconnect patch (LGPL-3.0, 2026-12-27); upstream binaries do not contain it.

| 文件 / File | SHA-256 |
| --- | --- |
| Windows `easytier-core.exe` | `CD804DCAD47031F501B6E1D51B54A28FA483D5490A9DD470B60D9470AACEDD8D` |
| Windows `easytier-cli.exe` | `0F454344A2F943C5B8D197F3643ED9139B0F06A532CB34C6AEE7AC00C01CCE12` |

---

## 5. Android 端 EasyTier 集成 / Android Integration

Android 通过 `com.easytier.jni.EasyTierJNI` 调用随 APK 分发的 arm64-v8a 共享库。
两个库由 §4 所述同一份已修补的源码构建。JNI 库编入了 FFI crate，不通过 `DT_NEEDED` 引用单独的 FFI `.so`。
修改 FFI 后应重建并替换**两个**文件。下列校验值对应仓库 `jniLibs` 中的输入文件。

| 文件 / File | SHA-256 |
| --- | --- |
| `libeasytier_android_jni.so` | `95D0380292FEE3649C6EF013E7718D2CC0250F0D4EB11C4FA74C934DD10AB7B9` |
| `libeasytier_ffi.so` | `1E13A00D74FAA61E04053C270EEE3D340F80A6590FF3D75BBF629466EE4D1A3A` |

---

## 6. 源码获取方式 / How to Obtain the Corresponding Source

- [EasyTier v2.7.2 源码](https://github.com/EasyTier/EasyTier/tree/2d5d1c9ee8538dbed4e3111f4f19e73a279a7d3c)（所有平台同一提交），[官方发行文件及校验值](https://github.com/EasyTier/EasyTier/releases/tag/v2.7.2)。
- [MCTier 源码与构建脚本](https://github.com/pmh1314520/MCTier)：Windows `scripts/build-easytier-npcap-free.ps1`，Linux `MCTier-Linux/scripts/fetch-binaries.sh`，macOS `MCTier-MacOS/scripts/build-easytier.sh`。
- Android：默认使用 `MCTier-Android/scripts/build-easytier-jni.ps1`（只传 `-EasyTierRoot` 时按原样构建自定义源码），可按 `docs/android/rebuild-with-modified-easytier.md` 自行修改、重新构建、签名和安装。
- [MCTier 3.11.0 对应源码与补丁](https://github.com/pmh1314520/MCTier/blob/5f13532c93fa18e8d2c97552cf3c48649f3d53f5/patches/easytier-2.7.2-udp-rejoin.patch)：`patches/easytier-2.7.2-udp-rejoin.patch`，SHA-256 `5963266A814D406C5404EA95F31BDA350C9AE8C64C084087B7CD107BDEB0771A`。可在本版本的 MCTier 仓库根目录执行 `node scripts/prepare-easytier.mjs prepare <新目录>`，自动检出上游固定版本、应用补丁并校验修改后的源码。旧版 2.6.0 补丁不适用于本版。
- 编译器版本、构建路径与编译参数可能导致重新构建的二进制校验值不同。

---

## 7. Windows 端其他内嵌二进制 / Other Bundled Windows Binaries

以下二进制随 EasyTier 官方 Windows 发布包一同获得，构建时内嵌进 `MCTier.exe`，
运行期由 `resource_manager.rs` 释放到应用数据目录，供 `easytier-core.exe` 使用。
均**未经修改**，SHA-256 可独立复核。两者均允许随本项目再分发。

| 组件 | 版本 | 许可证 | 版权 | SHA-256 | 是否修改 |
| --- | --- | --- | --- | --- | --- |
| `wintun.dll` | 0.14.1 (amd64) | Wintun Prebuilt Binaries License | Copyright (C) 2018-2021 WireGuard LLC. All Rights Reserved. | `E5DA8447DC2C320EDC0FC52FA01885C103DE8C118481F683643CACC3220DAFCE` | 否 |
| `WinDivert64.sys` | 2.2.2 | **LGPL-3.0**（双许可中所选分支） | Copyright (C) Basil Nemeth / WinDivert contributors | `8DA085332782708D8767BCACE5327A6EC7283C17CFB85E40B03CD2323A90DDC2` | 否 |

### Wintun

Wintun 官方 `Prebuilt Binaries License` 全文见 `licenses/LICENSE-Wintun.txt`
（取自 `https://www.wintun.net/builds/wintun-0.14.1.zip` 内 `wintun/LICENSE.txt`）。

MCTier 仅通过官方 `wintun.h` 暴露的 Permitted API 间接使用该库（由 EasyTier 调用），
未反向工程、未修改、未移除任何版权或专有声明，符合其 §3(b)(c)(d)。

依其 §3(e)：**WireGuard LLC、WireGuard 项目与 Wintun 项目均未对 MCTier 作任何背书。**

### WinDivert

WinDivert 采用 LGPL-3.0 / GPL-2.0 双许可。**MCTier 选择 LGPL-3.0 分支。**

- LGPL-3.0 全文：`licenses/LICENSE-LGPL-3.0.txt`
- GPL-3.0 全文（LGPL-3.0 引用并入）：`licenses/LICENSE-GPL-3.0.txt`
- GPL-2.0 全文（另一可选分支，一并提供以便复核）：`licenses/LICENSE-GPL-2.0.txt`
- 上游：https://reqrypt.org/windivert.html

WinDivert 属 §3 许可证边界所述的 LGPL 组件，MCTier 自定义协议同样**不适用**于它。

---

## 8. Windows Npcap 依赖的移除 / Removal of the Npcap Dependency

官方 Windows v2.7.2 的 core 导入 `Packet.dll`。本项目不分发该程序，也不分发 Npcap 文件。
`scripts/fetch-binaries.ps1` 只从官方压缩包中提取所需驱动和开发用的 Web 工具。
`scripts/build-easytier-npcap-free.ps1` 校验 tag 指向的提交后，使用 `cargo build --locked`
和显式特性列表构建 core 与 cli，保留除 `faketcp` 外的默认特性，源码修改仅为 §4 的 UDP 代理补丁。
该脚本检查两份 PE 的导入表及版本，发现 `Packet.dll` 或其他 pcap 导入时终止。
本版 Windows 内核不提供 FakeTCP；普通 TCP、UDP、QUIC 不依赖该特性。

---

## 9. LocalVQE / GGML / 模型权重 / LocalVQE, GGML and Model Weights

> **桌面端已移除**：桌面端不再做任何语音降噪/回声消除处理，改为直接发送未经处理的
> 麦克风原声。原先随前端分发的 Web 版 LocalVQE 资产（`localvqe.wasm`、`localvqe.js`、
> `localvqe-worker.js`、`localvqe-bridge-worklet.js`、`localvqe-pi-v1-49k-f32.gguf`）
> 以及纯 Rust 的 `sonora` APM 依赖均已从仓库与发布物中删除。本节现仅适用于 Android 端。

| 组件 | 平台 | 许可证 | SHA-256 |
| --- | --- | --- | --- |
| `liblocalvqe.so` | Android | Apache-2.0（含 GGML，MIT） | `F89813078AE254854807BF2577F59CA42691CAE6E94C4DDFC01DFE2260EF2B51` |
| `localvqe-pi-v1-49k-f32.gguf` | Android | 模型权重，见下 | `0E0C82A8E9703E818B64DEDD0FC306394CF5BBB59FCEC1CCCA82099D352D0C26` |

- **LocalVQE**：Apache-2.0，https://github.com/localai-org/LocalVQE
  （全文：`licenses/LICENSE-Apache-2.0.txt`）
- **GGML**：MIT，Copyright (c) 2023 Georgi Gerganov，https://github.com/ggerganov/ggml
  （全文：`licenses/LICENSE-MIT.txt`）。`liblocalvqe.so` 中包含 `ggml_*` 符号，即运行时静态包含 GGML。
- **模型权重**：GTCRN 结构，模型来源 https://huggingface.co/LocalAI-io/LocalVQE 。
  其训练数据来自 **ICASSP 2023 Deep Noise Suppression (DNS) Challenge**
  与 **AEC Challenge**（Microsoft，**CC BY 4.0**）。按 CC BY 4.0 要求保留数据集署名：

  ```
  Portions of the training data are derived from the Microsoft DNS Challenge
  and AEC Challenge datasets, licensed under Creative Commons Attribution 4.0
  International (CC BY 4.0).
  https://creativecommons.org/licenses/by/4.0/
  ```

- **安全说明**：Android 端音频增强全程在本地完成，麦克风与播放音频不会被上传。

---

## 10. 应用依赖 / Application Dependencies

以下为主要直接依赖；完整清单可分别用 `npm ls`、`cargo tree`、Gradle 依赖报告生成，
其许可证文本随各自包分发。

**Android（Gradle）**

| 依赖 | 版本 | 许可证 |
| --- | --- | --- |
| `io.github.webrtc-sdk:android` | 144.7559.09 | BSD-3-Clause（The WebRTC project authors） |
| `com.squareup.okhttp3:okhttp` | 4.12.0 | Apache-2.0 |
| `org.nanohttpd:nanohttpd` | 2.3.1 | BSD-3-Clause |
| `com.google.zxing:core` | 3.5.3 | Apache-2.0 |
| `com.journeyapps:zxing-android-embedded` | 4.3.0 | Apache-2.0 |
| `top.yukonga.miuix.kmp:miuix` | 0.8.8 | Apache-2.0 |
| `org.jetbrains.kotlinx:kotlinx-*` | 见 `build.gradle.kts` | Apache-2.0 |
| `androidx.*` / Compose BOM | 见 `build.gradle.kts` | Apache-2.0 |

**桌面端**：Tauri 2（Apache-2.0 / MIT）、React（MIT）、Ant Design（MIT）、
axum / tokio / serde 等 Rust crate（多为 Apache-2.0 / MIT 双许可）。

桌面构建还使用以下维护版本。仓库的非商业许可不覆盖这些第三方源码：

- [tauri-plugin-single-instance 2.5.5](https://crates.io/crates/tauri-plugin-single-instance/2.5.5)（Copyright 2019–2023 Tauri Programme within The Commons Conservancy，Apache-2.0 或 MIT）。`vendor/tauri-plugin-single-instance/` 保留上游许可；MCTier 将 Linux 实现和测试适配到 zbus 6 及 Tauri 的异步运行时，保留原 D-Bus 接口。Windows、macOS 的插件实现不变。
- [sherpa-onnx-sys 1.13.8](https://crates.io/crates/sherpa-onnx-sys/1.13.8)（Apache-2.0）。`vendor/sherpa-onnx-sys/` 保留上游绑定与许可，仅调整构建清单及脚本。各桌面架构在解压前按固定 SHA-256 核对官方静态库，未改动原生库或 Android AAR。
- Linux 的系统凭据存储使用 `keyring-core`、`dbus-secret-service-keyring-store`（MIT 或 Apache-2.0），沿用加密的 Secret Service 会话。桌面时间处理使用 Jiff（MIT 或 Unlicense）。

常用许可证全文集中存放于 `licenses/`：Apache-2.0、MIT、BSD-3-Clause、
GPL-2.0、GPL-3.0、LGPL-3.0、Wintun Prebuilt Binaries License。

---

## 11. 商标与非官方声明 / Trademarks and Non-Affiliation

```
本项目不是官方 Minecraft 产品，未获 Mojang Studios 或 Microsoft 批准、认可、关联或背书。
Minecraft 是 Mojang Synergies AB 及其关联主体的商标。

This project is not an official Minecraft product. It is not approved by or
associated with Mojang Studios or Microsoft. Minecraft is a trademark of
Mojang Synergies AB.
```

Wintun / WireGuard 相关声明见 §7。

---

## 12. 默认服务与元数据披露 / Default Services and Metadata Disclosure

使用**默认**配置时会连接以下由项目方或第三方运营的服务；自建部署可完全避免：

| 服务 | 默认地址 | 服务端可见的元数据 |
| --- | --- | --- |
| 信令服务器 | `wss://mctier.pmhs.top/signaling` | 客户端公网 IP、连接时间、大厅标识、成员数与昵称、客户端版本 |
| EasyTier 节点 | `udp://us01.225284.xyz:11010` | 客户端公网 IP、连接时间、流量特征（作为中继时转发加密流量） |
| 版本检查 | `https://gitee.com/api/v5/repos/peng-minghang/mctier/tags` | 请求发起 IP 与时间（由 Gitee 记录） |

- **用途**：信令用于成员发现与房间管理；EasyTier 节点用于 P2P 打洞与必要时中继；
  版本检查用于提示新版本。
- **保留期限与删除**：项目方自建服务仅保留运行期必要的连接状态，不做长期用户画像；
  如需删除相关记录可通过仓库 issue 或作者联系方式提出。第三方服务（Gitee）的数据
  处理遵循其自身政策。
- **澄清**：应用内"本地数据统计绝不上报网络"仅指**本地使用统计**功能不外发；
  它**不代表**所有功能都不访问网络 —— 组网、信令、版本检查按上表访问对应服务。
- 可在设置中更换为自建信令与自建 EasyTier 节点，从而不接触上述默认服务。

---

## 13. 维护承诺 / Maintenance Commitment

每次升级第三方组件时，MCTier 将同步更新本文件中的：版本号、commit SHA、修改状态、
补丁文件与二进制 SHA-256，并在发布说明中一并记录。

## 14. 本地文件预览与语音转写 / Local Preview and Transcription

- `pdfjs-dist` 6.3.289 (Apache-2.0): https://github.com/mozilla/pdf.js . Used without source changes for desktop canvas PDF rendering with MCTier controls. Worker, CMaps, fonts and decoder WASM are bundled locally under `pdfjs/`, including their license files. The built-in browser PDF viewer is not used.

- `@aiden0z/pptx-renderer` 1.3.0 (Apache-2.0): https://github.com/aiden0z/pptx-renderer . Used without source changes to render PPTX slide pages on desktop and Android. Embedded fonts and supported shapes retain their source appearance; complex effects may differ from PowerPoint.
- `libarchive.js` 2.0.2 (MIT), using libarchive (BSD): https://github.com/nika-begiashvili/libarchivejs . The build inlines WASM and replaces the worker's `import.meta.url` with `self.location.href` for opaque sandbox compatibility. Only archive headers are listed; entries are not extracted.
- `sherpa-onnx` 1.13.8 (Apache-2.0): https://github.com/k2-fsa/sherpa-onnx . Desktop uses its static Rust/C API; Android uses the official JNI AAR. AAR SHA-256: `633c24321e06b1fe79feafa03ea16cbc0f8a286641e2da3559bac91bdb13bd96`.
- Zipformer-CTC int8 Chinese model: https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-small-ctc-zh-int8-2025-04-01 . Both clients bundle gzip-compressed model data and tokens (less than 20,000,000 bytes combined); the revision, extracted sizes and SHA-256 values are pinned in `shared/speech-model.json`. Build machines obtain and verify the assets. Installed clients decompress and verify them locally on first transcription and reuse the verified cache, without network requests. Voice data is processed locally and is not uploaded. This compact model targets Mandarin rather than the previous multilingual SenseVoice model.

Preview engine license texts are bundled with the generated offline viewer assets. The speech model is bundled with the installer as described above. System Office conversion, where available, runs locally with macro automation disabled.
