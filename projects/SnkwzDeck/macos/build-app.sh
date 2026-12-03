#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
python3 scripts/sync-core-catalog.py
cp ../app/src/main/assets/databases/arcade-clones.tsv Sources/SnkwzDeck/Resources/arcade-clones.tsv
cp ../app/src/main/assets/databases/sources.json Sources/SnkwzDeck/Resources/arcade-index-sources.json
clang -Wall -Wextra -Werror -dynamiclib -arch arm64 -arch x86_64 -mmacosx-version-min=13.0 Native/input_adapter.c -o Sources/SnkwzDeck/Resources/deck-input.dylib
codesign --force --sign - Sources/SnkwzDeck/Resources/deck-input.dylib
swift build -c release
BIN_DIR=$(swift build -c release --show-bin-path)
APP="../releases/SnkwzDeck-macOS.app"
mkdir -p "$APP/Contents/MacOS" "$APP/Contents/Resources"
cp "$BIN_DIR/SnkwzDeck" "$APP/Contents/MacOS/"
for bundle in "$BIN_DIR/"*.bundle; do
  [ ! -d "$bundle" ] || cp -R "$bundle" "$APP/Contents/Resources/"
done
ICONSET=$(mktemp -d)/SnkwzDeck.iconset
mkdir -p "$ICONSET"
for size in 16 32 128 256 512; do
  sips -z "$size" "$size" ../app/src/main/res/drawable-nodpi/snkwzdeck_icon.png --out "$ICONSET/icon_${size}x${size}.png" >/dev/null
  double=$((size * 2))
  sips -z "$double" "$double" ../app/src/main/res/drawable-nodpi/snkwzdeck_icon.png --out "$ICONSET/icon_${size}x${size}@2x.png" >/dev/null
done
iconutil -c icns "$ICONSET" -o "$APP/Contents/Resources/SnkwzDeck.icns"
rm -rf "$(dirname "$ICONSET")"
cat > "$APP/Contents/Info.plist" <<'PLIST'
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict><key>CFBundleExecutable</key><string>SnkwzDeck</string><key>CFBundleIdentifier</key><string>io.orbit.snkwzdeck.macos</string><key>CFBundleName</key><string>SnkwzDeck</string><key>CFBundleIconFile</key><string>SnkwzDeck.icns</string><key>CFBundlePackageType</key><string>APPL</string><key>CFBundleShortVersionString</key><string>0.2.5</string><key>CFBundleVersion</key><string>7</string><key>LSMinimumSystemVersion</key><string>13.0</string><key>GCSupportedGameControllers</key><array><dict><key>Profile</key><string>ExtendedGamepad</string></dict><dict><key>Profile</key><string>MicroGamepad</string></dict></array><key>NSHighResolutionCapable</key><true/></dict></plist>
PLIST
codesign --force --deep --sign - "$APP"
printf 'Built: %s\n' "$APP"
