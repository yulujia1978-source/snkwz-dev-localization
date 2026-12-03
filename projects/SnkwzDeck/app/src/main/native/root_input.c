/* ARM64 static Linux-syscall helper. No shell evaluation, libc, networking or SELinux changes. */
#include "root_input_policy.h"
typedef unsigned long u64;typedef unsigned int u32;typedef unsigned short u16;typedef unsigned char u8;
void *memset(void *d,int v,u64 n){u8 *p=d;for(u64 i=0;i<n;i++)p[i]=(u8)v;return d;}
void *memcpy(void *d,const void *s,u64 n){u8 *a=d;const u8 *b=s;for(u64 i=0;i<n;i++)a[i]=b[i];return d;}
#ifdef ROOT_INPUT_HOST_TEST
extern long fake_call(long,long,long,long,long);
static long call(long n,long a,long b,long c,long d){return fake_call(n,a,b,c,d);}
#else
static long call(long n,long a,long b,long c,long d){register long x8 __asm__("x8")=n;register long x0 __asm__("x0")=a;register long x1 __asm__("x1")=b;register long x2 __asm__("x2")=c;register long x3 __asm__("x3")=d;__asm__ volatile("svc 0":"+r"(x0):"r"(x8),"r"(x1),"r"(x2),"r"(x3):"memory","cc");return x0;}
#endif
static long openfile(const char *s,int flags){return call(56,-100,(long)s,flags,0);}static long readfd(int f,void *b,long n){return call(63,f,(long)b,n,0);}static long writefd(int f,const void *b,long n){return call(64,f,(long)b,n,0);}static long ioctl(int f,u64 req,long a){return call(29,f,(long)req,a,0);}static void closefd(int f){call(57,f,0,0,0);}
static int length(const char *s){int n=0;while(s[n])n++;return n;}static int same(const char *a,const char *b){while(*a&&*a==*b){a++;b++;}return *a==*b;}static void line(const char *s){writefd(1,s,length(s));writefd(1,"\n",1);}static char *number(char *p,long n){if(n<0){*p++='-';n=-n;}char b[24];int i=0;do{b[i++]=(char)('0'+n%10);n/=10;}while(n);while(i)*p++=b[--i];*p=0;return p;}
static int fail(const char *s,long errno_value){char b[200];int n=0;const char *prefix="ERROR ";while(*prefix)b[n++]=*prefix++;while(*s&&n<150)b[n++]=*s++;b[n++]=' ';number(b+n,errno_value);line(b);return 1;}
#define IOC(dir,t,n,s) (((u64)(dir)<<30)|((u64)(s)<<16)|((u64)(t)<<8)|(n))
#define GETBITS(ev,size) IOC(2,'E',0x20+(ev),size)
#define GRAB IOC(1,'E',0x90,4)
#define USET(n) IOC(1,'U',n,4)
#define CREATE IOC(0,'U',1,0)
#define DESTROY IOC(0,'U',2,0)
struct timespec {long sec,nsec;};struct event {long sec,usec;u16 type,code;int value;};struct pollfd {int fd;short events,revents;};struct input_id {u16 bus,vendor,product,version;};struct absinfo {int value,min,max,fuzz,flat,resolution;};struct setup {struct input_id id;char name[80];u32 ff;};struct abssetup {u16 code,pad;struct absinfo info;};
static long millis(void){struct timespec t={0,0};call(113,1,(long)&t,0,0);return t.sec*1000+t.nsec/1000000;}
static int bit(const u8 *b,int n){return (b[n/8]>>(n%8))&1;}
static int pad_device(int fd,char *name,u8 *keys){memset(name,0,80);memset(keys,0,96);if(ioctl(fd,IOC(2,'E',6,80),(long)name)<0)return 0;if(same(name,"SnkwzDeck Virtual Gamepad"))return 0;if(ioctl(fd,GETBITS(1,96),(long)keys)<0)return 0;for(int i=288;i<319;i++)if(bit(keys,i))return 1;return 0;}
static void path(int n,char *b){const char *s="/dev/input/event";while(*s)*b++=*s++;number(b,n);}
static int validpath(const char *s){const char *prefix="/dev/input/event";while(*prefix)if(*s++!=*prefix++)return 0;if(!*s)return 0;while(*s)if(*s<'0'||*s++>'9')return 0;return 1;}
static int list_devices(void){int count=0;for(int i=0;i<128;i++){char p[40],name[80];u8 keys[96];path(i,p);int fd=(int)openfile(p,2048);if(fd<0)continue;if(pad_device(fd,name,keys)){writefd(1,"DEVICE\t",7);writefd(1,p,length(p));writefd(1,"\t",1);line(name);count++;}closefd(fd);}return count?0:fail("no_gamepad_event_device",0);}
static int pollio(struct pollfd *p,int n,int ms){struct timespec t={ms/1000,(ms%1000)*1000000L};return (int)call(73,(long)p,n,(long)&t,0);}
static int learn(const char *p){int fd=(int)openfile(p,2048);if(fd<0)return fail("open_source",fd);char name[80];u8 keys[96];if(!pad_device(fd,name,keys)){closefd(fd);return fail("not_gamepad",0);}if(ioctl(fd,GRAB,1)<0){closefd(fd);return fail("learn_grab_denied",0);}line("LEARN_READY");long start=millis();while(millis()-start<10000){struct pollfd poll[2]={{fd,1,0},{0,1,0}};if(pollio(poll,2,100)<0||(poll[1].revents&(1|8|16)))break;struct event e;while(readfd(fd,&e,sizeof(e))==sizeof(e))if(e.type==1&&e.value==1){char b[40]="KEY ";number(b+4,e.code);line(b);closefd(fd);return 0;}}closefd(fd);return fail("learn_timeout",0);}
static struct policy policy;static int virtual_fd=-1,source_fd=-1,active=0;static u8 absbits[8];
struct trigger {int axis,key,min,max,digital;};static struct trigger triggers[2];
static int emit(int type,int code,int value){struct event e={0,0,(u16)type,(u16)code,value};return writefd(virtual_fd,&e,sizeof(e))==sizeof(e);}
static int trigger_index(int axis){for(int i=0;i<2;i++)if(triggers[i].axis==axis)return i;return -1;}
static int axis_output(int axis,int value){int i=trigger_index(axis);return i>=0&&policy.combo[triggers[i].key]?triggers[i].min:value;}
static void release_all(void){for(int i=0;i<KEY_COUNT;i++){if(policy.output[i])emit(1,i,0);policy.held[i]=policy.output[i]=0;}emit(0,0,0);}
static int change_active(int enable){if(enable==active)return 1;if(!enable){release_all();ioctl(source_fd,GRAB,0);active=0;line("ACTIVE released");return 1;}u8 down[96]={0};if(ioctl(source_fd,IOC(2,'E',0x18,96),(long)down)<0)return 0;for(int i=0;i<KEY_COUNT;i++)if(bit(down,i)){line("WAIT release_buttons");return 2;}for(int i=0;i<2;i++)if(triggers[i].axis>=0&&policy.combo[triggers[i].key]){struct absinfo a;if(ioctl(source_fd,IOC(2,'E',0x40+triggers[i].axis,sizeof(a)),(long)&a)<0)return 0;if(trigger_down(a.value,a.min,a.max,0)){line("WAIT release_triggers");return 2;}}
long r=ioctl(source_fd,GRAB,1);if(r<0){fail("grab_denied",r);return 0;}for(int i=0;i<KEY_COUNT;i++)policy.blocked[i]=(u8)bit(down,i);for(int i=0;i<64;i++)if(bit(absbits,i)){struct absinfo a;if(ioctl(source_fd,IOC(2,'E',0x40+i,sizeof(a)),(long)&a)>=0)emit(3,i,axis_output(i,a.value));}emit(0,0,0);active=1;line("ACTIVE enabled");return 1;}
static int clone_device(const char *p){char name[80];u8 keys[96],types[4]={0},rels[2]={0},props[4]={0};source_fd=(int)openfile(p,2048);if(source_fd<0)return fail("open_source",source_fd);if(!pad_device(source_fd,name,keys))return fail("not_gamepad",0);
 virtual_fd=(int)openfile("/dev/uinput",2049);if(virtual_fd<0)virtual_fd=(int)openfile("/dev/input/uinput",2049);if(virtual_fd<0)return fail("uinput_unavailable_or_selinux",virtual_fd);
 if(ioctl(source_fd,GETBITS(0,sizeof(types)),(long)types)<0)return fail("read_capabilities",0);
 ioctl(source_fd,GETBITS(3,8),(long)absbits);
 for(int i=0;i<2;i++){triggers[i].axis=-1;triggers[i].key=312+i;triggers[i].digital=bit(keys,312+i);const int candidates[2][2]={{2,10},{5,9}};for(int c=0;c<2;c++){int axis=candidates[i][c];struct absinfo a;if(bit(absbits,axis)&&ioctl(source_fd,IOC(2,'E',0x40+axis,sizeof(a)),(long)&a)>=0&&a.max>a.min&&(a.min>=0||(long)a.value-a.min<=((long)a.max-a.min)/4)){triggers[i].axis=axis;triggers[i].min=a.min;triggers[i].max=a.max;break;}}if(policy.combo[312+i]){if(!triggers[i].digital&&triggers[i].axis<0)return fail(i?"R2_event_or_axis_missing":"L2_event_or_axis_missing",0);const char *label=i?"TRIGGER R2 axis=":"TRIGGER L2 axis=";writefd(1,label,length(label));char code[32];number(code,triggers[i].axis);line(code);}}
ioctl(source_fd,GETBITS(2,2),(long)rels);ioctl(source_fd,IOC(2,'E',9,4),(long)props);
 if(ioctl(virtual_fd,USET(100),1)<0)return fail("uinput_keys_denied",0);
 for(int i=0;i<KEY_COUNT;i++)if(bit(keys,i)|| (i>=304&&i<=318)){if(ioctl(virtual_fd,USET(101),i)<0)return fail("set_key_capability",i);}
 for(int i=0;i<64;i++)if(bit(absbits,i)){struct abssetup a={0,0,{0,0,0,0,0,0}};a.code=(u16)i;if(ioctl(source_fd,IOC(2,'E',0x40+i,sizeof(a.info)),(long)&a.info)<0)return fail("read_axis",i);if(ioctl(virtual_fd,USET(100),3)<0||ioctl(virtual_fd,USET(103),i)<0||ioctl(virtual_fd,IOC(1,'U',4,sizeof(a)),(long)&a)<0)return fail("clone_axis",i);}
 for(int i=0;i<16;i++)if(bit(rels,i)){ioctl(virtual_fd,USET(100),2);ioctl(virtual_fd,USET(102),i);}for(int i=0;i<32;i++)if(bit(props,i))ioctl(virtual_fd,USET(110),i);
 struct setup s;memset(&s,0,sizeof(s));if(ioctl(source_fd,IOC(2,'E',2,8),(long)&s.id)<0)return fail("read_id",0);s.id.bus=3;s.id.vendor=0x1209;s.id.product=0xd3c0;s.id.version=1;memcpy(s.name,"SnkwzDeck Virtual Gamepad",25);if(ioctl(virtual_fd,IOC(1,'U',3,sizeof(s)),(long)&s)<0||ioctl(virtual_fd,CREATE,0)<0)return fail("create_virtual_gamepad",0);return 0;
}
static int read_config(const char *file){
 int fd=(int)openfile(file,0);if(fd<0)return fail("open_config",fd);char b[8192];long n=readfd(fd,b,sizeof(b)-1);closefd(fd);if(n<0||n>=8191)return fail("invalid_config_size",n);b[n]=0;
 char *p=b;int fields[3],field=0,is_combo=0;u8 seen_combo[KEY_COUNT]={0};
 while(*p){
  if(*p=='C'&&field==0&&!is_combo){is_combo=1;p++;if(*p!=' ')return fail("invalid_combo_prefix",0);continue;}
  if(*p=='\n'){
   if(field&&field!=3)return fail("invalid_config",field);
   if(is_combo&&!field)return fail("invalid_combo",0);
   if(field==3){int from=fields[0],to=fields[1],hz=fields[2];if(from<0||from>=KEY_COUNT||hz<0||hz>30)return fail("invalid_mapping",from);
    if(is_combo){int count=0;for(int k=0;k<12;k++)if(to&(1<<k))count++;if(to<0||to>4095||count<2||seen_combo[from])return fail("invalid_combo",from);seen_combo[from]=1;policy.combo[from]=to;policy.half_ms[from]=hz?500/hz:0;}
    else{if(to<304||to>318||seen_combo[from])return fail("invalid_mapping",from);policy.target[from]=to;policy.half_ms[from]=hz?500/hz:0;}
   }field=0;is_combo=0;p++;continue;
  }
  if(*p==' '||*p=='\r'||*p=='\t'){p++;continue;}
  if(*p<'0'||*p>'9'||field>=3)return fail("invalid_number",field);int v=0;while(*p>='0'&&*p<='9'){v=v*10+*p++-'0';if(v>10000)return fail("number_overflow",v);}fields[field++]=v;
 }return field||is_combo?fail("config_requires_final_newline",0):0;
}
static int hold_command(const char *s){const char *prefix="HOLD ";while(*prefix)if(*s++!=*prefix++)return 0;int values[2];for(int i=0;i<2;i++){if(*s<'0'||*s>'9')return -1;int n=0;while(*s>='0'&&*s<='9'){n=n*10+*s++-'0';if(n>100)return -1;}values[i]=n;if(i==0){if(*s++!=' ')return -1;}}if(*s||values[0]>15||values[1]<1||values[1]>30)return -1;policy_turbo(&policy,values[0],values[1]);return 1;}
static int run(const char *device,const char *config){policy_init(&policy);if(read_config(config)||clone_device(device))return 1;line("READY");long last=millis(),combo=0;char command[40];int used=0;u8 physical[KEY_COUNT]={0};while(1){long now=millis();if(now-last>3000){line("STOP watchdog");break;}struct pollfd p[2]={{0,1,0},{source_fd,1,0}};if(pollio(p,2,10)<0)break;if(p[0].revents& (1|8|16)){char chunk[64];long n=readfd(0,chunk,sizeof(chunk));if(n<=0)break;for(int i=0;i<n;i++){char c=chunk[i];if(c=='\n'){command[used]=0;used=0;last=now;if(same(command,"STOP"))goto done;if(same(command,"ACTIVE 1")){if(!change_active(1))goto done;}else if(same(command,"ACTIVE 0"))change_active(0);else if(!same(command,"PING")){int hold_result=hold_command(command);if(hold_result!=1){line("ERROR invalid_command");goto done;}}}else if(used<39)command[used++]=c;else goto done;}}
 if(p[1].revents&(8|16)){line("ERROR source_disconnected");break;}if(p[1].revents&1){struct event e;long n;while((n=readfd(source_fd,&e,sizeof(e)))==sizeof(e)){if(e.type==1&&e.code<KEY_COUNT&&e.value!=2)physical[e.code]=(u8)(e.value!=0);if(!active)continue;if(e.type==0&&e.code==3){line("ERROR event_overflow");goto done;}if(e.type==1)policy_key(&policy,e.code,e.value,now);else if((e.type==3&&e.code<64&&bit(absbits,e.code))||e.type==2||(e.type==0&&e.code==0)){int value=e.value;if(e.type==3){int i=trigger_index(e.code);if(i>=0&&policy.combo[triggers[i].key]){if(!triggers[i].digital)policy_key(&policy,triggers[i].key,trigger_down(e.value,triggers[i].min,triggers[i].max,policy.held[triggers[i].key]),now);value=axis_output(e.code,e.value);}}if(!emit(e.type,e.code,value))goto done;}}if(n<0&&n!=-11){line("ERROR source_read_failed");break;}}
 if(physical[314]&&physical[315]){if(!combo)combo=now;if(now-combo>=2000){line("STOP emergency_select_start");break;}}else combo=0;
 if(active){u8 desired[KEY_COUNT];policy_desired(&policy,now,desired);int changed=0;for(int i=0;i<KEY_COUNT;i++)if(desired[i]!=policy.output[i]){if(!emit(1,i,desired[i]))goto done;policy.output[i]=desired[i];changed=1;}if(changed&&!emit(0,0,0))break;}
 }
 done:change_active(0);line("STOP released");return 0;
}
__attribute__((used)) long entry(long *stack){int argc=(int)stack[0];char **argv=(char **)(stack+1);if(call(175,0,0,0,0)!=0)return fail("requires_root",0);int result;if(argc==2&&same(argv[1],"--list"))result=list_devices();else if(argc==3&&same(argv[1],"--learn")&&validpath(argv[2]))result=learn(argv[2]);else if(argc==4&&same(argv[1],"--run")&&validpath(argv[2]))result=run(argv[2],argv[3]);else result=fail("invalid_arguments",0);if(active)change_active(0);if(virtual_fd>=0){ioctl(virtual_fd,DESTROY,0);closefd(virtual_fd);}if(source_fd>=0)closefd(source_fd);return result;}
#ifndef ROOT_INPUT_HOST_TEST
__asm__(".text\n.global _start\n_start:\nmov x0, sp\nbl entry\nmov x8, #93\nsvc #0\n");

#endif
