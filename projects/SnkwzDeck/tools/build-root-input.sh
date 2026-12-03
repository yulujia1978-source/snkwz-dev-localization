#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
mkdir -p .tools/root-input app/src/main/assets/root-input
clang -target aarch64-linux-android26 -ffreestanding -fno-builtin -fno-stack-protector -O2 -Wall -Wextra -Werror -c app/src/main/native/root_input.c -o .tools/root-input/root_input.o
.tools/macos/sdk/build-tools/34.0.0/lld-bin/lld -flavor gnu -static -e _start .tools/root-input/root_input.o -o app/src/main/assets/root-input/snkwz-input-arm64
