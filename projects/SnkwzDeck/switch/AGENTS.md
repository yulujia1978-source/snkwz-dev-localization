# SnkwzDeck Switch project requirements

- Native C/C++17 Nintendo Switch app using libnx and linear framebuffer software rendering.
- Preserve devkitPro/devkitA64 and tools/build-ns.sh; do not migrate to Android, SDL, deko3d, or another renderer unless the user explicitly requests it.
- Final installation/release format is NSP, launched from HOME. The existing architecture is a host-process NSP forwarding to the SD NRO; NRO remains an intermediate and runtime resource.
- Preserve forwarder/manifest.json identity, existing icon and app name, and the original ExeFS/NPDM template. Do not invent a different Title ID.
- Host NSP build: tools/build-nsp.sh with the user's local key-file path. On-console alternative: the existing NSP Maker generation flow. Never publish a renamed NRO or a test-key packing fixture as an installable NSP.
- If real packaging keys, installed NSP metadata, or a device are unavailable, state which steps remain unverified; do not claim a final installable NSP or HOME verification.
- Keep ROM scanning, favorites, game database, pad control, launch logs, and the validated libnx envSetNextLoad handoff.
- UTF-8 display must validate byte sequences. CJK font fallback lives in RomFS, with OFL notice. Font failure must be diagnosable.
- Cover images preserve aspect ratio and clip to the card frame. Long titles use wrapping and a complete selected-title display without corrupting UTF-8.
- Resource accesses use explicit romfs:/ and sdmc:/ paths. Verify shared-font, RomFS and SD results through launch.log on hardware.
- Relevant checks: tools/test.sh (including framebuffer ASan/UBSan), native build, NRO asset integrity, stable identity/icon, NSP container structure. HOME launch, SD access, actual CJK display and RetroArch switching require device tests.
