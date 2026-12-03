package io.orbit.launcher;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Platform-independent cache transaction; provider names are authoritative. */
final class SharedRomCache {
    interface Opener {InputStream open()throws IOException;}
    static final class Source {
        final String relative,outputName;final long size;final Opener opener;final byte[] descriptor;
        Source(String r,long s,Opener o,byte[] d){this(r,s,o,d,null);}Source(String r,long s,Opener o,byte[] d,String name){relative=r;size=s;opener=o;descriptor=d;outputName=name;}
    }
    static final class Item {
        final String id,name;String path;long size,modified;String digest;
        Item(String i,String p,String n){id=i;path=p;name=n;}
    }
    interface Store {
        Item create(String name)throws IOException;
        OutputStream write(Item item)throws IOException;
        InputStream read(Item item)throws IOException;
        void publish(Item item)throws IOException;
        void delete(Item item)throws IOException;
        void log(String event);
        default boolean hierarchy(){return false;}
        default boolean unchanged(Item item)throws IOException{return false;}
    }
    static String hash(String input)throws IOException{return digest(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)));}
    static String digest(InputStream in)throws IOException {
        try{MessageDigest d=MessageDigest.getInstance("SHA-256");byte[] b=new byte[128*1024];int n;while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("复制已取消");d.update(b,0,n);}return hex(d.digest());}
        catch(java.security.NoSuchAlgorithmException e){throw new IOException(e);}
    }
    static String hex(byte[] hash){StringBuilder out=new StringBuilder();for(byte b:hash)out.append(String.format(Locale.ROOT,"%02x",b&255));return out.toString();}
    static String name(String relative)throws IOException {
        String ext=RomReferences.extension(relative);
        if(!ext.matches("[a-z0-9]{1,16}"))ext="rom";
        String identity=Arrays.asList("ccd","img","sub").contains(ext)?relative.substring(0,relative.lastIndexOf('.')):relative;return "rom-"+hash(identity)+"."+ext;
    }
    static String desired(Source source)throws IOException{return source.outputName==null?name(source.relative):RomReferences.relative(source.outputName);}
    static boolean valid(List<Source> sources,Map<String,Item> cached,Store store)throws IOException {
        if(cached==null||cached.size()!=sources.size())return false;
        try{
            for(Source s:sources){Item item=cached.get(s.relative);if(item==null||item.path==null||item.digest==null||item.size<0||(s.descriptor==null&&s.size>=0&&s.size!=item.size))return false;
                if(s.outputName!=null&&!item.name.equals(new File(desired(s)).getName()))return false;
                if(store.unchanged(item)){store.log("cache_metadata_reused path="+item.path);continue;}
                try(InputStream in=store.read(item)){
                    CountingInputStream counted=new CountingInputStream(in);String actual=digest(counted);
                    if(counted.count!=item.size||!actual.equals(item.digest)){store.log("cache_invalid relative="+s.relative+" bytes="+counted.count+" expected="+item.size);return false;}
                }
            }
            store.log("cache_reused files="+cached.size());return true;
        }catch(Exception e){if(e instanceof InterruptedIOException)throw (InterruptedIOException)e;if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("准备已取消");store.log("cache_invalid exception="+e);return false;}
    }
    static final class CountingInputStream extends FilterInputStream {
        long count;CountingInputStream(InputStream in){super(in);}
        public int read()throws IOException{int n=in.read();if(n!=-1)count++;return n;}
        public int read(byte[] b,int off,int len)throws IOException{int n=in.read(b,off,len);if(n>0)count+=n;return n;}
    }
    static Map<String,Item> create(List<Source> sources,Store store)throws IOException {
        LinkedHashMap<String,Item> items=new LinkedHashMap<>();ArrayList<Item> created=new ArrayList<>();HashSet<String> outputNames=new HashSet<>(),outputPaths=new HashSet<>();String parent=null;
        try{
            // Reserve all output names before rewriting any cross-file references.
            for(Source s:sources){
                Item item=store.create(desired(s));created.add(item);
                if(item.path==null||item.name==null||(!store.hierarchy()&&!outputNames.add(item.name))||!outputPaths.add(item.path))throw new IOException("系统返回了重复或无效的副本路径");
                if(!RomReferences.extension(item.name).equals(RomReferences.extension(desired(s))))throw new IOException("系统改变了 ROM 扩展名："+item.name);
                String actualParent=new File(item.path).getParent();if(!store.hierarchy()&&parent!=null&&!parent.equals(actualParent))throw new IOException("系统将配套文件存入不同目录");parent=actualParent;
                if(s.outputName!=null&&!new File(desired(s)).getName().equals(item.name))throw new IOException("系统改变了街机短名称："+item.name);
                items.put(s.relative,item);store.log("reserved relative="+s.relative+" requested="+desired(s)+" actual="+item.name+" uri="+item.id+" path="+item.path);
            }
            for(Source s:sources)if(RomReferences.extension(s.relative).equals("ccd")){
                String stem=s.relative.substring(0,s.relative.lastIndexOf('.'));Item main=items.get(s.relative);String actualStem=main.name.substring(0,main.name.lastIndexOf('.'));
                for(String ext:new String[]{"img","sub"}){Item sibling=items.get(stem+"."+ext);if(sibling==null){if(ext.equals("img"))throw new IOException("CloneCD 缺少 IMG 文件");continue;}if(!sibling.name.equals(actualStem+"."+ext))throw new IOException("系统改变了 CloneCD 配套文件名称，无法匹配 CCD/IMG/SUB");}
            }
            for(Source s:sources){
                Item item=items.get(s.relative);byte[] payload=s.descriptor==null?null:RomReferences.rewrite(s.relative,s.descriptor,items);
                try(InputStream input=payload==null?s.opener.open():new ByteArrayInputStream(payload);OutputStream raw=store.write(item)){
                    if(input==null||raw==null)throw new IOException("无法读取或写入 ROM");
                    MessageDigest digest=MessageDigest.getInstance("SHA-256");
                    java.security.DigestOutputStream out=new java.security.DigestOutputStream(raw,digest);
                    item.size=RomReferences.copy(input,out,payload==null?s.size:payload.length);out.flush();item.digest=hex(digest.digest());
                }
                // Reopen through the actual URI; never trust a stale MediaStore _size value.
                try(InputStream raw=store.read(item)){CountingInputStream in=new CountingInputStream(raw);String digest=digest(in);if(in.count!=item.size||!digest.equals(item.digest))throw new IOException("启动副本校验失败："+item.name);}
                store.log("copied relative="+s.relative+" bytes="+item.size+" sha256="+item.digest);
            }
            for(Item item:created)store.publish(item);
            store.log("transaction_complete files="+created.size());return items;
        }catch(Exception e){
            store.log("transaction_failed exception="+e);
            for(Item item:created)try{store.delete(item);store.log("cleanup uri="+item.id);}catch(Exception cleanup){store.log("cleanup_failed uri="+item.id+" exception="+cleanup);e.addSuppressed(cleanup);}
            if(e instanceof IOException)throw (IOException)e;throw new IOException("无法创建 ROM 启动副本："+e.getMessage(),e);
        }
    }
}
