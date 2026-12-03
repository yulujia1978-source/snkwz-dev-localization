package io.orbit.launcher;
import java.util.*;
public class RootInputConfigTest {
 static void eq(Object a,Object b){if(!Objects.equals(a,b))throw new AssertionError(a+" != "+b);}
 public static void main(String[] args){
  List<RootInputConfig.Rule> rules=RootInputConfig.parse("304 305 10\n307 304 0\n");eq(2,rules.size());eq("304 305 10\n307 304 0\n",RootInputConfig.serialize(rules));eq("A",RootInputConfig.label(304));
  for(String s:new String[]{"-1 304 5\n","768 304 10\n","304 999 10\n","304 305 31\n","304 305 10\n304 307 5\n","304 305\n"})try{RootInputConfig.parse(s);throw new AssertionError(s);}catch(IllegalArgumentException expected){}
  List<RootInputConfig.Combo> combos=RootInputConfig.combos("C 307 3 0\nC 310 5 10\n");eq(2,combos.size());eq("X → A+B · 普通",combos.get(0).title());eq("C 307 3 0\nC 310 5 10\n",RootInputConfig.serializeCombos(combos));
  for(String invalid:new String[]{"C 307 1 0\n","C 307 4096 0\n","C 768 3 0\n","C 307 3 31\n","C 307 3 0\nC 307 5 10\n","307 3 0\n"})try{RootInputConfig.combos(invalid);throw new AssertionError(invalid);}catch(IllegalArgumentException expected){}
  eq(true,RootInputConfig.validDevice("/dev/input/event12"));eq(false,RootInputConfig.validDevice("/dev/input/event12;reboot"));eq(false,RootInputConfig.validDevice("/dev/input/../file"));
  eq("com.retroarch.aarch64",RootInputConfig.foregroundPackage("mResumedActivity: ActivityRecord{aa u0 com.retroarch.aarch64/.MainActivity t8}"));eq("org.ppsspp.ppsspp",RootInputConfig.foregroundPackage("topResumedActivity=ActivityRecord{abc u0 org.ppsspp.ppsspp/.PpssppActivity t4}"));eq(null,RootInputConfig.foregroundPackage("activity information unavailable"));eq("top.game",RootInputConfig.foregroundPackage("mResumedActivity: ActivityRecord{aa u0 other.app/.Other}\ntopResumedActivity=ActivityRecord{bb u0 top.game/.Main}"));
  eq("com.retroarch",RootInputConfig.foregroundPackage("mCurrentFocus=Window{abcd u0 com.retroarch/.RetroActivityFuture}"));eq(null,RootInputConfig.foregroundPackage("mCurrentFocus=Window{abcd u0 NotificationShade}\ntopResumedActivity=ActivityRecord{aa u0 com.retroarch/.Main}"));
  eq(true,RootInputConfig.needsActivityFocus("SNKWZ_ROOT_OK uid=0\nmFocusedApp=ActivityRecord{aa u0 com.retroarch/.Main}"));
  eq(false,RootInputConfig.needsActivityFocus("mCurrentFocus=null"));
  eq(false,RootInputConfig.needsActivityFocus("mCurrentFocus=Window{abc u0 NotificationShade}"));
  eq(null,RootInputConfig.foregroundPackage("mCurrentFocus=null\nmResumedActivity: ActivityRecord{aa u0 com.retroarch/.Main}"));
  eq("com.retroarch.aarch64",RootInputConfig.foregroundPackage("SNKWZ_ROOT_OK uid=0 mode=interactive-stdin\n  mCurrentFocus=Window{abc u0 com.retroarch.aarch64/com.retroarch.browser.retroactivity.RetroActivityFuture}"));
  eq("HOLD 1 10",RootInputConfig.holdCommand(1,10));eq("HOLD 0 5",RootInputConfig.holdCommand(0,5));for(int mask:new int[]{-1,16})try{RootInputConfig.holdCommand(mask,10);throw new AssertionError("invalid mask");}catch(IllegalArgumentException expected){}
  System.out.println("Root configuration PASS: numeric rules, turbo limits, duplicate refusal, generated paths, Android foreground package parsing and unknown-state pause.");
 }
}
