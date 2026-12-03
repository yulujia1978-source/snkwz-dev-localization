package io.orbit.launcher;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
public class ThemeImportTest {
 static void eq(Object expected,Object actual){if(!Objects.equals(expected,actual))throw new AssertionError(expected+" != "+actual);}
 static final class Files implements ThemeImport.Source {final Map<String,byte[]> files=new LinkedHashMap<>();Files add(String path,String text){files.put(path,text.getBytes(StandardCharsets.UTF_8));return this;}public List<String> names(){return new ArrayList<>(files.keySet());}public byte[] read(String path,int max)throws IOException{byte[] data=files.get(path);if(data==null)throw new IOException("missing "+path);if(data.length>max)throw new IOException("too large");return data;}}
 interface Run {void run()throws Exception;}
 static void reject(Run run)throws Exception{try{run.run();throw new AssertionError("expected rejection");}catch(IOException expected){}}
 public static void main(String[] args)throws Exception{
  for(String id:SkinTheme.IDS){SkinTheme skin=SkinTheme.builtin(id);eq(skin.name,SkinTheme.decode(skin.encode()).name);eq(skin.bg,SkinTheme.decode(skin.encode()).bg);eq(0xffff3b30,skin.focus);}
  Files es=new Files().add("theme.xml","<theme><variables><ink>eeeeee</ink></variables><include>core/common.xml</include><view name='gamelist'><text name='game'><color>${ink}</color><fontSize>0.025</fontSize><fontPath>assets/font.ttf</fontPath></text><textlist name='gamelist'><backgroundColor>18222fff</backgroundColor><selectedColor>ff3b30ff</selectedColor></textlist><image name='background'><path>assets/bg.png</path></image></view></theme>")
   .add("core/common.xml","<theme><view name='system'><rectangle name='background'><color>102030ff</color></rectangle></view></theme>")
   .add("assets/bg.png","fixture image").add("assets/font.ttf","fixture font");
  SkinTheme skin=new ThemeImport(es).convert();eq(0xff102030,skin.bg);eq(0xffeeeeee,skin.text);eq(0xff18222f,skin.panel);eq("assets/bg.png",skin.background);eq("assets/font.ttf",skin.font);eq(0xffff3b30,skin.focus);eq(1f,skin.scale);
  Files qml=new Files().add("peg/theme.cfg","name: 中文天马皮肤\nauthor: fixture\n").add("peg/theme.qml","import QtQuick 2.0\nFocusScope { property color backgroundColor: '#121722'; property color textColor: '#fafafa'; property color accentColor: '#deaeff'; property color cardColor: '#202536'; property string backgroundSource: 'assets/bg.webp'; property string fontPath: 'font.ttf'; function ignored() { launchSomething(); } }")
   .add("peg/assets/bg.webp","fixture").add("peg/font.ttf","fixture");
  skin=new ThemeImport(qml).convert();eq("中文天马皮肤",skin.name);eq(0xff121722,skin.bg);eq(0xffdeaeff,skin.accent);eq("peg/assets/bg.webp",skin.background);eq("peg/font.ttf",skin.font);eq(true,skin.report.contains("不执行"));
  Files components=new Files().add("theme.cfg","name: component palette").add("theme.qml","FocusScope { ComponentPalette {} }").add("Palette.qml","QtObject { property color backgroundColor: '#04080c'; property color textColor: '#ffffff' }");eq(0xff04080c,new ThemeImport(components).convert().bg);
  eq(0x80112233,ThemeImport.color("11223380",true));eq(0x80112233,ThemeImport.color("#80112233",false));eq(null,ThemeImport.color("Qt.rgba(1,0,0,1)",false));
  eq("assets/font.ttf",ThemeImport.resolve("core/common.xml","../assets/font.ttf"));
  reject(()->ThemeImport.resolve("theme.xml","../../outside.png"));reject(()->ThemeImport.resolve("theme.xml","https://host/bg.png"));reject(()->ThemeImport.resolve("theme.xml","/system/font.ttf"));
  Files cycle=new Files().add("theme.xml","<theme><include>other.xml</include><text name='title'><color>ffffff</color></text></theme>").add("other.xml","<theme><include>theme.xml</include></theme>");eq(true,new ThemeImport(cycle).convert().report.contains("循环"));
  reject(()->new ThemeImport(new Files().add("theme.xml","<!DOCTYPE theme [<!ENTITY x SYSTEM 'file:///secret'>]><theme><text><color>&x;</color></text></theme>")).convert());
  reject(()->new ThemeImport(new Files().add("gamelist.xml","<gameList/>")).convert());reject(()->new ThemeImport(new Files().add("theme.cfg","name: missing qml")).convert());reject(()->new ThemeImport(new Files().add("theme.cfg","name: dynamic").add("theme.qml","FocusScope { property color backgroundColor: api.dynamicPalette }")).convert());
  reject(()->new ThemeImport(new Files().add("theme.xml","<theme><include>../outside.xml</include></theme>")).convert());
  SkinTheme invalid=new SkinTheme();invalid.background="../../elsewhere.png";reject(()->SkinTheme.decode(invalid.encode()));invalid.background="";invalid.columns=7;reject(()->SkinTheme.decode(invalid.encode()));
  Files missing=new Files().add("theme.xml","<theme><text name='title'><color>eeeeee</color><fontPath>missing.ttf</fontPath></text></theme>");eq(true,new ThemeImport(missing).convert().report.contains("资源未找到"));
  Files variant=new Files().add("theme.xml","<theme><include>variants/${variant}.xml</include><text><color>eeeeee</color></text></theme>");eq(true,new ThemeImport(variant).convert().report.contains("条件 include"));
  File zipFile=File.createTempFile("skin-fixture-",".zip");try{try(ZipOutputStream out=new ZipOutputStream(new FileOutputStream(zipFile))){out.putNextEntry(new ZipEntry("sample/theme.xml"));out.write("<theme><text><color>ffffff</color></text></theme>".getBytes(StandardCharsets.UTF_8));out.closeEntry();out.putNextEntry(new ZipEntry("__MACOSX/._theme.xml"));out.write(new byte[2]);out.closeEntry();}RomPreparation task=new RomPreparation();try(ThemeZipSource zip=new ThemeZipSource(zipFile,task)){eq(1,zip.names().size());eq("ES 静态转换",new ThemeImport(zip).convert().source);reject(()->zip.read("sample/theme.xml",4));task.cancel("cancelled");reject(()->zip.read("sample/theme.xml",512));}
  try(ZipOutputStream out=new ZipOutputStream(new FileOutputStream(zipFile))){out.putNextEntry(new ZipEntry("../theme.xml"));out.write(new byte[]{1});out.closeEntry();}reject(()->new ThemeZipSource(zipFile,new RomPreparation()));
  try(ZipOutputStream out=new ZipOutputStream(new FileOutputStream(zipFile))){for(String path:new String[]{"theme.xml","./theme.xml"}){out.putNextEntry(new ZipEntry(path));out.write(new byte[]{1});out.closeEntry();}}reject(()->new ThemeZipSource(zipFile,new RomPreparation()));
  }finally{zipFile.delete();}
  System.out.println("Theme import PASS: four usable palettes, ES include/variables/colors/font/background, Pegasus static properties/components/name/assets, color conventions, bounded resources, cycle handling, malformed/dynamic rejection, XXE and path isolation. Native Android import/render not tested.");
 }
}
