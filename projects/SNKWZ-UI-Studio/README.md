# SNKWZ UI Studio

**SNKWZ 网页可视化设计工作台** · SNKWZ Visual Web Editor
作者 **snkwz** · 开发方案 **V4.0** · 扩展 **0.2.0**

## 安装与使用

1. 解压发布 ZIP。打开 chrome://extensions，启用开发者模式，选择「加载已解压的扩展」，指向解压目录。也可以直接加载构建后的 dist 目录。
2. 打开网页后点击工具栏上的扩展图标。双击文字编辑，用右侧属性面板调整样式，点击「关闭并恢复网页」结束编辑。
3. 从扩展菜单的「选项」或实时编辑界面进入「本地工作区」。导入 HTML、ZIP、文件夹或 .snkwzui 工程。左侧「页面」用于切换，顶部文件图标用于新增页面。
4. 「项目 ZIP」导出整站源码，「可编辑项目」保留各页历史。文件夹图标可选择写入目的地，确认后备份同名文件，再写入源码。
5. 「海报识别」打开原有海报工作区。顶部 **EN / 中文** 切换网页工作区语言。海报工作区另有日语。

Edge 的安装入口为 edge://extensions，操作相同。本版已在 macOS 上的 Chromium 实测。Edge、Windows 和 Linux 尚待实机验收。

本地画布隔离导入项目的脚本。要测试导出项目的 JavaScript，可以解压项目 ZIP 后通过本地静态 HTTP 服务访问。第三方网页的实时导出提供前端快照或设计修改记录。

## 构建和测试

使用 Node.js 24 和 npm。扩展安装后，核心编辑和本地保存可以离线使用。

    npm ci
    npm run build
    npx playwright install chromium
    npm test
    npm run package

baseline/dist 保存工作区提供的 0.1.10 扩展构建。新增集成源码位于 src 和 scripts。原扩展包未提供原始 TypeScript、构建配置和源映射。

- [English README](README_EN.md)
- [V4.0 开发脚本](docs/DEVELOPMENT_V4.md)
- [测试报告](docs/TEST_REPORT.md) · [已知问题](docs/KNOWN_ISSUES.md)
- [开源分析](docs/UPSTREAM_ANALYSIS.md) · [复用清单](docs/SOURCE_REUSE_MAP.md) · [许可证](docs/LICENSE_REVIEW.md)
- [示例网站](examples/travel/index.html) · [Codex 交接示例](examples/handoff/CODEX.md)
