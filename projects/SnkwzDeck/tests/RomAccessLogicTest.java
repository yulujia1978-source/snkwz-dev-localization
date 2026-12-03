package io.orbit.launcher;
import java.io.*;
import java.nio.charset.*;
import java.util.*;
public final class RomAccessLogicTest {
    static void equal(Object expected,Object actual){if(!Objects.equals(expected,actual))throw new AssertionError(expected+" != "+actual);}
    static byte[] text(String s){return s.getBytes(StandardCharsets.UTF_8);}
    public static void main(String[] args)throws Exception{
        equal("/storage/emulated/0/ROMs/中文 游戏.gba",RetroArchPaths.documentPath("primary:ROMs/中文 游戏.gba","/storage/emulated/0"));
        equal("/storage/ABCD-1234/Games/game.nes",RetroArchPaths.documentPath("ABCD-1234:Games/game.nes","/storage/ABCD-1234"));
        equal(null,RetroArchPaths.documentPath("primary:../../secret","/storage/emulated/0"));
        equal(null,RetroArchPaths.documentPath("opaque-provider-id","/storage/emulated/0"));
        equal(Arrays.asList("中文 轨道.bin","Tracks/track02.bin"),RomReferences.parse("game.cue",text("FILE \"中文 轨道.bin\" BINARY\nTRACK 01 MODE1/2352\nFILE Tracks/track02.bin BINARY")));
        equal(Arrays.asList("disc1.cue","sub/disc2.chd"),RomReferences.parse("game.m3u",text("\uFEFF# comment\r\ndisc1.cue\r\nsub/disc2.chd\r\n")));
        equal(Arrays.asList("track01.bin","track 02.raw"),RomReferences.parse("game.gdi",text("2\n1 0 4 2352 track01.bin 0\n2 45000 0 2352 \"track 02.raw\" 0")));
        equal("sub/track.bin",RomReferences.relative("sub\\track.bin"));
        equal("track.bin",RomReferences.relative("sub/../track.bin"));
        for(String invalid:new String[]{"../escape","/absolute","C:\\evil"})try{RomReferences.relative(invalid);throw new AssertionError("Unsafe path accepted");}catch(IOException expected){}
        byte[] input=new byte[1024*1024+17];new Random(7).nextBytes(input);ByteArrayOutputStream out=new ByteArrayOutputStream();
        equal((long)input.length,RomReferences.copy(new ByteArrayInputStream(input),out,input.length));if(!Arrays.equals(input,out.toByteArray()))throw new AssertionError("Copy changed bytes");
        try{RomReferences.copy(new ByteArrayInputStream(input),new ByteArrayOutputStream(),input.length+1);throw new AssertionError("Truncated copy accepted");}catch(IOException expected){}
        String chinese="FILE \"中文.bin\" BINARY";equal(Arrays.asList("中文.bin"),RomReferences.parse("game.cue",chinese.getBytes(Charset.forName("GB18030"))));
        System.out.println("Internal/SD mount, descriptors, GB18030, path safety and streaming copy checks passed");
    }
}
