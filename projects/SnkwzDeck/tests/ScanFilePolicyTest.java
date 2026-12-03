package io.orbit.launcher;
import java.util.*;

public class ScanFilePolicyTest {
    static void check(boolean value){if(!value)throw new AssertionError();}
    static void equal(Object expected,Object actual){if(!Objects.equals(expected,actual))throw new AssertionError(expected+" != "+actual);}
    public static void main(String[] args)throws Exception{
        for(String name:Arrays.asList("._armwar.zip","._game.gba","._cover.png",".DS_Store","__MACOSX"))check(ScanFilePolicy.ignored(name));
        for(String name:Arrays.asList("armwar.zip","game.gba","_game.gba","game._.gba",".custom.gba"))check(!ScanFilePolicy.ignored(name));
        check(ScanFilePolicy.ignoredPath("SD/CPS2/._armwar.zip"));check(ScanFilePolicy.ignoredPath("SD/__MACOSX/CPS2/armwar.zip"));check(ScanFilePolicy.ignoredPath("4A6D-2392:CPS2/._armwar.zip"));check(!ScanFilePolicy.ignoredPath("SD/CPS2/armwar.zip"));
        RomScanEngineTest.Memory source=new RomScanEngineTest.Memory();RomScanEngine.Entry root=source.root("GBA"),mac=source.root("GBA/__MACOSX");source.add(root,mac,new byte[0]);source.add(mac,RomScanEngineTest.entry("GBA/__MACOSX/phantom.gba"),new byte[]{0});
        source.add(root,RomScanEngineTest.entry("GBA/game.gba"),new byte[]{0});source.add(root,RomScanEngineTest.entry("GBA/._game.gba"),new byte[]{0});source.add(root,RomScanEngineTest.entry("GBA/._cover.png"),new byte[]{0});source.add(root,RomScanEngineTest.entry("GBA/media/._game.png"),new byte[]{0});RomScanEngine.Entry image=RomScanEngineTest.entry("GBA/media/game.png");source.add(root,image,new byte[]{0});
        RomScanEngine.Control control=new RomScanEngine.Control();List<RomScanEngine.Result> games=new RomScanEngine(source,source,new RomDatabase(),control,"1").scan(root,"AUTO");equal(1,games.size());equal("game.gba",games.get(0).entry.name);equal(image.uri,games.get(0).coverUri);equal(1,source.reads);equal(1L,control.examined);equal(1L,control.images);equal(4L,control.skipped);
        // ZIP platform detection must also skip sidecars instead of creating a false mixed-platform set.
        source.add(root,RomScanEngineTest.entry("GBA/mixed.zip"),RomScanEngineTest.zip("game.gba","._phantom.nes","__MACOSX/other.md"));games=new RomScanEngine(source,source,new RomDatabase(),new RomScanEngine.Control(),"1").scan(root,"AUTO");equal("GBA",RomScanEngineTest.find(games,"mixed.zip").platform);
        // Explicit platform scans and a directly selected metadata root must obey the same filter.
        equal(2,RomScanEngineTest.scan(source,root,new RomDatabase(),"GBA","1").size());equal(0,RomScanEngineTest.scan(source,mac,new RomDatabase(),"AUTO","1").size());
        System.out.println("Scan file filtering passed: sidecar ROMs/images, ignored system directories, normal filenames retained, metadata never read, ZIP sidecars ignored and explicit-platform scans.");
    }
}
