# macOS 游戏采集与离线降噪开发经验

项目为 SNKWZ Game Recorder V0.1。记录日期为 2026-12-03（日本时间）。开发和基础验证在 Windows 10 x64 进行，目标环境为 macOS 14+、Mac mini M2 Pro、GC553G2 和外接麦克风。

## 先验证一段完整录制

第一轮用动态测试图、48 kHz 立体声游戏音和 44.1 kHz 单声道麦克风音验证链路。模拟源复用正式录制的格式转换、降噪、混音和 MP4 写入，界面和文件名均标明“模拟”。先录约 10 秒，再分别静音游戏和麦克风。短样本能同时检查声源路由、文件封装和停止录制后的收尾，也便于在没有采集卡时复现问题。合成噪声适合回归处理逻辑，真实语音和按键重叠时的自然度仍需听测。

本项目用 SwiftUI 和 AppKit 做单窗口界面，AVFoundation 采集与预览，AVAudioConverter 转换 PCM，AVAssetWriter 写 MP4，并通过 VideoToolbox 编码器描述键要求硬件编码。录制以设备报告的分辨率和帧率为候选，单独显示实测 FPS。59.94 和 60 保持为不同的帧率。OBS 的设备配置和 NextLevel 的写入生命周期用于查阅实现。 [Apple 会话配置](https://developer.apple.com/documentation/avfoundation/setting-up-a-capture-session) · [VideoToolbox 硬件编码要求](https://developer.apple.com/documentation/videotoolbox/kvtvideoencoderspecification_requirehardwareacceleratedvideoencoder) · [OBS 32.1.2 macOS 采集源码](https://github.com/obsproject/obs-studio/tree/fb4d98bf88fae5fc85cb11fc57f7c5e309282194/plugins/mac-avcapture) · [NextLevel 0.19.1](https://github.com/NextLevel/NextLevel/tree/edb3ba52aed8b49e9e197a275ea5e4846fb8c36d)

## 先统一时钟，再混音

视频、HDMI 游戏音频和麦克风由各自的采集会话输出。每路采样的 PTS 先从会话同步时钟转换到主机时钟。写入时间轴以第一帧视频为起点，PCM 样本按时间戳放入 48 kHz 混音缓冲。录制保留实际收到的视频帧时间戳。设备回调的到达时间只用于判断信号是否超时。 [Apple 会话同步时钟](https://developer.apple.com/documentation/avfoundation/avcapturesession/synchronizationclock)

游戏音频沿独立增益、静音和监听通路进入混音。麦克风先转为 48 kHz 单声道，再送到独立串行队列做降噪，归还后与游戏音频混成双声道 AAC。RNNoise V0.2 每次处理 480 点。用短脉冲探针测到主响应延后 960 点，即 20 毫秒，因此处理后的音频写回对应的原始采样时间。约 250 毫秒的混音等待窗口用于吸收设备及处理队列的到达差。AirPods 的固有延迟和跨设备长录漂移需要在实机上测量。

## 锁定 RNNoise 版本并核对 ARM 路径

采用 Xiph RNNoise v0.2，提交 `904a876dce1f9ab8860c0a5000ed151f9f6eef58`，以 BSD-3-Clause 为主，保留各源文件的原始许可。官方发行包附预训练模型，将所需 C 源码和模型编入 SwiftPM target，应用包随附许可。部署时可离线构建和运行。源码归档 `rnnoise-0.2.tar.gz` 的 SHA-256 为 `90fce4b00b9ff24c08dbfe31b82ffd43bae383d85c5535676d28b0a2b11c0d37`。 [RNNoise v0.2](https://github.com/xiph/rnnoise/releases/tag/v0.2)

| 遇到的问题 | 处理与复验 |
| --- | --- |
| x64 编译找不到上游 x86 头文件 | 补齐发行包内的依赖头文件，重跑 Windows x64 构建和 C 回归。 |
| ARM64 的 NEON 分支找不到 `os_support.h` | 原版在 ARM64 交叉编译中复现。回移上游修复 `372f7b4` 后，通过 C 核的编译、链接与 COFF ARM64 文件头检查。[上游修复](https://github.com/xiph/rnnoise/commit/372f7b4b76cde4ca1ec4605353dd17898a99de38) |
| JavaScript/WASM 语法扫描在退出时崩溃 | Windows 上为 Node 24 加上 `--liftoff-only --no-wasm-tier-up` 后，扫描正常退出。此项覆盖 Swift 语法。 |

四档降噪通过对齐原声与处理后信号的混合比例实现，分别为 0%、45%、75% 和 95%。后续依次应用软噪声门、麦克风增益、可切换的人声压缩与补偿增益，以及样本峰值限制。测试将初始化失败和非有限输出分别注入引擎，两种情况都回退到时间对齐的原始麦克风输入并保留用户增益。

## 验证记录

| 层级 | 证据与结果 |
| --- | --- |
| 静态检查 | 12 个 Swift 文件通过 Tree-sitter 语法扫描。检查了脚本语法、LF 换行、Info.plist 的权限键以及本地文档链接。 |
| Windows x64 宿主测试 | LLVM MinGW 23.1.6 与 Git Bash 执行 C 回归。覆盖 RNNoise 实际推理、两帧对齐、复位、档位、噪声门、压缩、限幅和故障回退。合成噪声的稳态 RMS 相对关闭档变化为轻度 −5.2 dB、标准 −12.0 dB、强力 −26.0 dB，标准加噪声门 −22.5 dB。这些数值适用于该合成样本。 |
| C 核 ARM64 交叉构建 | 编译并链接出 Windows ABI 的 COFF ARM64 文件，架构通过文件头检查。 |
| 开发包交接 | 62 个文件在独立临时目录解包后逐字节比对，重新执行降噪与回退测试通过。归档包含离线模型、许可、Mac 上手说明和 SHA-256 清单。替身工具链验证许可写入及签名失败时保留旧包的流程。 |
| macOS arm64 本机 | 2026-12-03 用 Apple SDK 执行 `swift build`，应用编译和链接通过。编译器报告 SwiftUI `Binding` 的 Sendable 警告。C 降噪和故障回退测试通过，实测主响应延后 960 点。当前 Command Line Tools 缺少 XCTest，`swift test` 停在导入 XCTest。 |
| 签名与硬件 | 应用包签名、模拟界面及 MP4、GC553G2 的信号与游戏原声、AirPods 采样率变化和 30 分钟音画同步待验证。 |

## 目标机复测顺序

1. 在 Apple Silicon Mac 上用项目内的 `bash tests/test-voice-dsp.sh` 和 `swift test` 跑基础测试，再用 `bash scripts/build-macos.sh` 生成 ARM64 `.app`。核对架构、签名和权限清单。
2. 运行 `bash scripts/run-macos.sh --simulate`，检查麦克风原声与处理后试听，录一段 10 秒 MP4 并播放。切换静音验证游戏和麦克风的独立路由。
3. 接 GC553G2 和麦克风，记录系统、采集卡固件、主机输出模式及输入设备。先测短录、设备重连和反复启停，再测试人声和键盘或手柄同时出现的声音。
4. 开启标准降噪录制 30 分钟，在开始及结束附近分别记录可定位的同步声画事件。比较两个位置的音画偏差，同时记录丢帧、CPU 和内存。保存文件、轨道检查输出及复现步骤。

原工作区证据可按以下相对路径定位：

- `SNKWZ-Game-Recorder/docs/DEVELOPMENT.md` 记录实现及验证范围。
- `SNKWZ-Game-Recorder/tests/test-voice-dsp.sh` 和 `tests/voice-dsp.c` 是合成信号回归入口与用例，后者相对于项目目录。
- `SNKWZ-Game-Recorder/docs/HARDWARE-TEST.md` 是 Mac 首轮复测清单。
- `knowledge/development/game-recorder.md` 记录开发过程中的复验及打包证据。
