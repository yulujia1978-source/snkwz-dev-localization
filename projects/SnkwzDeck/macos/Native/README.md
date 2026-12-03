# libretro input assist

`input_adapter.c` forwards the original selected libretro core and transforms only port 0 digital joypad input. `input_policy.h` supplies deterministic per-button autofire and L2/R2 macros. The app activates the adapter only when assistance is configured, disables speculative latency frames for that launch, and removes the temporary adapter after the process exits.

`libretro.h` is the upstream API header from RetroArch v1.22.2, with its original MIT license and copyright notice retained:
https://github.com/libretro/RetroArch/blob/v1.22.2/libretro-common/include/libretro.h

Build: `../build-app.sh` compiles and signs an arm64/x86_64 universal library. `../scripts/test.py` includes deterministic native API checks; `../scripts/probe-retroarch.py` tests the actual local frontend launch with isolated config and save directories.
