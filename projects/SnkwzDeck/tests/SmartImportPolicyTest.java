package io.orbit.launcher;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
public class SmartImportPolicyTest {
 static void eq(Object expected,Object actual){if(!Objects.equals(expected,actual))throw new AssertionError(expected+" != "+actual);}
 static EmulatorCatalog.Probe probe(String present,String verified){return new EmulatorCatalog.Probe(){public EmulatorCatalog.Availability core(EmulatorCatalog.Profile p,String core){if(core.equals(present))return EmulatorCatalog.Availability.PRESENT;return EmulatorCatalog.Availability.UNKNOWN;}public boolean verified(EmulatorCatalog.Profile p,String core){return (p.pkg+":"+core).equals(verified);}};}
 static List<EmulatorCatalog.Choice> choices(String system,String filename,Set<String> installed,EmulatorCatalog.Probe probe)throws Exception{CoreCompatibility formats=new CoreCompatibility();formats.load(new FileInputStream("app/src/main/assets/databases/core-formats.tsv"));return EmulatorCatalog.choices(system,filename,installed,formats,probe);}
 public static void main(String[] args)throws Exception{
  Set<String> ra=Set.of("com.retroarch.aarch64");eq(0,choices("GBA","x.gba",Set.of(),probe("","")).size());
  eq("mgba_libretro_android.so",choices("GBA","口袋.gba",ra,probe("","")).get(0).core);
  eq("gpsp_libretro_android.so",choices("GBA","x.gba",ra,probe("gpsp_libretro_android.so","")).get(0).core);
  eq("gpsp_libretro_android.so",choices("GBA","x.gba",ra,probe("mgba_libretro_android.so","com.retroarch.aarch64:gpsp_libretro_android.so")).get(0).core);
  eq("org.ppsspp.ppsspp",choices("PSP","Homebrew.cso",Set.of("org.ppsspp.ppsspp","com.retroarch.aarch64"),probe("","")).get(0).profile.pkg);
  eq("org.dolphinemu.dolphinemu",choices("Wii","Own.rvz",Set.of("org.dolphinemu.dolphinemu"),probe("","")).get(0).profile.pkg);
  eq(0,choices("PS2","Own.chd",ra,probe("play_libretro_android.so","")).size());
  eq("xyz.aethersx2.android",choices("PS2","Own.chd",Set.of("xyz.aethersx2.android"),probe("","")).get(0).profile.pkg);
  eq(0,choices("PSP","bundle.zip",Set.of("org.ppsspp.ppsspp"),probe("","")).size());
  eq(1,choices("CPS2","original.zip",ra,probe("mame2003_plus_libretro_android.so","")).size());eq("fbneo_libretro_android.so",choices("CPS2","original.zip",ra,probe("mame2003_plus_libretro_android.so","")).get(0).core);
  EmulatorCatalog.Probe missing=new EmulatorCatalog.Probe(){public EmulatorCatalog.Availability core(EmulatorCatalog.Profile p,String f){return EmulatorCatalog.Availability.MISSING;}public boolean verified(EmulatorCatalog.Profile p,String f){return false;}};
  eq(0,choices("FC","Own.nes",ra,missing).size());eq(EmulatorCatalog.Availability.UNKNOWN,choices("FC","Own.nes",ra,probe("","")).get(0).availability);
  eq("com.github.stenzek.duckstation.EmulationActivity",EmulatorCatalog.byPackage("com.github.stenzek.duckstation").activity);eq("xyz.aethersx2.android.EmulationActivity",EmulatorCatalog.byPackage("xyz.aethersx2.android").activity);
  eq(List.of("scph5500.bin","scph5501.bin","scph5502.bin"),LaunchCheck.bios("PS1","swanstation_libretro_android.so"));eq(0,LaunchCheck.bios("GBA","mgba_libretro_android.so").size());
  // Mixed ZIP under a misleading platform folder must not be classified by that folder.
  RomScanEngineTest.Memory source=new RomScanEngineTest.Memory();RomScanEngine.Entry root=source.root("GBA");source.add(root,RomScanEngineTest.entry("GBA/mixed.zip"),RomScanEngineTest.zip("own.gba","own.sfc"));
  List<RomScanEngine.Result> results=RomScanEngineTest.scan(source,root,new RomDatabase(),"AUTO","smart");eq("待分类",results.get(0).platform);
  // A blocked provider must retain a reviewable entry without guessing a platform from .gba.
  RomScanEngine.Source blocked=new RomScanEngine.Source(){public List<RomScanEngine.Entry> children(RomScanEngine.Entry e){return List.of(RomScanEngineTest.entry("SD/GBA/Own.gba"));}public byte[] head(RomScanEngine.Entry e,int n)throws IOException{throw new IOException("permission denied");}public List<String> archiveNames(RomScanEngine.Entry e){return List.of();}};
  RomScanEngine.Cache noCache=new RomScanEngine.Cache(){public RomScanEngine.Result get(RomScanEngine.Entry e,String s){return null;}public void put(RomScanEngine.Result r,String s){}};
  eq("待分类",new RomScanEngine(blocked,noCache,new RomDatabase(),new RomScanEngine.Control(),"smart").scan(RomScanEngineTest.entry("SD"),"AUTO").get(0).platform);
  AndroidLaunchPlan psp=new AndroidLaunchPlan("org.ppsspp.ppsspp",false,"","/storage/卡/Game.iso","content://rom/游戏.cso");eq("android.intent.action.VIEW",psp.action);eq("--pause-menu-exit",psp.extras.get("org.ppsspp.ppsspp.Args"));
  AndroidLaunchPlan dolphin=new AndroidLaunchPlan("org.dolphinemu.dolphinemu",false,"","raw","content://rom/Own.rvz");eq(false,dolphin.companions);eq("content://rom/Own.rvz",dolphin.extras.get("AutoStartFile"));
  AndroidLaunchPlan ps2=new AndroidLaunchPlan("xyz.aethersx2.android",false,"","raw","content://sd/中文.chd");eq("android.intent.action.MAIN",ps2.action);eq(false,ps2.data);eq("content://sd/中文.chd",ps2.extras.get("bootPath"));
  AndroidLaunchPlan retro=new AndroidLaunchPlan("com.retroarch.aarch64",true,"mgba_libretro_android.so","/storage/emulated/0/游戏.gba","content://rom/游戏.gba");eq("/storage/emulated/0/游戏.gba",retro.extras.get("ROM"));eq("/data/data/com.retroarch.aarch64/cores/mgba_libretro_android.so",retro.extras.get("LIBRETRO"));
  String rootUri="content://com.android.externalstorage.documents/tree/4A6D-2392%3A/document/4A6D-2392%3ACPS2%2Farmwar.zip",subUri="content://com.android.externalstorage.documents/tree/4A6D-2392%3ACPS2/document/4A6D-2392%3ACPS2%2Farmwar.zip";
  eq(RomIdentity.key(rootUri),RomIdentity.key(subUri));eq(false,RomIdentity.key(rootUri).equals(RomIdentity.key(subUri.replace("armwar","1944d"))));
  eq("document:test:a+b.gba",RomIdentity.key("content://test/tree/x/document/a+b.gba"));eq("content://media/external/file/1",RomIdentity.key("content://media/external/file/1"));
  eq(true,PathResetPolicy.preference("source:rom-uri"));eq(false,PathResetPolicy.preference("title:rom-uri"));
  System.out.println("PASS smart import: installed adapter mapping, missing emulators/cores, UNKNOWN distinct from MISSING, verified preference, direct standalone adapters, format filtering, experimental core exclusion, misleading folders/mixed ZIPs, provider failure review, BIOS categories");
 }
}
