# 构建、封装与兼容性经验

## PS5 原生移植

- 先做独立硬件探针，再接上游引擎与原生 SDL2 平台后端。OpenBOR 7533 沿用上游 PAK、脚本、音画、存档逻辑，在 PS5 侧缩小改动到启动和平台接口。Retro 将 FCEUmm、Snes9x、Genesis Plus GX、mGBA 作为独立静态核心，并用相同提交构建 Windows DLL 实测统一前端的会话行为。
- 对照已知成功的固定工具链。两项工程用 Windows Git Bash、LLVM 23.1.6、Payload SDK v0.50、PacBrew v0.41.1。Retro 还记录 CMake 4.2.3。PS4Mount 的已验证组合为 SDK v0.44 和 Zig 0.13.0 内置 Clang/LLD 18.1.6；Trophies/Turbo 参考各自的 v0.42 项目配置。
- 校验 ELF64、x86-64、PIE、16 KiB 装载段、入口与依赖。引擎检测还需确认真实引擎符号，防止错把探针当成引擎。两次同环境构建后比较 SHA-256。Launcher 另检标识、图标和包内 ELF，独立标题另检 eboot.bin、libc.prx、进程参数和模块结构。保留上游固定提交、许可证及归档哈希。[OpenBOR（E001）](../../evidence.md#e001) · [Retro（E002）](../../evidence.md#e002)
- mGBA 复用 PS5 RetroArch 同提交及 locale 兼容补丁，静态 libretro 与 RGB565 路线完成构建，并以 Windows 原创测试卡带核对红色像素和 SRAM。实际 Flash、EEPROM 与硬件仍待测。[Retro 许可证与提交（E003）](../../evidence.md#e003)

## 文件操作、应用生命周期与兼容

- PS4Mount 将主机固定链接名与外部真实文件名分开，以单文件目录消除歧义，保持旧布局可读取。使用真实临时文件并模拟平台接口，验证中文、空格、大小写扩展名、重名、回滚、旧布局、origin 元数据与失败中间态。[PS4Mount（E004）](../../evidence.md#e004)
- Trophies/Turbo 的宿主验证覆盖旧实例正常释放、禁止同版或降级、超时保留旧服务、浏览器重连。Turbo 的双进程测试还覆盖 PID 重用和并发启动；日志保留版本、监听结果和停止标记。[Trophies（E005）](../../evidence.md#e005) · [Turbo（E006）](../../evidence.md#e006)

## Web 扩展、OCR 与导出

- UI Studio 使用真实 DOM 和增量事务、手势结束时提交，IndexedDB 一次保存项目内容与历史。对活页面用独立 Chromium 临时配置验收真实 MV3 动作，导出 ZIP 和单 HTML 必须经 HTTP 重开，再测原交互和未编辑区域的像素差。[网页验收（E007）](../../evidence.md#e007) · [实现参考（E008）](../../evidence.md#e008)
- Poster Editor 用 RapidOCR / PP-OCRv5 和 Fabric 编辑。识别证据用原图坐标。框选碎裂时用原识别器读整行，区分文字边缘与可修改区域。样式使用已知字形及局部估算。回归同时检查遮罩外像素、工作区重开、导出合成和 PSD 独立层。PSD 使用 psd-tools 读取验证，Photoshop GUI 范围仍待测。[海报测试报告（E009）](../../evidence.md#e009)
- GUI 交付保留源码和产物分层。Lazy_AMPR 有 Python 3.12 与 PyInstaller 的 Windows 流程，Linux AppImage 使用原生 Linux 构建；文件夹处理与 OSFMount 挂载分别看平台支持。中文包验收见 [汉化报告（E010）](../../evidence.md#e010) · [构建说明（E011）](../../evidence.md#e011)。

## 本地媒体工具的任务回归

- 工作队列分别验证文件可读、元数据稳定、任务调度、临时成品写入和最终保存。输出目录可位于输入目录下时，以已保存成品的规范路径排除回流。完成或清理任务后保留历史与排除记录，重启后复测目录扫描。界面只在卡片展开时构建历史，批量读取文件元数据设并发上限，编码队列保留串行。2026-12-03 在本机 macOS arm64 重跑 `auto-queue-ui.test.cjs`、`output-directory.test.cjs`、`auto-queue-manager.test.cjs`，17 项通过。[视频工具（E076）](../../evidence.md#e076)
- 长视频先用短样本做完整剪辑。先用合成镜头和测试视觉接口验转场、缓存、镜头替换及解码，再换真实模型检查语义质量。缓存沿用相同输入、模型与抽帧设置。模型、依赖和任务数据可单独准备，源码仓库保留依赖声明和测试入口。[AI Studio（E077）](../../evidence.md#e077)
