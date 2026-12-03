# 工作区项目与证据

| 项目或目录 | 已有证据及覆盖范围 |
| --- | --- |
| SNKWZ Game Recorder V0.1 | macOS 原生游戏采集、统一时钟和离线 RNNoise。Mac 开发包已按包内 SHA-256 清单校验并展开为独立工程。已知硬件验收范围见开发经验和源包内报告。[开发经验](../../macos-game-capture-rnnoise.md) · [源码证据（E075）](../../evidence.md#e075) |
| SnkwzDeck Android、macOS 与 Switch | 本机 `app/build.gradle` 声明 Android 0.1.50。macOS 源码在 `macos/Sources/`，Switch 源码在 `switch/source/`，根目录 README 记有 macOS 0.2.5、Switch 0.2.1。三端共享部分设计和资料，各自维护构建、启动行为和实机验收记录。[项目说明（E012）](../../evidence.md#e012) · [本机入口（E074）](../../evidence.md#e074) |
| 视频去重 macOS | `video-dedupe-macos/` 的 README 记录到 1.0.19。独立源码仓库在 `d8a7c41` 的 README 记录 1.0.15。指定路径下核对 35 个同路径文件，21 个字节一致，14 个不同。差异包括目录队列、界面状态、服务端及测试。工作区保留两个版本作为后续审阅基线。[源码与验证（E076）](../../evidence.md#e076) |
| SNKWZ AI Studio | 本机有 `pipeline.py`、`server.py`、`web/` 和冒烟入口。录像分析、镜头替换和导出复用阶段产物。正式长录素材与 Windows 实机验收仍待补充。[源码与验证（E077）](../../evidence.md#e077) |
| SNKWZ-Retro-PS5 v0.2.0 | Windows 宿主四核两轮，十槽存读档、资源释放、归档、中文路径和 GBA SRAM 通过。PS5 ELF 和独立标题结构已检，目标机待验。[测试报告（E002）](../../evidence.md#e002) |
| SNKWZ-OpenBOR-PS5 | OpenBOR 7533 引擎、诊断 ELF、简体中文和双语版本已编译。UTF-8 和配置回归为 Windows；PS5 13.60、USB 与实体控制器待验。[测试报告（E001）](../../evidence.md#e001) |
| SNKWZ-UI-Studio | MV3 实时编辑、静态工作区、ZIP／HTML 导出再运行、390 px 响应视口已在 Chrome 验证。海报功能有独立的 OCR、图层和高保真修复记录。本机 `v4-integration` 的 `28928a5` 在 `e396582` 基线上加入多页工作区和导出。2026-11-30 的 Chrome 报告覆盖 3 条端到端用例，任意系统路径授权和物理拖动待人工验证。[网页验收（E007）](../../evidence.md#e007) · [海报复测（E013）](../../evidence.md#e013) · [许可核查（E078）](../../evidence.md#e078) |
| SNKWZ-Poster-Editor | Windows CPU 桌面 Chrome 验证 OCR、文字图层、样式保留、PSD/PNG、工程恢复。原图和样例边界详见报告。[测试报告（E009）](../../evidence.md#e009) |
| 公众号排版工具 | wechat-mp-html-personal 为开发目录，releases/snkwz-typesetting-tool-v0.5.25-github 是交付快照。两份有 浏览器测试入口，功能文档有光标保留、唯一正文定位与恢复。实际账号草稿、手机预览待验证。[源码说明（E014）](../../evidence.md#e014) · [交付版说明（E015）](../../evidence.md#e015) |
| PS4Mount 保留原名 | ps4mount-preserve-names 为源码，PS4Mount-0.7.3-preserve-names 为 ELF、源码 ZIP 和哈希；记录 89 项文件操作与 156 项核心单测通过。PS5 挂载与启动待测。[验证及构建（E004）](../../evidence.md#e004) |
| PS5 Trophies v0.2.3 | 早期版本有主机读取、手机／电脑浏览器访问的用户验证。当前版本完成宿主升级接替、删除停止及重连测试，主机复测待做。[说明和测试（E005）](../../evidence.md#e005) |
| PS5 Turbo | source/ 与 v0.4.3 交付目录并存。0.2.6 有特定游戏正常的用户反馈。0.4.3 有宿主及交叉编译证据，包括三语界面、双进程交接、重连、周期和持久化。[交付版说明（E006）](../../evidence.md#e006) |
| ProsperoSunshine 0.7.0 汉化 | 源码为 a8171a3 基线，PPSA47989 和 dist/ 有汉化产物，.tools/ 有构建和封装脚本。上游 STATUS 记录 13.00 和 10.20 的串流实测，汉化包需分别验收。[上游状态（E016）](../../evidence.md#e016) · [中文封装检查（E017）](../../evidence.md#e017) |
| ampr-emu 与 Lazy_AMPR | 前者有独立打包工具和 Windows 汉化 EXE，后者有源码和中文构建，界面检查截图证实页面及窄宽布局。资源处理依目标配置，不能从界面验收推出跨游戏兼容。[软件汉化资料](../localization/software.md) |
| Xenia Canary | xenia-canary-source 是上游检出，HEAD 2372a54；另有 Windows EXE 和 Linux AppImage。未见工作区自编译或独立汉化记录。[源码说明（E018）](../../evidence.md#e018) |
| Chaos Seed、比波猴赛车、实况足球 2 | 游戏文本、字体、封包和验证记录见 [游戏汉化](../localization/games.md)。 |
| 其他交付与参照 | Porpoise 4.0 ZIP 用作独立标题来源参照。HearBridge ELF、Orbit 调试 APK、捕鱼达人 APK、Switch 合金装备汉化 NSP，以及 SFC 版 Chaos Seed 原镜像只有当前形态或说明，未发现对应的本地开发验收。 |
| Remotion 周边工程 | chichibu-yomatsuri-30s、tensai-friday-30s、tensai-promo 各有源码、依赖及渲染或 QA 脚本。作为内容制作工程收录。[秩父制作记录（E019）](../../evidence.md#e019) · [Tensai 30 秒（E020）](../../evidence.md#e020) · [Tensai promo（E021）](../../evidence.md#e021) |

发布 ZIP、预览盘、图标和翻译素材按归属项目汇总。依赖检出、缓存和生成目录用于交叉核对，盘点不把其视为新开发项目。ZIP 查阅了目录和必要的文本条目；RAR、APK、NSP、ELF 等现成件按文件及配套资料登记。
