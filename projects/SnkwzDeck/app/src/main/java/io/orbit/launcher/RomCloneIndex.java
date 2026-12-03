package io.orbit.launcher;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
/** Exact DAT cloneof relationships only; romof BIOS dependencies never hide games. */
final class RomCloneIndex {
    final Map<String,String> parents=new HashMap<>();
    static String scope(String platform){return LibraryPlatforms.fbneo(platform)?"FBNeo":platform;}
    void add(String name,String platform,String parent){if(name==null||platform==null)return;parents.put(scope(platform)+":"+name.toLowerCase(Locale.ROOT),parent==null?"":parent.toLowerCase(Locale.ROOT));}
    void load(InputStream input)throws IOException{try(BufferedReader reader=new BufferedReader(new InputStreamReader(input,StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null){if(Thread.currentThread().isInterrupted())throw new IOException("主 ROM 索引加载已取消");String[] fields=line.split("\t",-1);if(fields.length>=3)add(fields[0],fields[1],fields[2]);}}}
    boolean isClone(String filename,String platform){if(filename==null||platform==null)return false;String name=RomDatabase.base(filename),parent=parents.get(scope(platform)+":"+name);return parent!=null&&!parent.isEmpty()&&!parent.equals(name);}
}
