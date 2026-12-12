# 2026-12-12 开发与验证记录

## SNKWZ Media PS5 v0.1.0

- Windows x64 使用固定版本 LLVM-MinGW、PS5 Payload SDK v0.50 和 PacBrew v0.41.1 交叉编译。最终 ELF64 x86-64 DYN 的装载段对齐、入口与系统依赖检查通过。
- 播放核心复用 SDL_kitchensink、FFmpeg 和 libcurl 自定义读取。HLS 首次回退失败，按媒体非零起始时间校正跳转后，桌面合成 MP4/HLS 的播放、暂停、跳转和取消回归通过。用回环 HTTP 夹具验证同集备用地址和网络异常。
- 桌面只观测 SDL 纹理帧和已排队 PCM，PS5 13.60 启动、实体手柄、音画同步、长时间播放仍待验证。证据位于原项目 docs/TEST_REPORT.md。

## snkwz 排版工具 v0.6.4

- 新增 6 款透明 GIF 动态分割线。Chrome 模拟编辑页等 35 项测试通过，覆盖动图解码、文件一致性、插入、收藏及重复导入。
- 微信草稿保存重开与手机实机显示待验证。动图在重开后丢失时，可通过微信图片入口上传对应的本地 GIF。证据位于排版工具项目 docs/TEST_REPORT.md。
