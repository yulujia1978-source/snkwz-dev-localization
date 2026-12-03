# 可复用脚本及代码入口

本目录提供共用校验入口，项目内脚本保持原路径和相对依赖。运行有写入行为的项目脚本时，按报告的版本、工作目录和临时输出要求执行。

| 任务 | 现成入口 | 证据或写入范围 |
| --- | --- | --- |
| 词库格式校验 | [Test-LocalizationDictionary.ps1](Test-LocalizationDictionary.ps1) | 新增只读检查，校验严格 UTF-8、列、必填项及唯一条目。 |
| 工具路径定位 | [Get-WorkspaceTool.ps1](../tools/Get-WorkspaceTool.ps1) | 只查询文件路径，支持命名查询。 |
| OpenBOR 构建和检查 | [构建脚本（E046）](../evidence.md#e046) · [ELF 检查（E047）](../evidence.md#e047) · [字体生成（E048）](../evidence.md#e048) | 先按测试报告准备依赖；编译写入工程产物，ELF 检查可对现成件运行。 |
| Retro 多核与独立标题 | [宿主回归（E049）](../evidence.md#e049) · [标题检查（E050）](../evidence.md#e050) · [Mac 构建入口（E051）](../evidence.md#e051) | Windows 回归证据见 TEST_REPORT；Mac 脚本按当前证据仍需本机验收。 |
| PS4Mount 文件操作与回退 | [Windows 编译（E052）](../evidence.md#e052) · [保留原名回归（E053）](../evidence.md#e053) · [原名规则源码（E054）](../evidence.md#e054) | 使用临时文件及模拟 API。实际挂载另测。 |
| 海报数字、阴影、导出 | [日期样例回归（E055）](../evidence.md#e055) · [PSD 核查（E056）](../evidence.md#e056) · [OCR 基准（E057）](../evidence.md#e057) | 海报服务及浏览器用原项目配置，支持可复现样例和量化结果。 |
| Chrome 扩展测试 | [公众号浏览器回归（E058）](../evidence.md#e058) · [Studio 浏览器测试配置（E059）](../evidence.md#e059) | 公众号账号保存另验证，Studio 见 Chrome 报告。 |
| PSP 文本与字库 | [导出（E060）](../evidence.md#e060) · [译文校验（E061）](../evidence.md#e061) · [回填（E024）](../evidence.md#e024) · [镜像核验（E062）](../evidence.md#e062) | 绑定游戏目录和格式，部分脚本写回生成目录；在独立工作副本运行。 |
| Saturn 文本与扇区 | [回家工程（E028）](../evidence.md#e028) 内的重建汉化.py、回写工具/sector_ecc.py、fusion_bitmap.py | 解压到独立工作目录，按内附“先看这里.txt”运行。重建产物在 Build。 |
| AMPR 与 ProsperoSunshine 中文版 | [AMPR 构建（E063）](../evidence.md#e063) · [Tk 界面测试（E042）](../evidence.md#e042) · [Prospero 应用宿主检查（E064）](../evidence.md#e064) · [中文封装（E017）](../evidence.md#e017) | 脚本可能绑定本机路径或更新发布目录，先看源码、基线包和工作目录。 |

在本仓库执行以下检查。工具定位需传入完整工作区路径。

    pwsh -NoProfile -File ./tools/Get-WorkspaceTool.ps1 -WorkspaceRoot 'D:/path/to/snkwzQD'
    pwsh -NoProfile -File ./scripts/Test-LocalizationDictionary.ps1
