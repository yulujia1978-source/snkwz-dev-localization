# 开源和系统技术记录

V0.1 将 RNNoise 与官方模型一起编入应用。下表的其他项目仅用于调研和方案对照。

| 项目 | 已核对版本及许可证 | 参考范围 |
| --- | --- | --- |
| [RNNoise](https://github.com/xiph/rnnoise/releases/tag/v0.2) | v0.2，提交 904a876dce1f9ab8860c0a5000ed151f9f6eef58，BSD-3-Clause（个别文件保留其原始许可） | 采用官方源码包中的推理 C 文件和内嵌模型 `rnnoise_data.c`。回移上游 [ARM/NEON 构建修复](https://github.com/xiph/rnnoise/commit/372f7b4b76cde4ca1ec4605353dd17898a99de38)，保留 0.2 模型及推理算法。源码、[COPYING](../src/VoiceDSP/vendor/COPYING) 和作者说明随工程分发，应用包包含许可文本。 |
| [SpeexDSP](https://github.com/xiph/speexdsp) · [WebRTC Audio Processing](https://github.com/webrtc-mirror/webrtc/tree/main/modules/audio_processing) | 备选和参考 | V0.1 只集成 RNNoise。 |
| [OBS Studio](https://github.com/obsproject/obs-studio/tree/fb4d98bf88fae5fc85cb11fc57f7c5e309282194/plugins/mac-avcapture) | 32.1.2，提交 fb4d98bf88fae5fc85cb11fc57f7c5e309282194，仓库 COPYING 为 GPL v2 | macOS 采集插件的设备枚举、帧率协商、手动设置 activeFormat 的调用顺序。应用直接调用 AVFoundation。 |
| [NextLevel](https://github.com/NextLevel/NextLevel/tree/edb3ba52aed8b49e9e197a275ea5e4846fb8c36d) | 0.19.1，提交 edb3ba52aed8b49e9e197a275ea5e4846fb8c36d，MIT | 调研 AVAssetWriter 生命周期和输入就绪判断。该库面向 iOS，未集成。 |

复用的系统技术为 SwiftUI、AppKit、AVFoundation、Core Media、Core Video、AVAudioEngine/AVAudioConverter 和 VideoToolbox，随 macOS SDK 与系统部署。底层音频设备由 macOS 管理。FFmpeg 和 OBS 无需安装。RNNoise 作为 SwiftPM C target 静态链接，模型在 `src/VoiceDSP/vendor/src/rnnoise_data.c`，离线构建时无需拉取依赖或模型。

官方归档 `rnnoise-0.2.tar.gz` 的 SHA-256 为 `90fce4b00b9ff24c08dbfe31b82ffd43bae383d85c5535676d28b0a2b11c0d37`。V0.1 仅收录发行包里的库源文件和头文件、COPYING、AUTHORS，编译采用上游基础源文件列表；工具、下载脚本和训练数据未引入。

采用的原生接口依据包括 [Apple 会话配置](https://developer.apple.com/documentation/avfoundation/setting-up-a-capture-session)、[会话同步时钟](https://developer.apple.com/documentation/avfoundation/avcapturesession/synchronizationclock)、[编码器描述键](https://developer.apple.com/documentation/avfoundation/avvideoencoderspecificationkey) 和 [硬件编码要求](https://developer.apple.com/documentation/videotoolbox/kvtvideoencoderspecification_requirehardwareacceleratedvideoencoder)。采集卡的设备能力以操作系统枚举为准。[AVerMedia Apple Silicon 说明](https://www.avermedia.com/Pr/support/faq/w5QVBQXz)
