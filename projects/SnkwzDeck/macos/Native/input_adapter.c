/* Transparent libretro forwarding adapter; no global event injection or device proxy. */
#include "libretro.h"
#include "input_policy.h"
#include <dlfcn.h>
#include <stdio.h>
#include <stdlib.h>
#include <pthread.h>
static void *core;
static const char *core_path;
static pthread_once_t once = PTHREAD_ONCE_INIT;
static retro_environment_t environment;
static retro_input_poll_t input_poll;
static retro_input_state_t input_state;
static deck_policy policy;
static uint64_t frame;
static uint16_t snapshot;
static bool snapshot_valid;
#define API(ret, name, args) static ret (*real_##name) args;
API(void, retro_set_environment, (retro_environment_t))
API(void, retro_set_video_refresh, (retro_video_refresh_t))
API(void, retro_set_audio_sample, (retro_audio_sample_t))
API(void, retro_set_audio_sample_batch, (retro_audio_sample_batch_t))
API(void, retro_set_input_poll, (retro_input_poll_t))
API(void, retro_set_input_state, (retro_input_state_t))
API(void, retro_init, (void))
API(void, retro_deinit, (void))
API(unsigned, retro_api_version, (void))
API(void, retro_get_system_info, (struct retro_system_info *))
API(void, retro_get_system_av_info, (struct retro_system_av_info *))
API(void, retro_set_controller_port_device, (unsigned, unsigned))
API(void, retro_reset, (void))
API(void, retro_run, (void))
API(size_t, retro_serialize_size, (void))
API(bool, retro_serialize, (void *, size_t))
API(bool, retro_unserialize, (const void *, size_t))
API(void, retro_cheat_reset, (void))
API(void, retro_cheat_set, (unsigned, bool, const char *))
API(bool, retro_load_game, (const struct retro_game_info *))
API(bool, retro_load_game_special, (unsigned, const struct retro_game_info *, size_t))
API(void, retro_unload_game, (void))
API(unsigned, retro_get_region, (void))
API(void *, retro_get_memory_data, (unsigned))
API(size_t, retro_get_memory_size, (unsigned))
#undef API
static unsigned mask_env(const char *key) {
    const char *text = getenv(key);
    if (!text) return 0;
    char *end; unsigned long value = strtoul(text, &end, 10);
    return *end == 0 && value <= 65535 ? (unsigned)value : 0;
}
static void load_core(void) {
    core_path = getenv("SNKWZ_DECK_CORE");
    if (!core_path || !*core_path) { fprintf(stderr, "[ERROR] [Core] SnkwzDeck original core path missing\n"); return; }
    core = dlopen(core_path, RTLD_NOW | RTLD_LOCAL);
    if (!core) { fprintf(stderr, "[ERROR] [Core] SnkwzDeck cannot load original core: %s\n", dlerror()); return; }
    bool complete = true;
#define LOAD(name) real_##name = dlsym(core, #name); if (!real_##name) { fprintf(stderr, "[ERROR] [Core] SnkwzDeck core missing %s\n", #name); complete = false; }
    LOAD(retro_set_environment) LOAD(retro_set_video_refresh) LOAD(retro_set_audio_sample)
    LOAD(retro_set_audio_sample_batch) LOAD(retro_set_input_poll) LOAD(retro_set_input_state)
    LOAD(retro_init) LOAD(retro_deinit) LOAD(retro_api_version) LOAD(retro_get_system_info)
    LOAD(retro_get_system_av_info) LOAD(retro_set_controller_port_device) LOAD(retro_reset)
    LOAD(retro_run) LOAD(retro_serialize_size) LOAD(retro_serialize) LOAD(retro_unserialize)
    LOAD(retro_cheat_reset) LOAD(retro_cheat_set) LOAD(retro_load_game) LOAD(retro_load_game_special)
    LOAD(retro_unload_game) LOAD(retro_get_region) LOAD(retro_get_memory_data) LOAD(retro_get_memory_size)
#undef LOAD
    if (!complete) { dlclose(core); core = NULL; return; }
    policy.turbo = mask_env("SNKWZ_DECK_TURBO") & 3843u; /* B/Y/A/X/L/R only */
    policy.combo_l2 = mask_env("SNKWZ_DECK_L2") & 3843u;
    policy.combo_r2 = mask_env("SNKWZ_DECK_R2") & 3843u;
    fprintf(stderr, "[INFO] [SnkwzDeck] Input adapter ready turbo=%u L2=%u R2=%u\n", policy.turbo, policy.combo_l2, policy.combo_r2);
}
static void ensure(void) { pthread_once(&once, load_core); }
static bool env_callback(unsigned cmd, void *data) {
    if (cmd == RETRO_ENVIRONMENT_GET_LIBRETRO_PATH && data && core_path) { *(const char **)data = core_path; return true; }
    return environment ? environment(cmd, data) : false;
}
static void sample(void) {
    uint16_t raw = 0;
    if (input_state) for (unsigned i = 0; i < 16; i++) if (input_state(0, RETRO_DEVICE_JOYPAD, 0, i)) raw |= 1u << i;
    snapshot = deck_transform(&policy, raw, frame); snapshot_valid = true;
}
static void poll_callback(void) { if (input_poll) input_poll(); sample(); }
static int16_t state_callback(unsigned port, unsigned device, unsigned index, unsigned id) {
    if (port == 0 && (device & RETRO_DEVICE_MASK) == RETRO_DEVICE_JOYPAD && index == 0 && (id < 16 || id == RETRO_DEVICE_ID_JOYPAD_MASK)) {
        if (!snapshot_valid) sample();
        return id == RETRO_DEVICE_ID_JOYPAD_MASK ? (int16_t)snapshot : (int16_t)((snapshot >> id) & 1);
    }
    return input_state ? input_state(port, device, index, id) : 0;
}
void retro_set_environment(retro_environment_t cb) { ensure(); environment = cb; if(core) real_retro_set_environment(env_callback); }
void retro_set_input_poll(retro_input_poll_t cb) { ensure(); input_poll = cb; if(core) real_retro_set_input_poll(poll_callback); }
void retro_set_input_state(retro_input_state_t cb) { ensure(); input_state = cb; if(core) real_retro_set_input_state(state_callback); }
void retro_run(void) { ensure(); snapshot_valid = false; if(core) real_retro_run(); frame++; }
void retro_reset(void) { ensure(); policy.held = 0; snapshot_valid = false; if(core) real_retro_reset(); }
void retro_get_system_info(struct retro_system_info *info) { ensure(); if(core) real_retro_get_system_info(info); else { memset(info, 0, sizeof(*info)); info->library_name = "SnkwzDeck input adapter error"; info->library_version = "1"; info->valid_extensions = ""; } }
#define VOID0(name) void name(void) { ensure(); if(core) real_##name(); }
#define VOID1(name,type) void name(type a) { ensure(); if(core) real_##name(a); }
#define RET0(ret,name,fallback) ret name(void) { ensure(); return core ? real_##name() : fallback; }
#define RET1(ret,name,type,fallback) ret name(type a) { ensure(); return core ? real_##name(a) : fallback; }
VOID1(retro_set_video_refresh, retro_video_refresh_t)
VOID1(retro_set_audio_sample, retro_audio_sample_t)
VOID1(retro_set_audio_sample_batch, retro_audio_sample_batch_t)
VOID0(retro_init) VOID0(retro_deinit) VOID0(retro_cheat_reset) VOID0(retro_unload_game)
VOID1(retro_get_system_av_info, struct retro_system_av_info *)
RET0(unsigned, retro_api_version, RETRO_API_VERSION)
RET0(size_t, retro_serialize_size, 0)
RET0(unsigned, retro_get_region, RETRO_REGION_NTSC)
RET1(bool, retro_load_game, const struct retro_game_info *, false)
RET1(void *, retro_get_memory_data, unsigned, NULL)
RET1(size_t, retro_get_memory_size, unsigned, 0)
void retro_set_controller_port_device(unsigned port, unsigned device) { ensure(); if(core) real_retro_set_controller_port_device(port,device); }
bool retro_serialize(void *data, size_t size) { ensure(); return core && real_retro_serialize(data,size); }
bool retro_unserialize(const void *data, size_t size) { ensure(); policy.held = 0; snapshot_valid = false; return core && real_retro_unserialize(data,size); }
void retro_cheat_set(unsigned index, bool enabled, const char *code) { ensure(); if(core) real_retro_cheat_set(index,enabled,code); }
bool retro_load_game_special(unsigned type, const struct retro_game_info *info, size_t count) { ensure(); return core && real_retro_load_game_special(type,info,count); }
