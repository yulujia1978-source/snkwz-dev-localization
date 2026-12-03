#include <assert.h>
#include <stdio.h>
#include "../app/src/main/native/root_input_policy.h"
int main(void){struct policy p;unsigned char d[KEY_COUNT];policy_init(&p);
 p.target[304]=305;policy_key(&p,304,1,100);policy_desired(&p,100,d);assert(d[305]&&!d[304]);policy_key(&p,304,0,110);policy_desired(&p,110,d);assert(!d[305]);
 p.half_ms[304]=50;policy_key(&p,304,1,100);policy_desired(&p,149,d);assert(d[305]);policy_desired(&p,150,d);assert(!d[305]);policy_desired(&p,200,d);assert(d[305]);policy_key(&p,304,0,210);policy_desired(&p,210,d);assert(!d[305]);
 // Two physical buttons sharing one target never release the other button's held output.
 p.half_ms[304]=0;p.target[307]=305;policy_key(&p,304,1,300);policy_key(&p,307,1,300);policy_key(&p,304,0,310);policy_desired(&p,310,d);assert(d[305]);policy_key(&p,307,0,320);policy_desired(&p,320,d);assert(!d[305]);
 p.blocked[304]=1;policy_key(&p,304,1,400);policy_desired(&p,400,d);assert(!d[305]);policy_key(&p,304,0,410);policy_key(&p,304,1,420);policy_desired(&p,420,d);assert(d[305]);
 // Passthrough, independent simultaneous buttons and ignored hardware repeat.
 policy_init(&p);policy_key(&p,19,1,500);policy_key(&p,315,1,500);policy_desired(&p,500,d);assert(d[19]&&d[315]);policy_key(&p,304,2,500);policy_desired(&p,500,d);assert(!d[304]);
 for(int hz=5;hz<=30;hz+=5){policy_init(&p);p.half_ms[304]=500/hz;policy_key(&p,304,1,0);policy_desired(&p,p.half_ms[304]-1,d);assert(d[304]);policy_desired(&p,p.half_ms[304],d);assert(!d[304]);policy_key(&p,304,0,p.half_ms[304]);policy_desired(&p,1000,d);assert(!d[304]);}
 // Enabled switch never generates input without a physical hold.
 policy_init(&p);policy_turbo(&p,15,10);policy_desired(&p,1000,d);assert(!d[304]&&!d[305]&&!d[307]&&!d[308]);
 policy_key(&p,304,1,1000);policy_desired(&p,1000,d);assert(d[304]);policy_desired(&p,1050,d);assert(!d[304]);policy_desired(&p,1100,d);assert(d[304]);
 policy_key(&p,304,0,1110);policy_desired(&p,1110,d);assert(!d[304]);policy_desired(&p,1200,d);assert(!d[304]);
 // Re-press starts immediately; heartbeat does not restart a held key's phase.
 policy_key(&p,304,1,1237);policy_desired(&p,1237,d);assert(d[304]);policy_turbo(&p,15,10);policy_desired(&p,1287,d);assert(!d[304]);
 // Different keys have independent physical-press phases; a normal key passes through.
 policy_key(&p,305,1,1287);policy_key(&p,315,1,1287);policy_desired(&p,1287,d);assert(!d[304]&&d[305]&&d[315]);
 policy_key(&p,305,0,1300);policy_desired(&p,1300,d);assert(!d[305]&&d[315]);
 // Switch off while held restores a continuous ordinary hold, then release stops it.
 policy_turbo(&p,0,10);policy_desired(&p,1301,d);assert(d[304]);policy_desired(&p,1350,d);assert(d[304]);policy_key(&p,304,0,1360);policy_desired(&p,1360,d);assert(!d[304]);
 // All four switches independently require their physical key and stop on release.
 const int keys[4]={304,305,307,308};for(int k=0;k<4;k++){policy_init(&p);policy_turbo(&p,1<<k,10);policy_key(&p,keys[k],1,2000);policy_desired(&p,2000,d);assert(d[keys[k]]);policy_desired(&p,2050,d);assert(!d[keys[k]]);policy_key(&p,keys[k],0,2060);policy_desired(&p,2100,d);assert(!d[keys[k]]);}
 // X -> A+B suppresses X, holds both until release, and retains a separately held B.
 policy_init(&p);p.combo[307]=3;policy_key(&p,307,1,3000);policy_desired(&p,3000,d);assert(d[304]&&d[305]&&!d[307]);policy_desired(&p,3900,d);assert(d[304]&&d[305]);policy_key(&p,305,1,3901);policy_key(&p,307,0,3902);policy_desired(&p,3902,d);assert(!d[304]&&d[305]&&!d[307]);policy_key(&p,305,0,3903);policy_desired(&p,3903,d);assert(!d[305]);
 // Two combos sharing a target aggregate, rather than accidentally releasing one another.
 p.combo[308]=5;policy_key(&p,307,1,4000);policy_key(&p,308,1,4000);policy_desired(&p,4000,d);assert(d[304]&&d[305]&&d[307]&&!d[308]);policy_key(&p,307,0,4010);policy_desired(&p,4010,d);assert(d[304]&&!d[305]&&d[307]);policy_key(&p,308,0,4020);policy_desired(&p,4020,d);assert(!d[304]&&!d[307]);
 // Combo turbo emits all selected outputs in phase; release cancels every output.
 policy_init(&p);p.combo[307]=3;p.half_ms[307]=50;policy_turbo(&p,4,15);policy_key(&p,307,1,5000);policy_desired(&p,5049,d);assert(d[304]&&d[305]);policy_desired(&p,5050,d);assert(!d[304]&&!d[305]);policy_desired(&p,5100,d);assert(d[304]&&d[305]);policy_key(&p,307,0,5110);policy_desired(&p,5200,d);assert(!d[304]&&!d[305]);
 // L1/R1/L2/R2 use the same combo press/release state as face buttons.
 const int shoulders[4]={310,311,312,313};for(int k=0;k<4;k++){policy_init(&p);p.combo[shoulders[k]]=3;policy_key(&p,shoulders[k],1,6000);policy_desired(&p,6000,d);assert(d[304]&&d[305]&&!d[shoulders[k]]);policy_key(&p,shoulders[k],0,6010);policy_desired(&p,6010,d);assert(!d[304]&&!d[305]);}
 assert(!trigger_down(0,0,255,0));assert(!trigger_down(130,0,255,0));assert(trigger_down(150,0,255,0));assert(trigger_down(130,0,255,1));assert(!trigger_down(100,0,255,1));assert(!trigger_down(255,10,10,0));assert(!trigger_down(-32768,-32768,32767,0));assert(trigger_down(32767,-32768,32767,0));
 puts("Root native policy PASS: remap, turbo duty cycle, immediate release, shared target reference state, blocked initial keys, passthrough, simultaneous holds, hardware repeats, 5–30Hz.");return 0;}
