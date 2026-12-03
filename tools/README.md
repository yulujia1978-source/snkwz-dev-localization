# 成熟开源工具与源码索引

源码 URL 来自本地 Git remote、锁文件、许可证或项目报告。二进制和依赖保留在原工作区。已有完整工作区时，传入 -WorkspaceRoot 使用 [工具定位脚本](Get-WorkspaceTool.ps1) 查看本地可用入口及真实路径。

## 已经在本地项目使用

| 项目和源码 | 使用记录 |
| --- | --- |
| [OpenBOR](https://github.com/DCurrent/openbor/tree/5c8261444de6b61f8e2ce6e79e3d86a2949e55bd) | 4.0.7533 引擎；[获取和固定版本清单（E065）](../evidence.md#e065)。 |
| [PS5 Payload SDK](https://github.com/ps5-payload-dev/sdk) · [PacBrew](https://github.com/ps5-payload-dev/pacbrew-repo/releases/tag/v0.41.1) · [LLVM MinGW](https://github.com/mstorsjo/llvm-mingw/releases/tag/20261117) | OpenBOR/Retro 固定 SDK v0.50 与 PacBrew v0.41.1 SDL2 等静态库。其他工程按各自 0.42/0.44 配置。[版本记录](../knowledge/development/build-and-test.md) |
| [FCEUmm](https://github.com/libretro/libretro-fceumm/tree/236ccdfc911e84c60fea6b9d0699c2d440a8de14) · [Snes9x](https://github.com/libretro/snes9x/tree/fae2fea08f74180759ef540ee94259213f503480) · [Genesis Plus GX](https://github.com/libretro/Genesis-Plus-GX/tree/c2838c7dc4236fc2fe94e5dbd08b41486067918e) · [mGBA](https://github.com/libretro/mgba/tree/7a12d6d4b9acb14c0ae62c9166b6a2f3d08007f6) | Retro 静态核心及宿主 DLL。发布前按 GPL、非商业等依赖条款核查组合产物。[完整许可（E003）](../evidence.md#e003) |
| [Porpoise](https://github.com/elripalda/Porpoise-Dolphin-Emulator-for-PS5/tree/db6c13e20a9e4c3e16e088ecb8b3d0098efa73b2/tooling/native) · [zlib](https://github.com/madler/zlib/tree/v1.3.2) | Retro 复用独立标题原生入口、链接及 libc.prx 生成器，宿主打包工具复用 zlib。[许可证（E003）](../evidence.md#e003) |
| [ProsperoSunshine](https://github.com/Darkatek7/ProsperoSunshine/tree/a8171a3) · [Sunshine](https://github.com/LizardByte/Sunshine/tree/a679b059096bcdd502e2192ce4f6a3c3732fbaae) · [ps5-homebrew-ui](https://github.com/Phononenom/ps5-homebrew-ui) · [moonlight-common-c](https://github.com/moonlight-stream/moonlight-common-c) | 0.7.0 中文化基线、串流后端、应用 UI 和客户端组件。完整依赖版本及 SHA-256 见 [deps.lock（E066）](../evidence.md#e066)。 |
| [PS4Mount](https://github.com/gasb07/ps4mount/tree/807d9e2) · [Zig](https://github.com/ziglang/zig/tree/0.13.0) | 保留原文件名分支与 Windows 构建工具。[本地依据（E004）](../evidence.md#e004) |
| [ps5-gyroaim](https://github.com/jmelovich/ps5-gyroaim) | PS5 Turbo 基础来源。[复用说明（E067）](../evidence.md#e067) |
| [ampr_emu](https://github.com/drakmor/ampr_emu) · [LZ4](https://github.com/lz4/lz4) · [PyInstaller](https://github.com/pyinstaller/pyinstaller) | Lazy_AMPR 整合工具，使用 LZ4 和 PyInstaller 封装。[桌面说明（E011）](../evidence.md#e011) |
| [WeChat MP HTML Source Helper](https://github.com/shyboy/wechat-mp-html-source-helper/tree/178ecfd) · [snkwz 排版工具](https://github.com/yulujia1978-source/snkwz-typesetting-tool) | 扩展二次开发基线和交付仓库。[开发目录说明（E014）](../evidence.md#e014) |
| [Moveable](https://github.com/daybrush/moveable) · [Selecto](https://github.com/daybrush/selecto) · [JSZip](https://github.com/Stuk/jszip) · [Dexie](https://github.com/dexie/Dexie.js) · [Playwright](https://github.com/microsoft/playwright) · [PostCSS](https://github.com/postcss/postcss) · [parse5](https://github.com/inikulin/parse5) | Studio 的拖动、框选、归档、存储、浏览器测试及解析依赖。[锁定版本（E068）](../evidence.md#e068) |
| [Fabric.js](https://github.com/fabricjs/fabric.js) · [RapidOCR](https://github.com/RapidAI/RapidOCR) · [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR) · [ONNX Runtime](https://github.com/microsoft/onnxruntime) · [rembg](https://github.com/danielgatis/rembg) · [OpenCV](https://github.com/opencv/opencv) · [ag-psd](https://github.com/Agamnentzar/ag-psd) · [psd-tools](https://github.com/psd-tools/psd-tools) | 编辑、识别、修复、分层和导出。Poster Editor 记录 Fabric 7.4.0、RapidOCR 3.8.1、ag-psd 34.2.3、psd-tools 1.27.0；其余 React、Vite、FastAPI 等依赖见 [版本与许可证（E022）](../evidence.md#e022)。 |
| [Gradle](https://github.com/gradle/gradle/tree/v8.9.0) · [OpenJDK 17u](https://github.com/openjdk/jdk17u) · [Remotion](https://github.com/remotion-dev/remotion) | Android 构建与三项视频制作工程的既有工具。各项目固定版本见 [Android README（E012）](../evidence.md#e012) 和 [Remotion 示例依赖（E069）](../evidence.md#e069)。 |
| [Noto Sans SC](https://github.com/google/fonts/tree/main/ofl/notosanssc) · [方舟像素](https://github.com/TakWolf/ark-pixel-font) · [缝合像素](https://github.com/TakWolf/fusion-pixel-font) · [思源黑体](https://github.com/adobe-fonts/source-han-sans) | Retro、ProsperoSunshine 和 Chaos Seed 测试的 CJK 字体见 [字体记录](../knowledge/localization/fonts-and-encoding.md)。Noto 本地文件随 [OFL（E070）](../evidence.md#e070)。 |

## 已检出、对照或调研

- [PPSSPP](https://github.com/hrydgard/ppsspp)、[Xenia Canary](https://github.com/xenia-canary/xenia-canary/tree/2372a54) 有本地运行时或源码。比波猴赛车游戏显示和本地 Xenia 构建未确认。
- [YmirPS5](https://github.com/Wamphyre/YmirPS5/tree/v0.7.3) 为 Chaos Seed 兼容补丁的目标源码。[Mednafen 镜像](https://github.com/libretro-mirrors/mednafen-git) 的历史记录为 SH-2 路线参考。
- [PS5-Suite](https://github.com/manos555555/PS5-Suite/tree/9aebf59fa756dd2b7e86987debf1e72520a3c43d) 为奖杯结构参考；[NATIVE-EMUS-PS5](https://github.com/klortekhq/NATIVE-EMUS-PS5) 供构建和 libretro 头文件参考；[PS5 RetroArch](https://github.com/mihawk-99/PS5_RetroArch/blob/v4.7.0-beta-4/patches/mgba/native-locale-type.patch) 提供 mGBA locale 补丁。两类用途按具体复用部件记账。
- UI Studio 的 ProjectVisBug、GrapesJS、Stylebot、SingleFile 等对照源码及固定提交见 [上游分析（E008）](../evidence.md#e008)。文字修复方向的逐项对比见 [高保真报告（E013）](../evidence.md#e013)。
