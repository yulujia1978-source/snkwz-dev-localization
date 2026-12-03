package io.orbit.launcher;
import java.util.Locale;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
final class RomPlatform {
    static String fromName(String name){String ext=RomReferences.extension(name);if(ext.equals("gb")||ext.equals("dmg"))return "GB";return PlatformCatalog.unique(name);}
    static String folderHint(String path){return PlatformCatalog.folder(path);}
    static String automatic(String name,String folder,String archive){
        String detected=fromName(name);if(detected==null)detected=archive;
        if(detected==null)detected=folderHint(folder);
        return detected==null?"待分类":detected;
    }
    static String fromFile(java.io.File file)throws java.io.IOException {
        String[] encodings={"UTF-8","GB18030","CP437"};
        Exception last=null;
        for(String encoding:encodings){
            try(ZipFile zip=new ZipFile(file,java.nio.charset.Charset.forName(encoding))){return fromZip(zip);}
            catch(java.io.IOException|IllegalArgumentException e){last=e;}
        }
        throw new java.io.IOException("无法识别压缩包目录",last);
    }
    static String fromZip(ZipFile zip){
        String platform=null;Enumeration<? extends ZipEntry> entries=zip.entries();int count=0;
        while(entries.hasMoreElements()){
            if(++count>4096)return null;
            ZipEntry entry=entries.nextElement();if(entry.isDirectory())continue;
            String found=fromName(entry.getName());if(found==null)continue;
            if(platform!=null&&!platform.equals(found))return null;
            platform=found;
        }
        return platform;
    }
}
