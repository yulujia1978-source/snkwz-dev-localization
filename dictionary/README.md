# 汉化术语示例

公开版选收原工作区术语和常见界面标签，便于对照翻译习惯与使用 TSV 格式。

| 词库 | 条目 | 内容 |
| --- | ---: | --- |
| [仙窟活龙大战](chaos-seed.tsv) | 20 | 部分菜单和房间名称 |
| [比波猴赛车](piposaru.tsv) | 26 | 常用菜单标签 |
| [Lazy_AMPR](lazy-ampr.tsv) | 23 | 常见 GUI 标签 |

列为 Project、Id、Source、Target、Evidence、Reference。source 表示来源已核对，static-roundtrip 表示对应资源有静态回读证据，draft 用于草稿。Reference 对应 [原工作区证据目录](../evidence.md)。完整 803 条词库和翻译工程保留在原工作区。跨项目使用时按语境、界面长度和控制标记核对。

在仓库根目录运行：

    pwsh -NoProfile -File ./scripts/Test-LocalizationDictionary.ps1
