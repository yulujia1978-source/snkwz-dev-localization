package io.orbit.launcher;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
public class SmartImportScannerTest {
 static void eq(Object e,Object a){if(!Objects.equals(e,a))throw new AssertionError(e+" != "+a);}
 static byte[] iso(boolean psp){byte[] b=new byte[50000];b[32768]=1;ExtendedPlatformTest.magic(b,32769,"CD001");ExtendedPlatformTest.le(b,32768+158,17);ExtendedPlatformTest.le(b,32768+166,2048);int dir=17*2048;b[dir]=48;ExtendedPlatformTest.le(b,dir+2,18);ExtendedPlatformTest.le(b,dir+10,32);if(psp){b[dir+25]=2;b[dir+32]=8;ExtendedPlatformTest.magic(b,dir+33,"PSP_GAME");}else{b[dir+32]=12;ExtendedPlatformTest.magic(b,dir+33,"SYSTEM.CNF;1");ExtendedPlatformTest.magic(b,18*2048,"BOOT2 = cdrom0:\\OWN.ELF;1");}return b;}
 public static void main(String[] args)throws Exception{
  RomScanEngineTest.Memory single=new RomScanEngineTest.Memory();RomScanEngine.Entry fc=single.root("SD/FC");single.add(fc,RomScanEngineTest.entry("SD/FC/自制游戏.nes"),Files.readAllBytes(Path.of("tests/fixtures/homebrew/SnkwzDeck-loop.nes")));eq("FC",RomScanEngineTest.scan(single,fc,new RomDatabase(),"AUTO","1").get(0).platform);
  RomScanEngineTest.Memory mixed=new RomScanEngineTest.Memory();RomScanEngine.Entry root=mixed.root("SD");
  mixed.add(root,RomScanEngineTest.entry("SD/PS1/Own.cue"),"FILE \"track1.bin\" BINARY\nTRACK 01 MODE1/2352\nFILE \"track2.bin\" BINARY\nTRACK 02 AUDIO\n".getBytes(StandardCharsets.UTF_8));for(int n=1;n<=2;n++)mixed.add(root,RomScanEngineTest.entry("SD/PS1/track"+n+".bin"),new byte[]{0,1,2});
  mixed.add(root,RomScanEngineTest.entry("SD/PS2/中文 ISO.iso"),iso(false));mixed.add(root,RomScanEngineTest.entry("SD/PS2/Original.chd"),"MComprHD".getBytes(StandardCharsets.UTF_8));
  mixed.add(root,RomScanEngineTest.entry("SD/PSP/English.iso"),iso(true));mixed.add(root,RomScanEngineTest.entry("SD/PSP/中文.cso"),"CISO".getBytes(StandardCharsets.UTF_8));
  mixed.add(root,RomScanEngineTest.entry("SD/unknown.iso"),new byte[]{1,2,3});mixed.add(root,RomScanEngineTest.entry("SD/unknown.chd"),"MComprHD".getBytes(StandardCharsets.UTF_8));
  RomDatabase db=new RomDatabase();db.add("originalset",new RomDatabase.Match("CPS2","Original Arcade Test","synthetic set database","",new ArrayList<>()));mixed.add(root,RomScanEngineTest.entry("SD/Arcade/originalset.zip"),RomScanEngineTest.zip("original-chip.bin"));
  List<RomScanEngine.Result> results=RomScanEngineTest.scan(mixed,root,db,"AUTO","1");eq("PS1",RomScanEngineTest.find(results,"Own.cue").platform);eq(true,RomScanEngineTest.find(results,"track1.bin").hidden);eq(true,RomScanEngineTest.find(results,"track2.bin").hidden);eq("PS2",RomScanEngineTest.find(results,"中文 ISO.iso").platform);eq("PS2",RomScanEngineTest.find(results,"Original.chd").platform);eq("PSP",RomScanEngineTest.find(results,"English.iso").platform);eq("PSP",RomScanEngineTest.find(results,"中文.cso").platform);eq("CPS2",RomScanEngineTest.find(results,"originalset.zip").platform);eq("待分类",RomScanEngineTest.find(results,"unknown.iso").platform);eq("待分类",RomScanEngineTest.find(results,"unknown.chd").platform);
  int reads=mixed.reads;RomScanEngine.Control control=new RomScanEngine.Control();new RomScanEngine(mixed,mixed,db,control,"1").scan(root,"AUTO");eq(reads,mixed.reads);eq((long)results.size(),control.reused);
  System.out.println("PASS smart scanner: single platform, mixed platforms, synthetic arcade set ZIP, PS1 CUE/two BIN tracks, PS2 ISO/CHD, PSP ISO/CSO, Chinese/English names, unknown shared formats, zero-read incremental rescan. CHD/CSO checked by directory evidence; not gameplay or physical SD.");
 }
}
