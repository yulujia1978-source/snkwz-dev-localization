#!/usr/bin/env bash
set -euo pipefail

if [[ "$(uname -s)" != Darwin || "$(uname -m)" != arm64 ]]; then
    echo "请在 Apple Silicon Mac 的原生 ARM64 终端执行此脚本。" >&2
    exit 1
fi
if [[ ! "$(sw_vers -productVersion | cut -d. -f1)" -ge 14 ]]; then
    echo "需要 macOS 14 或更新版本。" >&2
    exit 1
fi
if ! xcrun --find swift >/dev/null 2>&1 || ! xcrun --sdk macosx --show-sdk-path >/dev/null 2>&1; then
    echo "请安装 Xcode 15 或更新版本，并选择可用的 Xcode 工具链。" >&2
    exit 1
fi

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$root"
mkdir -p "$root/build"
bin_dir="$(xcrun swift build -c release --arch arm64 --show-bin-path)"
xcrun swift build -c release --arch arm64

executable=SNKWZGameRecorder
app_name="SNKWZ Game Recorder.app"
app="$root/build/$app_name"
staging="$(mktemp -d "$root/build/.package.XXXXXXXX")"
stage="$staging/$app_name"
backup="$staging/previous.app"
cleanup() {
    if [[ -e "$backup" && ! -e "$app" ]]; then
        if ! mv "$backup" "$app"; then
            echo "旧应用保留在 $backup" >&2
            return
        fi
    fi
    rm -rf -- "$staging"
}
trap cleanup EXIT

mkdir -p "$stage/Contents/MacOS" "$stage/Contents/Resources"
install -m 755 "$bin_dir/$executable" "$stage/Contents/MacOS/$executable"
install -m 644 "$root/src/Info.plist" "$stage/Contents/Info.plist"
install -m 644 "$root/src/VoiceDSP/vendor/COPYING" "$stage/Contents/Resources/RNNoise-LICENSE.txt"
plutil -lint "$stage/Contents/Info.plist"
if [[ "$(lipo -archs "$stage/Contents/MacOS/$executable")" != arm64 ]]; then
    echo "产物不是单架构 ARM64。" >&2
    exit 1
fi
codesign --force --sign "${SNKWZ_CODESIGN_IDENTITY:--}" "$stage"
codesign --verify --strict "$stage"
if [[ -e "$app" ]]; then mv "$app" "$backup"; fi
mv "$stage" "$app"
printf '应用已生成：%s\n' "$app"
