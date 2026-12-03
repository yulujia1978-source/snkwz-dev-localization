#ifndef DECK_INPUT_POLICY_H
#define DECK_INPUT_POLICY_H
#include <stdint.h>
#include <string.h>
typedef struct {
    uint16_t turbo, combo_l2, combo_r2, held;
    uint64_t starts[16];
} deck_policy;
/* One snapshot per input poll; only configured digital buttons are transformed. */
static uint16_t deck_transform(deck_policy *p, uint16_t raw, uint64_t frame) {
    uint16_t expanded = raw;
    if (p->combo_l2 && (raw & (1u << 12))) expanded = (expanded & ~(1u << 12)) | p->combo_l2;
    if (p->combo_r2 && (raw & (1u << 13))) expanded = (expanded & ~(1u << 13)) | p->combo_r2;
    uint16_t result = expanded;
    for (unsigned i = 0; i < 16; i++) {
        uint16_t bit = (uint16_t)(1u << i);
        if ((expanded & bit) && !(p->held & bit)) p->starts[i] = frame;
        if ((p->turbo & bit) && (expanded & bit) && ((frame - p->starts[i]) % 6 >= 3)) result &= ~bit;
    }
    p->held = expanded;
    return result;
}
#endif
