package io.orbit.launcher;
public final class RetroArchCoresTest {
    public static void main(String[] args){
        String[] platforms={"街机","FC","SFC","MD","GB","GBC","GBA","N64","NDS","PCE","Neo Geo","SS","DC","PS1","PS2","PSP","GC","32X","MAME","DOS","Amiga","MSX"};
        for(String platform:platforms){
            String[][] cores=RetroArchCores.forPlatform(platform);
            if(cores.length==0)throw new AssertionError("Missing defaults: "+platform);
            java.util.HashSet<String> seen=new java.util.HashSet<>();
            for(String[] core:cores){
                if(core.length!=2||core[0].isEmpty()||!core[1].matches("[a-z0-9_]+")||!seen.add(core[1]))throw new AssertionError(platform);
                String path=RetroArchPaths.corePath("com.retroarch",RetroArchCores.file(core[1]));
                if(!path.endsWith("_libretro_android.so"))throw new AssertionError(path);
            }
        }
        if(!RetroArchCores.file(RetroArchCores.forPlatform("FC")[0][1]).equals("fceumm_libretro_android.so"))throw new AssertionError("FC default changed");
        if(RetroArchCores.forPlatform("SFC")[0][1].equals(RetroArchCores.forPlatform("FC")[0][1]))throw new AssertionError("FC core leaked into SFC");
        String[][] mapping={{"FC","fceumm"},{"SFC","snes9x"},{"GB","gambatte"},{"GBC","gambatte"},{"GBA","mgba"},{"NDS","melonds"},{"N64","mupen64plus_next"},{"MD","genesis_plus_gx"},{"32X","picodrive"},{"SS","mednafen_saturn"},{"DC","flycast"},{"PS1","swanstation"},{"PSP","ppsspp"},{"街机","fbneo"},{"MAME","mame2003_plus"},{"PCE","mednafen_pce_fast"},{"Neo Geo","fbneo"},{"DOS","dosbox_pure"},{"Amiga","puae"},{"MSX","bluemsx"}};
        for(String[] row:mapping)if(!RetroArchCores.forPlatform(row[0])[0][1].equals(row[1]))throw new AssertionError("Default mismatch: "+row[0]);
        System.out.println("22-platform catalog checks passed");
    }
}
