#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
if [ "$(uname -s)-$(uname -m)" != Darwin-arm64 ]; then
  echo '此脚本适用于 Apple Silicon。其他平台请从 Ollama 官网安装。'
  exit 1
fi
mkdir -p .runtime
if [ ! -x .runtime/ollama ]; then
  archive="$(mktemp -t snkwz-ollama)"
  trap 'rm -f "$archive"' EXIT
  curl -fL --retry 2 https://github.com/ollama/ollama/releases/latest/download/ollama-darwin.tgz -o "$archive"
  tar -xzf "$archive" -C .runtime
fi
host=http://127.0.0.1:11434
if ! curl -fsS --max-time 1 "$host/api/version" >/dev/null 2>&1; then
  OLLAMA_MODELS="$PWD/.runtime/models" OLLAMA_HOST=127.0.0.1:11434 OLLAMA_NO_CLOUD=1 \
    .runtime/ollama serve > .runtime/ollama.log 2>&1 &
  vision_pid=$!
  trap 'kill "$vision_pid" 2>/dev/null || true; if [ -n "${archive:-}" ]; then rm -f "$archive"; fi' EXIT
  for (( attempt=0; attempt<50; attempt++ )); do
    if curl -fsS --max-time 1 "$host/api/version" >/dev/null 2>&1; then break; fi
    sleep 1
  done
fi
OLLAMA_HOST=127.0.0.1:11434 .runtime/ollama pull "${1:-qwen2.5vl:3b}"
if [ "$#" -eq 0 ]; then
  OLLAMA_HOST=127.0.0.1:11434 .runtime/ollama pull qwen3-embedding:0.6b
fi
echo '模型下载完成。启动工作台后，在 AI 模型中选用刚下载的模型名称。'
