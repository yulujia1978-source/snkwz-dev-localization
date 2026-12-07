# 软件汉化与封装

| 项目 | 已实施的方法与验收范围 |
| --- | --- |
| Lazy_AMPR 0.0.1 | 按 UI 字面量替换，保留 TOML 键、扩展名、配置目录、格式标记及多类型筛选分隔符。PyInstaller 封装应用和 worker。中文包有六页截图、主题及窄宽布局检查，报告含不同宽度下的批量卡片列数。游戏资源兼容另验。[字面量源码（E041）](../../evidence.md#e041) · [截图报告（E010）](../../evidence.md#e010) |
| AMPR Pack GUI | Tkinter 加入简体中文及默认选项，保留英文、俄语、LZ4 后端和原配置字段。独立 spec 封装 EXE。检查脚本创建界面、断言中文和自然窗口宽度，并初始化 LZ4，本轮未重新运行。[检查（E042）](../../evidence.md#e042) · [打包配置（E043）](../../evidence.md#e043) |
| ProsperoSunshine 0.7.0 | 用本地脚本修改应用层文案、嵌入 Noto Sans SC 相关资源及 zh-Hans 标题。封装脚本断言相较基线仅修改 eboot.bin 和 sce_sys/param.json，核对 PPSA47989、容器标记、中文 UTF-8 样本、ZIP 内路径及哈希。上游串流证据适用于上游环境，汉化应用待目标机验收。[封装（E017）](../../evidence.md#e017) · [Windows 构建（E044）](../../evidence.md#e044) |
| SNKWZ-OpenBOR-PS5 | 使用像素字子集改选包菜单，中英文配置可持久化并回退。Windows 已测混排、无效 UTF-8、截断、CRLF、坏配置和写入失败。PS5 画面、按键和持久化待验。[测试（E001）](../../evidence.md#e001) · [菜单补丁（E045）](../../evidence.md#e045) |
| PS5 Turbo、UI Studio | Turbo 三语切换、刷新记忆与重连经桌面浏览器手机视口验证；UI Studio 双语切换经浏览器工作区验证。[Turbo（E006）](../../evidence.md#e006) · [UI Studio（E007）](../../evidence.md#e007) |
| SNKWZ Game Recorder V0.2 | 核对日语覆盖原有英文界面的 111 个固定文案键及格式占位符。Mac 实测从中文即时切换到日语，重开后保留设置。AppKit 保存目录面板使用应用语言，macOS 自有菜单及设备名称保留其来源文案。[开发与验收记录](../development/macos-game-capture-rnnoise.md) |

复用替换脚本先查写入位置。根目录 translate_ui.py 指向现有 Lazy_AMPR 源码，适合查看字面量或在隔离副本中改用。先核查典型页面，再查长字符串、各主题、窄屏、缺失配置、worker 和实际发布包。
