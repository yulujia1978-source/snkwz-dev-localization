#include "../Native/libretro.h"
#include <string.h>
static retro_environment_t env;
static retro_input_poll_t poll_input;
static retro_input_state_t read_input;
static unsigned results[5];
void retro_set_environment(retro_environment_t cb) { env = cb; }
void retro_set_video_refresh(retro_video_refresh_t cb) { (void)cb; }
void retro_set_audio_sample(retro_audio_sample_t cb) { (void)cb; }
void retro_set_audio_sample_batch(retro_audio_sample_batch_t cb) { (void)cb; }
void retro_set_input_poll(retro_input_poll_t cb) { poll_input = cb; }
void retro_set_input_state(retro_input_state_t cb) { read_input = cb; }
void retro_init(void) {}
void retro_deinit(void) {}
unsigned retro_api_version(void) { return RETRO_API_VERSION; }
void retro_get_system_info(struct retro_system_info *info) { *info = (struct retro_system_info){"Input test core","1","bin",false,false}; }
void retro_get_system_av_info(struct retro_system_av_info *info) { memset(info,0,sizeof(*info)); }
void retro_set_controller_port_device(unsigned port, unsigned device) { (void)port; (void)device; }
void retro_reset(void) {}
void retro_run(void) {
    poll_input();
    results[0] = (uint16_t)read_input(0,RETRO_DEVICE_JOYPAD,0,RETRO_DEVICE_ID_JOYPAD_MASK);
    results[1] = 0;
    for (unsigned i=0;i<16;i++) if(read_input(0,RETRO_DEVICE_JOYPAD,0,i)) results[1] |= 1u<<i;
    results[2] = read_input(1,RETRO_DEVICE_JOYPAD,0,RETRO_DEVICE_ID_JOYPAD_A);
    results[3] = read_input(0,RETRO_DEVICE_ANALOG,0,0);
    const char *path = NULL;
    results[4] = env(RETRO_ENVIRONMENT_GET_LIBRETRO_PATH,&path) && path && strstr(path,"fake-input.dylib") != NULL;
}
size_t retro_serialize_size(void) { return sizeof(results); }
bool retro_serialize(void *data, size_t size) { if(size != sizeof(results)) return false; memcpy(data,results,size); return true; }
bool retro_unserialize(const void *data, size_t size) { if(size != sizeof(results)) return false; memcpy(results,data,size); return true; }
void retro_cheat_reset(void) {}
void retro_cheat_set(unsigned index, bool enabled, const char *code) { (void)index; (void)enabled; (void)code; }
bool retro_load_game(const struct retro_game_info *game) { (void)game; return true; }
bool retro_load_game_special(unsigned type, const struct retro_game_info *game, size_t count) { (void)type; (void)game; (void)count; return true; }
void retro_unload_game(void) {}
unsigned retro_get_region(void) { return RETRO_REGION_NTSC; }
void *retro_get_memory_data(unsigned id) { (void)id; return results; }
size_t retro_get_memory_size(unsigned id) { (void)id; return sizeof(results); }
