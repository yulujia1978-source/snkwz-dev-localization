package io.orbit.launcher;
import java.util.*;
import java.nio.charset.StandardCharsets;

public class CoverMatcherTest {
    static void equal(Object expected,Object actual){if(!Objects.equals(expected,actual))throw new AssertionError(expected+" != "+actual);}
    static RomScanEngine.Entry entry(String path){return RomScanEngineTest.entry(path);}
    static RomScanEngine.Result game(String path,String platform){RomScanEngine.Result r=new RomScanEngine.Result();r.entry=entry(path);r.platform=platform;r.title=CoverMatcher.stem(r.entry.name);return r;}
    static void assign(List<RomScanEngine.Result> games,List<RomScanEngine.Entry> images)throws Exception{CoverMatcher.assign(games,images,Collections.emptyMap(),new RomScanEngine.Control());}
    public static void main(String[] args)throws Exception{
        // User's SD card layout: /storage/4A6D-2392/CPS2/imgs/<shortname>.png.
        // SAF logical paths retain the folder hierarchy; native SD paths are not synthesized.
        for(String root:Arrays.asList("CPS2","SD/CPS2"))for(String name:Arrays.asList("19xxa","1944d","armwar")){RomScanEngine.Result cps=game(root+"/"+name+".zip","CPS2");RomScanEngine.Entry img=entry(root+"/imgs/"+name+".png");assign(Arrays.asList(cps),Arrays.asList(img));equal(img.uri,cps.coverUri);}
        RomScanEngine.Result gba=game("ROMS/GBA/Same.gba","GBA"),md=game("ROMS/MD/Same.md","MD");
        RomScanEngine.Entry a=entry("ROMS/GBA/media/images/Same-image.PNG"),b=entry("ROMS/MD/media/box2d/Same.png");assign(Arrays.asList(gba,md),Arrays.asList(a,b));equal(a.uri,gba.coverUri);equal(b.uri,md.coverUri);
        // Shared media must not cross platforms; unqualified duplicates are deliberately ambiguous.
        RomScanEngine.Entry shared=entry("ROMS/media/Same.jpg");assign(Arrays.asList(gba,md),Arrays.asList(shared));equal(null,gba.coverUri);equal(null,md.coverUri);
        RomScanEngine.Entry qualified=entry("ROMS/media/GBA/Same.jpg");assign(Arrays.asList(gba,md),Arrays.asList(qualified));equal(qualified.uri,gba.coverUri);equal(null,md.coverUri);
        RomScanEngine.Entry box=entry("ROMS/GBA/media/covers/Same-cover.webp");assign(Arrays.asList(gba),Arrays.asList(a,box));equal(box.uri,gba.coverUri);
        RomScanEngine.Entry twin=entry("ROMS/GBA/media/covers/Same-cover.jpg");assign(Arrays.asList(gba),Arrays.asList(box,twin));equal(null,gba.coverUri);
        RomScanEngine.Result suffix=game("ROMS/GBA/Real-image.gba","GBA");RomScanEngine.Entry suffixArt=entry("ROMS/GBA/media/Real-image.png");assign(Arrays.asList(suffix),Arrays.asList(suffixArt));equal(suffixArt.uri,suffix.coverUri);
        RomScanEngine.Result region=game("ROMS/GBA/Same (Japan).gba","GBA");assign(Arrays.asList(region),Arrays.asList(a));equal(null,region.coverUri);
        RomScanEngine.Entry screenshot=entry("ROMS/GBA/media/screenshots/Same.png"),titleArt=entry("ROMS/GBA/media/titles/Same.png"),marquee=entry("ROMS/GBA/media/marquees/Same.png");assign(Arrays.asList(gba),Arrays.asList(screenshot,titleArt,marquee));equal(screenshot.uri,gba.coverUri);
        assign(Arrays.asList(gba),Arrays.asList(a,screenshot,titleArt,marquee));equal(a.uri,gba.coverUri);
        RomScanEngine.Entry fullName=entry("ROMS/GBA/media/images/Same.gba.png");assign(Arrays.asList(gba),Arrays.asList(fullName));equal(fullName.uri,gba.coverUri);
        RomScanEngine.Result compressed=game("ROMS/GBA/Same.gba.gz","GBA");assign(Arrays.asList(compressed),Arrays.asList(a));equal(a.uri,compressed.coverUri);
        RomScanEngine.Entry fullSuffix=entry("ROMS/GBA/media/images/Same.gba-image.png");assign(Arrays.asList(gba),Arrays.asList(fullSuffix));equal(fullSuffix.uri,gba.coverUri);
        // XML mapping uses enumerated SAF documents and supports relative names and XML escaping.
        RomScanEngine.Entry xml=entry("ROMS/GBA/gamelist.xml"),custom=entry("ROMS/GBA/media/covers/custom & art.jpg");
        String content="<gameList><game><path>./Same.gba</path><thumbnail>./missing.png</thumbnail><image>./media/covers/custom &amp; art.jpg</image></game></gameList>";
        Map<String,String> mappings=CoverMatcher.gamelist(xml,content.getBytes(StandardCharsets.UTF_8),new RomScanEngine.Control());CoverMatcher.assign(Arrays.asList(gba),Arrays.asList(a,custom),mappings,new RomScanEngine.Control());equal(custom.uri,gba.coverUri);
        mappings=CoverMatcher.gamelist(xml,"<gameList><game><path>./Same.gba</path><image>../../outside.jpg</image></game></gameList>".getBytes(StandardCharsets.UTF_8),new RomScanEngine.Control());equal(0,mappings.size());
        try{CoverMatcher.gamelist(xml,"<!DOCTYPE gameList [<!ENTITY x SYSTEM 'file:///etc/passwd'>]><gameList><game><path>&x;</path></game></gameList>".getBytes(StandardCharsets.UTF_8),new RomScanEngine.Control());throw new AssertionError("DOCTYPE accepted");}catch(java.io.IOException expected){}
        // Existing metadata cache still discovers newly added media; scan never reads image bytes.
        RomScanEngineTest.Memory source=new RomScanEngineTest.Memory();RomScanEngine.Entry root=source.root("GBA"),rom=entry("GBA/Own.gba");source.add(root,rom,new byte[]{0});
        List<RomScanEngine.Result> first=RomScanEngineTest.scan(source,root,new RomDatabase(),"AUTO","1");equal(null,first.get(0).coverUri);int reads=source.reads;
        RomScanEngine.Entry media=entry("GBA/media/Own.png");source.add(root,media,new byte[]{1,2});List<RomScanEngine.Result> second=RomScanEngineTest.scan(source,root,new RomDatabase(),"AUTO","1");equal(reads,source.reads);equal(media.uri,second.get(0).coverUri);
        media.modified=20;List<RomScanEngine.Result> third=RomScanEngineTest.scan(source,root,new RomDatabase(),"AUTO","1");equal("20:2",third.get(0).coverStamp);equal(reads,source.reads);
        RomScanEngine.Entry other=entry("GBA/media/custom.jpg"),list=entry("GBA/gamelist.xml");source.add(root,other,new byte[]{5});source.add(root,list,"<gameList><game><path>Own.gba</path><image>media/custom.jpg</image></game></gameList>".getBytes(StandardCharsets.UTF_8));List<RomScanEngine.Result> mapped=RomScanEngineTest.scan(source,root,new RomDatabase(),"AUTO","1");equal(other.uri,mapped.get(0).coverUri);equal(reads+1,source.reads);
        // Cover association also remains linear for ordinary large collections.
        List<RomScanEngine.Result> games=new ArrayList<>();List<RomScanEngine.Entry> covers=new ArrayList<>();for(int i=0;i<12050;i++){games.add(game("GBA/Own-"+i+".gba","GBA"));covers.add(entry("GBA/media/images/Own-"+i+".png"));}assign(games,covers);for(int i=0;i<games.size();i++)equal(covers.get(i).uri,games.get(i).coverUri);
        System.out.println("Cover matching passed: media layouts, platform isolation, ambiguous names, XML SAF mapping/security, incremental artwork changes, no image reads during scanning, 12,050 covers.");
    }
}
