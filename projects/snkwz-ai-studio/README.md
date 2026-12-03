# SNKWZ AI Studio

本地游戏解说剪辑工作台。导入游戏录像和解说词后，系统检测转场，抽取关键帧，用视觉模型给镜头分类并描述内容，再按解说语义和配音时间选择镜头。你可以在时间轴上查看来源、入点、画面描述和低相关度提示，替换镜头并重新导出。

## 在这台 Mac 上启动

1. 双击 `start.command`。也可以在本目录打开终端，运行 `./start.command`。
2. 浏览器打开 [本地剪辑工作台](http://127.0.0.1:8765/)。
3. 新建项目，填写游戏视频或目录的绝对路径，每行一个。目录会递归查找视频。粘贴实际解说词，或选择 TXT / Markdown 文件。
4. 选择模板和配音方式，点击「开始智能剪辑」。可以关闭浏览器，保持终端中的服务运行即可。
5. 在成片预览里检查画面与字幕。在时间轴选择候选镜头，再点击「应用替换并导出」。旧版本仍可从制作记录打开。

首次启动会安装 Python 依赖。需要 Python 3.9+ 和带 `libx264`、`libass` 的 FFmpeg / FFprobe。本工作区可复用现有的 FFmpeg；移到其他机器后，可将 FFmpeg 加入 PATH，或设置 `STUDIO_FFMPEG` 和 `STUDIO_FFPROBE` 指向可执行文件。Windows 可以在安装 Python、FFmpeg 和视觉模型服务后运行 `start-windows.bat`，目前未在 Windows 实机验证。

## 视觉模型与配音

- 当前 Mac 已放置便携 Ollama、视觉模型 `qwen2.5vl:3b` 和检索模型 `qwen3-embedding:0.6b`。启动脚本会在 11434 端口空闲时启动便携服务，保持界面中的默认模型地址和名称即可。换到另一台 Apple Silicon Mac 时，可运行 `./install-local-vision.command` 下载。见 [Ollama 兼容接口说明](https://docs.ollama.com/api/openai-compatibility)、[Qwen2.5-VL 模型](https://ollama.com/library/qwen2.5vl:3b)和 [Qwen3 Embedding 模型](https://ollama.com/library/qwen3-embedding:0.6b)。
- 可换成接受多张图片的 OpenAI 兼容接口，地址填到 API 基路径，例如以 `/v1` 结尾，应用会追加 `chat/completions`。云端密钥使用启动环境变量 `STUDIO_VISION_KEY`。云端只接收关键帧；本地 Ollama 的模型推理在本机执行。
- 「可选语义向量模型」接入兼容的 `/embeddings` 接口，用向量相似度检索。配置 `STUDIO_EMBEDDING_KEY` 可用单独密钥；相同接口地址可以共用视觉密钥。留空时使用模型生成的中文镜头描述、分类和关键词进行本地文本匹配。
- Edge TTS 默认用普通话男声并使用服务返回的语句时间戳。联网配音会发出文案；需要离线时可以切换 macOS 系统配音。
- 使用本人录音时填音频文件路径。系统会做轻度降噪和响度处理，再用 faster-whisper 把原文与录音对齐；首次使用会下载 Whisper 模型。也可以直接提供与录音对齐的 SRT。文案和声音差异过大时任务会报错，便于先修正文案或字幕。
- 配乐从你填的音频路径读取。系统会循环配乐，并在旁白时压低配乐和游戏原声。

长录像默认每个片段抽两张关键帧。初次试用可先选择几分钟素材，确认模型和模板效果，再导入长录像。相同文件、模型和抽帧设置的分析结果会在项目内复用。剪辑优先保留原速，自动跳过模型标记的菜单、加载和黑屏。镜头不足时会报告可覆盖的时长，便于补素材。

## 成品与验证

成片默认使用 H.264/AAC、30 fps，模板支持横屏或竖屏 1080p。可选 VideoToolbox。可从工作台下载 MP4、SRT 字幕、WAV 配音和 JSON 时间轴。项目、任务、缓存和成片保存在本目录 `data/` 下，可通过 `STUDIO_DATA` 改位置。失败任务的错误日志可从制作记录打开。

在终端复现核心流程：

```sh
.venv/bin/python smoke_test.py --edge
.venv/bin/python smoke_test.py --vision-url http://127.0.0.1:11434/v1 --embedding-model qwen3-embedding:0.6b --edge
```

第一条用可重复的测试镜头和测试专用视觉接口检查转场、匹配顺序、镜头替换、缓存、混音和 MP4 解码。第二条用真实的视觉和向量模型分析程序绘制的场景测试素材。两条命令的 `--edge` 都会调用真实 Edge TTS。正式的《仁王 2》30～60 分钟实录验收需提供对应录像和 3～5 分钟解说稿。

这版交付第一阶段核心功能。声音克隆、可拖拽的完整多轨编辑、视频工程格式导出、素材库和批量制作等留在后续阶段。
