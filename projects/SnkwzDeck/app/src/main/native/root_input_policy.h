/* Original SnkwzDeck policy. Linux key codes; no ROM, emulator configuration or kernel changes. */
#define KEY_COUNT 768
struct policy {int target[KEY_COUNT],half_ms[KEY_COUNT],combo[KEY_COUNT];unsigned char held[KEY_COUNT],blocked[KEY_COUNT],output[KEY_COUNT];long since[KEY_COUNT];int turbo_mask,turbo_half;};
static void policy_init(struct policy *p){p->turbo_mask=0;p->turbo_half=50;for(int i=0;i<KEY_COUNT;i++){p->target[i]=i;p->half_ms[i]=p->combo[i]=0;p->held[i]=p->blocked[i]=p->output[i]=0;p->since[i]=0;}}
static void policy_key(struct policy *p,int code,int value,long now){if(code<0||code>=KEY_COUNT||value==2)return;if(!value){p->held[code]=0;p->blocked[code]=0;}else if(!p->blocked[code]&&!p->held[code]){p->held[code]=1;p->since[code]=now;}}
/* Switches only select a duty cycle. A physical key-down is always required. */
static void policy_turbo(struct policy *p,int mask,int hz){p->turbo_mask=mask;p->turbo_half=500/hz;}
static void policy_desired(struct policy *p,long now,unsigned char *desired){
 for(int i=0;i<KEY_COUNT;i++)desired[i]=0;
 const int keys[4]={304,305,307,308};
 for(int i=0;i<KEY_COUNT;i++)if(p->held[i]){
  int half=p->half_ms[i];for(int k=0;k<4;k++)if(!p->combo[i]&&i==keys[k]&&(p->turbo_mask&(1<<k)))half=p->turbo_half;
  if(!half||((now-p->since[i])/half)%2==0){
   if(p->combo[i]){const int outputs[12]={304,305,307,308,310,311,312,313,314,315,317,318};for(int k=0;k<12;k++)if(p->combo[i]&(1<<k))desired[outputs[k]]=1;}
   else if(p->target[i]>=0&&p->target[i]<KEY_COUNT)desired[p->target[i]]=1;
  }
 }
}

/* Independent press/release thresholds stop an analog trigger chattering at midpoint. */
static int trigger_down(int value,int min,int max,int was_down){if(max<=min)return 0;long range=(long)max-min;long amount=(long)value-min;return amount*100>=range*(was_down?45:55);}
