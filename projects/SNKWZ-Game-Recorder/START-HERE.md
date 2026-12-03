# SNKWZ Game Recorder V0.1 · 回家继续开发与测试

2026-12-03（日本时间）。此包包含 Swift 工程、RNNoise 0.2 源码与内嵌模型、许可证和测试。Mac 应用需要在 Apple Silicon 上构建。随包文档记录了 Windows 验证结果及实机待测项目。

在 Finder 解压 ZIP。用终端进入解压后的 SNKWZ-Game-Recorder。需要 macOS 14+ 和 Xcode 15+ 的 macOS SDK，首次使用 Xcode 时先完成工具链配置。

```sh
uname -m
xcodebuild -version
bash tests/test-voice-dsp.sh
swift test
bash scripts/build-macos.sh
bash scripts/run-macos.sh --simulate
```

在模拟模式点麦克风“测试”，试听“原始声音”和“降噪声音”，再录制 10 秒并用 QuickTime 播放。确认正常后退出应用，连接 GC553G2、主机和麦克风，再用 `bash scripts/run-macos.sh` 进入真实模式。默认录制目录是 `~/Movies/SNKWZ`。

记录 Mac、Xcode、采集卡固件、主机输出模式和麦克风。按实机清单逐项记录，保留终端错误、复现步骤和短 MP4。完成基础输入和录制后再测 30 分钟音画同步。

[项目说明](README.md) · [开发与验证](docs/DEVELOPMENT.md) · [实机测试清单](docs/HARDWARE-TEST.md) · [已知问题](docs/KNOWN-ISSUES.md) · [开源记录](docs/OPEN-SOURCE.md)
