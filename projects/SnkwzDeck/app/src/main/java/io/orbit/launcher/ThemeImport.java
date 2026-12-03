package io.orbit.launcher;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import javax.xml.parsers.*;
import org.w3c.dom.*;
/** Static subset converter for ES XML and Pegasus QML. No script or launcher commands. */
final class ThemeImport {
 interface Source {List<String> names();byte[] read(String path,int max)throws IOException;}
 final Source files;final SkinTheme skin=new SkinTheme();final Set<String> visited=new HashSet<>();final Map<String,String> vars=new HashMap<>();int colors,documents;final List<String> notes=new ArrayList<>();
 ThemeImport(Source source){files=source;}
 SkinTheme convert()throws IOException{
  String entry=find("theme.xml");String cfg=find("theme.cfg");
  if(entry!=null){skin.source="ES 静态转换";skin.name="ES · "+label(entry);xml(entry,0);notes.add("已转换静态配色/字体/背景；布局、视频、动画、条件变体采用前端原生界面。");}
  else if(cfg!=null){skin.source="天马静态转换";skin.name="天马 · "+label(cfg);for(String line:text(cfg).split("\\R"))if(line.trim().startsWith("name:"))skin.name=line.substring(line.indexOf(':')+1).trim();String qml=resolve(cfg,"theme.qml");if(!files.names().contains(qml))throw new IOException("天马皮肤缺少 theme.qml");qml(qml);if(colors==0)for(String component:files.names())if(component.endsWith(".qml")&&!component.equals(qml)&&component.startsWith(cfg.contains("/")?cfg.substring(0,cfg.lastIndexOf('/')+1):"")){qml(component);if(colors>0)break;}notes.add("仅转换 QML 静态属性；QML/JavaScript 不执行，原布局和动画不能原样运行。");}
  else throw new IOException("目录中没有 theme.xml 或 theme.cfg，无法识别 ES/天马皮肤");
  if(colors==0)throw new IOException("主题中未找到可转换的静态颜色；动态 QML/复杂 XML 需要专门适配");
  skin.validate();skin.report="转换来源："+skin.source+"\n读取配置 "+documents+" 个 · 静态颜色 "+colors+" 项\n"+String.join("\n",notes);skin.validate();return skin;
 }
 String find(String name){return files.names().stream().filter(p->p.equals(name)||p.endsWith("/"+name)).sorted(Comparator.comparingInt(String::length).thenComparing(p->p)).findFirst().orElse(null);}
 static String label(String path){int end=path.lastIndexOf('/');if(end<0)return "导入皮肤";String dir=path.substring(0,end);return dir.substring(dir.lastIndexOf('/')+1);}
 String text(String path)throws IOException{if(++documents>128)throw new IOException("主题配置文件超过 128 个");return new String(files.read(path,512*1024),StandardCharsets.UTF_8).replace("\ufeff","");}
 static String resolve(String from,String value)throws IOException{if(value.length()>2048)throw new IOException("资源路径过长");value=value.trim().replace('\\','/');if(value.isEmpty()||value.startsWith("/")||value.contains(":")||value.indexOf('\0')>=0||value.contains("${"))throw new IOException("不支持的资源路径："+value);int slash=from.lastIndexOf('/');String joined=(slash<0?"":from.substring(0,slash+1))+value;ArrayDeque<String> parts=new ArrayDeque<>();for(String part:joined.split("/")){if(part.equals("..")){if(parts.isEmpty())throw new IOException("资源路径越出主题目录");parts.removeLast();}else if(!part.equals(".")&&!part.isEmpty())parts.add(part);}return String.join("/",parts);}
 String expand(String value){for(int i=0;i<8;i++){String old=value;for(Map.Entry<String,String> e:vars.entrySet())value=value.replace("${"+e.getKey()+"}",e.getValue());if(value.equals(old))break;}return value;}
 void resource(String from,String value,boolean font){try{String path=resolve(from,expand(value));String ext=path.substring(path.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);if(!(font?Arrays.asList("ttf","otf"):Arrays.asList("png","jpg","jpeg","webp")).contains(ext)){notes.add("跳过不支持的资源："+path);return;}if(!files.names().contains(path)){notes.add("资源未找到："+path);return;}if(font)skin.font=path;else skin.background=path;}catch(IOException e){notes.add(e.getMessage());}}
 static Integer color(String value,boolean es){String s=value.trim();Map<String,String> named=new HashMap<>();named.put("black","000000");named.put("white","ffffff");named.put("red","ff0000");named.put("blue","0000ff");if(named.containsKey(s.toLowerCase(Locale.ROOT)))s=named.get(s.toLowerCase(Locale.ROOT));if(s.startsWith("#"))s=s.substring(1);try{if(s.matches("[0-9a-fA-F]{6}"))return (int)(0xff000000L|Long.parseLong(s,16));if(s.matches("[0-9a-fA-F]{8}")){long n=Long.parseLong(s,16);return es?(int)((n>>>8)|((n&255)<<24)):(int)n;}}catch(NumberFormatException ignored){}return null;}
 void palette(String key,String value,boolean es){Integer c=color(expand(value),es);if(c!=null){skin.set(key,c);colors++;}}
 void xml(String path,int depth)throws IOException{if(depth>12)throw new IOException("主题 include 层级超过 12");if(!visited.add(path)){notes.add("重复/循环 include 已跳过："+path);return;}String content=text(path);if(Pattern.compile("<!DOCTYPE|<!ENTITY",Pattern.CASE_INSENSITIVE).matcher(content).find())throw new IOException("主题 XML 不支持 DTD/实体");try{
  DocumentBuilderFactory f=DocumentBuilderFactory.newInstance();f.setExpandEntityReferences(false);for(String feature:new String[]{"http://apache.org/xml/features/disallow-doctype-decl","http://xml.org/sax/features/external-general-entities","http://xml.org/sax/features/external-parameter-entities"})try{f.setFeature(feature,feature.contains("disallow"));}catch(ParserConfigurationException ignored){}DocumentBuilder builder=f.newDocumentBuilder();builder.setEntityResolver((publicId,systemId)->new org.xml.sax.InputSource(new StringReader("")));Document doc=builder.parse(new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)));if(!doc.getDocumentElement().getTagName().equals("theme"))throw new IOException("不是 ES theme XML");
  NodeList variableNodes=doc.getElementsByTagName("variables");for(int i=0;i<variableNodes.getLength();i++)for(Node n=variableNodes.item(i).getFirstChild();n!=null;n=n.getNextSibling())if(n instanceof Element)vars.put(n.getNodeName(),n.getTextContent().trim());
  NodeList includes=doc.getElementsByTagName("include");for(int i=0;i<includes.getLength();i++){String raw=expand(includes.item(i).getTextContent());try{String include=resolve(path,raw);if(files.names().contains(include))xml(include,depth+1);else notes.add("include 未找到："+include);}catch(IOException e){if(raw.contains("${")){notes.add("条件 include 未转换："+raw);}else throw e;}}
  NodeList all=doc.getElementsByTagName("*");for(int i=0;i<all.getLength();i++){Element element=(Element)all.item(i);if(!(element.getParentNode() instanceof Element))continue;Element parent=(Element)element.getParentNode();String tag=element.getTagName(),name=parent.getAttribute("name").toLowerCase(Locale.ROOT),kind=parent.getTagName(),value=element.getTextContent().trim();boolean background=name.contains("background"),panel=kind.equals("textlist")||kind.equals("grid");
   if(tag.equals("backgroundColor"))palette(panel?"panel":"bg",value,true);
   else if(tag.equals("color")||tag.equals("primaryColor")||tag.equals("textColor"))palette(background?"bg":"text",value,true);
   else if(tag.equals("selectedColor")||tag.equals("selectorColor"))palette("focus",value,true);
   else if(tag.equals("path")&&background)resource(path,value,false);
   else if(tag.equals("fontPath"))resource(path,value,true);
   else if(tag.equals("fontSize"))try{float size=Float.parseFloat(expand(value));if(size>0)skin.scale=Math.max(.75f,Math.min(1.5f,size<1?size*720/18:size/18));}catch(NumberFormatException ignored){}
  }
 }catch(IOException e){throw e;}catch(Exception e){throw new IOException("主题 XML 解析失败："+e.getMessage(),e);}}
 void qml(String path)throws IOException{String data=text(path).replaceAll("(?s)/\\*.*?\\*/","").replaceAll("(?m)//[^\\r\\n]*","");Matcher m=Pattern.compile("(?:property\\s+(?:color|string)\\s+)?([A-Za-z_][A-Za-z0-9_]*)\\s*:\\s*[\"'](#[0-9a-fA-F]{6,8}|black|white|red|blue)[\"']").matcher(data);while(m.find()){String key=m.group(1).toLowerCase(Locale.ROOT);if(key.contains("background"))palette("bg",m.group(2),false);else if(key.contains("panel")||key.contains("card"))palette("panel",m.group(2),false);else if(key.contains("accent")||key.contains("highlight"))palette("accent",m.group(2),false);else if(key.contains("focus")||key.contains("select"))palette("focus",m.group(2),false);else if(key.contains("muted")||key.contains("secondary"))palette("muted",m.group(2),false);else if(key.contains("text")||key.contains("foreground"))palette("text",m.group(2),false);else if(key.equals("color")&&colors==0)palette("bg",m.group(2),false);}
  Matcher font=Pattern.compile("(?:source|fontPath)\\s*:\\s*[\"']([^\"']+\\.(?:ttf|otf))[\"']",Pattern.CASE_INSENSITIVE).matcher(data);if(font.find())resource(path,font.group(1),true);
  Matcher image=Pattern.compile("(?:backgroundSource|backgroundImage)\\s*:\\s*[\"']([^\"']+)[\"']").matcher(data);if(image.find())resource(path,image.group(1),false);
 }
}
