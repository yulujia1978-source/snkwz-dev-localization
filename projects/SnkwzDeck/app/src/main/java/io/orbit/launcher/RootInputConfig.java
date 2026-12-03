package io.orbit.launcher;
import java.util.*;

/** Validated evdev mapping; simple line format consumed by the static helper. */
final class RootInputConfig {
    static final int[] OUTPUTS={304,305,307,308,310,311,312,313,314,315,317,318};
    static final String[] LABELS={"A","B","X","Y","L1","R1","L2","R2","SELECT","START","L3","R3"};
    static String holdCommand(int mask,int hz){if(mask<0||mask>15||hz<1||hz>30)throw new IllegalArgumentException("连发开关或速度无效");return "HOLD "+mask+" "+hz;}
    static String label(int code){for(int i=0;i<OUTPUTS.length;i++)if(OUTPUTS[i]==code)return LABELS[i];return "物理键 "+code;}
    static class Rule {int source,target,hz;Rule(int s,int t,int h){if(s<0||s>=768||Arrays.stream(OUTPUTS).noneMatch(n->n==t)||h<0||h>30)throw new IllegalArgumentException("无效按键/连发参数");source=s;target=t;hz=h;}}
    static List<Rule> parse(String text){List<Rule> rules=new ArrayList<>();Set<Integer> used=new HashSet<>();for(String line:text.split("\n")){if(line.trim().isEmpty())continue;String[] c=line.trim().split("\\s+");if(c.length!=3)throw new IllegalArgumentException("按键配置字段无效");Rule r=new Rule(Integer.parseInt(c[0]),Integer.parseInt(c[1]),Integer.parseInt(c[2]));if(!used.add(r.source))throw new IllegalArgumentException("物理按键重复");rules.add(r);if(rules.size()>64)throw new IllegalArgumentException("按键规则过多");}return rules;}
    static String serialize(List<Rule> rules){StringBuilder b=new StringBuilder();for(Rule r:rules)b.append(r.source).append(' ').append(r.target).append(' ').append(r.hz).append('\n');return b.toString();}
    static final class Combo {final int source,mask,hz;Combo(int source,int mask,int hz){if(source<0||source>=768||mask<0||mask>4095||Integer.bitCount(mask)<2||hz<0||hz>30)throw new IllegalArgumentException("组合需要至少两个有效按键");this.source=source;this.mask=mask;this.hz=hz;}
        String title(){StringJoiner names=new StringJoiner("+");for(int i=0;i<OUTPUTS.length;i++)if((mask&(1<<i))!=0)names.add(LABELS[i]);return label(source)+" → "+names+(hz==0?" · 普通":" · 连发 "+hz+" 次/秒");}}
    static List<Combo> combos(String text){List<Combo> result=new ArrayList<>();Set<Integer> used=new HashSet<>();for(String line:text.split("\n")){if(line.trim().isEmpty())continue;String[] c=line.trim().split("\\s+");if(c.length!=4||!c[0].equals("C"))throw new IllegalArgumentException("组合配置字段无效");Combo combo=new Combo(Integer.parseInt(c[1]),Integer.parseInt(c[2]),Integer.parseInt(c[3]));if(!used.add(combo.source))throw new IllegalArgumentException("组合触发键重复");result.add(combo);if(result.size()>64)throw new IllegalArgumentException("组合规则过多");}return result;}
    static String serializeCombos(List<Combo> combos){StringBuilder b=new StringBuilder();for(Combo c:combos)b.append("C ").append(c.source).append(' ').append(c.mask).append(' ').append(c.hz).append('\n');return b.toString();}
    static boolean validDevice(String path){return path!=null&&path.matches("/dev/input/event[0-9]{1,3}");}
    static boolean needsActivityFocus(String window){return !window.contains("mCurrentFocus");}
    static String foregroundPackage(String text){if(text.contains("mCurrentFocus")){java.util.regex.Matcher focused=java.util.regex.Pattern.compile("mCurrentFocus[^\\r\\n]*? ([a-zA-Z][a-zA-Z0-9_.]*)/").matcher(text);return focused.find()?focused.group(1):null;}for(String field:new String[]{"topResumedActivity","mResumedActivity","mFocusedActivity"}){java.util.regex.Matcher m=java.util.regex.Pattern.compile(field+"[^\\r\\n]*? ([a-zA-Z][a-zA-Z0-9_.]*)/").matcher(text);if(m.find())return m.group(1);}return null;}
}
