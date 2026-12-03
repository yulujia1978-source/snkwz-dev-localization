#include "VoiceDSP.h"
#include "rnnoise.h"

#include <assert.h>
#include <math.h>
#include <stdio.h>
#include <stdlib.h>

#ifdef SNKWZ_TEST_RNNOISE_FALLBACK
struct DenoiseState { int unused; };
static struct DenoiseState engine;
static int allocation_fails;
int rnnoise_get_frame_size(void) { return 480; }
DenoiseState *rnnoise_create(RNNModel *model) { (void)model; return allocation_fails ? NULL : &engine; }
int rnnoise_init(DenoiseState *state, RNNModel *model) { (void)state; (void)model; return 0; }
void rnnoise_destroy(DenoiseState *state) { (void)state; }
float rnnoise_process_frame(DenoiseState *state, float *out, const float *in) {
    (void)state; (void)in;
    for (int i = 0; i < SNKWZ_VOICE_FRAME; ++i) out[i] = i ? 0 : NAN;
    return 0;
}
#endif

static float energy(const float *signal) {
    float total = 0;
    for (int i = 0; i < SNKWZ_VOICE_FRAME; ++i) total += signal[i] * signal[i];
    return total;
}

#if !defined(SNKWZ_TEST_RNNOISE_FALLBACK)
static void test_rnnoise_timing(void) {
    DenoiseState *state = rnnoise_create(NULL);
    assert(state);
    float input[SNKWZ_VOICE_FRAME] = {0};
    float output[SNKWZ_VOICE_FRAME];
    float levels[4];
    for (int frame = 0; frame < 4; ++frame) {
        for (int i = 0; i < SNKWZ_VOICE_FRAME; ++i) input[i] = frame == 0 ? 3000 * sinf(i * 0.1f) : 0;
        rnnoise_process_frame(state, output, input);
        levels[frame] = energy(output);
    }
    rnnoise_destroy(state);
    const int delay = SNKWZ_VOICE_DELAY / SNKWZ_VOICE_FRAME;
    assert(delay == 2 && levels[delay] > 100 * levels[1] && levels[delay] > 10 * levels[3]);
    printf("RNNoise dominant impulse response: %d samples\n", SNKWZ_VOICE_DELAY);
}

static void test_alignment_and_reset(void) {
    SNKWZVoice *voice = snkwz_voice_create();
    assert(voice);
    float input[SNKWZ_VOICE_FRAME];
    float dry[SNKWZ_VOICE_FRAME], wet[SNKWZ_VOICE_FRAME];
    for (int pass = 0; pass < 2; ++pass) {
        for (int frame = 0; frame < 10; ++frame) {
            const float amplitude = (float)(frame + 1) * 0.025f;
            for (int i = 0; i < SNKWZ_VOICE_FRAME; ++i) input[i] = amplitude;
            const int status = snkwz_voice_process(voice, input, 0, 0, 0, 0.5f, dry, wet);
            if (frame < 2) {
                assert(status == 0);
            } else {
                assert(status == 1);
                for (int i = 0; i < SNKWZ_VOICE_FRAME; ++i) {
                    assert(fabsf(dry[i] - (float)(frame - 1) * 0.025f) < 1e-6f);
                    assert(fabsf(wet[i] - dry[i] * 0.5f) < 1e-6f);
                }
            }
        }
        snkwz_voice_reset(voice);
    }
    snkwz_voice_destroy(voice);
}

static float run_signal(int mode, int gate, int automatic, int loud) {
    SNKWZVoice *voice = snkwz_voice_create();
    assert(voice);
    uint32_t random = 0x2142d15c;
    float input[SNKWZ_VOICE_FRAME], dry[SNKWZ_VOICE_FRAME], wet[SNKWZ_VOICE_FRAME];
    float total = 0;
    for (int frame = 0; frame < 220; ++frame) {
        for (int i = 0; i < SNKWZ_VOICE_FRAME; ++i) {
            random = random * 1664525u + 1013904223u;
            const float noise = ((float)(random >> 16) / 32768 - 1) * 0.010f;
            const float hum = 0.003f * sinf((float)(i + frame * SNKWZ_VOICE_FRAME) * 0.012f);
            const float click = frame % 17 == 0 && i < 12 ? 0.025f * (1 - i / 12.0f) : 0;
            input[i] = loud ? (i % 2 == 0 ? 1 : -1) : noise + hum + click;
        }
        const int status = snkwz_voice_process(voice, input, mode, gate, automatic, 1, dry, wet);
        assert(status == (frame < 2 ? 0 : 1));
        if (status == 1) {
            for (int i = 0; i < SNKWZ_VOICE_FRAME; ++i) assert(isfinite(wet[i]) && fabsf(wet[i]) <= 0.89126f);
            if (frame >= 100) total += energy(wet);
        }
    }
    snkwz_voice_destroy(voice);
    return total;
}

int main(void) {
    test_rnnoise_timing();
    test_alignment_and_reset();

    const float bypass = run_signal(0, 0, 0, 0);
    const float light = run_signal(1, 0, 0, 0);
    const float standard = run_signal(2, 0, 0, 0);
    const float strong = run_signal(3, 0, 0, 0);
    const float gated = run_signal(2, 1, 0, 0);
    assert(bypass > light && light > standard && standard > strong && standard > gated);
    assert(run_signal(0, 0, 1, 1) < run_signal(0, 0, 0, 1) * 0.8f);
    printf("Noise RMS relative to off (dB): light %.1f standard %.1f strong %.1f standard+gate %.1f\n",
           10 * log10(light / bypass), 10 * log10(standard / bypass),
           10 * log10(strong / bypass), 10 * log10(gated / bypass));
    puts("PASS: RNNoise timing, alignment, reset, modes, gate, compressor and limiter");
    return 0;
}
#else
int main(void) {
    for (allocation_fails = 0; allocation_fails <= 1; ++allocation_fails) {
        SNKWZVoice *voice = snkwz_voice_create();
        assert(voice);
        float input[SNKWZ_VOICE_FRAME];
        float dry[SNKWZ_VOICE_FRAME], wet[SNKWZ_VOICE_FRAME];
        for (int frame = 0; frame < 4; ++frame) {
            for (int i = 0; i < SNKWZ_VOICE_FRAME; ++i) input[i] = frame == 0 ? 0.25f : 0.5f;
            const int status = snkwz_voice_process(voice, input, 3, 1, 1, 0.5f, dry, wet);
            assert(status == (frame < 2 ? 0 : -1));
            if (frame >= 2) {
                const float expected = frame == 2 ? 0.25f : 0.5f;
                for (int i = 0; i < SNKWZ_VOICE_FRAME; ++i) {
                    assert(dry[i] == expected && wet[i] == expected * 0.5f);
                }
            }
        }
        snkwz_voice_destroy(voice);
    }
    puts("PASS: aligned raw fallback on failed initialization and non-finite output");
    return 0;
}
#endif
