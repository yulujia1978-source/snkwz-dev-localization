package io.orbit.launcher;
import java.util.*;

/** Stable IDs preserve all existing per-platform preferences. Formats are scan candidates, not launch guarantees. */
final class PlatformCatalog {
    static final String VERSION="2026-10-09.3";
    static final LinkedHashMap<String,Set<String>> FORMATS=new LinkedHashMap<>();
    static final Map<String,String> ALIASES=new HashMap<>();
    static {
        add("街机","zip 7z","arcade 街机");add("MAME","zip 7z chd","mame mame2003 mame2003plus");
        add("FBNeo","zip 7z","fbneo fbn finalburnneo finalburnalpha fba");
        add("CPS1","zip 7z","cps1 cps-1");add("CPS2","zip 7z","cps2 cps-2");add("CPS3","zip 7z","cps3 cps-3");
        add("Neo Geo","zip 7z","neogeo neo-geo neo geo mvs aes");
        add("FC","nes unf unif zip 7z gz","fc nes famicom nintendoentertainmentsystem");add("FDS","fds zip 7z gz","fds famicomdisk famicomdisksystem");
        add("SFC","sfc smc swc fig bs zip 7z gz","sfc snes superfamicom supernintendoentertainmentsystem");
        add("N64","n64 z64 v64 zip 7z gz","n64 nintendo64");
        add("GB","gb dmg zip 7z gz","gb gameboy");add("GBC","gbc gb zip 7z gz","gbc gameboycolor");
        add("GBA","gba agb zip 7z gz","gba gameboyadvance");add("NDS","nds dsi ids srl zip 7z gz","nds ds nintendods");
        add("3DS","3ds cci cia cxi app 3dsx elf axf","3ds nintendo3ds");
        add("GC","iso gcm rvz gcz ciso m3u wia tgc dol elf","gc ngc gamecube nintendogamecube");add("Wii","iso rvz gcz wbfs ciso dol elf m3u wia wad dff","wii nintendowii");
        add("SG-1000","sg sg1 sc zip 7z gz","sg1000 sg-1000");add("SMS","sms zip 7z gz","sms mastersystem segamastersystem mastersystemmarkiii");add("GG","gg zip 7z gz","gg gamegear");
        add("MD","md gen smd mdx bin zip 7z gz","md genesis megadrive megadrivegenesis mega drive");add("32X","32x bin zip 7z gz","32x sega32x");
        add("Mega-CD","cue bin iso chd m3u","megacd mega-cd segacd sega-cd");
        add("SS","cue bin iso img chd m3u ccd zip","ss saturn segasaturn");add("DC","gdi cdi cue bin chd m3u","dc dreamcast");
        add("PS1","cue bin iso chd pbp m3u ccd img exe psexe psf ecm mds mdf","ps1 psx playstation");add("PS2","iso bin chd cso m3u cue elf isz","ps2 playstation2");add("PSP","iso cso pbp chd elf prx","psp playstationportable");
        add("PCE","pce sgx zip 7z gz","pce pcengine pc engine turbografx16 pcengineturbografx16");add("PCE-CD","cue bin iso img chd m3u ccd","pcecd pce-cd pcenginecd turbografxcd pcenginecdturbografxcd");
        add("WonderSwan","ws zip 7z gz","ws wonderswan");add("WonderSwan Color","wsc zip 7z gz","wsc wonderswancolor");
        add("Neo Geo Pocket","ngp zip 7z gz","ngp neogeopocket");add("Neo Geo Pocket Color","ngc ngpc zip 7z gz","ngpc neogeopocketcolor");
        add("Atari 2600","a26 bin rom zip 7z gz","a2600 atari2600 2600");add("Atari 5200","a52 bin rom zip 7z gz","a5200 atari5200 5200");add("Atari 7800","a78 bin zip 7z gz","a7800 atari7800 7800");
        add("Atari Lynx","lnx lyx zip 7z gz","lynx atarilynx");add("Atari Jaguar","j64 jag jags rom bin abs cof prg cue cdi chd zip 7z gz","jaguar atarijaguar");add("3DO","iso cue bin chd m3u","3do panasonic3do");
        add("DOS","zip dosz exe com conf","dos dosbox");add("Amiga","adf hdf lha lzh ipf dms m3u zip","amiga");add("MSX","rom mx1 mx2 dsk cas m3u zip","msx msx1 msx2");
    }
    static void add(String id,String types,String aliases){FORMATS.put(id,new HashSet<>(Arrays.asList(types.split(" "))));ALIASES.put(normalize(id),id);for(String alias:aliases.split(" "))ALIASES.put(normalize(alias),id);}
    static String normalize(String s){return s.toLowerCase(Locale.ROOT).replaceAll("[\\s_\\-]","");}
    static String[] platforms(){ArrayList<String> all=new ArrayList<>();all.add("全部");all.addAll(FORMATS.keySet());all.add("待分类");return all.toArray(new String[0]);}
    static String folder(String path){String found=null;for(String part:path.replace('\\','/').replace(':','/').split("/")){String normalized=normalize(part);String match=ALIASES.get(normalized);if(match==null)for(String vendor:new String[]{"nintendo","sega","sony","snk","nec","bandai","panasonic"})if(normalized.startsWith(vendor)){match=ALIASES.get(normalized.substring(vendor.length()));if(match!=null)break;}if(match!=null)found=match;}return found;}
    static boolean accepts(String name,String platform){String ext=RomReferences.extension(name);if("AUTO".equals(platform)){for(Set<String> formats:FORMATS.values())if(formats.contains(ext))return true;return false;}Set<String> formats=FORMATS.get(platform);return formats!=null&&formats.contains(ext);}
    static String unique(String name){String ext=RomReferences.extension(name);String found=null;for(Map.Entry<String,Set<String>> e:FORMATS.entrySet()){if(!e.getValue().contains(ext))continue;if(found!=null)return null;found=e.getKey();}return found;}
    static boolean arcade(String id){return Arrays.asList("街机","MAME","FBNeo","CPS1","CPS2","CPS3","Neo Geo").contains(id);}
}
