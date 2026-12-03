package io.orbit.launcher;
import java.util.*;
/** Android Intent contract, pure so payloads can be validated without a device. */
final class AndroidLaunchPlan {
 final String action;final boolean data,companions;final Map<String,Object> extras=new LinkedHashMap<>();
 AndroidLaunchPlan(String pkg,boolean retro,String core,String path,String uri){EmulatorCatalog.Profile p=EmulatorCatalog.byPackage(pkg);action=retro||p!=null&&(p.kind==EmulatorCatalog.Kind.DOLPHIN||p.kind==EmulatorCatalog.Kind.BOOT_PATH)?"android.intent.action.MAIN":"android.intent.action.VIEW";data=p==null||p.kind!=EmulatorCatalog.Kind.BOOT_PATH;companions=p==null||p.kind!=EmulatorCatalog.Kind.DOLPHIN;
  if(retro){extras.put("ROM",path);extras.put("LIBRETRO",RetroArchPaths.corePath(pkg,core));}
  else if(p!=null){if(p.kind==EmulatorCatalog.Kind.BOOT_PATH){extras.put("bootPath",uri);extras.put("resumeState",false);}if(p.kind==EmulatorCatalog.Kind.DOLPHIN)extras.put("AutoStartFile",uri);if(p.kind==EmulatorCatalog.Kind.PPSSPP)extras.put("org.ppsspp.ppsspp.Args","--pause-menu-exit");}
 }
}
