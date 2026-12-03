package io.orbit.launcher;
import java.io.*;
import java.nio.charset.StandardCharsets;
/** Bounded ISO9660/PBP probes. Shared containers without positive evidence remain unclassified. */
final class DiscProbe {
    interface Reader{byte[] read(long offset,int length)throws IOException;}
    static long u32(byte[] b,int o){return ZipDirectory.u32(b,o);}
    static String detect(String name,Reader reader)throws IOException{
        String extension=RomReferences.extension(name);
        if(extension.equals("pbp")){
            byte[] header=reader.read(0,40);if(header.length<40||!RomHeaders.at(header,0,"\000PBP"))return null;
            long psar=u32(header,36);byte[] payload=reader.read(psar,16);
            if(RomHeaders.at(payload,0,"PSISOIMG")||RomHeaders.at(payload,0,"PSTITLEIMG"))return "PS1";
            byte[] executable=reader.read(u32(header,32),4);if(RomHeaders.at(executable,0,"~PSP")||RomHeaders.at(executable,0,"\177ELF"))return "PSP";
            return null;
        }
        if(!extension.equals("iso"))return null;
        byte[] descriptor=reader.read(16L*2048,2048);if(descriptor.length<2048||descriptor[0]!=1||!RomHeaders.at(descriptor,1,"CD001"))return null;
        long sector=u32(descriptor,158),length=u32(descriptor,166);if(length<=0||length>128*1024)return null;
        byte[] directory=reader.read(sector*2048,(int)length);
        for(int offset=0;offset<directory.length;){int record=directory[offset]&255;if(record==0){offset=(offset/2048+1)*2048;continue;}if(record<34||offset+record>directory.length)break;int nameLength=directory[offset+32]&255;if(offset+33+nameLength>offset+record)break;
            String file=new String(directory,offset+33,nameLength,StandardCharsets.ISO_8859_1).toUpperCase(java.util.Locale.ROOT);
            if(file.equals("PSP_GAME")&&(directory[offset+25]&2)!=0)return "PSP";
            if(file.equals("SYSTEM.CNF;1")||file.equals("SYSTEM.CNF")){
                long extent=u32(directory,offset+2),size=u32(directory,offset+10);if(size>0&&size<=4096){String boot=new String(reader.read(extent*2048,(int)size),StandardCharsets.ISO_8859_1).toUpperCase(java.util.Locale.ROOT);if(boot.matches("(?s).*\\bBOOT2\\s*=.*"))return "PS2";if(boot.matches("(?s).*\\bBOOT\\s*=\\s*CDROM:.*"))return "PS1";}
            }
            offset+=record;
        }
        return null;
    }
}
