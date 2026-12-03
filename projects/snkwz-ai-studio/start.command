#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
export HF_HOME="${HF_HOME:-$PWD/.runtime/huggingface}"
if [ -f .runtime/models/manifests/registry.ollama.ai/library/qwen3-embedding/0.6b ]; then
  export STUDIO_DEFAULT_EMBEDDING="${STUDIO_DEFAULT_EMBEDDING:-qwen3-embedding:0.6b}"
fi
PYTHON="${STUDIO_PYTHON:-python3}"
[ -x .venv/bin/python ] || "$PYTHON" -m venv .venv
if ! cmp -s requirements.txt .venv/installed-requirements; then
  .venv/bin/python -m pip install -r requirements.txt
  cp requirements.txt .venv/installed-requirements
fi
if [ -x .runtime/ollama ] && ! curl -fsS --max-time 1 http://127.0.0.1:11434/api/version >/dev/null 2>&1; then
  OLLAMA_MODELS="$PWD/.runtime/models" OLLAMA_HOST=127.0.0.1:11434 OLLAMA_NO_CLOUD=1 \
    .runtime/ollama serve > .runtime/ollama.log 2>&1 &
  vision_pid=$!
  trap 'kill "$vision_pid" 2>/dev/null || true' EXIT
fi
port="${STUDIO_PORT:-8765}"
if [ "${1:-}" != "--no-open" ]; then
  (
    for (( attempt=0; attempt<20; attempt++ )); do
      if curl -fsS --max-time 1 "http://127.0.0.1:$port/api/system" >/dev/null 2>&1; then
        open "http://127.0.0.1:$port"
        exit
      fi
      sleep 1
    done
  ) &
fi
.venv/bin/python -m uvicorn server:app --host 127.0.0.1 --port "$port"
