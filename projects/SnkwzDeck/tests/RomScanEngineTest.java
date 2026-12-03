package io.orbit.launcher;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

public class RomScanEngineTest {
    static void check(boolean value){if(!value)throw new AssertionError();}
    static void equal(Object expected,Object actual){if(!Objects.equals(expected,actual))throw new AssertionError(expected+" != "+actual);}
    static RomScanEngine.Entry entry(String path){RomScanEngine.Entry e=new RomScanEngine.Entry("content://test/"+path,path.substring(path.lastIndexOf('/')+1),path);e.parent="parent-id";e.size=4096;e.modified=1;return e;}
    static class Memory implements RomScanEngine.Source,RomScanEngine.Cache {
        final Map<String,List<RomScanEngine.Entry>> folders=new HashMap<>();final Map<String,byte[]> data=new HashMap<>();final Map<String,String> signatures=new HashMap<>();final Map<String,RomScanEngine.Result> cached=new HashMap<>();int reads;
        public List<RomScanEngine.Entry> children(RomScanEngine.Entry e){return folders.getOrDefault(e.uri,Collections.emptyList());}
        public byte[] head(RomScanEngine.Entry e,int limit){reads++;byte[] bytes=data.getOrDefault(e.uri,new byte[0]);return Arrays.copyOf(bytes,Math.min(limit,bytes.length));}
        public String checksum(RomScanEngine.Entry e){reads++;java.util.zip.CRC32 crc=new java.util.zip.CRC32();crc.update(data.get(e.uri));return String.format(Locale.ROOT,"%08x",crc.getValue());}
        public RomDatabase.Match archiveMatch(RomScanEngine.Entry e,RomDatabase db,String hint)throws IOException{byte[] bytes=data.get(e.uri);RomDatabase.Match found=null;for(ZipDirectory.Record r:ZipDirectory.records((o,n)->Arrays.copyOfRange(bytes,(int)o,(int)o+n),bytes.length)){RomDatabase.Match m=db.checksum(r.crc,r.size,hint);if(m!=null){if(found!=null&&!found.platform.equals(m.platform))return null;found=m;}}return found;}
        public List<String> archiveNames(RomScanEngine.Entry e)throws IOException{reads++;byte[] bytes=data.getOrDefault(e.uri,new byte[0]);return ZipDirectory.names((offset,length)->Arrays.copyOfRange(bytes,(int)offset,(int)offset+length),bytes.length);}
        public String discPlatform(RomScanEngine.Entry e)throws IOException{byte[] b=data.getOrDefault(e.uri,new byte[0]);return DiscProbe.detect(e.name,(o,n)->o>=b.length?new byte[0]:Arrays.copyOfRange(b,(int)o,(int)Math.min(b.length,o+n)));}
        public RomScanEngine.Result get(RomScanEngine.Entry e,String signature){return signature.equals(signatures.get(e.uri))?copy(cached.get(e.uri)):null;}
        public void put(RomScanEngine.Result r,String signature){signatures.put(r.entry.uri,signature);cached.put(r.entry.uri,copy(r));}
        static RomScanEngine.Result copy(RomScanEngine.Result r){if(r==null)return null;RomScanEngine.Result c=new RomScanEngine.Result();c.entry=r.entry;c.platform=r.platform;c.title=r.title;c.evidence=r.evidence;c.references.addAll(r.references);return c;}
        RomScanEngine.Entry root(String name){RomScanEngine.Entry r=entry(name);r.directory=true;folders.put(r.uri,new ArrayList<>());return r;}
        void add(RomScanEngine.Entry root,RomScanEngine.Entry e,byte[] b){folders.get(root.uri).add(e);data.put(e.uri,b);e.size=b.length;}
    }
    static RomScanEngine.Result find(List<RomScanEngine.Result> results,String suffix){for(RomScanEngine.Result r:results)if(r.entry.path.endsWith(suffix))return r;throw new AssertionError(suffix);}
    static byte[] zip(String... names)throws Exception{ByteArrayOutputStream bytes=new ByteArrayOutputStream();try(ZipOutputStream zip=new ZipOutputStream(bytes)){for(String name:names){zip.putNextEntry(new ZipEntry(name));zip.write(new byte[]{1});zip.closeEntry();}}return bytes.toByteArray();}
    static List<RomScanEngine.Result> scan(Memory source,RomScanEngine.Entry root,RomDatabase db,String selected,String version)throws Exception{return new RomScanEngine(source,source,db,new RomScanEngine.Control(),version).scan(root,selected);}
    public static void main(String[] args)throws Exception {
        RomDatabase database=new RomDatabase();database.tsv(new FileInputStream("app/src/main/assets/databases/fbneo.tsv"),"FBNeo");database.tsv(new FileInputStream("app/src/main/assets/databases/mame2003-plus.tsv"),"MAME2003+");
        equal("CPS1",database.match("sf2.zip",null).platform);equal("CPS2",database.match("ssf2.zip",null).platform);equal("CPS3",database.match("sfiii.zip",null).platform);equal("Neo Geo",database.match("mslug.zip",null).platform);equal("MAME",database.match("sf2.zip","MAME").platform);check(database.match("NOT-A-GAME.zip",null)==null);
        Memory memory=new Memory();RomScanEngine.Entry root=memory.root("Mixed");
        for(String ext:new String[]{"nes","sfc","md"}){Path path=Paths.get("tests/fixtures/homebrew/SnkwzDeck-loop."+ext);memory.add(root,entry("Mixed/"+path.getFileName()),Files.readAllBytes(path));}
        memory.add(root,entry("Mixed/sf2.zip"),zip("chip.bin"));memory.add(root,entry("Mixed/other.zip"),zip("game.gba"));memory.add(root,entry("Mixed/mixed.zip"),zip("game.gba","game.sfc"));memory.add(root,entry("Mixed/unknown.chd"),new byte[]{1,2});memory.add(root,entry("Mixed/Wii/game.iso"),new byte[0]);memory.add(root,entry("Mixed/PS1/list.m3u"),"disc.cue\n".getBytes(StandardCharsets.UTF_8));memory.add(root,entry("Mixed/PS1/disc.cue"),"FILE \"track.bin\" BINARY\nTRACK 01 MODE1/2352".getBytes(StandardCharsets.UTF_8));memory.add(root,entry("Mixed/PS1/track.bin"),new byte[]{1,2});
        List<RomScanEngine.Result> result=scan(memory,root,database,"AUTO","1");equal("FC",find(result,"loop.nes").platform);equal("SFC",find(result,"loop.sfc").platform);equal("MD",find(result,"loop.md").platform);equal("CPS1",find(result,"sf2.zip").platform);equal("GBA",find(result,"other.zip").platform);equal("待分类",find(result,"mixed.zip").platform);equal("待分类",find(result,"unknown.chd").platform);equal("Wii",find(result,"game.iso").platform);check(!find(result,"list.m3u").hidden&&find(result,"disc.cue").hidden&&find(result,"track.bin").hidden);
        int reads=memory.reads;scan(memory,root,database,"AUTO","1");equal(reads,memory.reads);memory.folders.get(root.uri).get(0).modified++;scan(memory,root,database,"AUTO","1");equal(reads+1,memory.reads);scan(memory,root,database,"AUTO","2");check(memory.reads>reads+1);
        equal("MD",find(scan(memory,root,database,"MD","1"),"loop.md").platform);
        // Header evidence overrides a misleading suffix/folder. This is a format fixture, not a game.
        byte[] nes=Files.readAllBytes(Paths.get("tests/fixtures/homebrew/SnkwzDeck-loop.nes"));memory.add(root,entry("Mixed/MD/misnamed.bin"),nes);equal("FC",find(scan(memory,root,database,"AUTO","3"),"misnamed.bin").platform);
        // XML DAT import and external entities must not cause network or file reads.
        String xml="<!DOCTYPE datafile SYSTEM 'file:///does-not-exist'><datafile><game name='own-game'><description>Own Game</description><rom name='own-game.gba'/></game></datafile>";RomDatabase user=new RomDatabase();user.xml(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)),"GBA","test DAT");equal("GBA",user.match("own-game.gba",null).platform);
        String crcDat="<datafile><game name='custom'><description>Original Custom ROM</description><rom name='custom.bin' size='3' crc='55bc801d'/></game></datafile>";RomDatabase checksums=new RomDatabase();checksums.xml(new ByteArrayInputStream(crcDat.getBytes(StandardCharsets.UTF_8)),"MD","CRC test");Memory crcSource=new Memory();RomScanEngine.Entry crcRoot=crcSource.root("Unknown");crcSource.add(crcRoot,entry("Unknown/renamed.bin"),new byte[]{1,2,3});equal("MD",find(scan(crcSource,crcRoot,checksums,"AUTO","1"),"renamed.bin").platform);
        ByteArrayOutputStream archived=new ByteArrayOutputStream();try(ZipOutputStream stream=new ZipOutputStream(archived)){stream.putNextEntry(new ZipEntry("renamed.bin"));stream.write(new byte[]{1,2,3});stream.closeEntry();}crcSource.add(crcRoot,entry("Unknown/custom.zip"),archived.toByteArray());equal("MD",find(scan(crcSource,crcRoot,checksums,"AUTO","1"),"custom.zip").platform);
        // Scale and incremental reads: more than 10k entries, no files written by scanner.
        Memory large=new Memory();RomScanEngine.Entry bulk=large.root("GBA");for(int i=0;i<12050;i++)large.add(bulk,entry("GBA/fixture-"+i+".gba"),new byte[]{0});long start=System.nanoTime();RomScanEngine.Control control=new RomScanEngine.Control();List<RomScanEngine.Result> many=new RomScanEngine(large,large,new RomDatabase(),control,"1").scan(bulk,"AUTO");equal(12050,many.size());equal(12050L,control.examined);int initial=large.reads;RomScanEngine.Control second=new RomScanEngine.Control();new RomScanEngine(large,large,new RomDatabase(),second,"1").scan(bulk,"AUTO");equal(initial,large.reads);equal(12050L,second.reused);
        // Pause/resume and cancellation must unwind rather than waiting forever.
        RomScanEngine.Control paused=new RomScanEngine.Control();paused.pause(true);CountDownLatch started=new CountDownLatch(1);FutureTask<Boolean> checkpoint=new FutureTask<>(()->{started.countDown();paused.checkpoint();return true;});new Thread(checkpoint).start();check(started.await(1,TimeUnit.SECONDS));check(!checkpoint.isDone());paused.pause(false);check(checkpoint.get(1,TimeUnit.SECONDS));RomScanEngine.Control canceled=new RomScanEngine.Control();canceled.pause(true);canceled.cancel();try{canceled.checkpoint();throw new AssertionError();}catch(InterruptedIOException expected){}
        // Cyclic playlists must not suppress every entry.
        RomScanEngine.Result a=new RomScanEngine.Result(),b=new RomScanEngine.Result();a.entry=entry("cycle/a.m3u");b.entry=entry("cycle/b.m3u");a.platform=b.platform="待分类";a.references.add("b.m3u");b.references.add("a.m3u");RomScanEngine.group(Arrays.asList(a,b));check(!a.hidden&&!b.hidden);
        System.out.println("Scanner passed: legal original FC/SFC/MD ROM identification, DAT matching, mixed folders, header precedence, disc grouping, XML security, pause/cancel, 12,050 records and zero-read incremental rescan in "+((System.nanoTime()-start)/1_000_000)+" ms (memory backend; not Android device performance)");
    }
}
