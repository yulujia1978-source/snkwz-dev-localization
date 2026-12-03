package io.orbit.launcher;
import java.io.*;
import java.nio.charset.*;
import java.util.*;
import java.util.regex.*;
final class RomReferences {
    static String extension(String name){int dot=name.lastIndexOf('.');return dot<0?"":name.substring(dot+1).toLowerCase(Locale.ROOT);}
    static boolean descriptor(String name){return Arrays.asList("cue","m3u","gdi","ccd").contains(extension(name));}
    static String relative(String value)throws IOException {
        value=value.replace('\\','/');
        if(value.startsWith("/")||value.contains(":"))throw new IOException("游戏引用必须是相对路径："+value);
        ArrayList<String> parts=new ArrayList<>();
        for(String part:value.split("/")){
            if(part.isEmpty()||part.equals("."))continue;
            if(part.equals("..")){if(parts.isEmpty())throw new IOException("游戏引用超出目录，请将入口与配套文件整理到同一目录："+value);parts.remove(parts.size()-1);}
            else parts.add(part);
        }
        if(parts.isEmpty())throw new IOException("无效的配套文件路径");
        return String.join("/",parts);
    }
    static String decode(byte[] bytes)throws IOException {
        for(String encoding:new String[]{"UTF-8","GB18030"}){
            try{return Charset.forName(encoding).newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(bytes)).toString().replace("\uFEFF","");}
            catch(CharacterCodingException ignored){}
        }
        throw new IOException("无法读取游戏清单编码");
    }
    static List<String> parse(String name,byte[] bytes)throws IOException {
        List<String> paths=new ArrayList<>();String ext=extension(name);if(ext.equals("ccd")){String stem=name.substring(0,name.lastIndexOf('.'));paths.add(stem+".img");paths.add(stem+".sub");return paths;}
        for(String line:decode(bytes).split("\\r?\\n")){
            line=line.trim();if(line.isEmpty()||line.startsWith("#"))continue;
            if(ext.equals("m3u")){paths.add(line);continue;}
            Matcher m;
            if(ext.equals("cue"))m=Pattern.compile("^FILE\\s+(?:\"([^\"]+)\"|(\\S+))\\s+\\S+",Pattern.CASE_INSENSITIVE).matcher(line);
            else m=Pattern.compile("^\\d+\\s+\\d+\\s+\\d+\\s+\\d+\\s+(?:\"([^\"]+)\"|(\\S+))\\s+\\d+.*$").matcher(line);
            if(m.find())paths.add(m.group(1)!=null?m.group(1):m.group(2));
            else if((ext.equals("cue")&&line.toUpperCase(Locale.ROOT).startsWith("FILE "))||(ext.equals("gdi")&&!line.matches("\\d+")))throw new IOException("无法解析游戏引用："+line);
        }
        return paths;
    }
    static byte[] rewrite(String source,byte[] bytes,Map<String,SharedRomCache.Item> outputs)throws IOException {
        if(extension(source).equals("ccd"))return bytes;
        String base=source.contains("/")?source.substring(0,source.lastIndexOf('/')+1):"",ext=extension(source);
        StringBuilder out=new StringBuilder();
        for(String line:decode(bytes).split("\\r?\\n",-1)){
            String trimmed=line.trim();String rewritten=line;
            if(ext.equals("m3u")&&!trimmed.isEmpty()&&!trimmed.startsWith("#"))rewritten=target(base,trimmed,outputs);
            else if(ext.equals("cue")||ext.equals("gdi")){
                Pattern pattern=ext.equals("cue")?Pattern.compile("^(\\s*FILE\\s+)(?:\"([^\"]+)\"|(\\S+))(\\s+\\S+.*)$",Pattern.CASE_INSENSITIVE):Pattern.compile("^(\\s*\\d+\\s+\\d+\\s+\\d+\\s+\\d+\\s+)(?:\"([^\"]+)\"|(\\S+))(\\s+\\d+.*)$");
                Matcher match=pattern.matcher(line);
                if(match.matches()){String ref=match.group(2)!=null?match.group(2):match.group(3);rewritten=match.group(1)+"\""+target(base,ref,outputs)+"\""+match.group(4);}
            }
            out.append(rewritten).append('\n');
        }
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }
    private static String target(String base,String ref,Map<String,SharedRomCache.Item> outputs)throws IOException {
        SharedRomCache.Item item=outputs.get(relative(base+ref));if(item==null)throw new IOException("清单引用缺少配套文件："+ref);return item.name;
    }
    static long copy(InputStream in,OutputStream out,long expected)throws IOException {
        byte[] buffer=new byte[128*1024];long total=0;int n;
        while((n=in.read(buffer))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("复制已取消");out.write(buffer,0,n);total+=n;}
        if(expected>=0&&total!=expected)throw new IOException("ROM 复制不完整，请检查存储设备");
        return total;
    }
}
