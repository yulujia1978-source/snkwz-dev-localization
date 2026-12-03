package io.orbit.launcher;

/** Android key values are stable; pure policy permits meaningful local regression tests. */
final class GamepadInput {
    static final int NONE=0,CONFIRM=1,BACK=2,LEFT_TAB=3,RIGHT_TAB=4,FAVORITE=5,UP=19,DOWN=20,LEFT=21,RIGHT=22;
    static int action(int key){switch(key){case 96:case 23:case 66:return CONFIRM;case 97:case 4:return BACK;case 102:return LEFT_TAB;case 103:return RIGHT_TAB;case 99:return FAVORITE;case 19:case 20:case 21:case 22:return key;default:return NONE;}}
    static int direction(float hatX,float hatY,float x,float y,float flat){
        // A physical d-pad wins over an unrelated stick, instead of summing opposing axes.
        if(Math.max(Math.abs(hatX),Math.abs(hatY))>.35f){x=hatX;y=hatY;flat=0;}
        if(Math.max(Math.abs(x),Math.abs(y))<Math.max(.35f,flat+.05f))return NONE;
        return Math.abs(x)>Math.abs(y)?(x>0?RIGHT:LEFT):(y>0?DOWN:UP);
    }
    static final class Repeat {
        int held;long next;
        int update(int direction,long now){if(direction==NONE){reset();return NONE;}if(direction!=held){held=direction;next=now+350;return direction;}return tick(now);}
        int tick(long now){if(held!=NONE&&now>=next){next=now+120;return held;}return NONE;}
        void reset(){held=NONE;next=0;}
    }
}
