package io.orbit.launcher;
public final class RetroArchPathsTest {
    static void equal(String expected,String actual){if(!java.util.Objects.equals(expected,actual))throw new AssertionError("Expected "+expected+" got "+actual);}
    public static void main(String[] args){
        equal("/storage/emulated/0/DCIM/SharedFolder/中文 游戏.nes",RetroArchPaths.primaryDocumentPath("primary:DCIM/SharedFolder/中文 游戏.nes"));
        equal(null,RetroArchPaths.primaryDocumentPath("1234-5678:game.nes"));
        equal(null,RetroArchPaths.primaryDocumentPath("primary:../game.nes"));
        equal(null,RetroArchPaths.primaryDocumentPath("primary:/game.nes"));
        equal("/data/data/com.retroarch.aarch64/cores/fceumm_libretro_android.so",RetroArchPaths.corePath("com.retroarch.aarch64","fceumm_libretro_android.so"));
        equal("/custom/core.so",RetroArchPaths.corePath("com.retroarch","/custom/core.so"));
        System.out.println("RetroArch path checks passed");
    }
}
