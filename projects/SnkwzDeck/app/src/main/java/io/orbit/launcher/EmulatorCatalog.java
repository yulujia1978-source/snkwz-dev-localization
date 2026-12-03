package io.orbit.launcher;
import java.util.*;
/** Pure Android adapter descriptors. Installation discovery lives only in AndroidEmulators. */
final class EmulatorCatalog {
 enum Kind {RETROARCH,PPSSPP,DOLPHIN,BOOT_PATH,VIEW}
 enum Availability {PRESENT,MISSING,UNKNOWN}
 static final class Profile {
  final String pkg,activity,label,url,formats;final Kind kind;final Set<String> platforms;
  Profile(String pkg,String activity,String label,Kind kind,String platforms,String formats,String url){this.pkg=pkg;this.activity=activity;this.label=label;this.kind=kind;this.platforms=new HashSet<>(Arrays.asList(platforms.split("\\|")));this.formats=formats;this.url=url;}
  boolean supports(String system,String filename){return platforms.contains(system)&&(kind==Kind.RETROARCH||Arrays.asList(formats.split("\\|")).contains(RomReferences.extension(filename)));}
 }
 static final List<Profile> ALL=new ArrayList<>();
 static {String systems=String.join("|",PlatformCatalog.FORMATS.keySet());
  add("org.ppsspp.ppsspp","org.ppsspp.ppsspp.PpssppActivity","PPSSPP",Kind.PPSSPP,"PSP","iso|cso|pbp|chd|elf|prx","https://www.ppsspp.org/download/");
  add("org.ppsspp.ppssppgold","org.ppsspp.ppsspp.PpssppActivity","PPSSPP Gold",Kind.PPSSPP,"PSP","iso|cso|pbp|chd|elf|prx","https://www.ppsspp.org/download/");
  add("org.dolphinemu.dolphinemu","org.dolphinemu.dolphinemu.ui.main.MainActivity","Dolphin",Kind.DOLPHIN,"GC|Wii","iso|gcm|rvz|gcz|wbfs|ciso|wia|tgc|dol|elf","https://dolphin-emu.org/download/");
  add("com.github.stenzek.duckstation","com.github.stenzek.duckstation.EmulationActivity","DuckStation",Kind.BOOT_PATH,"PS1","cue|bin|iso|chd|pbp|m3u|ccd|img|exe","https://www.duckstation.org/");
  add("xyz.aethersx2.android","xyz.aethersx2.android.EmulationActivity","AetherSX2 / NetherSX2",Kind.BOOT_PATH,"PS2","iso|bin|chd|cso|m3u|elf","https://purei.org/downloads.php");
  add("com.virtualapplications.play","com.virtualapplications.play.MainActivity","Play!",Kind.VIEW,"PS2","iso|bin|chd|cso|elf","https://purei.org/downloads.php");
  add("com.flycast.emulator","com.flycast.emulator.MainActivity","Flycast",Kind.VIEW,"DC","gdi|cdi|cue|chd|m3u","https://flyinghead.github.io/flycast-builds/");
  for(String pkg:new String[]{"com.retroarch.aarch64","com.retroarch","com.retroarch.ra32"})add(pkg,"com.retroarch.browser.retroactivity.RetroActivityFuture","RetroArch",Kind.RETROARCH,systems,"","https://www.retroarch.com/?page=platforms");
 }
 static void add(String p,String activity,String label,Kind kind,String systems,String formats,String url){ALL.add(new Profile(p,activity,label,kind,systems,formats,url));}
 static Profile byPackage(String p){for(Profile profile:ALL)if(profile.pkg.equals(p))return profile;return null;}
 interface Probe {Availability core(Profile profile,String file);boolean verified(Profile profile,String core);}
 static final class Choice {final Profile profile;final String core;final Availability availability;final int rank;Choice(Profile p,String c,Availability a,int rank){profile=p;core=c;availability=a;this.rank=rank;}}
 static List<Choice> choices(String system,String filename,Set<String> callable,CoreCompatibility compatibility,Probe probe){ArrayList<Choice> choices=new ArrayList<>();
  for(Profile p:ALL){if(!callable.contains(p.pkg)||!p.supports(system,filename))continue;if(p.kind!=Kind.RETROARCH){choices.add(new Choice(p,"",Availability.PRESENT,probe.verified(p,"")?0:20));continue;}
   if(Arrays.asList("PS2","GC","Wii","3DS").contains(system))continue; // No automatic experimental Android cores.
   String[][] cores;try{cores=RetroArchCores.forPlatform(system);}catch(IllegalArgumentException e){continue;}
   for(int i=0;i<cores.length;i++){if(PlatformCatalog.arcade(system)&&!system.equals("MAME")&&!cores[i][1].equals("fbneo"))continue;String file=RetroArchCores.file(cores[i][1]);if(compatibility.problem(filename,file)!=null)continue;Availability state=probe.core(p,file);if(state==Availability.MISSING)continue;int rank=probe.verified(p,file)?0:state==Availability.PRESENT?10:40;choices.add(new Choice(p,file,state,rank+i));}
  }choices.sort(Comparator.comparingInt(c->c.rank));return choices;
 }
 static String guideUrl(String system){return system.equals("PSP")?"https://www.ppsspp.org/download/":Arrays.asList("GC","Wii").contains(system)?"https://dolphin-emu.org/download/":system.equals("PS2")?"https://purei.org/downloads.php":"https://www.retroarch.com/?page=platforms";}
}
