# snkwzQD 开发与汉化知识库

整理自 snkwzQD 工作区的软件开发、移植、编译封装和中日文汉化实践。记录经过验证的做法、已遇到的故障、失败路线，以及仍需实机确认的事项。首次整理于 2026-12-03（日本时间）。

| 内容 | 入口 |
| --- | --- |
| 工作区约定与经验更新 | [AGENTS.md](AGENTS.md) |
| 项目盘点、构建、回归和兼容性 | [开发知识库](knowledge/development/README.md) |
| 界面与游戏汉化、字体、编码和回填 | [汉化知识库](knowledge/localization/README.md) |
| 失败路线、复现条件、已验证修复及复验规则 | [开发失败经验](knowledge/development/failures/INDEX.md) · [汉化失败经验](knowledge/localization/failures/INDEX.md) |
| 成熟开源依赖、源码与固定版本 | [工具索引](tools/README.md) |
| 可复用代码、脚本及验证入口 | [脚本索引](scripts/README.md) |
| 69 条汉化术语示例 | [词库](dictionary/README.md) |
| 实验报告和产物的原位置 | [证据目录](evidence.md) |

证据按静态、构建、宿主自动化、模拟器、目标机和用户反馈分层。带编号的引用用于定位原工作区的报告与脚本。原项目源码、安装包、游戏镜像及完整译稿随各自项目管理。

## 本地检查

使用 PowerShell 7 在仓库根目录执行：

    pwsh -NoProfile -File ./scripts/Test-LocalizationDictionary.ps1

新增经验时填写项目版本、测试环境、样本、验证层级与证据出处。第三方工具的许可与来源见工具索引及对应上游仓库。
