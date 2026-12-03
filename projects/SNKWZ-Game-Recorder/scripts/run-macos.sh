#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
app="$root/build/SNKWZ Game Recorder.app"
simulate=0
rebuild=0

for arg in "$@"; do
    case "$arg" in
        --simulate) simulate=1 ;;
        --rebuild) rebuild=1 ;;
        -h|--help)
            echo "用法：bash scripts/run-macos.sh [--simulate] [--rebuild]"
            exit 0 ;;
        *) printf '未知参数：%s\n' "$arg" >&2; exit 2 ;;
    esac
done

if [[ "$(uname -s)" != Darwin || "$(uname -m)" != arm64 ]]; then
    echo "请在 Apple Silicon Mac 的原生 ARM64 终端启动。" >&2
    exit 1
fi
if [[ $rebuild -eq 1 || ! -x "$app/Contents/MacOS/SNKWZGameRecorder" ]]; then
    bash "$root/scripts/build-macos.sh"
fi
if [[ $simulate -eq 1 ]]; then
    open -a "$app" --args --simulate
else
    open -a "$app"
fi
