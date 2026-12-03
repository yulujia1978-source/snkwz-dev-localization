package io.orbit.launcher;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.xml.parsers.*;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;

/** Metadata-only index. A short-name match does not validate the ROM set. */
final class RomDatabase {
    static final class Match {final String platform,title,source,parent;final List<String> disks;Match(String p,String t,String s){this(p,t,s,"",Collections.emptyList());}Match(String p,String t,String s,String parent,List<String> disks){platform=p;title=t;source=s;this.parent=parent;this.disks=disks;}}
    interface Checkpoint {void check()throws IOException;}
    Checkpoint checkpoint=()->{};
    final RomCloneIndex clones=new RomCloneIndex();
    final ArcadeSupport support=new ArcadeSupport();
    final Map<String,List<Match>> names=new HashMap<>();
    final Map<String,List<Match>> checksums=new HashMap<>();final Set<Long> checksumSizes=new HashSet<>();
    void addChecksum(String crc,long size,Match match){String key=crc.toLowerCase(Locale.ROOT)+":"+size;checksums.computeIfAbsent(key,k->new ArrayList<>()).add(0,match);checksumSizes.add(size);}
    Match checksum(String crc,long size,String hint){List<Match> matches=checksums.get(crc.toLowerCase(Locale.ROOT)+":"+size);if(matches==null)return null;Match found=null;for(Match m:matches){if(hint!=null&&m.platform.equals(hint))return m;if(found!=null&&!found.platform.equals(m.platform))return null;found=m;}return found;}
    void add(String name,Match match){names.computeIfAbsent(base(name),key->new ArrayList<>()).add(0,match);}
    static String base(String name){name=name.replace('\\','/');name=name.substring(name.lastIndexOf('/')+1);int dot=name.lastIndexOf('.');return (dot>0?name.substring(0,dot):name).toLowerCase(Locale.ROOT);}
    void tsv(InputStream stream,String source)throws IOException{try(BufferedReader reader=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null){checkpoint.check();String[] parts=line.split("\t",-1);if(parts.length>=3)add(parts[0],new Match(parts[2],parts[1],source,parts.length>3?parts[3]:"",parts.length>4&&!parts[4].isEmpty()?Arrays.asList(parts[4].split(",")):Collections.emptyList()));}}}
    Match match(String name,String hint){List<Match> matches=names.get(base(name));if(matches==null)return null;
        if(hint!=null)for(Match match:matches)if(hint.equals(match.platform)||((hint.equals("FBNeo")||hint.equals("街机"))&&!match.platform.equals("MAME")&&PlatformCatalog.arcade(match.platform)))return match;
        // Arcade preference applies only after a genuine DAT short-name match.
        Match result=null;for(Match match:matches){if(match.platform.equals("MAME")){if(result==null)result=match;}else if(result==null||result.platform.equals("MAME"))result=match;else if(!result.platform.equals(match.platform))return null;}return result;
    }
    void xml(InputStream input,String platform,String source)throws IOException {
        try{
            SAXParserFactory factory=SAXParserFactory.newInstance();factory.setNamespaceAware(false);try{factory.setFeature(javax.xml.XMLConstants.FEATURE_SECURE_PROCESSING,true);}catch(Exception ignored){}
            for(String feature:new String[]{"http://xml.org/sax/features/external-general-entities","http://xml.org/sax/features/external-parameter-entities","http://apache.org/xml/features/nonvalidating/load-external-dtd"})try{factory.setFeature(feature,false);}catch(Exception ignored){}
            DefaultHandler handler=new DefaultHandler(){String name,title,tag,parent,supportReason;boolean playable;List<String> disks=new ArrayList<>();StringBuilder text=new StringBuilder();List<String> roms=new ArrayList<>(),crcs=new ArrayList<>();List<Long> sizes=new ArrayList<>();int entries;
                public InputSource resolveEntity(String publicId,String systemId){return new InputSource(new StringReader(""));}
                public void startElement(String uri,String local,String q,Attributes a)throws SAXException{try{checkpoint.check();}catch(IOException e){throw new SAXException(e);}tag=q;text.setLength(0);if(q.equals("game")||q.equals("machine")){name=a.getValue("name");title=name;parent=a.getValue("romof");clones.add(name,platform,a.getValue("cloneof"));roms.clear();crcs.clear();sizes.clear();disks.clear();boolean bios=Arrays.asList("yes","1").contains(a.getValue("isbios")),device=Arrays.asList("yes","1").contains(a.getValue("isdevice"));playable=!Arrays.asList("no","0").contains(a.getValue("runnable"))&&!bios&&!device;supportReason=bios?"BIOS 支持包":device?"设备支持包":"不可独立运行的支持包";}if(q.equals("disk")&&name!=null&&a.getValue("name")!=null)disks.add(a.getValue("name"));if(q.equals("rom")&&name!=null&&a.getValue("name")!=null){roms.add(a.getValue("name"));String crc=a.getValue("crc"),size=a.getValue("size");if(crc!=null&&crc.matches("(?i)[a-f0-9]{8}")&&size!=null)try{long bytes=Long.parseLong(size);if(bytes>=0){crcs.add(crc);sizes.add(bytes);}}catch(NumberFormatException ignored){}}}
                public void characters(char[] c,int start,int length)throws SAXException{if(text.length()+length>65536)throw new SAXException("DAT 字段过大");text.append(c,start,length);}
                public void endElement(String uri,String local,String q)throws SAXException{if(q.equals("description"))title=text.toString();if((q.equals("game")||q.equals("machine"))&&name!=null){if(++entries>500000)throw new SAXException("DAT 条目超过 500000");if(!playable&&PlatformCatalog.arcade(platform))support.add(name,platform,supportReason);if(playable){Match match=new Match(platform,title,source,parent==null?"":parent,new ArrayList<>(disks));add(name,match);if(!PlatformCatalog.arcade(platform)){for(String rom:roms)add(rom,match);for(int i=0;i<crcs.size();i++)addChecksum(crcs.get(i),sizes.get(i),match);}}name=null;}}
            };
            SAXParser parser=factory.newSAXParser();parser.parse(input,handler);
        }catch(Exception e){throw new IOException("DAT 读取失败（仅支持 XML DAT）："+e.getMessage(),e);}
    }
}
