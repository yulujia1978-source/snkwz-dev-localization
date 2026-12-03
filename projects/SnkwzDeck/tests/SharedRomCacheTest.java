package io.orbit.launcher;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
public final class SharedRomCacheTest {
    static class Backend implements SharedRomCache.Store {
        final Map<String,byte[]> data=new HashMap<>();int counter,deleted;boolean rename,failWrite,failPublish,duplicate,pending;
        public SharedRomCache.Item create(String name){String id="uri-"+(++counter);String actual=rename?name.substring(0,name.lastIndexOf('.'))+" (1)"+name.substring(name.lastIndexOf('.')):name;if(duplicate)actual="same.sfc";data.put(id,new byte[0]);return new SharedRomCache.Item(id,"/shared/"+(pending?".pending-123-":"")+actual,actual);}
        public OutputStream write(SharedRomCache.Item item){return new ByteArrayOutputStream(){public void write(byte[] b,int off,int len){if(failWrite)throw new RuntimeException("simulated write error");super.write(b,off,len);}public void close(){data.put(item.id,toByteArray());}};}
        public InputStream read(SharedRomCache.Item item)throws IOException{byte[] value=data.get(item.id);if(value==null)throw new FileNotFoundException(item.id);return new ByteArrayInputStream(value);}
        public void publish(SharedRomCache.Item item)throws IOException{if(failPublish)throw new IOException("simulated publish failure");if(pending)item.path="/shared/"+item.name;}
        public void delete(SharedRomCache.Item item){data.remove(item.id);deleted++;}
        public void log(String event){}
    }
    static SharedRomCache.Source source(String name,String content,boolean descriptor){byte[] bytes=content.getBytes(StandardCharsets.UTF_8);return new SharedRomCache.Source(name,bytes.length,()->new ByteArrayInputStream(bytes),descriptor?bytes:null);}
    static void check(boolean condition){if(!condition)throw new AssertionError();}
    public static void main(String[] args)throws Exception {
        List<SharedRomCache.Source> single=Arrays.asList(source("中文 游戏.sfc","12345",false));Backend renamed=new Backend();renamed.rename=true;
        Map<String,SharedRomCache.Item> cache=SharedRomCache.create(single,renamed);check(cache.values().iterator().next().name.contains(" (1)"));
        check(SharedRomCache.valid(single,cache,renamed));int allocations=renamed.counter;if(!SharedRomCache.valid(single,cache,renamed))SharedRomCache.create(single,renamed);check(renamed.counter==allocations);
        SharedRomCache.Item main=cache.values().iterator().next();renamed.data.put(main.id,"54321".getBytes(StandardCharsets.UTF_8));check(!SharedRomCache.valid(single,cache,renamed));renamed.data.remove(main.id);check(!SharedRomCache.valid(single,cache,renamed));
        check(!SharedRomCache.hash("content://sd-a/game.sfc:10:20").equals(SharedRomCache.hash("content://internal/game.sfc:10:20")));
        check(!SharedRomCache.name("A/game.sfc").equals(SharedRomCache.name("B/game.sfc")));
        Backend publishing=new Backend();publishing.pending=true;Map<String,SharedRomCache.Item> published=SharedRomCache.create(single,publishing);check(!published.values().iterator().next().path.contains(".pending-"));check(SharedRomCache.valid(single,published,publishing));
        List<SharedRomCache.Source> disc=Arrays.asList(source("playlist.m3u","sub/disc.cue\n",true),source("sub/disc.cue","FILE \"track 中文.bin\" BINARY\nTRACK 01 MODE1/2352",true),source("sub/track 中文.bin","track-data",false));
        Backend b=new Backend();b.rename=true;Map<String,SharedRomCache.Item> bundle=SharedRomCache.create(disc,b);
        String playlist=new String(b.data.get(bundle.get("playlist.m3u").id),StandardCharsets.UTF_8);check(playlist.contains(bundle.get("sub/disc.cue").name));
        String cue=new String(b.data.get(bundle.get("sub/disc.cue").id),StandardCharsets.UTF_8);check(cue.contains(bundle.get("sub/track 中文.bin").name));check(SharedRomCache.valid(disc,bundle,b));
        for(int mode=0;mode<3;mode++){
            Backend broken=new Backend();broken.failWrite=mode==0;broken.failPublish=mode==1;broken.duplicate=mode==2;
            try{SharedRomCache.create(Arrays.asList(source("first.sfc","abc",false),source("second.sfc","def",false)),broken);throw new AssertionError("Failure accepted");}catch(IOException expected){}
            check(broken.data.isEmpty());check(broken.deleted==2);
        }
        Backend truncated=new Backend();SharedRomCache.Source wrong=new SharedRomCache.Source("game.sfc",9,()->new ByteArrayInputStream(new byte[]{1,2}),null);
        try{SharedRomCache.create(Arrays.asList(wrong),truncated);throw new AssertionError("Truncated source accepted");}catch(IOException expected){}check(truncated.data.isEmpty());
        System.out.println("Provider rename and pending-to-final path, cache reuse/corruption/missing rows, same-name isolation, CUE/M3U rewrites, failed-write/publish/collision cleanup and truncation passed");
    }
}
