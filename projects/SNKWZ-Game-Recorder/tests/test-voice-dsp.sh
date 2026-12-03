#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
out="./build/voice-validation"
mkdir -p "$out"
flags=(-std=c99 -O2 -Wno-cpp -Isrc/VoiceDSP/include -Isrc/VoiceDSP/vendor/include -Isrc/VoiceDSP/vendor/src)
compiler="${CC:-cc}"

"$compiler" "${flags[@]}" src/VoiceDSP/VoiceDSP.c src/VoiceDSP/vendor/src/*.c tests/voice-dsp.c -lm -o "$out/voice-dsp"
"$out/voice-dsp"
"$compiler" "${flags[@]}" -DSNKWZ_TEST_RNNOISE_FALLBACK src/VoiceDSP/VoiceDSP.c tests/voice-dsp.c -lm -o "$out/voice-fallback"
"$out/voice-fallback"
