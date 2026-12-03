# SnkwzDeck 智能导入方案与实现范围

本项目目前是原生 Android Activity + SAF 扫描器，游戏记录与平台设置保存在原有 SharedPreferences，扫描缓存使用独立 SQLite ScanIndex。ROM 准备由 RomAccess 在后台进行，已支持取消、超时、唯一名称副本与多轨引用。中文数据库为随 APK 打包的构建期 SQLite；封面已有跨 imgs/media、天马/ES 清单索引。本次不改写这些数据库结构，也不替换现有 UI 渲染器。

## 本次方案
1. 保留 RomScanEngine、RomAccess、ChineseNameStore、CoverMatcher，在其外增加 SmartImport 调度层。
2. 普通模式的导入按钮直接选择总目录。后台递归扫描完成后自动检测模拟器和创建平台配置；不确定项进入待确认列表。
3. EmulatorCatalog 保存适配器映射和推荐顺序；AndroidEmulators 使用 PackageManager 检查已安装、启用、导出且允许调用的 Activity。不给应用增加 QUERY_ALL_PACKAGES 或 Root 依赖。
4. AndroidLaunchPlan 为每种模拟器生成不同 Intent 参数。RetroArch 使用 ROM + LIBRETRO，PPSSPP 使用 ACTION_VIEW，Dolphin 使用内容 URI/AutoStartFile，DuckStation/AetherSX2 使用 bootPath，Flycast/Play! 使用 ACTION_VIEW。Dolphin 的 ClipData 只传光盘入口，避免将 BIN 配套文件当成多张光盘。
5. 自动配置按当前 ROM 格式筛选核心。优先用户亲自确认成功的配置，然后已检测到的核心/独立模拟器，再考虑无法验证的推荐核心。保留用户手动配置；不自动选用 PS2/GC/Wii/3DS 的实验性 Android RetroArch 核心。
6. 复用原来的 ROM 准备及 Root 手柄服务建立流程。提前检查可判定的核心、已授权 BIOS 检查目录与声明格式，失败显示明确分类；取消和超时不会直接启动模拟器。
7. 手动显示名称另存 title:<原游戏URI>，只影响列表/搜索/详情；不改 ROM 名称、收藏键、存档或中文数据库。
8. SAF 去重按 authority + document ID，同一文件从不同父级树授权只新增一次。source:<原游戏URI> 保存当前可用扫描 URI，使原游戏身份和收藏不随授权变化。原有历史重复记录不删除。

## 使用
- 新安装且没有游戏或扫描根目录时显示三步向导；已有游戏库不强制重做向导。
- 普通模式默认点击游戏直接启动。长按游戏或手柄 Y 管理名称、平台与默认模拟器；X 继续收藏。
- 设置 → 智能导入 / 普通与高级模式：总目录导入、增量重扫、待确认列表、检测、修改默认模拟器、模式切换。
- 高级模式保留按平台导入、XML DAT、核心/自定义路径、BIOS 检查目录和附加 Intent JSON 参数。
- BIOS 检查目录只检查用户指定目录。仍需在模拟器内设置同一 BIOS/system 目录；前端不修改模拟器的私有配置。
- 在线服务按用户选择关闭。本地图片、天马/ES 媒体配置和缩略图缓存继续使用；无网络上传或封面下载。

## 检测边界
“启动接口可调用”表示 Activity 可调用，不等于核心安装或游戏运行已经验证。Android 的应用隔离通常无法读取 RetroArch 私有核心/BIOS；探测结果分 PRESENT / MISSING / UNKNOWN，UNKNOWN 不冒充 MISSING，也不计为游戏已验证。用户可以在高级设置中主动确认当前配置正常游玩；Intent 派发成功不会自动标记已验证。

无法获取独立模拟器内部的错误反馈时，前端不能可靠区分其 BIOS/核心/ROM 内部失败，也不能强制每种模拟器退出即回到前端。前端保留在返回栈；PPSSPP 加入其官方提供的暂停菜单退出选项，其他模拟器返回行为仍取决于版本及其自身界面。不会结束模拟器进程或修改其私有数据。

目前推荐映射覆盖：FC/SFC/MD/GB/GBC/GBA/NDS/N64、街机及其他已有 RetroArch 平台；PSP 的 PPSSPP，GC/Wii 的 Dolphin，PS1 的 DuckStation，PS2 的现有 AetherSX2 兼容接口或 Play!，DC 的 Flycast。其他独立模拟器仍可通过已有高级包名配置。

## SteamOS 独立后端
`tools/steamos_emulators.py` 独立通过 PATH 与 Flatpak 查询发现 RetroArch、PPSSPP、Dolphin、PCSX2，使用 Linux `_libretro.so` 核心和 argv 参数启动，不调用 Android 安装检测、Intent、包名或 SAF 逻辑。

可以在 Linux 上直接运行：
```
python3 tools/steamos_emulators.py
python3 tools/steamos_emulators.py --platform GBA --rom /path/to/own.gba
python3 tools/steamos_emulators.py --platform PSP --rom /path/to/own.iso --adapter ppsspp --launch
```
不带 --launch 只生成启动计划。保存默认配置使用独立 Linux JSON；每次启动重新校验发现结果。Flatpak 启动仅临时授权 ROM 和核心所在目录只读，不写入全局 override。仅检测核心文件是否存在，不冒充验证核心能加载。当前仓库尚无 SteamOS 图形前端，本次提供的是可调用、可独立运行的后端，未交付 Steam Deck 整机 UI。

## 接口依据
- [RetroArch 官方启动参数](https://docs.libretro.com/guides/cli-intro/)
- [PPSSPP 官方前端集成](https://www.ppsspp.org/docs/reference/front-end-integration/)
- [Dolphin 官方内容 URI / AutoStartFile 接口](https://github.com/dolphin-emu/dolphin/blob/master/Source/Android/app/src/main/java/org/dolphinemu/dolphinemu/utils/StartupHandler.kt)
- [ES-DE 上游 Android 启动接口参数](https://gitlab.com/es-de/emulationstation-de/-/blob/master/resources/systems/android/es_systems.xml)及[Activity 标识](https://gitlab.com/es-de/emulationstation-de/-/blob/master/resources/systems/android/es_find_rules.xml)
- [Flatpak 官方 run 权限说明](https://docs.flatpak.org/en/latest/flatpak-command-reference.html)

接口事实用于独立实现；没有复制其他前端的扫描器或运行代码。外部模拟器版本兼容仍需设备验证。
