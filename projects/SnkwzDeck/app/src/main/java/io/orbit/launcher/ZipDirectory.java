package io.orbit.launcher;
import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.util.*;
/** Seek directly to ZIP central directory. No extraction and no temporary ROM files. */
final class ZipDirectory {
    interface Reader {byte[] read(long offset,int count)throws IOException;}
    static long u32(byte[] b,int o){return ((long)b[o]&255)|(((long)b[o+1]&255)<<8)|(((long)b[o+2]&255)<<16)|(((long)b[o+3]&255)<<24);}
    static int u16(byte[] b,int o){return (b[o]&255)|((b[o+1]&255)<<8);}
    static final class Record {final String name,crc;final long size;Record(String n,long crc,long size){name=n;this.crc=String.format(java.util.Locale.ROOT,"%08x",crc);this.size=size;}}
    static List<String> names(Reader reader,long size)throws IOException{List<String> names=new ArrayList<>();for(Record record:records(reader,size))names.add(record.name);return names;}
    static List<Record> records(Reader reader,long size)throws IOException {
        if(size<22)throw new IOException("ZIP 太短");int tailSize=(int)Math.min(size,65557);byte[] tail=reader.read(size-tailSize,tailSize);int end=-1;
        for(int i=tail.length-22;i>=0;i--)if(u32(tail,i)==0x06054b50L&&i+22+u16(tail,i+20)==tail.length){end=i;break;}
        if(end<0)throw new IOException("找不到 ZIP 目录");
        if(u16(tail,end+4)!=0||u16(tail,end+6)!=0)throw new IOException("暂不检查分卷 ZIP");
        long length=u32(tail,end+12),offset=u32(tail,end+16);int count=u16(tail,end+10);
        if(count==65535||length==0xffffffffL||offset==0xffffffffL)throw new IOException("ZIP64 请用目录或 DAT 指定平台");
        if(length>4*1024*1024||offset+length>size||count>20000)throw new IOException("ZIP 目录超过检查上限");
        byte[] directory=reader.read(offset,(int)length);ArrayList<Record> names=new ArrayList<>();int position=0;
        for(int n=0;n<count;n++){
            if(position+46>directory.length||u32(directory,position)!=0x02014b50L)throw new IOException("ZIP 目录损坏");
            int nameSize=u16(directory,position+28),extra=u16(directory,position+30),comment=u16(directory,position+32);int next=position+46+nameSize+extra+comment;
            if(next>directory.length)throw new IOException("ZIP 文件名越界");
            byte[] bytes=Arrays.copyOfRange(directory,position+46,position+46+nameSize);boolean utf8=(u16(directory,position+8)&2048)!=0;String decoded=null;
            for(String encoding:utf8?new String[]{"UTF-8"}:new String[]{"UTF-8","GB18030","CP437"})try{decoded=Charset.forName(encoding).newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();break;}catch(CharacterCodingException ignored){}
            if(decoded==null)throw new IOException("ZIP 文件名编码无效");if(!decoded.endsWith("/"))names.add(new Record(decoded,u32(directory,position+16),u32(directory,position+24)));position=next;
        }
        return names;
    }
}
