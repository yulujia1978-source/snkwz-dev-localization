package io.orbit.launcher;
import java.io.*;
import java.util.*;

public class FBNeoCoverTest {
    static void check(boolean value){if(!value)throw new AssertionError();}
    static void equal(Object expected,Object actual){if(!Objects.equals(expected,actual))throw new AssertionError(expected+" != "+actual);}
    static RomScanEngine.Result game(String path,String platform){return CoverMatcherTest.game(path,platform);}
    static RomScanEngine.Entry image(String path){return CoverMatcherTest.entry(path);}
    static void assign(List<RomScanEngine.Result> games,List<RomScanEngine.Entry> images,ArcadeCoverAliases aliases)throws Exception{CoverMatcher.assign(games,images,Collections.emptyMap(),new RomScanEngine.Control(),aliases,null);}
    public static void main(String[] args)throws Exception{
        RomDatabase db=new RomDatabase();db.tsv(new FileInputStream("app/src/main/assets/databases/fbneo.tsv"),"FBNeo");ArcadeCoverAliases aliases=new ArcadeCoverAliases(db,new RomScanEngine.Control());
        // Separate arcade tabs retain cross-category cover matching and original launch platform IDs.
        for(String platform:Arrays.asList("CPS1","CPS2","CPS3","Neo Geo","FBNeo","街机")){RomScanEngine.Result r=game("SD/"+platform+"/armwar.zip",platform);equal(platform,LibraryPlatforms.display(r.platform));equal(platform,r.platform);}equal("MAME",LibraryPlatforms.display("MAME"));
        List<String> visible=Arrays.asList(LibraryPlatforms.visible());check(visible.contains("FBNeo")&&visible.contains("CPS2")&&visible.contains("Neo Geo"));
        for(String name:Arrays.asList("armwar","19xxa","1944d")){
            RomScanEngine.Result r=game("SD/FBNEO/"+name+".zip","FBNeo");RomScanEngine.Entry art=image("SD/CPS2/imgs/"+name+".png");assign(Arrays.asList(r),Arrays.asList(art),aliases);equal(art.uri,r.coverUri);
        }
        for(String folder:Arrays.asList("CPS1","CPS2","CPS3","NEOGEO","FBNEO"))for(String media:Arrays.asList("imgs","images","media","boxFront","box2d","box3d")){
            RomScanEngine.Result r=game("SD/FBNEO/test.zip","FBNeo");RomScanEngine.Entry art=image("SD/"+folder+"/"+media+"/test.png");assign(Arrays.asList(r),Arrays.asList(art),aliases);equal(art.uri,r.coverUri);
        }
        RomScanEngine.Result r=game("SD/CPS2/armwar.zip","CPS2");r.title="机甲战士";RomScanEngine.Entry own=image("SD/CPS2/imgs/armwar.png"),other=image("SD/CPS1/imgs/armwar.png"),direct=image("SD/CPS2/armwar.jpg"),title=image("SD/CPS2/imgs/机甲战士.png");
        assign(Arrays.asList(r),Arrays.asList(other,own,title),aliases);equal(own.uri,r.coverUri);assign(Arrays.asList(r),Arrays.asList(own,direct),aliases);equal(direct.uri,r.coverUri);assign(Arrays.asList(r),Arrays.asList(other,title),aliases);equal(other.uri,r.coverUri);
        assign(Arrays.asList(r),Arrays.asList(title),aliases);equal(title.uri,r.coverUri);equal("机甲战士",r.title);r.displayTitle="机甲战士";r.title="unchanged metadata title";assign(Arrays.asList(r),Arrays.asList(title),aliases);equal(title.uri,r.coverUri);equal("unchanged metadata title",r.title);
        RomScanEngine.Entry media=image("SD/CPS2/media/custom.png");Map<String,String> xml=Collections.singletonMap(CoverMatcher.key(r.entry.path),CoverMatcher.key(media.path));CoverMatcher.assign(Arrays.asList(r),Arrays.asList(own,media),xml,new RomScanEngine.Control(),aliases,null);equal(own.uri,r.coverUri);
        RomScanEngine.Result clone=game("SD/FBNEO/armwara.zip","CPS2");assign(Arrays.asList(clone),Arrays.asList(own),aliases);equal(own.uri,clone.coverUri);
        // A parent's common cover may be shared by two related clones across physical folders.
        RomScanEngine.Result clone2=game("SD/CPS2/armwaru.zip","CPS2");assign(Arrays.asList(clone,clone2),Arrays.asList(own),aliases);equal(own.uri,clone.coverUri);equal(own.uri,clone2.coverUri);
        RomScanEngine.Entry dbTitle=image("SD/CPS2/imgs/"+aliases.title("armwar.zip")+".png");assign(Arrays.asList(r),Arrays.asList(dbTitle),aliases);equal(dbTitle.uri,r.coverUri);
        // Authorized standalone imgs trees retain their original platform hint and content URI.
        RomScanEngine.Entry standalone=image("imgs/armwar.png");standalone.sourcePlatform="CPS2";standalone.tree="content://test/tree/SD%3ACPS2%2Fimgs";standalone.parent="SD:CPS2/imgs";r.entry.tree="content://test/tree/SD%3AFBNEO";r.entry.parent="SD:FBNEO";assign(Arrays.asList(r),Arrays.asList(standalone),aliases);equal(standalone.uri,r.coverUri);
        standalone.readable=false;List<String> reasons=new ArrayList<>();CoverMatcher.assign(Arrays.asList(r),Arrays.asList(standalone),Collections.emptyMap(),new RomScanEngine.Control(),aliases,(g,reason,dirs,permission)->{equal("armwar.zip",g.entry.name);equal("CPS2",g.platform);check(dirs.contains("imgs"));check(!permission);reasons.add(reason);});equal(null,r.coverUri);check(reasons.get(0).contains("授权"));
        RomScanEngine.Entry conflict=image("SD/CPS2/imgs/armwar.webp");assign(Arrays.asList(r),Arrays.asList(own,conflict),aliases);equal(null,r.coverUri);check(r.coverReason.contains("冲突"));
        RomScanEngine.Entry console=image("SD/GBA/imgs/armwar.png");assign(Arrays.asList(r),Arrays.asList(console),aliases);equal(null,r.coverUri);
        // Separate roots share one image index. Incremental scans read no image or cached ROM bytes.
        RomScanEngineTest.Memory memory=new RomScanEngineTest.Memory();RomScanEngine.Entry romRoot=memory.root("FBNEO"),artRoot=memory.root("CPS2"),imgFolder=memory.root("CPS2/imgs");memory.add(romRoot,image("FBNEO/armwar.zip"),RomScanEngineTest.zip("fixture.bin"));memory.add(artRoot,imgFolder,new byte[0]);RomScanEngine.Entry art=image("CPS2/imgs/armwar.png");memory.add(imgFolder,art,new byte[]{1});
        RomScanEngine.Control control=new RomScanEngine.Control();control.covers.defer=true;List<RomScanEngine.Result> found=new ArrayList<>();RomScanEngine engine=new RomScanEngine(memory,memory,db,control,"1");found.addAll(engine.scan(romRoot,"AUTO"));found.addAll(engine.scan(artRoot,"AUTO"));check(found.get(0).coverUri==null);equal(1,control.covers.images.size());CoverMatcher.assign(found,new ArrayList<>(control.covers.images.values()),control.covers.explicit,control,aliases,null);equal(art.uri,found.get(0).coverUri);equal("CPS2",found.get(0).platform);int reads=memory.reads;
        RomScanEngine.Control again=new RomScanEngine.Control();again.covers.defer=true;RomScanEngine incremental=new RomScanEngine(memory,memory,db,again,"1");incremental.scan(romRoot,"AUTO");incremental.scan(artRoot,"AUTO");equal(reads,memory.reads);
        RomScanEngineTest.Memory combined=new RomScanEngineTest.Memory();RomScanEngine.Entry sd=combined.root("SD");for(String[] item:new String[][]{{"CPS1","sf2"},{"CPS2","ssf2"},{"CPS3","sfiii"},{"NEOGEO","mslug"},{"FBNEO","88games"}}){RomScanEngine.Entry directory=combined.root("SD/"+item[0]),imgs=combined.root("SD/"+item[0]+"/imgs");combined.add(sd,directory,new byte[0]);combined.add(directory,imgs,new byte[0]);combined.add(directory,image("SD/"+item[0]+"/"+item[1]+".zip"),RomScanEngineTest.zip("metadata-fixture.bin"));combined.add(imgs,image("SD/"+item[0]+"/imgs/"+item[1]+".png"),new byte[]{0});}List<RomScanEngine.Result> all=RomScanEngineTest.scan(combined,sd,db,"AUTO","1");equal(5,all.size());for(RomScanEngine.Result item:all){check(visible.contains(LibraryPlatforms.display(item.platform)));check(item.coverUri!=null);}
        // No per-game directory traversal: 12,050 short names look up the one constructed image index.
        List<RomScanEngine.Result> games=new ArrayList<>();List<RomScanEngine.Entry> images=new ArrayList<>();for(int i=0;i<12050;i++){games.add(game("SD/FBNEO/fixture-"+i+".zip","FBNeo"));images.add(image("SD/CPS2/imgs/fixture-"+i+".png"));}assign(games,images,aliases);for(int i=0;i<games.size();i++)equal(images.get(i).uri,games.get(i).coverUri);
        RomScanEngine.Control canceled=new RomScanEngine.Control();canceled.cancel();try{CoverMatcher.assign(games,images,Collections.emptyMap(),canceled,aliases,null);throw new AssertionError();}catch(InterruptedIOException expected){}
        System.out.println("FBNeo cover tests passed: separate display without platform mutation, 5 arcade folders / 6 media layouts, cross-root matching, short-name/original-folder precedence, aliases, titles, SAF metadata, conflicts, permission diagnostics, cancellation and 12,050 indexed matches. No commercial ROM/image files used.");
    }
}
