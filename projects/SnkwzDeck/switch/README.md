# SnkwzDeck NS · 0.2.7

从现有安卓前端继续移植的 libnx / C++17 NS 前端。已实现游戏管理、多目录浏览导入、后台可取消扫描、缓存、中文名、元数据封面、皮肤、核心与独立 NRO 启动、RetroArch 连发 / 组合配置。完整状态与差异见 `FEATURES.md`，不能视为所有安卓功能已经等价完成。

## 安装与升级

测试包：`../releases/ns/SnkwzDeck-NS-0.2.3.zip`。

解压，将 `switch` 文件夹合并到 SD 卡根目录；最终程序是 `/switch/snkwzdeck/snkwzdeck.nro`。升级只替换程序，读取 0.1.0 的目录、收藏和核心配置。没有预置游戏或演示库，不包含 BIOS / 模拟器。

你提供的 `pifu/RetroArch` 中 `retroarch`、`switch` 两个目录也应按原布局放到 SD 根目录。例如：

```text
sdmc:/switch/snkwzdeck/snkwzdeck.nro
sdmc:/retroarch/cores/fceumm_libretro_libnx.nro
sdmc:/retroarch/system/
sdmc:/roms/FC/游戏.nes
sdmc:/roms/FC/imgs/游戏.png
```

从 hbmenu 打开程序。首次扫描默认 `/roms`；可以从顶部「导入」或点击左摇杆，浏览并选择其他 SD 目录，不用手输路径。收藏等配置保存在 `/switch/snkwzdeck/config.txt`；游戏缓存是 `library.txt`。重置只清理前端记录，不删原游戏、封面、存档或 RetroArch 核心。

## 操作

- 方向键 / 左摇杆选择，A 确认；B 返回，扫描时取消。
- L/R 平台，X 收藏，Y 搜索，ZR 收藏筛选，ZL 重扫。
- 点击左摇杆：导入；点击右摇杆：当前游戏管理；−：通用设置。
- 卡片首行按上可进入顶部按钮；第一张卡片按左进入平台列表。
- 触屏：点击菜单、平台与分页；点卡片选择，再点启动；长按卡片打开管理。
- + 打开退出确认。

「通用设置」可切名称语言、排序、恢复隐藏游戏、诊断、重置以及 RetroArch 输入设置。原始 ROM 文件名不会因中文显示 / 改名而改变。启动历史统计请求次数，不表示游戏已成功运行。

## ROM、封面与元数据

自动识别使用正向签名、唯一扩展名、ZIP 成员和兼容目录提示；无法可靠识别的列为待分类，可从游戏管理手动分类。保留不同 ROM 版本，不做相似标题合并。多目录扫描会去重，深度限 16，游戏限 50000，图像候选限 100000。可取消扫描保留旧库；重扫更新缓存，首次运行后不会每次开机重扫。

同名 PNG / JPG / JPEG / WebP、`imgs`、`media` / `.media`、`media/游戏/boxFront.png`、角色后缀封面均可识别。声明在 `metadata.pegasus.txt` / `gamelist.xml` 的资产路径优先；同等匹配发生歧义时不任意取图。单图限制 4096×4096，缩略图缓存限制内存。

中文名复用安卓离线索引，采用 Unicode NFKC 和精确键；街机只匹配真实短名。没有可信匹配时保留原名。元数据 / CUE 支持 UTF-8、UTF-16 和 GB18030 回退；ZIP 名称还支持 CP437。ZIP64、读取 7z 内部成员和不明 ISO 深度探测尚未实现。

光盘应保留 CUE / M3U / GDI / CCD / MDS 的相邻配套文件；启动检查缺失与循环引用。用户 XML DAT / MAME XML 可以导入，限制 16 MiB / 50000 条；不解析文本 clrmamepro DAT，不计算大 ROM 哈希。

## 模拟器、连发与组合

每个平台可选已安装核心、自定义 NRO 核心或独立模拟器 NRO。核心文件名使用 `_libretro_libnx.nro`，Android `.so` 不适用。独立 NRO 默认接收 ROM 位置参数，并支持用户附加参数；是否直达游戏须逐项目确认。BIOS 目录只用于前端检查，模拟器实际 BIOS 设置须保持正确。

RetroArch 输入设置以玩家 1 的追加配置生效，不执行 shell、不写其原配置。用户所给核心为 RetroArch 1.22.2，已核对参数接口。支持一个按住触发的连发目标及 L/ZL/R/ZR 组合；重绑和单 Joy-Con 限制见 `FEATURES.md`。不提供跨模拟器系统级注入，也不提供退出核心自动回到前端。

## 皮肤

支持导入主题目录或 ZIP。目录内应有 `theme.xml`、`theme.cfg` / `theme.qml`，或 `skin.ini` / `skin.json`。转换静态配色、背景、字体、字号；不执行 QML / JS，不复制外部程序布局和动画。ZIP 资源路径检查越界，限制单文件 16 MiB、总量 64 MiB。不支持 ZIP64 或加密主题。

原生皮肤示例：

```ini
name=我的皮肤
bg=#0c121b
panel=#18222f
text=#dbe6f0
accent=#69dbff
focus=#ff3b30
background=background.png
font=font.ttf
columns=4
list=false
```

## 构建与验证

本机使用官方 devkitPro ARM64 镜像，devkitA64 r29.2-1 / libnx 4.12.0-1 / switch-tools 1.13.1-1。原生工具链可直接 `make -C switch`；已配置的 Apple container 构建方式：

```sh
sh switch/tools/test.sh
sh switch/tools/build-ns.sh
sh switch/tools/package.sh
```

`tools/sync_catalog.py` 同步安卓平台 / 核心 ID；`tools/export_names.py` 从安卓 SQLite 导出无 SQLite 依赖的精确名称索引。发布时需保留 `romfs` 中所有 NOTICE / 来源文件。

构建脚本仅挂载内部磁盘的 NS 工程副本，编译后拷回 NRO。若服务未运行：

```sh
~/.codex/tools/ns-container/runtime071/bin/container system start --app-root "$HOME/.codex/tools/ns-container/state071internal" --install-root "$HOME/.codex/tools/ns-container/runtime071" --disable-kernel-install
```

固定工具链镜像 digest：`sha256:645416b7ca52cbeccec64423d8a536e7f856521eceb964d4e7feeff54c5001f4`。

主机测试启用 ASan / UBSan，覆盖旧配置、缓存、取消、ZIP / 路径越界、光盘依赖、中文索引、编码、DAT、皮肤和输入配置。电脑渲染预览检查不等于 NS 实机通过；详见 `BUILD.md` 和 `TESTING.txt`。


## 0.2.1 启动修复

已增加运行模式、NRO、参数边界及资源退出校验。受限 Applet 模式禁止启动 RetroArch；实际目标与完整参数写入 `/switch/snkwzdeck/launch.log`。路径与版本依据项目 RetroArch 1.22.2 包核对，实体 SD 仍需以运行日志确认。修复和实机验证说明见 `LAUNCH_FIX.md`。

## 0.2.2 封面与连发操作

封面按原比例居中裁剪并填满封面框，超出部分不会覆盖标题。连发页面直接切换 A/B/X/Y/L/R/ZL/ZR 开关，按住对应按键连发、松开停止；每个平台一个连发键，开启新键会替换旧键。速度和组合映射移至高级设置；开启连发时清除与该键冲突的组合映射。保留 0.2.1 的启动修复。

## 0.2.3 NSP 中文与布局修复

保持 C++ / libnx framebuffer、HOME 上的 NSP 入口及现有转发器身份。
最终 NSP 构建入口为 tools/build-nsp.sh，详见 forwarder/README.md；原 NRO 工具链保留。
中文名称用校验后的 UTF-8 绘制；打包 OFL 中文后备字体，额外加载标准、简中、扩展简中、繁中共享字体。
名称索引在缓存名称恢复前挂载，缺中文名的旧缓存会尝试补译。
卡片标题双行自适应，过长时用省略号，选中后底部滚动完整标题；封面按比例铺满更宽的卡片框，列表封面增至 82×44。
字体、数据库及 SD 访问诊断在 /switch/snkwzdeck/launch.log。
没有取得实际安装 NSP 与打包密钥，不能声称已输出最终可安装 NSP 或完成 HOME 实机验证。

## 0.2.4 固定卡片尺寸

三列、两行，每张卡片 320×200；封面区域 280×145（水平居中，保持比例铺满并居中裁剪）；名称区域 280×36（字号 18，最多两行）。旧 columns 配置不再影响卡片模式，列表模式保留。手柄上下按三列移动，触屏使用同一卡片矩形。超长名称在底部滚动完整显示。

## 0.2.5 日志修复

按用户日志确认 SFC 实际为 RetroArch 1.20.0，保留独立核心和位置 ROM 参数。修复 Horizon 不能覆盖已有文件的保存问题，名称索引在 RomFS 卸载前关闭，增加退出检查点与核心日志。保留 320×200 卡片及现有 NSP 身份。实机复测要求见 LOG_REVIEW.md。

## 0.2.6 图片空白画布

封面显示前检测明显的大面积近黑/透明外围画布，只在有效内容面积不超过原图75%、且主体至少16×16时裁切。留2像素保护边缘，背景图不处理，普通满幅/纯黑图片不裁切。之后维持280×145封面框，等比例居中铺满。原文件不改。

## 0.2.7 用户文件核对

上传配置处于原文件名模式，提供保留路径/历史的中文配置。名称与封面分析及启动协议修正见 DEVICE_FINDINGS.md。封面未匹配与读取失败分别提示；发现RetroArch缩略图，容许标点、空格、下划线及.zip.png差异。静态核心直接接受位置ROM，公共入口-L不作为NRO加载机制。
