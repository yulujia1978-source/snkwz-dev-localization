# 开发与验证

## 构建和打包

使用 macOS 14 或以上的 Apple Silicon。安装并打开 Xcode 15 或更新版本，完成首次配置。如命令行选错工具链，可在 Xcode 的 Locations 里选择 Command Line Tools，或对本次命令设置 `DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer`。

项目使用 Swift Package Manager。用 Xcode 打开 `Package.swift` 可浏览源码和运行核心测试；正常启动尽量使用脚本生成的应用包，以便 macOS 读取产品标识和权限说明。

```sh
uname -m
sw_vers
xcrun --sdk macosx --show-sdk-version
swift test
bash scripts/build-macos.sh
bash scripts/run-macos.sh --rebuild --simulate
```

打包脚本把 `src/Info.plist` 安装到应用包，使用 `lipo` 检查单架构 ARM64，再签名并验证。默认签名适用本机开发；可设置 `SNKWZ_CODESIGN_IDENTITY` 选择本机已有的证书标识。重新临时签名后若系统要求重新授权，使用相同路径的应用重新授权。

已生成的 ARM64 应用可用以下命令复查：

```sh
lipo -archs 'build/SNKWZ Game Recorder.app/Contents/MacOS/SNKWZGameRecorder'
codesign --verify --strict --verbose=2 'build/SNKWZ Game Recorder.app'
plutil -lint 'build/SNKWZ Game Recorder.app/Contents/Info.plist'
```

## 实现结构

- `src/App/DeviceCatalog.swift` 枚举系统设备和格式。在设备报告的合法帧率区间内列出常用帧率和区间端点。录制尺寸限制为偶数像素的逐行 SDR 画面，支持大小不超过 1920 × 1080、帧率不超过 60。预览按 16:9 区域等比装入，实际文件保留所选模式的尺寸。
- `src/App/CapturePipeline.swift` 将视频、游戏音频和麦克风分别连接到原生会话，避免依赖在单个会话中合并两路音频的自动布线。在串行队列上配置会话与处理样本，每路根据自身会话时钟通过 Core Media 转为主机时钟。原生预览层直接显示视频，会话输出同时向写入器传递像素缓冲。
- `src/App/AudioCapture.swift` 通过 AVAudioConverter 将各路原生 PCM 规范为 48 kHz 双声道浮点，跟踪输入格式变化。游戏监听使用独立 AVAudioEngine 输出。
- `src/App/MicrophoneProcessing.swift` 将麦克风转换为单声道，按 480 点分帧，通过独立串行队列调用本地 RNNoise；游戏声音从原通路直接进入混音。RNNoise 0.2 的合成脉冲实测主响应延后 960 点（20 毫秒）。处理输出按对应原始输入时间戳提交给原有的 250 毫秒混音等待窗口。格式变化或明显的 PTS 跳变会重置残留帧及模型状态。
- `src/VoiceDSP/VoiceDSP.c` 按档位将去噪结果与时间对齐的原声混合，湿声比例为 0%、45%、75%、95%。之后依次执行软噪声门、独立麦克风增益、可切换的人声压缩与补偿增益、样本峰值限制。模型初始化失败或输出非有限值时，旁路处理链并提供原始声及用户增益。队列积压也旁路，恢复时重新建立处理时间轴。
- 麦克风测试保存约三秒同时点的两路片段供本机 A/B 试听。片段不写文件，下一次测试或重新配置设备时释放。
- `src/Core/RecordingPolicy.swift` 实现格式约束和有界音频时间轴。每个音频块按自己的主机时间定位在第一帧视频后的 48 kHz 样本刻度上。游戏和麦克风分别应用增益，混合后限幅。时间轴保留约 250 毫秒等待迟到数据，空缺以静音填充。同一来源的重叠不会重复累加。
- `src/App/MP4Recorder.swift` 要求 VideoToolbox 硬件编码。视频保留相对首帧的实际 PTS，AAC 通过 AVAssetWriter 写入同一 MP4。停止时以最后写入视频帧的结束时间封装，成功后将同目录的临时文件移到最终文件名。录制中配置变更被锁定，失去所选设备时尝试结束本段。
- `src/App/MockCapture.swift` 生成有独立时间戳的模拟画面、48 kHz 立体声游戏音及 44.1 kHz 单声道麦克风音，复用后续混音与写入路径。

## 验证记录

2026-12-03（日本时间），V0.1，Windows 10 x64 开发机。

- 静态检查通过。Tree-sitter 扫描 11 个 Swift 文件（含包清单、测试和 MP4 检查器），未报告语法错误。两个脚本通过 Git Bash 语法和 LF 检查，Info.plist 通过 XML 解析及权限键核对。Tree-sitter 的首次 Windows/WASM 运行在进程退出时崩溃，使用 Node 的 `--liftoff-only --no-wasm-tier-up` 后退出码为 0。
- Windows 宿主脚本检查通过。运行入口确认帮助和未知参数处理，两个脚本都拒绝在 Windows 执行原生操作。在独立测试目录用替身命令模拟 ARM64 Mac，验证了包目录及权限清单放置、首次自动构建、模拟启动参数、重建和签名失败时保留旧包。替身检查不覆盖 Mach-O、真实签名以及应用启动。
- macOS 原生编译、Swift 单元测试、模拟应用运行、MP4 产物解析、真实硬件和用户反馈均待验证。

### 麦克风降噪宿主回归

2026-12-03（日本时间），Windows x64 使用工作区 LLVM MinGW 23.1.6 和 Git Bash 执行 `bash tests/test-voice-dsp.sh`。真实 RNNoise 推理与注入失败分别构建和运行。另将同一 C 代码交叉编译、链接成 COFF ARM64，并读取文件头确认架构。0.2 发行包未经修复时，NEON 编译引用不存在的 os_support.h；回移 Xiph 的构建修复后 ARM64 编译通过。该产物使用 Windows ABI，Apple SDK 构建待验证。Swift 静态扫描覆盖 12 个文件，Bash 脚本和本地文档链接通过。用替身命令打包时核对许可文件与源码一致，并确认签名前已经写入应用包。合成输入为确定性噪声、低频嗡声和按键样式脉冲，另用高峰值样本测动态处理。

| 用例 | 结果 |
| --- | --- |
| RNNoise 脉冲响应 | 主响应在 960 点，测试验证 480 点帧和重置时的两帧预热 |
| 相对关闭的稳态噪声 RMS | 轻度 −5.2 dB，标准 −12.0 dB，强力 −26.0 dB；标准加噪声门 −22.5 dB |
| 动态处理 | 压缩降低高电平样本能量，正常链路峰值不超过约 −1 dBFS |
| 降级 | 独立注入初始化失败与非有限值，均继续输出时间对齐的原始麦克风及用户增益 |

该样本用于功能及数值回归。真实人声、说话同时出现的按键声、游戏轨道隔离、AirPods 重协商及长时同步按硬件清单复测。

已有文件时，可在 Mac 上使用原生 AVFoundation 读取 MP4 的轨道属性和时长：

```sh
mkdir -p build
xcrun swiftc -parse-as-library tests/inspect-mp4.swift -o build/inspect-mp4
build/inspect-mp4 "$HOME/Movies/SNKWZ/实际文件名.mp4"
```

检查器验证一条 H.264 视频轨、一条 48 kHz 双声道 AAC 音轨和有效时长，并输出轨道起止差。内容层面的音画同步需要用画面与声音同时发生的可定位事件确认。
