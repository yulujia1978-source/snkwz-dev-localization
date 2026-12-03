#ifndef SNKWZ_VOICE_DSP_H
#define SNKWZ_VOICE_DSP_H

#include <stdint.h>

enum { SNKWZ_VOICE_FRAME = 480, SNKWZ_VOICE_DELAY = 960 };
typedef struct SNKWZVoice SNKWZVoice;

SNKWZVoice *snkwz_voice_create(void);
void snkwz_voice_destroy(SNKWZVoice *voice);
void snkwz_voice_reset(SNKWZVoice *voice);

// 0: warming up. 1: 480 aligned dry/wet samples. -1: aligned dry fallback.
// Input/output use normalized mono PCM at 48 kHz. The output PTS is the input PTS minus 960 samples.
int snkwz_voice_process(SNKWZVoice *voice, const float *input, int32_t mode, int32_t gate,
                        int32_t automatic, float gain, float *dry, float *wet);

#endif
