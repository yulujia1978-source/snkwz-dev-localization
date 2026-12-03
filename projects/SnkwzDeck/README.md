# SnkwzDeck · Android 掌机启动器

原生 Android / Java，横屏，Android 8.0 以上。无原生 CPU 库，可用于 ARM 掌机和 x86_64 安卓模拟器。

## 第一版
- 深色主机风格界面，自适应三列或四列卡片。
- 平台筛选、游戏名搜索、收藏、明确标注的演示卡片。
- 通过系统目录选择器导入 ROM，递归扫描、去重、保存游戏库和读取权限。
- FC / SFC / MD / GB / GBC / GBA / N64 / NDS / 街机 / Neo Geo / PCE / SS / DC / PS1 / PS2 / PSP / GC 平台目录。
- 方向键移动焦点、A 确认、L/R 切换平台、触摸操作、长按收藏。
- 每个平台配置模拟器包名，尝试通用 ACTION_VIEW URI 启动。

## 当前边界
平台列表是游戏库分类，不代表已验证所有模拟器。独立模拟器的专用 Intent、各 RetroArch 核心的逐平台实机验证、真实封面、游玩记录、删除目录和增量重扫尚未实现。B 键在主页面显示退出确认，弹窗使用系统返回键。部分模拟器不能接收 content URI，当前提供临时 URI 授权与启动副本；0.1.21 起按需通过 SAF 创建启动副本。不含游戏、BIOS 或模拟器。

## 构建与运行
Android Studio 打开本目录，使用 JDK 17、Android SDK 35、Gradle 8.9、Android Gradle Plugin 8.7.3。
在项目中配置 local.properties 的 sdk.dir，执行 Gradle assembleDebug。
APK 位置：app/build/outputs/apk/debug/app-debug.apk。
安装：adb install -r app/build/outputs/apk/debug/app-debug.apk。
也可把 APK 拖到安卓模拟器窗口。建议 Android 11 或以上横屏模拟器。

## 手动验收
1. 首次启动应显示 DEMO 卡片，点击应提示导入，不应假装启动游戏。
2. 导入包含对应扩展名文件的目录，重复导入不应增加相同 URI。
3. 重启 App 验证游戏和收藏持久化；搜索和平台筛选应组合生效。
4. 试用方向键、A、L/R、触摸，检查三列与四列屏幕布局。
5. 未配置包名时提示设置；配置未安装应用时应显示启动失败提示。
6. 在真实掌机逐个验证模拟器的 URI 接收能力。


## 0.1.12 · FC / RetroArch

1. 在 RetroArch 中安装并验证 FC 核心（FCEUmm、Nestopia UE、Mesen 或 QuickNES）。
2. 前端选择“设置 → FC → RetroArch”，选择显示“已安装”的版本和同一个核心，保存。
3. 选择“导入 → FC”，进入“内部存储 → DCIM → SharedFolder”，授权目录。
4. 点击导入的游戏，再点击“启动”。RetroArch 使用显式 RetroActivityFuture Intent，传递 ROM 和 LIBRETRO 完整路径。

支持普通版、aarch64、ra32 包名。默认核心路径为 /data/data/<包名>/cores/<核心文件名>；自定义安装位置可在设置中填写完整核心路径。
仅将系统 externalstorage 文档提供者的 primary: 文档 URI 转为 /storage/emulated/0/ 下的路径；不猜测其他提供者、SD 卡或云盘路径，也不复制 ROM。RetroArch 本身需具备该目录的读取权限。
如果 RetroArch 已在运行但未加载新游戏，请先从 RetroArch 菜单退出后再试；具体表现取决于安装的版本。

验证：路径测试覆盖中文、空格、非主存储、路径穿越和核心路径；assembleDebug 构建通过。当前 ADB shell 连接返回 error: closed，尚未完成此版本的模拟器端游戏启动验证。
参考接口：https://github.com/libretro/RetroArch/blob/master/pkg/android/phoenix/src/com/retroarch/browser/retroactivity/RetroActivityFuture.java

## 0.1.13 · 全平台 RetroArch 配置

前端现有 17 个游戏平台均可通过“设置 → 平台 → RetroArch”配置。包含 35 项核心预设和“其他核心（填写完整路径）”，每个平台分别保存版本、核心与自定义路径。0.1.12 的 FC 配置键保持兼容。

先在 RetroArch 安装并验证核心，再在前端选择同一个核心、导入对应平台 ROM。预设只提供启动参数，不自动安装或检测私有目录中的核心，也不保证设备能运行所有平台。PS2 的 Play! 为实验性；GC 的 Dolphin 等核心需确认安装版本是否提供。BIOS、光盘配套文件及核心资源应按核心文档准备。

补充 GC/PCE/PS1/PS2/SS/DC 导入格式；光盘的 BIN 轨道文件不单独显示为游戏，请导入 CUE/M3U 等入口并保留相邻文件。ROM 路径仍限内部主存储文档提供者，不支持自动转换 SD 卡或云盘 URI。

验证：17 平台核心目录测试、中文/空格/无效 ROM 路径测试通过；35 个核心 ID 与 libretro-core-info 官方索引核对通过；assembleDebug 和 APK 签名验证通过。ADB shell 仍返回 error: closed，未声称通过模拟器端全平台启动测试。

核心资料：https://github.com/libretro/libretro-core-info
PS2 Play!：https://docs.libretro.com/library/play/
GC Dolphin：https://docs.libretro.com/library/dolphin/

## 0.1.14 · 配置选择与 SFC/MD 分类修复

RetroArch 配置改用明确的版本/核心按钮和单选列表；保存验证失败时保持当前窗口及填写内容。选择预设核心会清除旧自定义路径，避免自定义路径覆盖新选择。具体设备上的选择问题仍需用户复验，ADB shell 返回 error: closed，无法远程复现。

SFC/MD 导入 ZIP 时检查内部文件扩展名（至多复制 32 MiB 到临时缓存，使用 ZIP 中央目录，不解压 ROM；缓存随后删除）。明确属于其他平台的 ZIP 跳过。含多个平台、7z、BIN 或超过上限等无法判定的内容仍以用户选择的平台为准。MD 增加 SMD 扩展名。

重新按正确平台导入相同 URI，会更新现有游戏分类而非仅去重；已有收藏保持。也可点游戏 → 管理 → 更改游戏平台，手动纠正任何记录。

SFC/MD 普通文件、ZIP 内嵌目录、混合平台和不明格式回归测试通过；assembleDebug 与 APK 签名验证通过。模拟器实际点击和游戏启动尚未验证。

## 0.1.15 · 用户核心映射

按用户列表设置各平台默认核心。新增 32X、MAME、DOS、Amiga、MSX 配置和导入入口，共 22 个游戏平台（不含全部）。NES/SNES/Genesis/Saturn/Dreamcast/PC Engine 对应原有 FC/SFC/MD/SS/DC/PCE 分类，保留原有游戏与配置键。PS1 默认改为 SwanStation；SS 加入 Beetle Saturn 默认预设及安卓可用性提示。已有手动核心选择保持不变，需自行选择新预设后保存。

32X 支持 32x/bin/zip/7z，DOS 支持 zip/dosz/exe/com/conf，Amiga 支持 adf/hdf/lha/lzh/ipf/dms/m3u/zip，MSX 支持 rom/mx1/mx2/dsk/cas/m3u/zip。复杂 DOS/Amiga 内容需先在 RetroArch 验证入口文件和配套资源，不提供自动生成配置或自动安装 BIOS/核心。

核心选项仍为预设，不是已安装核心扫描。Beetle Saturn 官方文档未列出 Android 支持，用户需确认所装版本提供核心，否则选择 Yabause/YabaSanshiro 等已安装核心：https://docs.libretro.com/library/beetle_saturn/

22 平台目录及用户默认映射测试、官方核心 ID 核对通过。具体平台运行仍需实机验证。

## 0.1.16 · ZIP 编码扫描修复

针对 MALFORMED[1] 类文件名解码异常，ZIP 分类读取按 UTF-8、GB18030、CP437 顺序重试。编码/损坏文件导致 ZIP 内容检查失败时，只对当前压缩包回退到用户选择的平台，记录日志并在扫描结束提示数量；不再让可选 ZIP 检查中断整个导入。该回退仅导入游戏记录，不修复损坏 ROM，不保证 RetroArch 能运行该文件。目录权限或目录查询错误仍会报告扫描失败。

临时缓存仍有 32 MiB 上限并在 finally 删除。通过 UTF-8 中文、GB18030 中文、CP437 名称、损坏 ZIP 及 SFC/MD 分类回归测试；assembleDebug 与 APK 签名验证通过。未获得用户触发错误的原 ZIP，实际文件需更新后重扫验证。

## 0.1.18 · MD 核心补充

MD 列表新增用户截图中的 BlastEm 和 Genesis Plus GX Wide，保留 Genesis Plus GX/PicoDrive 与已有配置。文件名分别为 blastem_libretro_android.so、genesis_plus_gx_wide_libretro_android.so，与官方 core-info 核对。更新后进入 设置 → MD → RetroArch 选择新核心并保存；核心需已安装，非自动下载或已安装列表扫描。

## 0.1.19 · 不分平台文件夹导入

导入菜单新增“文件夹导入（不分平台）”，直接选总目录递归扫描，保留按平台导入入口。根据唯一扩展名、ZIP 内容（32 MiB 检查上限）、目录名别名识别平台。多平台共享格式（如 ISO/CHD/PBP/CSO/7z）不猜测，缺少目录提示时列为“待分类”。可筛选待分类并从游戏 → 管理 → 更改游戏平台；待分类游戏启动前提示先分类。PS1/PSP PBP 与 PS2/PSP CSO 保持共享格式，不做唯一推断。

自动导入重复 URI 去重，无法识别时不覆盖已有明确分类。目录名只是分类提示，不代表内容已验证；可手动修正。仍需逐平台配置模拟器和核心。不读取大型压缩包或游戏文件内容来猜测光盘平台。深度仍限 16 层；复杂光盘目录中 BIN 文件可能作为待分类项导入。

混合目录、目录别名、扩展名优先级、压缩包识别、模糊格式测试及 ZIP 编码回归测试通过；assembleDebug 和 APK 签名验证通过。安卓目录选择器实机操作未验证。

## 0.1.20 · V1 + V2 签名与标准单 APK

app/build.gradle 为 debug/release 明确设置 v1SigningEnabled=true、v2SigningEnabled=true，并关闭 ABI/density splits。运行 assembleDebug assembleRelease 分别生成一个可独立安装 APK（不是 AAB/APKS 或 split APK）。

Debug 沿用当前 ~/.android/debug.keystore，支持覆盖 0.1.11–0.1.19 的调试版。Release 使用独立本地密钥 .signing/snkwzdeck-release.jks；keystore.properties 保存本地签名配置，两者排除版本控制。请在安全位置备份密钥和配置，以便以后保持同一 release 签名；不要分享密码或提交仓库。Release 和 debug 证书不同，不能相互覆盖；卸载会删除应用数据。未配置 release 密钥时验证任务拒绝构建，避免意外分发 unsigned 包。

验证：assembleDebug/assembleRelease（含 lintVitalRelease）通过；两包 ZIP 完整性、zipalign、JAR 签名条目及单 APK 元数据检查通过。用 apksigner verify --verbose --min-sdk-version 23 强制验证 V1 路径，两包均显示 V1=true、V2=true。普通 verify 默认读取实际 minSdk=26，可能显示 V1=false 表示未使用 V1 验证，应结合强制验证和 META-INF 签名条目检查；不改变实际最低 Android 8.0 要求。

## 0.1.21 · SAF ROM 访问、SD 卡与启动副本

- 原 ROM 通过 ContentResolver 和持久目录授权读取，任何已授权 ROM 目录均可使用，不要求 DCIM/SharedFolder。SD 卡和内部存储都从 Android 系统目录选择器导入，原 ROM 不移动或修改。
- 外部存储文档 ID 仅用于识别对应卷；主卷使用系统主存储目录，Android 11+ 的 SD 卡用 StorageManager/StorageVolume 发现挂载点。只有文件可读时才使用原路径，其他文档提供者绝不把 content URI 猜成文件路径。
- 普通 ACTION_VIEW 模拟器：不可直接访问的 ROM 复制到 app 缓存，通过只读、未导出的 RomShareProvider 和临时 URI grant 共享（包括所需引用文件）。模拟器仍需支持 ACTION_VIEW/content URI。
- RetroArch：原路径不可访问时自动复制；Android 10+ 默认开启兼容模式，将副本通过 MediaStore.Downloads 放入系统 Download/SnkwzDeck/<内容元数据哈希>/ 并获取真实生成路径，避免将前端私有缓存路径传给其他应用。Android 8–9 的副本在 app 专属外部目录。可关闭兼容模式优先原路径，但无法替模拟器验证其私有读取权限；RetroArch 本身仍需允许读取共享存储。
- 流式后台复制，大文件不整体载入内存，检查可用空间及复制长度，临时/未完成副本失败时清理。带有效大小及修改时间的文件按来源/元数据/引用文件生成缓存键并复用副本；没有可信元数据时重新复制。更改源文件可能留下旧启动副本，占用额外空间；共享副本可从文件管理器删除，不影响原 ROM。
- CUE/M3U/GDI：复制相对引用文件，支持下级目录和嵌套清单；找不到配套文件、越界或清单过大时明确报错。引用上级目录的 SAF 组合、DOS/Amiga 的任意目录资源不自动复制；请整理入口及配套文件到同一目录树。新导入保存父目录 document ID；旧外部存储记录尽量推导父目录，其它旧提供者的组合游戏需重新导入一次保存父目录信息。撤销读取权限需重新授权。
- 保留 debug/release 双签名与标准单 APK；当前 RG556 未连接到可用测试环境，未声称完成实机验证。

验证：内部/SD 卡挂载路径与非法路径、CUE/M3U/GDI 引用、UTF-8/GB18030 清单、中文空格、流式复制内容一致性及截断检查通过；assembleDebug/assembleRelease（含 lintVitalRelease）通过。SAF/MediaStore/跨应用读取仍需 RG556 实机验收。

依据 Android SAF 文档：https://developer.android.com/training/data-storage/shared/documents-files
共享副本使用 MediaStore：https://developer.android.com/training/data-storage/shared/media

## 0.1.22 · ROM 副本命名、缓存及发布路径修复

旧版 publicCopy 在 MediaStore insert 后要求 _display_name 与来源文件名完全一致，否则抛出“共享副本文件名冲突”。它还在 IS_PENDING=1 时保存 _data，却未在发布后更新最终路径。系统规范化/重命名及临时 .pending-* 路径均需要专门处理；当前没有 RG556 原始日志，不把某一种改名原因当成已经实机确认。

新 SharedRomCache 事务层：
- 来源 URI、文件大小/修改时间及引用文件组成缓存键；缺少元数据时使用内容 SHA-256，移除每次随机改变缓存键的旧逻辑。
- 每次创建使用独立 UUID 目录隔离残留；文件名用原相对路径的 SHA-256 加原扩展名，不使用含特殊字符的原名称作为 MediaStore 名称。MD、SFC 等同名 ROM 的来源 URI 不同，缓存目录不同。
- 以系统返回的实际 DISPLAY_NAME/URI 为准，核对扩展名、路径唯一性、配套文件目录；正确使用扩展名对应 MIME。
- 创建所有条目后才重写 CUE/M3U/GDI 引用；全部配套文件平铺到同一启动目录，引用更新为实际名称。发布时重新查询最终 _data，处理 pending → final 路径变化；确认原生文件可读且大小一致后才传给 RetroArch。
- 缓存索引在 app 私有目录独立保存，缓存复用校验 URI/路径/长度/SHA-256，不依赖 MediaStore 可能过时的 _size。旧版单文件缓存先与原 ROM 做完整内容比对，符合才接管复用；旧组合副本重新建立。源缺失/权限撤销仍要求重新授权。
- 写入、校验、发布或索引保存失败时清理本次创建的条目；不删除旧有效缓存，不移动/修改原 ROM。私有缓存也加入 SHA-256 校验、独立临时文件与替换完成文件的流程。
- 保持内部存储/SD 卡 SAF 读取、已有游戏库 JSON 与 prefs 键不变。副本需要模拟器自身的共享存储权限；不能用前端权限代替 RetroArch 权限。

诊断：设置 → 启动日志；Logcat tag SnkwzRomCopy。app 私有 rom-launch.log（512 KiB 轮转）记录来源 URI、源元数据、缓存键、MIME、请求名称、实际名称、pending/final 路径、复制大小、SHA-256、缓存复用/失效、清理结果、异常堆栈及最终 Intent 参数。不向外部服务发送日志。

验证：可注入存储后端测试覆盖系统重命名、pending 路径切换、有效缓存复用、同长度损坏/缺失缓存、同名来源隔离、CUE/M3U 引用改写、写入/发布/真实冲突失败清理和截断源；内部/SD 卡路径、导入分类、ZIP 编码与 22 平台核心目录回归通过。assembleDebug/assembleRelease（含 lintVitalRelease）及 V1/V2 签名检查通过。Android MediaStore 与 RetroArch 跨应用读取仍需 RG556 复测。

参考 Android MediaProvider 路径生成与 pending 文件处理：https://android.googlesource.com/platform/packages/providers/MediaProvider/+/refs/heads/main/src/com/android/providers/media/util/FileUtils.java


## 0.1.23 · 准备游戏取消、超时与 SAF 阶段诊断

启动 ROM 使用每任务独立后台线程，不再与扫描共享单线程队列，也不再持有整个复制流程的全局锁。SAF 查询和打开文件使用 CancellationSignal；已打开的输入、输出流和 Cursor 由任务跟踪，取消时在后台关闭。取消、页面销毁和超时均使任务失效，旧任务即使随后返回，也不会启动模拟器或关闭新任务的进度窗口。

准备窗口显示当前查询/打开/读取/复制/发布阶段、已处理 MB、已知文件大小时的进度条及耗时，可按“取消”。30 秒没有完成读写或阶段进展时明确报告阻塞阶段；总准备时限 10 分钟。流式读取、写入前后检查任务状态，复制校验取消不再被当作普通缓存失效吞掉。失败清理仍只处理本次分配的副本，不删除原 ROM、游戏库、封面和历史有效缓存。若系统文件提供者不响应 CancellationSignal/关闭请求，界面仍能返回且不会误启动，后台清理须等待该提供者返回；日志保留开始阶段和停止原因。

共享缓存保存已校验副本的最终修改时间：源 URI/大小/修改时间组成的缓存键一致，且 MediaStore 最终路径/文件名/已发布状态、本地可读性、大小、修改时间一致时直接复用，不再逐字节读取整个缓存。旧索引仍走完整 SHA-256 校验，不覆盖用户游戏记录。私有副本也在独立索引目录保存校验完成标记。源提供者不返回可信大小或修改时间时，为避免复用变更但元数据未知的 ROM，仍在可取消、有超时的后台读取源内容生成缓存键。

Logcat `SnkwzRomCopy` 及“设置 → 启动日志”记录每次 query/open/insert/publish 的开始、query 完成、耗时、读取/写入阶段、取消或超时阶段和字节数，以及 Intent 发出成功或实际异常。主线程的日志落盘移至后台。Intent 继续使用配置的 RetroArch 显式 Activity、ROM 文件系统路径、LIBRETRO 路径和配套 URI 授权。

验证：8 组本地 Java 回归测试通过，新增无进展/总超时、阻塞流取消、已取消任务不得继续、取消缓存校验不得转为重复制、复制进度不重复计数、快速缓存复用、取消复制清理，以及 GBA/SFC/MD/FC 扩展名副本事务测试。debug/release 标准单 APK 编译并验证 V1/V2 签名。当前 `adb devices -l` 没有设备；未获得 RG556 实际 Logcat，未声称这四个平台已经实机进入 RetroArch。可用 USB 调试连接后执行：

```sh
.tools/macos/sdk/platform-tools/adb logcat -v threadtime SnkwzRomCopy:I SnkwzDeck:E AndroidRuntime:E '*:S'
```

安装同签名 debug 更新包保留已有数据，复测内部存储/SD 卡游戏；必要时从设置导出屏幕里的启动日志以判断最后阻塞阶段。

## 0.1.24 · 多平台增量识别与可取消扫描

支持 40 个请求平台，加上原有街机/DOS/Amiga/MSX 共 44 个配置平台。GC/SS/DC 等历史 ID 保留，界面显示 NGC/Saturn/Dreamcast；旧游戏、收藏、封面、模拟器配置不清空。新增平台的 RetroArch 预设与所有平台通用独立模拟器包名配置可选，预设不代表核心已安装或已实机验证。

入口：导入 → 文件夹导入（不分平台）/按平台导入；可添加多个内部存储/SD 卡授权目录，再选择“增量扫描全部已授权目录”。自动识别结合文件头、扩展名、最近一层平台目录和数据库证据，共享格式证据不足保留“待分类”，可从游戏管理手动指定。扫描迭代遍历，最大目录层级 128；后台线程、进度/字节/耗时、暂停/继续/取消、30 秒无进展超时。源 ROM 不移动、不复制；ZIP 直接 seek 读取中央目录，旧 zipPlatform 临时复制逻辑已删除。

内置 FBNeo/MAME 2003-Plus 官方 DAT 的 13,701 条短名称记录，细分 CPS1/2/3/Neo Geo，保留父集/磁盘信息。可导入所属平台 XML DAT，支持名称及 CRC32+大小：模糊原文件大小匹配时流式读取 CRC，ZIP 使用中央目录 CRC。名称或 CRC 匹配不等于核心版本/BIOS/ROM 集完整性已验证。

独立 SQLite 扫描索引记录来源 URI、大小、修改时间、路径、手动扫描平台、平台规则版本和数据库版本。可信元数据未变时复用识别及引用记录；修改或数据库更新重检，缺少元数据则重新检查。取消不提交半次扫描至游戏库，已完成的索引可在重扫复用；某个授权目录失效时记录警告并继续其它目录。保留历史明确分类和手动分类，不覆盖旧标题以免改变收藏键。

光盘 CUE/GDI/M3U/CCD 引用合并显示，隐藏仅新增 companion 标志而不删记录或源文件。循环清单保留入口。分页每页 90 款，游戏 JSON 在后台序列化，支持 10,000+ 记录而不创建上万视图。

启动沿用可取消/有超时后台准备和有效缓存复用。街机缓存使用新的策略键，独立目录内保留短名称和 CHD 子目录；可找到的父 ZIP/BIOS 随副本准备。CCD/IMG/SUB 同名干保持一致，副本改名导致核心不能识别时明确报错并清理本次副本。核心格式根据官方 core-info 快照检查，MAME 2003-Plus 的 7z 和 Citra 的 CIA 等不直接支持的输入给出具体说明；独立模拟器仍按其 ACTION_VIEW 支持能力处理。

验收详见 releases/SnkwzDeck-0.1.24-validation.md：原创 CC0 FC/SFC/MD ROM 识别、本地 12,050 条合成记录及增量/暂停/取消、40 平台目录、数据库/CRC、光盘合并、缓存/命名/路径回归通过。当前无 ADB 设备，所有平台 Android/RetroArch 实际游戏启动未测试，已在详情和逐平台表中明确标注。ZIP64/7z 内部检查、压缩光盘内部识别及数据库外的复杂配套布局有明确限制，不将它们标成已验证。


## 0.1.25 · media 游戏封面

ROM 目录中已有的封面现在可显示在游戏卡片和详情页。支持同目录图片，以及 `media/`、`media/images/`、`media/covers/`、`media/box2d/`、`media/box3d/`、`media/miximages/`、`images/` 和 `downloaded_images/` 等常见结构。按 ROM 原文件名匹配（去扩展名，不随意去地区标记），兼容 `-image`、`-cover`、`-boxart`、`_image` 等图片后缀；数据库完整游戏名也可作为候选。支持 PNG/JPG/JPEG/WebP/BMP/GIF（静态首帧）。同名跨平台优先各自目录，匹配不唯一时保留占位图，避免串图。

`gamelist.xml` 中 `<path>` 与 `<image>`/`<boxart>`/`<thumbnail>` 的相对路径关联优先于文件名匹配。只引用实际扫描到的授权文件；禁用外部实体/外部 DTD，限制 XML 为 8 MiB。不会修改 XML、复制 ROM 或封面，不根据 SD 卡 SAF ID 猜测真实路径。封面所在目录必须包含在授权扫描范围内；若 `media` 与游戏目录同级，应选择两者共同父目录授权扫描。

图片读取和缩小解码由独立两个后台线程完成，与 ROM 启动/扫描线程分离；最大读取 12 MiB，缩至最长边不超过 640 像素，内存缓存 12 MiB，单次加载 10 秒超时。切换页面取消旧加载，失败回退原占位图，并在 Logcat `SnkwzCover` 记录原因。扫描仅收集图片文件元数据；识别缓存命中时仍重新关联新增图片，修改时间和大小变化使封面缓存更新。

更新已有游戏时只写入匹配成功的封面 URI/版本标记，保留旧标题、收藏键、手动平台和已有封面信息，兼容没有封面字段的旧游戏库。更新后选择“导入 → 增量扫描全部已授权目录”，扫描结果显示匹配封面数量；已有游戏不需要删除或重新建立。

验证见 `releases/SnkwzDeck-0.1.25-validation.md`。Debug 标准单 APK 为 `releases/SnkwzDeck-0.1.25-debug.apk`，沿用 debug 签名并支持 V1/V2。当前没有 ADB 设备，RG556 封面实际展示与 SD 卡提供者读取尚待实机验证。


## 0.1.26 · 封面漏匹配修正与诊断

修复用户实际 SD 卡 CPS2/imgs/19xxa.png 布局：新增 imgs/img 目录识别，可按 19xxa.zip 等 ROM 短名称匹配对应图片。兼容保留 ROM 扩展名的图片，如 Game.gba.png、Game.zip-image.jpg，以及 Game.gba.gz 对应 Game.png。新增 screen/title/marquee/mix 等 scraper 后缀；按 boxart/box2d、box3d、miximage、image、普通图片、截图、缩略图、标题图、marquee 的顺序选择素材，避免截图/标题图/横幅并列导致没有封面。真正不唯一的同类图片仍不强行选择，跨平台同名和地区版本保持隔离。

扫描进度和完成统计增加图片数量。发现 ROM 但没有任何匹配封面时，弹窗区分“授权范围内无图片”和“有图片但未匹配”，后者列出最多 5 个实际图片路径示例。设置中的启动日志保存图片数量、匹配数量和示例路径。已有游戏/收藏/平台设置保留；安装更新后需重新扫描授权目录，media 位于授权目录外时必须重新选择共同父目录。

本地 11 组 Java 回归测试及 Debug 编译/lint、标准单 APK V1/V2 签名和 ZIP 对齐验证通过。没有连接 RG556，已确认用户提供的 CPS2/imgs 目录在旧版匹配规则中被漏掉；实际安装版本与扫描结果未知；未声称实机封面显示已通过。


## 0.1.27 · 一键重置路径

入口：设置 → 重置路径 → 确认重置。清空游戏列表、收藏及已关联封面 URI、扫描目录记录/授权、RetroArch/独立模拟器和核心路径配置；清理应用 cache/rom-share、应用外部 files/rom-launch、files/rom-copy-index 与独立 rom-scan-index.db。Android 10+ 共享副本仅清理本应用所有且位于 Download/SnkwzDeck/ 下的 MediaStore Downloads 记录，包含待发布副本。不会递归清理 SD 卡授权目录、原 ROM、imgs/media 图片、RetroArch 本身、下载的核心、BIOS 或存档；导入 DAT 和界面样式保留。

按钮先展示范围再确认，要求扫描/启动/DAT 任务已经退出，避免仍在写入时清理。清理后台执行，显示阶段/计数，有停止按钮、30 秒无进展和 60 秒总超时；确认后的已完成操作不会回滚。清理失败显示具体阶段或缓存项，并记录启动日志 path_reset 事件。系统提供者不响应取消时等待窗口会退出，但在清理线程实际退出前不允许新导入/启动。

清理序列排在本页面待保存游戏记录之后，避免旧快照复活游戏列表；释放权限失败的历史目录也不会由“增量扫描”自动补回。重置后呈现空游戏库，重新选择目录和配置模拟器即可。文件遍历不跟随符号链接，只允许指定的三个应用缓存目录名；禁止将原游戏目录作为删除目标。

12 组本地 Java 回归测试、Debug 编译与 lint、V1/V2 签名和 ZIP 对齐验证通过。没有连接 Android 设备，SAF 释放与 MediaStore 实际清理、确认窗口和重置后重新导入尚未 RG556 实机测试。详见 releases/SnkwzDeck-0.1.27-validation.md。


## 0.1.28 · FBNeo 统一展示与街机跨目录封面

定位并复现：旧匹配要求图片与 ROM 同目录范围/相同平台，FBNEO/armwar.zip → CPS2/imgs/armwar.png 被拒绝；boxFront 未加入媒体目录；各 SAF 根独立匹配，不共享索引。已有背景绘制在卡片底层，封面 ImageView 在上层，未发现背景覆盖封面的代码路径。

修复：所有已授权目录先扫描，再建立一个按图片文件名查找的索引；对街机按 ROM 短名称优先，选择 ROM 同目录/原平台图片，再允许其它 FBNeo 街机目录回退。冲突优先原所属平台；同等级无法确认时记录冲突。使用现有 FBNeo DAT 的 parent/clone 关系只读构建别名索引，名称回退包含现有中文标题和 DAT 英文标题；gamelist.xml 媒体映射作为街机最终回退，其他平台仍优先显式 XML。兼容 CPS1/CPS2/CPS3/NEOGEO/FBNEO 中 imgs/images/media/boxFront/box2d/box3d 等路径，图片不移动、不重命名。只枚举授权 SAF 树，URI 持久化授权沿用 Android 标准机制；根授权不允许时可以分别授权多个平台/封面目录并统一扫描。

游戏库页面合并 CPS1/CPS2/CPS3/Neo Geo/FBNeo 与历史街机分类为 FBNeo，MAME 保留独立页面。采用展示分组，不迁移已有 games JSON 的 platform IDs；原 ROM URI、中文标题、收藏键和启动所使用的平台配置均保留。设置中的原平台配置仍存在，以保留现有运行行为；本次没有改动 RetroArch Intent、ROM 准备/副本逻辑、DAT/SQLite schema 或收藏逻辑。

入口：导入 → 刷新封面缓存（重扫已授权目录）。此操作清空图片内存/失败缓存，重建封面索引并保存成功匹配的 URI/修改版本，复用未变的 ROM 识别记录。新增目录授权后也扫描全部已有根。扫描完成以可关闭弹窗持续显示“图片数/匹配封面数”；读取图片出错时卡片显示“封面读取失败”，详情显示具体错误及重新授权建议。

日志：设置 → 启动日志，显示封面匹配日志及启动日志。rom-cover.log 的头记录实际扫描媒体目录、树 URI 和读取授权；逐条失败记录 ROM 原文件名/URI、原平台、原目录平台、授权状态、失败原因，并引用头部的目录集合。Logcat 标签 SnkwzCover。图片打开/解码失败记录 cover_load_failed。日志读取后台进行，仅取文件头和尾，避免大规模扫描日志阻塞 UI。

13 组本地 Java 测试、Debug 编译/lint、V1/V2 与 ZIP 对齐验证通过，包含五个街机平台的混合目录扫描与展示分组、六类媒体目录、短名/原目录优先、跨独立授权树、别名、标题、冲突/权限/取消、12,050 个街机图片元数据索引。测试使用合成 ZIP 元数据与图片条目，无商业 ROM；真机重启后的 SAF 读取、PNG 解码/显示和游戏运行仍未经设备验证。详见 releases/SnkwzDeck-0.1.28-validation.md。


## 0.1.29 · 忽略 macOS 附属文件

扫描在识别/读取缓存/读取文件之前跳过 ._ 开头的 ROM 与图片，以及 .DS_Store、__MACOSX、.Spotlight-V100、.Trashes、.fseventsd、.TemporaryItems 等系统条目。目录直接不递归进入；ZIP 内的附属条目也不参与平台检测与 CRC 数据库匹配，避免把真实 GBA ZIP 误判为混合平台。不会移动、改名或删除 SD 卡上的原文件。

旧版已误导入的 ._ 游戏记录按照显示名或解码后的源 URI 路径标记为附属记录，从游戏列表、收藏视图与可见游戏数量中排除；原记录/收藏键仍保留，正常游戏不受影响。扫描结果显示忽略项目数，启动日志记录 ignored_metadata。更新后重新扫描即可，不需执行路径重置。

新增 ScanFilePolicyTest：附属 ROM/图片不读取、系统目录不扫描、有效游戏/封面保留、ZIP 混合附属项忽略、手动平台扫描遵守同样规则。14 组本地测试、Debug 编译/lint、V1/V2 签名与 ZIP 对齐通过；真机 UI 尚未验证。APK：releases/SnkwzDeck-0.1.29-debug.apk。


## 0.1.30 · 天马封面格式兼容

静态检查用户提供的 Pegasus G APK（alpha16-75-gc78a6851），核对其原生媒体模块与对应修订公开格式，发现 metadata 指定资源、media/游戏名/boxFront.png、Skraper 按资源类型分目录等规则。详细证据见 releases/Pegasus-cover-analysis.md。

新增自行实现的 Java/SAF 格式兼容：metadata.pegasus.txt、metadata.txt、命名 *.metadata.pegasus.txt/*.metadata.txt 中 game/file/files 与 assets.boxFront/box_front 等封面字段；多行文件/资源列表，BOM/中文/含逗号文件名；声明游戏的集合默认封面可作回退。同目录存在两个默认文件时优先 metadata.pegasus.txt。元数据仅用于封面和标题候选，不改变游戏库原标题、不执行 launch 命令、不覆盖模拟器配置。

支持 media 或 .media 下每游戏子目录里的 boxFront/box_front/boxart2D/poster/screenshot 等图片，以及 media/.media/skraper/box2dfront/ROM名.png、supporttexture、box3d、wheel、screenshot 等布局。多张编号截图稳定选择第一张，真正不同文件的同级冲突仍记录原因。APNG 文件使用静态 PNG 首帧解码。重叠 SAF 授权指向同一文档的图片不会当作不同图片冲突。

元数据相对路径和 Android 绝对路径只映射到已扫描、已授权的 content URI；旧卷 ID 可在扫描目录尾部唯一时重定位，路径不唯一则不绑定。无 HTTP 资源下载，也不执行自解压/root/shell。成功封面沿用现有 coverUri/coverStamp 字段保存，扫描不复制 ROM/图片；常规目录无 Pegasus 配置时跳过附加元数据路径索引构建。

使用：保留已有目录与 metadata 文件 → 导入 → 刷新封面缓存。扫描结果显示“天马封面配置 N 份”；读取/匹配失败通过现有日志查看。无需重置游戏库或改名。

15 组本地 Java 回归测试、Debug 编译/lint、V1/V2 和 ZIP 对齐验证通过。新增 PegasusMediaTest 验证元数据关联、typed media/Skraper、SD 根元数据、旧卷路径重定位、歧义/重叠授权、多行/BOM、默认图片、增量和取消。当前没有 Android 设备，真实图片解码与 RG556 重启后权限仍待实测。详见 releases/SnkwzDeck-0.1.30-validation.md。


## 0.1.31 · 隐藏 BIOS 与配套文件，保留全部游戏版本

按用户确认的范围，保留主集、地区版和改版，不按 cloneof/romof 全部隐藏。新增独立 arcade-support.tsv，从已有 FBNeo/MAME 官方 DAT 快照提取 30 个 isbios/isdevice/runnable=no 支持包记录，读取包名前先检查排除表。已知 BIOS/设备包无需读取 ROM 内容，也不会从旧误判缓存恢复为游戏。导入 XML DAT 同样保留这些排除标记，BIOS-only DAT 也可导入。

不把 BIOS/设备/街机 CHD 和无法识别为完整游戏的街机原始 bin/rom/img/sub 组件新建为游戏卡片。现有误导入记录仅写入 supportOnly/companion 隐藏标记，原路径/标题/收藏键保留。收藏视图也隐藏配套条目；原收藏数据未删除。M3U/CUE/GDI 等现有分组继续显示入口，引用的轨道不显示。DC 等完整 CHD 游戏、其它平台 ZIP 和已有用户手动指定的非街机游戏受保护。

支持文件只从前端列表隐藏，不删除、不改名；ROM 准备仍可读取原 BIOS、父集与磁盘。ROM-copy/RetroArch Intent 未修改，原 FBNeo/MAME 标题数据库、核心兼容数据和 SQLite schema 未变。顺带修正封面别名关系：共享 neogeo BIOS 的不同游戏不再被当成一个克隆家族，避免互相串封面。

更新后：导入 → 增量扫描全部已授权目录。结果显示屏蔽 BIOS/配套条目数。16 组本地测试、Debug 编译/lint、V1/V2 与 ZIP 对齐通过，实际 RG556 游戏执行仍未测试。仅排除数据库明确支持项/已识别配套项，不把所有未知 ROM、preliminary 驱动或地区版当作不能玩；ROM 集完整性、BIOS/父集是否齐全和安装核心兼容性仍需实际运行确认。

## 0.1.32：读取天马 ROM 中文标签

- 读取授权游戏目录内 metadata.pegasus.txt、metadata.txt 以及平台命名的 metadata 文件，按 file/files 指向的 ROM URI 绑定 game 中文名称。
- 中文标签显示于游戏卡片、详情、管理窗口；搜索同时支持中文标签、原始游戏名和 ROM 路径。
- 中文名称单独保存，不改 ROM 文件名、原数据库名称、收藏键、平台、封面和启动参数。没有新名称时保留已有标签；相互冲突的声明不任意选取。
- 扫描结果增加“中文名称匹配”数量。更新后执行“导入 → 增量扫描全部已授权目录”。
- 用户提供的天马 APK 未发现 ROM 中文名称表：109 项 ZIP 条目，唯一 assets RCC 解包后为 Qt QML 组件，非游戏名称数据库。实际名称需要用户天马游戏目录中的 metadata 文件。尚未获取该实际文件，不能宣称已导入其中文名称表。

## 0.1.33：ROM Name CN 离线名称数据库

- 构建阶段解析用户提供 ZIP 的 43 个 CSV，生成平台隔离 SQLite 索引；打包 56,870 条有效中文记录，覆盖现有前端的 32 个平台分组。
- 街机短名称精确匹配，CPS1/2/3 与 Neo Geo 对照向 FBNeo 和 MAME 共用；没有完整街机或 PS2 中文表，缺失译名保留原名。
- 设置增加“游戏名称显示语言”“中文名称匹配统计”“中文数据来源与声明”。默认简体中文，可切换英文或自动；首次升级后台匹配已有游戏，不需要清空游戏库。
- 同时读取 Pegasus metadata.pegasus.txt / metadata.txt 和 EmulationStation gamelist.xml 中文名称。游戏名称单独保存，收藏、源文件、封面、存档和启动身份不变。
- 数据来源 README 要求非商业使用、署名和保留声明，已随 APK 保存完整声明。
- 详细字段与覆盖报告见 releases/rom-name-cn-integration.md；本地验证通过，RG556 实机未验证。

## 0.1.34：街机中文名使用 MAME Name 严格匹配

- 街机 SQLite 独立 kind=2 索引仅由 CSV 第一列 MAME Name 生成，ROM 去一次扩展名、忽略大小写，保留数字/有效字符；不再退回 EN Name、中文标题或模糊别名。FBNeo/CPS1/2/3/NeoGeo/MAME 共用四份街机 CSV。
- 新扫描记录保存真实 romFilename；旧记录启动后后台重新匹配，标准 SD/内部存储 SAF document URI 提取真实文件名，其他 provider 仅读取 DISPLAY_NAME 元数据并限制为 3 秒。不会重扫或读取 ROM 内容。
- CN Name 优先于历史街机元数据标题；无命中保留原 name。列表、搜索、详情沿用相同显示函数，收藏键/ROM URI/封面/平台/启动配置保留。
- 设置新增“重新匹配中文名称（不扫描 ROM）”。rom-names.log 保存文件名、键、平台、来源、显示名、失败原因及总数/成功/失败，可在“设置 → 启动日志”查看。
- 指定四项成功 4、失败 0；街机导入数据核验成功 778、失败 0；17 组本地测试、编译/lint及 V1/V2 签名通过。RG556 UI 未连接验证。

## 0.1.35：前端手柄导航修复

- 显式处理十字键、左摇杆和 HAT 方向轴，修复没有初始焦点、页面刷新后焦点丢失及确认无操作对象的问题。
- 主页面：A 确认，B 返回/退出确认，L1/R1 切平台，X 收藏；搜索框 A 打开输入法，B 退出输入框。
- 菜单/详情/设置/核心选择/扫描对话框在各自窗口接收手柄输入；B 执行取消按钮原回调，扫描停止逻辑继续保留。弹窗内 L/R 不切后台平台。
- 摇杆长推延迟重复，回中/失焦/退后台/关闭弹窗停止重复；HAT 优先，不与摇杆相反方向互相抵消。
- 焦点可见样式沿用原界面，点击/触摸继续使用；不修改 ROM/核心/游戏库/封面/收藏存储规则。Logcat 标签 SnkwzGamepad 用于实机输入诊断。
- 18 组本地 Java 测试及 Debug 编译/lint 通过；RG556 手柄硬件和弹窗实机操作未验证。

## 0.1.36：游戏库红色焦点

游戏卡片获得手柄/键盘焦点时显示加粗亮红色边框、红色高亮和淡红内描边，离开焦点恢复原背景。沿用原焦点与点击行为，封面和游戏数据保留。

## 0.1.37：Root 全局游戏按键与连发（待真机验证）

- 设置 → 全局游戏按键 / 连发（Root）。默认关闭；先检测 Root / 选实体手柄，再录入物理键 → A/B/X/Y/L/R 等目标键，选择不连发或 5/10/15/20/30 次每秒，最后启用。按住触发，松开释放。
- 从前端启动任意已配置模拟器时启动一次前台服务。ARM64 Root 助手使用 evdev/uinput 建立 SnkwzDeck Virtual Gamepad，代理所选实体手柄；未改键及常见按键/轴透传。原游戏、封面、收藏、存档和模拟器配置不变。
- 每次启动按设备名称重新定位 event 编号；实体键录入不猜 Android A/B 与 Linux code 的关系。虚拟输出采用标准游戏手柄键位。首次可能必须在模拟器中把玩家 1 设备选择为 SnkwzDeck Virtual Gamepad，实际配置和兼容性取决于模拟器。
- 只在目标模拟器窗口获得焦点且屏幕解锁/点亮时启用；其他应用暂停（检测有延迟），回前端停止。通知栏停止按钮、前端停止会话、标准 SELECT+START 按住两秒、EOF/3 秒心跳超时/断连均释放代理。激活前有按钮仍按下时等候释放。
- 仅 ARM64；需内核 uinput 支持且 Root SELinux 域允许相关 ioctl。拒绝权限、缺接口、Android 未识别为手柄会显示日志，未取得可用接口不会接管手柄；不禁用 SELinux，不改系统文件或设备权限。振动反馈暂不透传。
- root-input.log / Logcat SnkwzRootInput 记录创建/激活/释放与具体失败原因。19 组 Java 测试、2 组原生 C 测试、Debug 编译/lint、签名及 ELF/打包检查通过；无 adb 设备，RG556 内核/SELinux/真实手柄/各模拟器未实测，不宣称所有模拟器通用兼容。

## 0.1.38：兼容 RG556 su 参数格式

- 所有 Root 调用统一改为无参数 ProcessBuilder 启动交互 su，通过 stdin 写命令。有限命令显式 exit 并保留命令退出码；后台输入助手 exec 后保留 stdin，避免退出文本破坏 PING/STOP/按键录入协议。
- 启动后 id -u 核验真实权限；分开并发读取 stdout/stderr，保留退出码/错误输出，超时与取消异步关闭进程及流，避免阻塞界面。
- 没有 su、未取得 uid=0、拒绝授权自动关闭 Root 自动映射并回到普通权限模式，保留现有映射配置和游戏数据。扫描、中文名、封面、普通手柄导航与 ROM 启动无需 Root。
- 原生助手改查有效 UID（geteuid），兼容实际权限与 real UID 不同的 su；缓存助手升级为 0.1.38。
- 本地模拟只支持 UID 参数的 su 成功复现旧 invalid uid/gid '-c'，新方式通过；20 组 Java 和 2 组原生测试、编译/lint/签名通过。RG556 真机尚未连接。

## 0.1.39：简单连发开关

- 设置 → 连发开关（Root），默认提供 A/B/X/Y 四个开关。开：游戏前台自动连续发送该键，不用按住实体键；关：停止自动连发，实体键正常工作。速度为慢/正常/快（5/10/15 次每秒），默认 10。
- 无需录入物理键或建立映射。首次开启自动检测手柄，唯一设备自动选择，多设备才选择；Android 通知权限允许后自动续接开关配置。
- 游戏中的通知栏提供 A/B 开关及停止全部。开关变化使用 AUTO 命令在线传给原生输入助手，停止全部会关闭所有开关。返回前端/其他窗口/锁屏仍沿用暂停释放机制。
- 原高级映射规则保留在高级设置，简单模式不加载这些规则，避免关闭简单开关后旧按住连发仍生效。
- 20 组 Java 测试、2 组 C 原生测试、编译/lint/签名通过。新增原生事件循环验证不按任何实体键也会自动重复 A，AUTO 0 释放输出且无规则配置也能工作；异常 AUTO 指令拒绝激活。
- 仍需可用 Root/uinput 与模拟器识别虚拟手柄；RG556 实机未连接验证。


0.1.40：开启 Root 连发时，等待 Android 注册虚拟手柄后才启动模拟器；修复授权弹窗恢复导致服务误停，增加焦点检测回退、失败提示和 20 秒启动上限。真机 RetroArch 验证待完成；玩家 1 可能需要选择 SnkwzDeck Virtual Gamepad。


0.1.41：按用户最新需求，将简单连发开关改为按住对应实体按键才连发、松开立即停止；开关关闭恢复普通按键。保留 A/B/X/Y 开关和速度配置，替换 native 协议与助手缓存。编译及本地测试通过，真机新行为待验证。


0.1.42：增加按键组合设置（一个触发键同时输出两个或更多键），支持普通按住组合、组合连发、修改/删除和启停。入口：设置 → 连发开关（Root）→ 按键组合。共用输出合并状态，松开不会误释放其他仍按住的输出；保存配置随升级保留。APK 编译和本地测试通过，真机界面及游戏验证待完成。


0.1.43：L1/L2/R1/R2 组合快捷入口直接显示在连发设置页。支持数字肩键，以及常见轴布局的 L2/R2 模拟扳机触发组合；未设置组合的扳机保持原轴透传。新增数字/模拟输入及释放等本地回归，真机验证待完成。


0.1.44：街机游戏库恢复 CPS1/CPS2/CPS3/Neo Geo 独立分类。历史 FBNeo 游戏后台通过打包索引和目录推导显示分类，原游戏记录不变。子分类独立配置优先，否则沿用原分类或 FBNeo 的启动配置；跨目录封面和中文名逻辑保留。21 个 Java 套件及 native 回归通过，真机验证待完成。

## macOS 0.2.5

新增原生 SwiftUI macOS 前端，沿用安卓 44 平台目录和中文 SQLite 名称库，支持本地封面、ES/天马元数据、手柄与键盘导航、静态主题导入和外部模拟器启动。

应用：`releases/SnkwzDeck-macOS.app`；源码、使用说明与验证范围：[macos/README.md](macos/README.md)。构建：`./macos/build-app.sh`；集成检查：`python3 macos/scripts/test.py`。

macOS 0.2.3 修复核心匹配和启动失败诊断，新增游戏库刷新、核心列表刷新与启动日志。真实前端已验证 FBNeo 加载 captcomm.zip；114 项功能检查通过。

macOS 0.2.4 新增可保存的键盘/手柄导航映射、RetroArch 玩家 1 按键与连发设置、主/副 ROM 显示开关和 macOS 应用图标。134 项功能检查通过，实际游戏启动已确认读取输入追加配置。

macOS 0.2.5 将手柄设置精简为按键连发开关及 L2/R2 一键组合，自动保存。移除高级手柄和键盘设置，保留主/副 ROM 开关及应用图标。

## NS 版移植工程（2026-10-10）

新增 `switch/`：基于 libnx 的独立 NS 前端源码，复用安卓配色、平台目录和核心预设，支持 SD 游戏库、封面、手柄导航、搜索、收藏与 RetroArch NRO 启动对接。详细构建、SD 布局与验收见 `switch/README.md`。已通过官方 devkitPro 容器镜像交叉编译并生成 NRO / SD 卡测试 ZIP；文件格式检查、主机逻辑测试和界面预览通过，尚未完成 NS 实机验证。原安卓工程未改动。


## NS 0.2.0 · 安卓功能继续移植

新增 SD 多目录浏览导入、后台可取消扫描、缓存与文件时间戳分类复用、游戏管理、中文 / 英文切换、230434 条安卓离线中文查询、天马 / ES 元数据封面、XML DAT 导入、皮肤目录 / ZIP 与原生布局、触屏及完整菜单导航、模拟器检测与自定义 NRO、启动记录、BIOS / 光盘检查，以及 RetroArch 按住连发和肩键组合配置。测试包在 `releases/ns/SnkwzDeck-NS-0.2.0.zip`。

主机回归、交叉编译与 NRO / RomFS 校验通过，实机待验证。系统级跨模拟器连发 / 组合、独立模拟器专用启动接口和退出自动返回仍有差异或待完成；不声称所有安卓功能已等价移植。完整状态见 `switch/FEATURES.md`。


## NS 0.2.1 · RetroArch 启动崩溃防护

核对项目 RetroArch 1.22.2 安装包与 libnx / hbloader 实现，修复未检查 512 字节目标路径缓冲区的问题，加入受限 Applet 模式拦截、NRO 校验、参数解析、退出前资源清理与逐阶段日志。测试包 `releases/ns/SnkwzDeck-NS-0.2.1.zip`。源代码 / 构建通过，实际 SD 路径与崩溃根因仍需设备日志和 fatal report 确认，详见 `switch/LAUNCH_FIX.md`。
