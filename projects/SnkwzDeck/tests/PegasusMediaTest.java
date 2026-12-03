package io.orbit.launcher;
import java.util.*;
import java.nio.charset.StandardCharsets;

public class PegasusMediaTest {
    static void check(boolean value){if(!value)throw new AssertionError();}
    static void equal(Object expected,Object actual){if(!Objects.equals(expected,actual))throw new AssertionError(expected+" != "+actual);}
    static RomScanEngine.Entry entry(String path){return CoverMatcherTest.entry(path);}
    static RomScanEngine.Result game(String path,String platform){return CoverMatcherTest.game(path,platform);}
    static PegasusMedia.Document parse(String path,String text)throws Exception{return PegasusMedia.parse(entry(path),text.getBytes(StandardCharsets.UTF_8),new RomScanEngine.Control());}
    static void match(List<RomScanEngine.Result> games,List<RomScanEngine.Entry> images,List<PegasusMedia.Document> docs)throws Exception{RomScanEngine.Control control=new RomScanEngine.Control();Map<String,RomScanEngine.Entry> configured=PegasusMedia.bind(games,images,docs,control,null);CoverMatcher.assign(games,images,Collections.emptyMap(),control,null,null,configured);}
    public static void main(String[] args)throws Exception{
        for(String name:Arrays.asList("metadata.pegasus.txt","metadata.txt","CPS2.metadata.pegasus.txt","Other.metadata.txt"))check(PegasusMedia.metadata(name));check(!PegasusMedia.metadata("notes.txt"));
        RomScanEngine.Result r=game("CPS2/中文游戏.zip","CPS2");r.title="Old title";RomScanEngine.Entry correct=entry("CPS2/imgs/armwar.png"),legacy=entry("CPS2/imgs/中文游戏.png");PegasusMedia.Document doc=parse("CPS2/metadata.pegasus.txt","\uFEFFcollection: CPS2\n# comment\ngame: 机甲战士\nfile: 中文游戏.zip\nassets.box_front: imgs/armwar.png\nlaunch: ignored command\n  ignored continuation\n");match(Arrays.asList(r),Arrays.asList(correct,legacy),Arrays.asList(doc));equal(correct.uri,r.coverUri);equal("Old title",r.title);equal("中文游戏.zip",r.entry.name);equal("CPS2",r.platform);
        RomScanEngine.Result first=game("GBA/A, B.gba","GBA"),second=game("GBA/disc2.gba","GBA");RomScanEngine.Entry custom=entry("GBA/assets/custom.png"),fallback=entry("GBA/assets/default.jpg");doc=parse("GBA/metadata.txt","collection: GBA\nassets.boxFront: assets/default.jpg\ngame: Multi\nfiles:\n  A, B.gba\n  disc2.gba\nassets.screenshot: missing.jpg\nassets.boxFront:\n  missing.png\n  assets/custom.png\n");match(Arrays.asList(first,second),Arrays.asList(custom,fallback),Arrays.asList(doc));equal(custom.uri,first.coverUri);equal(custom.uri,second.coverUri);
        doc=parse("GBA/metadata.txt","collection: GBA\nassets.boxFront: assets/default.jpg\ngame: A\nfile: A, B.gba\n");match(Arrays.asList(first),Arrays.asList(fallback),Arrays.asList(doc));equal(fallback.uri,first.coverUri);
        // Typed media/<ROM or configured title>/boxFront.jpg and Skraper layouts.
        for(String container:Arrays.asList("media",".media"))for(String type:Arrays.asList("boxFront","box_front","boxart2D","poster","screenshot")){r=game("CPS2/armwar.zip","CPS2");RomScanEngine.Entry art=entry("CPS2/"+container+"/armwar/"+type+".png");match(Arrays.asList(r),Arrays.asList(art),Collections.emptyList());equal(art.uri,r.coverUri);}
        r=game("CPS2/armwar.zip","CPS2");doc=parse("CPS2/metadata.txt","collection: CPS2\ngame: 机甲战士\nfile: armwar.zip\n");RomScanEngine.Entry title=entry("CPS2/media/机甲战士/boxFront.png");match(Arrays.asList(r),Arrays.asList(title),Arrays.asList(doc));equal(title.uri,r.coverUri);
        for(String folder:Arrays.asList("box2dfront","supporttexture","box3d","wheel","screenshot")){RomScanEngine.Entry art=entry("CPS2/skraper/"+folder+"/armwar.png");match(Arrays.asList(r),Arrays.asList(art),Collections.emptyList());equal(art.uri,r.coverUri);}
        RomScanEngine.Entry box=entry("CPS2/media/armwar/boxFront.png"),screen1=entry("CPS2/media/armwar/screenshot01.png"),screen2=entry("CPS2/media/armwar/screenshot02.png");match(Arrays.asList(r),Arrays.asList(screen2,screen1,box),Collections.emptyList());equal(box.uri,r.coverUri);match(Arrays.asList(r),Arrays.asList(screen2,screen1),Collections.emptyList());equal(screen1.uri,r.coverUri);
        // Absolute metadata paths and relocated volume IDs map only to already enumerated content URIs.
        doc=parse("CPS2/metadata.txt","collection: CPS2\ngame: X\nfile: /storage/OLD/CPS2/中文游戏.zip\nassets.boxFront: /storage/OLD/CPS2/imgs/armwar.png\n");r=game("CPS2/中文游戏.zip","CPS2");r.entry.document="NEW:CPS2/中文游戏.zip";correct.document="NEW:CPS2/imgs/armwar.png";match(Arrays.asList(r),Arrays.asList(correct),Arrays.asList(doc));equal(correct.uri,r.coverUri);check(r.coverUri.startsWith("content://"));
        RomScanEngine.Entry copy=entry("Other/CPS2/imgs/armwar.png");copy.document="OTHER:CPS2/imgs/armwar.png";RomScanEngine.Control control=new RomScanEngine.Control();Map<String,RomScanEngine.Entry> binding=PegasusMedia.bind(Arrays.asList(r),Arrays.asList(correct,copy),Arrays.asList(doc),control,null);equal(0,binding.size());
        // A metadata file at the SD volume root must not prepend an invalid slash to references.
        doc=parse("SD/metadata.txt","game: Root pack\nfile: CPS2/中文游戏.zip\nassets.boxFront: CPS2/imgs/armwar.png\n");doc.entry.document="NEW:metadata.txt";match(Arrays.asList(r),Arrays.asList(correct),Arrays.asList(doc));equal(correct.uri,r.coverUri);
        // Same physical image via overlapping tree grants is not a false conflict.
        copy=entry("CPS2/imgs/armwar.png");copy.uri="content://test/another-tree";copy.document=correct.document;RomScanEngine.Result same=game("CPS2/armwar.zip","CPS2");match(Arrays.asList(same),Arrays.asList(correct,copy),Collections.emptyList());check(same.coverUri!=null);
        doc=parse("CPS2/metadata.txt","game: X\nfile: 中文游戏.zip\nassets.boxFront: https://example.invalid/image.png\n");binding=PegasusMedia.bind(Arrays.asList(r),Arrays.asList(correct),Arrays.asList(doc),new RomScanEngine.Control(),null);equal(0,binding.size());
        // Metadata priority, incremental reread and zero image-byte reads through the scan integration.
        RomScanEngineTest.Memory source=new RomScanEngineTest.Memory();RomScanEngine.Entry root=source.root("GBA");source.add(root,entry("GBA/Own.gba"),new byte[]{0});source.add(root,entry("GBA/media/custom.png"),new byte[]{1});source.add(root,entry("GBA/metadata.pegasus.txt"),"game: 自建游戏\nfile: Own.gba\nassets.boxFront: media/custom.png\n".getBytes(StandardCharsets.UTF_8));source.add(root,entry("GBA/metadata.txt"),"game: ignored\nfile: Own.gba\nassets.boxFront: missing.png\n".getBytes(StandardCharsets.UTF_8));List<RomScanEngine.Result> results=RomScanEngineTest.scan(source,root,new RomDatabase(),"AUTO","1");equal("content://test/GBA/media/custom.png",results.get(0).coverUri);equal(2,source.reads);RomScanEngineTest.scan(source,root,new RomDatabase(),"AUTO","1");equal(3,source.reads);
        // Chinese display titles bind by the exact declared ROM path without changing original titles/URIs.
        r=game("CPS2/armwar.zip","CPS2");r.title="Armored Warriors";
        doc=parse("CPS2/metadata.pegasus.txt","game: 机甲战士（世界版）\nfile: armwar.zip\n");
        match(Arrays.asList(r),Collections.emptyList(),Arrays.asList(doc));
        equal("机甲战士（世界版）",r.metadataTitle);equal("Armored Warriors",r.title);equal("armwar.zip",r.entry.name);
        equal("机甲战士（世界版）",PegasusMedia.displayName(r.title,r.metadataTitle));equal("Armored Warriors",PegasusMedia.displayName(r.title,null));
        // Conflicting declarations never choose an arbitrary label. Different ROMs with the same basename stay separate.
        PegasusMedia.Document conflict=parse("CPS2/Other.metadata.txt","game: 另一个名称\nfile: armwar.zip\n");
        match(Arrays.asList(r),Collections.emptyList(),Arrays.asList(doc,conflict));equal(null,r.metadataTitle);
        RomScanEngine.Result other=game("MAME/armwar.zip","MAME");
        match(Arrays.asList(r,other),Collections.emptyList(),Arrays.asList(doc));equal("机甲战士（世界版）",r.metadataTitle);equal(null,other.metadataTitle);
        doc=parse("CPS2/metadata.txt","game: English only\nfile: armwar.zip\n");match(Arrays.asList(r),Collections.emptyList(),Arrays.asList(doc));equal(null,r.metadataTitle);
        // Rereading metadata updates the localized field even when ROM scan records are cached.
        equal("自建游戏",results.get(0).metadataTitle);
        // Cancellation applies to metadata parsing and index construction.
        control=new RomScanEngine.Control();control.cancel();try{PegasusMedia.parse(entry("GBA/metadata.txt"),new byte[]{1},control);throw new AssertionError();}catch(java.io.InterruptedIOException expected){}
        System.out.println("Pegasus compatibility passed: metadata path bindings and defaults, multiline files/assets, BOM/Chinese/comma names, typed per-game assets, Skraper, absolute/relocated paths, ambiguous roots, overlapping grants, ignored launch/remote commands, preferred metadata and incremental scan without image reads.");
    }
}
