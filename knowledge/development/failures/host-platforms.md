# 宿主与跨平台失败

| 项目与条件 | 现象 | 状态与复用处理 |
| --- | --- | --- |
| Game Recorder，Windows x64，RNNoise 0.2 | 首次编译缺上游 x86 头文件。 | **宿主编译已修复。** 补入同版本官方发行包对应文件，重跑宿主回归。[开发记录（E074）](../../../evidence.md#e074) |
| Game Recorder，RNNoise 0.2 ARM64 交叉编译 | NEON 分支缺 os_support.h，已复现。 | **交叉编译已修复。** 回移上游 372f7b4，C 核编译、链接和 COFF ARM64 文件头通过；Apple SDK 及真实设备待验。[开发记录（E074）](../../../evidence.md#e074) |
| Game Recorder，Windows 10 x64，Node 24 | Tree-sitter 检查在默认 WASM 分层编译下曾于进程退出时崩溃。 | **宿主绕过已验证。** 关闭 WASM 分层后正常退出；更深的运行时根因未确定。[开发记录（E074）](../../../evidence.md#e074) |
| SnkwzDeck，Android 通用 ACTION_VIEW | 项目说明记录部分模拟器无法接收 content URI，适配清单尚待补齐。 | **兼容范围受限。** 提示后由用户手动打开。逐个核查模拟器、设备组合及专用 Intent。[项目说明](../../../README.md) |
