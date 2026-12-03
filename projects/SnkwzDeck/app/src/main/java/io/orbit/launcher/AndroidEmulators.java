package io.orbit.launcher;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import java.io.*;
import java.util.*;
/** Android package visibility and exported Activity checks, never reused by SteamOS. */
final class AndroidEmulators {
 final Context context;AndroidEmulators(Context context){this.context=context;}
 ComponentName component(EmulatorCatalog.Profile p){if(p.pkg.equals("com.flycast.emulator")){try{context.getPackageManager().getActivityInfo(new ComponentName(p.pkg,p.activity),0);}catch(PackageManager.NameNotFoundException e){return new ComponentName(p.pkg,"com.reicast.emulator.MainActivity");}}return new ComponentName(p.pkg,p.activity);}
 Set<String> callable(){Set<String> out=new LinkedHashSet<>();List<String> detail=new ArrayList<>();PackageManager pm=context.getPackageManager();for(EmulatorCatalog.Profile p:EmulatorCatalog.ALL){if(Thread.currentThread().isInterrupted())break;try{ApplicationInfo app=pm.getApplicationInfo(p.pkg,0);ComponentName component=component(p);ActivityInfo activity=pm.getActivityInfo(component,0);boolean allowed=app.enabled&&activity.enabled&&activity.exported&&(activity.permission==null||context.checkSelfPermission(activity.permission)==PackageManager.PERMISSION_GRANTED);if(allowed)out.add(p.pkg);detail.add(p.pkg+" activity="+component.flattenToShortString()+" callable="+allowed);}catch(PackageManager.NameNotFoundException|SecurityException missing){detail.add(p.pkg+" unavailable="+missing.getClass().getSimpleName());}}new RomAccess(context).diagnostic("emulator_discovery "+String.join("; ",detail));return out;}
 String corePath(String pkg,String core){if(core.startsWith("/"))return core;try{return context.getPackageManager().getApplicationInfo(pkg,0).dataDir+"/cores/"+core;}catch(PackageManager.NameNotFoundException e){return RetroArchPaths.corePath(pkg,core);}}
 EmulatorCatalog.Availability core(String pkg,String path){File f=new File(corePath(pkg,path));if(f.isFile()&&f.length()>0)return EmulatorCatalog.Availability.PRESENT;File parent=f.getParentFile();if(parent!=null&&parent.isDirectory()&&parent.canRead())return EmulatorCatalog.Availability.MISSING;return EmulatorCatalog.Availability.UNKNOWN;}
 Intent intent(String pkg,boolean retro,String core,RomAccess.Prepared rom,String extraJson)throws org.json.JSONException{
  EmulatorCatalog.Profile p=EmulatorCatalog.byPackage(pkg);AndroidLaunchPlan plan=new AndroidLaunchPlan(pkg,retro,core,rom.path,rom.uri.toString());Intent i=new Intent(plan.action);
  if(retro)i.setComponent(new ComponentName(pkg,"com.retroarch.browser.retroactivity.RetroActivityFuture"));else if(p!=null)i.setComponent(component(p));else i.setPackage(pkg);
  for(Map.Entry<String,Object> e:plan.extras.entrySet()){if(e.getValue() instanceof Boolean)i.putExtra(e.getKey(),(boolean)e.getValue());else i.putExtra(e.getKey(),(String)e.getValue());}
  if(retro)i.putExtra("LIBRETRO",corePath(pkg,core));
  if(plan.data)i.setDataAndType(rom.uri,"application/octet-stream");
  i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);ClipData clip=ClipData.newRawUri("ROM",rom.uri);if(plan.companions)for(Uri uri:rom.grants)if(!uri.equals(rom.uri))clip.addItem(new ClipData.Item(uri));i.setClipData(clip);
  if(extraJson!=null&&!extraJson.trim().isEmpty()){org.json.JSONObject extras=new org.json.JSONObject(extraJson);if(extras.length()>32)throw new org.json.JSONException("启动参数最多 32 项");for(Iterator<String> keys=extras.keys();keys.hasNext();){String key=keys.next();if(Arrays.asList("ROM","LIBRETRO","bootPath","AutoStartFile","resumeState").contains(key))throw new org.json.JSONException("不能覆盖自动 ROM/核心参数："+key);Object value=extras.get(key);if(value instanceof Boolean)i.putExtra(key,(boolean)value);else if(value instanceof Number)i.putExtra(key,((Number)value).intValue());else if(value instanceof String)i.putExtra(key,(String)value);else throw new org.json.JSONException("启动参数仅支持字符串、整数或布尔值");}}
  return i;
 }
}
