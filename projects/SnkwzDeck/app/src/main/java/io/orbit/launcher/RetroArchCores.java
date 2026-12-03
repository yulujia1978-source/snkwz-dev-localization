package io.orbit.launcher;

/** Presets are choices, not a claim that a core is installed on the device. */
final class RetroArchCores {
    static String[][] forPlatform(String system) {
        switch(system){
            case "FDS": return new String[][]{{"Nestopia UE","nestopia"},{"FCEUmm","fceumm"},{"Mesen","mesen"}};
            case "FC": return new String[][]{{"FCEUmm","fceumm"},{"Nestopia UE","nestopia"},{"Mesen","mesen"},{"QuickNES","quicknes"}};
            case "SFC": return new String[][]{{"Snes9x","snes9x"},{"Snes9x 2010","snes9x2010"},{"Snes9x 2005 Plus","snes9x2005_plus"}};
            case "MD": return new String[][]{{"Genesis Plus GX","genesis_plus_gx"},{"PicoDrive","picodrive"},{"BlastEm","blastem"},{"Genesis Plus GX Wide","genesis_plus_gx_wide"}};
            case "GB": case "GBC": return new String[][]{{"Gambatte","gambatte"},{"SameBoy","sameboy"},{"mGBA","mgba"}};
            case "GBA": return new String[][]{{"mGBA","mgba"},{"gpSP","gpsp"},{"VBA Next","vba_next"}};
            case "N64": return new String[][]{{"Mupen64Plus-Next","mupen64plus_next"},{"ParaLLEl N64","parallel_n64"}};
            case "NDS": return new String[][]{{"melonDS","melonds"},{"DeSmuME","desmume"},{"DeSmuME 2015","desmume2015"}};
            case "FBNeo":case "CPS1":case "CPS2":case "CPS3":case "街机": case "Neo Geo": return new String[][]{{"FinalBurn Neo","fbneo"},{"MAME 2003-Plus","mame2003_plus"},{"MAME 2003","mame2003"},{"MAME","mame"}};
            case "PCE-CD": case "PCE": return new String[][]{{"Beetle PCE Fast","mednafen_pce_fast"},{"Beetle SuperGrafx","mednafen_supergrafx"}};
            case "SS": return new String[][]{{"Beetle Saturn（需确认安卓版本可用）","mednafen_saturn"},{"Yabause","yabause"},{"YabaSanshiro","yabasanshiro"}};
            case "DC": return new String[][]{{"Flycast","flycast"}};
            case "PS1": return new String[][]{{"SwanStation","swanstation"},{"PCSX ReARMed","pcsx_rearmed"},{"Beetle PSX","mednafen_psx"}};
            case "PS2": return new String[][]{{"Play!（实验性，需确认版本提供该核心）","play"}};
            case "PSP": return new String[][]{{"PPSSPP","ppsspp"}};
            case "Wii": case "GC": return new String[][]{{"Dolphin（需确认版本提供该核心）","dolphin"}};
            case "32X": return new String[][]{{"PicoDrive","picodrive"}};
            case "MAME": return new String[][]{{"MAME 2003-Plus","mame2003_plus"},{"MAME 2003","mame2003"},{"MAME","mame"}};
            case "3DS": return new String[][]{{"Citra（需确认安卓核心可用；CIA 请在独立模拟器安装）","citra"}};
            case "Mega-CD":return new String[][]{{"Genesis Plus GX","genesis_plus_gx"},{"PicoDrive","picodrive"}};
            case "SG-1000":case "SMS":case "GG": return new String[][]{{"Genesis Plus GX","genesis_plus_gx"},{"PicoDrive","picodrive"},{"Gearsystem（仅卡带平台）","gearsystem"}};
            case "WonderSwan":case "WonderSwan Color":return new String[][]{{"Beetle WonderSwan","mednafen_wswan"}};
            case "Neo Geo Pocket":case "Neo Geo Pocket Color":return new String[][]{{"Beetle NeoPop","mednafen_ngp"}};
            case "Atari 2600":return new String[][]{{"Stella","stella"}};
            case "Atari 5200":return new String[][]{{"a5200","a5200"}};
            case "Atari 7800":return new String[][]{{"ProSystem","prosystem"}};
            case "Atari Lynx":return new String[][]{{"Handy","handy"}};
            case "Atari Jaguar":return new String[][]{{"Virtual Jaguar（需确认安卓核心可用）","virtualjaguar"}};
            case "3DO":return new String[][]{{"Opera","opera"}};
            case "DOS": return new String[][]{{"DOSBox Pure","dosbox_pure"}};
            case "Amiga": return new String[][]{{"PUAE","puae"}};
            case "MSX": return new String[][]{{"blueMSX","bluemsx"}};
            default: throw new IllegalArgumentException("Unknown platform: "+system);
        }
    }
    static String file(String id){return id+"_libretro_android.so";}
}
