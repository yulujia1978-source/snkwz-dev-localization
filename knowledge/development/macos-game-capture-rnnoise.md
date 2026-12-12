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
| macOS 与目标机 | 待验证。包括 Apple SDK 原生编译和签名、Swift 单元测试、模拟界面及 MP4、GC553G2 的信号与游戏原声、AirPods 采样率变化和 30 分钟音画同步。 |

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

### V0.2 全屏黑屏排查

2026-12-04，V0.2.0 在 macOS 26.2、SDK 15.4 完成 ARM64 封装、临时签名和 RNNoise C 测试。模拟模式短录生成 2.67 秒 1080p HEVC，约 59.6 FPS，音频为 48 kHz 双声道 AAC。另一次内置盘对照中，旧版和新版均录到 1080p HEVC 60 FPS。外置盘曾出现短片帧率偏低，原因和长录结果待复验。主题切换期间录制连续，重启后语言和主题设置恢复。证据见项目 `docs/MAC-PACKAGING-20261204.md` 和 `docs/UI-VALIDATION-20261205.md`。

2026-12-05 用 PS5 和 Live Gamer Ultra 2.1 复现全屏画面为黑、状态仍显示 30 FPS。已确认采集回调仍在收到帧。窗口与全屏复用同一个预览视图，并用同一个 AVSampleBufferDisplayLayer 显示已通过检查的视频帧。只给预览副本设置显示时间，录制保留源帧时间戳。修订版在窗口与全屏均显示实际 1080p30 画面，退出后游戏音频电平仍有输入。断流时可用预览里的重连入口触发原设备刷新，实际断流恢复待复测。项目提交 `b6a3935`，验收见 `SNKWZ-Game-Recorder 2/docs/UI-VALIDATION-20261205.md`。

V0.2 的音量滑杆保留原生 Slider 的辅助功能，并让可见轨道使用完整矩形命中区直接处理点击与拖动，两者使用同一增益绑定。Mac 实测游戏音量点击及电平变化和麦克风拖动及两路独立更新，项目提交 `5ab9bbe`。

小窗口用窗口实际可用尺寸判定预览标签是否显示，避免使用已经为滚动布局抬高的内容尺寸。真实 PS5 预览缩至 1341 × 775 时左上角标签隐藏，恢复至 1672 × 941 后重新显示。

Game Recorder V0.2 在现有 AppStorage 语言选择中加入日本語。对照英文固定文案键核对日语覆盖率及格式占位符，实机核对即时切换和重开恢复。AppKit 保存目录面板接收当前应用语言，系统自有文案继续由 macOS 提供。

普通采集的状态浮层随后从窗口与全屏预览移除，避免窗口放大后再次遮挡画面。Mac 实机验证底部状态栏仍显示实测 30.0 FPS。

放大等比游戏预览时，预览高度会限制 16:9 画面的实际宽度。缩窄侧栏的同时压缩录制设置、保存区与录制按钮的垂直空间，实测相同窗口下 PS5 可见画面由约 684 × 385 增至 878 × 493 像素。

将录制计时器与启停按钮放到音频卡片下方后，约 1341 点宽的实机窗口无需滚动即可看到录制入口，原底部录制区的高度让给等比预览。

右栏设备和音频卡片保持内容高度，录制卡片占用该栏剩余高度。实机截图确认录制卡片与左侧设置底边对齐，放大录制控件后预览面积未缩小。

底部状态栏移入侧栏后采用纵向状态卡，长提示支持悬停查看，避免状态信息覆盖视频预览。实机确认 1080p30 采集状态显示在左侧。

录制控制卡片的状态标签复用 RecorderModel 的录制阶段和启动条件。PS5 实机验证连接中与可录制状态，录制中和保存中样式尚未试录验证。

保存路径与格式估算同排可消除常规窗口的底部滚动。在高度不足时把路径区放到预览上方，实测小窗无需滚动即可打开目录选择器。

正常退出应等待录制封装结束，再在采集串行队列停止所有 AVCaptureSession，并在主线程答复 AppKit 的终止请求。模拟录制退出已验证 MP4 完整。若首次启动已出现 USB UVC Probe 超时，需先恢复设备，再验连续重开；枚举到设备名称不足以确认视频流可用。

当设备通知只改变音频路由时，按实际输入设备 ID 重配受影响的音频会话，保留 HDMI 视频会话。Core Audio 的默认输入变化可单独触发自动话筒选择。Live Gamer Ultra 2.1 实测应用内停用、恢复 AirPods 话筒，日志确认仅话筒会话启停。蓝牙实际断开、重连和监听输出切换仍待验。

SwiftUI 调整布局后，若模拟采集有信号但彩条预览黑屏，先检查预览外层是否重复约束尺寸。移除重复约束，保留预览层的 `resizeAspect`，并在更新 NSView 时核对模拟显示层绑定。V0.2 用这组改动恢复了模拟彩条显示。
