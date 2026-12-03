#include "VoiceDSP.h"
#include "rnnoise.h"
#include <math.h>
#include <stdlib.h>
#include <string.h>

struct SNKWZVoice {
    DenoiseState *noise;
    float history[SNKWZ_VOICE_DELAY / SNKWZ_VOICE_FRAME][SNKWZ_VOICE_FRAME];
    unsigned frames;
    unsigned slot;
    float mix;
    float gate_gain;
    float compressor_gain;
    float limiter_gain;
    unsigned gate_hold;
    int healthy;
};

static float clamp(float value, float low, float high) {
    return fminf(high, fmaxf(low, value));
}

SNKWZVoice *snkwz_voice_create(void) {
    SNKWZVoice *voice = calloc(1, sizeof(*voice));
    if (voice) {
        if (rnnoise_get_frame_size() == SNKWZ_VOICE_FRAME) voice->noise = rnnoise_create(NULL);
        voice->healthy = voice->noise != NULL;
        voice->gate_gain = voice->compressor_gain = voice->limiter_gain = 1;
    }
    return voice;
}

void snkwz_voice_destroy(SNKWZVoice *voice) {
    if (!voice) return;
    if (voice->noise) rnnoise_destroy(voice->noise);
    free(voice);
}

void snkwz_voice_reset(SNKWZVoice *voice) {
    if (!voice) return;
    voice->frames = voice->slot = voice->gate_hold = 0;
    voice->mix = 0;
    voice->gate_gain = voice->compressor_gain = voice->limiter_gain = 1;
    voice->healthy = voice->noise && rnnoise_init(voice->noise, NULL) == 0;
}

int snkwz_voice_process(SNKWZVoice *voice, const float *input, int32_t mode, int32_t gate,
                        int32_t automatic, float gain, float *dry, float *wet) {
    static const float mix[] = {0, 0.45f, 0.75f, 0.95f};
    static const float gate_open[] = {0.008f, 0.005f, 0.008f, 0.014f};
    static const float gate_floor[] = {0.30f, 0.48f, 0.30f, 0.16f};
    const float ceiling = 0.89125f; // -1 dBFS sample peak
    if (!voice) return -1;
    if (mode < 0 || mode > 3) mode = 2;
    gain = clamp(gain, 0, 1);
    float scaled[SNKWZ_VOICE_FRAME];
    float cleaned[SNKWZ_VOICE_FRAME];
    const unsigned warmup = SNKWZ_VOICE_DELAY / SNKWZ_VOICE_FRAME;
    const int ready = voice->frames >= warmup;
    float *previous = voice->history[voice->slot];
    if (ready) memcpy(dry, previous, sizeof(scaled));
    for (int i = 0; i < SNKWZ_VOICE_FRAME; ++i) {
        previous[i] = isfinite(input[i]) ? clamp(input[i], -1, 1) : 0;
        scaled[i] = previous[i] * 32768.0f;
    }
    voice->slot = (voice->slot + 1) % warmup;
    if (!ready) ++voice->frames;

    if (voice->healthy) {
        const float vad = rnnoise_process_frame(voice->noise, cleaned, scaled);
        if (!isfinite(vad)) voice->healthy = 0;
        for (int i = 0; voice->healthy && i < SNKWZ_VOICE_FRAME; ++i) {
            if (!isfinite(cleaned[i])) voice->healthy = 0;
        }
    }
    if (!ready) return 0;
    if (!voice->healthy) {
        for (int i = 0; i < SNKWZ_VOICE_FRAME; ++i) wet[i] = dry[i] * gain;
        return -1;
    }

    float energy = 0;
    const float mix_step = (mix[mode] - voice->mix) / SNKWZ_VOICE_FRAME;
    for (int i = 0; i < SNKWZ_VOICE_FRAME; ++i) {
        const float amount = voice->mix + (i + 1) * mix_step;
        const float sample = dry[i] + (cleaned[i] / 32768.0f - dry[i]) * amount;
        wet[i] = sample;
        energy += sample * sample;
    }
    voice->mix = mix[mode];

    const float rms = sqrtf(energy / SNKWZ_VOICE_FRAME);
    if (rms >= gate_open[mode]) voice->gate_hold = 12;
    else if (voice->gate_hold) --voice->gate_hold;
    const float gate_target = !gate || voice->gate_hold ? 1 : gate_floor[mode];
    const float gate_end = voice->gate_gain + (gate_target - voice->gate_gain)
        * (gate_target > voice->gate_gain ? 0.8f : 0.08f);
    const float level = rms * gain * gate_end;
    const float threshold = 0.12589f; // -18 dBFS RMS
    const float compression = level > threshold ? powf(threshold / level, 2.0f / 3.0f) : 1;
    const float compressor_target = automatic ? compression * 1.258925f : 1; // +2 dB make-up
    const float compressor_end = voice->compressor_gain + (compressor_target - voice->compressor_gain)
        * (compressor_target < voice->compressor_gain ? 0.65f : 0.05f);
    for (int i = 0; i < SNKWZ_VOICE_FRAME; ++i) {
        const float fraction = (float)(i + 1) / SNKWZ_VOICE_FRAME;
        const float gated = wet[i] * (voice->gate_gain + (gate_end - voice->gate_gain) * fraction);
        const float compressed = gated * gain
            * (voice->compressor_gain + (compressor_end - voice->compressor_gain) * fraction);
        const float peak = fabsf(compressed);
        const float limit = peak > ceiling ? ceiling / peak : 1;
        voice->limiter_gain = fminf(limit, voice->limiter_gain + (1 - voice->limiter_gain) * 0.0004f);
        wet[i] = clamp(compressed * voice->limiter_gain, -ceiling, ceiling);
    }
    voice->gate_gain = gate_end;
    voice->compressor_gain = compressor_end;
    return 1;
}
