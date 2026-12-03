package io.orbit.launcher;
import java.nio.charset.StandardCharsets;
/** Only positive signatures; ambiguous media are never assigned merely because they are BIN/ISO. */
final class RomHeaders {
    static boolean at(byte[] b,int off,String s){byte[] magic=s.getBytes(StandardCharsets.ISO_8859_1);if(off<0||off+magic.length>b.length)return false;for(int i=0;i<magic.length;i++)if(b[off+i]!=magic[i])return false;return true;}
    static int u16(byte[] b,int o){return (b[o]&255)|((b[o+1]&255)<<8);}
    static boolean gbLogo(byte[] b){return at(b,0x104,"\u00ce\u00ed\u0066\u0066\u00cc\015\000\013\003\u0073\000\u0083");}
    static String detect(byte[] b){
        if(at(b,0,"NES\032")||at(b,0,"UNIF"))return "FC";if(at(b,0,"FDS\032")||at(b,0,"\001*NINTENDO-HVC*"))return "FDS";
        if(at(b,0,"\u0080\u0037\022\u0040")||at(b,0,"\u0037\u0080\u0040\022")||at(b,0,"\u0040\022\u0037\u0080"))return "N64";
        if(b.length>0x149&&gbLogo(b))return (b[0x143]&0x80)!=0?"GBC":"GB";
        if(b.length>0xbd&&at(b,4,"\u0024\u00ff\u00ae\u0051\u0069\u009a\u00a2\u0021")&&(b[0xb2]&255)==0x96)return "GBA";
        if(b.length>=0x160&&at(b,0xc0,"\044\377\256\121\151\232\242\041"))return "NDS";
        if(at(b,0x100,"NCSD")||at(b,0x100,"NCCH"))return "3DS";
        if(at(b,0x18,"\u005d\034\u009e\u00a3"))return "Wii";if(at(b,0x1c,"\u00c2\u0033\u009f\u003d"))return "GC";if(at(b,0,"WBFS"))return "Wii";
        if(at(b,0,"LYNX"))return "Atari Lynx";if(at(b,1,"ATARI7800"))return "Atari 7800";
        if(at(b,0,"SEGA SEGASATURN"))return "SS";if(at(b,0,"SEGA SEGAKATANA"))return "DC";if(at(b,0,"SEGADISCSYSTEM"))return "Mega-CD";
        if(at(b,0x100,"SEGA 32X"))return "32X";if(at(b,0x100,"SEGA"))return "MD";
        for(int o:new int[]{0x1ff0,0x3ff0,0x7ff0})if(at(b,o,"TMR SEGA")&&b.length>o+15){int region=(b[o+15]&255)>>4;return region>=5&&region<=7?"GG":"SMS";}
        for(int o:new int[]{0x7fc0,0x81c0,0xffc0,0x101c0})if(b.length>=o+32){int sum=u16(b,o+30),inverse=u16(b,o+28),mode=b[o+21]&255;if((sum^inverse)==65535&&sum!=0&&(mode==0x20||mode==0x21||mode==0x30||mode==0x31||mode==0x23||mode==0x25))return "SFC";}
        return null;
    }
}
