package io.orbit.launcher;
import java.io.*;
import java.util.*;
/** Snapshot of official core-info: distinguish directly supported formats from frontend extraction. */
final class CoreCompatibility {
    final Map<String,Set<String>> formats=new HashMap<>();final Set<String> blockExtract=new HashSet<>();
    void load(InputStream stream)throws IOException{try(BufferedReader reader=new BufferedReader(new InputStreamReader(stream,java.nio.charset.StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null){String[] fields=line.split("\t",-1);if(fields.length>=2){formats.put(fields[0],new HashSet<>(Arrays.asList(fields[1].split("\\|"))));if(fields.length>2&&fields[2].equals("true"))blockExtract.add(fields[0]);}}}}
    String problem(String name,String core){String id=new File(core).getName().replace("_libretro_android.so","");String ext=RomReferences.extension(name);Set<String> supported=formats.get(id);
        if(ext.equals("cia"))return "CIA 是安装包，请先在支持 CIA 的独立 3DS 模拟器中安装，再启动安装后的游戏。Citra 核心不直接加载 CIA。";
        if(supported==null)return null;
        if(supported.contains(ext))return null;
        if((ext.equals("zip")||ext.equals("7z"))&&!blockExtract.contains(id))return null;
        return "所选核心 "+id+" 未声明支持 ."+ext+"。请改选支持该格式的核心/独立模拟器，或先解压、转换格式。";
    }
}
