package io.orbit.launcher;
import java.io.*;
import java.util.*;

/** Java/SAF compatibility for Pegasus' documented artwork layouts and metadata asset fields. */
final class PegasusMedia {
    static boolean metadata(String name){String n=CoverMatcher.key(name);return n.equals("metadata.txt")||n.equals("metadata.pegasus.txt")||n.endsWith(".metadata.txt")||n.endsWith(".metadata.pegasus.txt");}
    static int role(String value){String s=CoverMatcher.key(value).replace("_","").replace("-","");if(Arrays.asList("boxfront","boxart2d","box2dfront","supporttexture","box3d").contains(s))return 100;if(Arrays.asList("boxfull","box","boxtexture").contains(s))return 90;if(Arrays.asList("poster","flyer").contains(s))return 80;if(Arrays.asList("cartridge","cart","disc","support").contains(s))return 70;if(Arrays.asList("steamgrid","tile").contains(s))return 60;if(s.matches("screenshot[0-9]*"))return 50;if(Arrays.asList("titlescreen","screenshottitle").contains(s))return 40;if(Arrays.asList("logo","wheel","wheelcarbon","wheelsteel").contains(s))return 30;if(Arrays.asList("marquee","screenmarquee","screenmarqueesmall").contains(s))return 20;if(Arrays.asList("background","fanart").contains(s))return 10;return 0;}
    static Set<String> imageKeys(RomScanEngine.Entry image){
        Set<String> names=CoverMatcher.aliases(image.name,true);if(role(CoverMatcher.stem(image.name))==0)return names;
        String folder=CoverMatcher.parent(image.path);String leaf=folder.substring(folder.lastIndexOf('/')+1);boolean media=false;for(String part:CoverMatcher.key(folder).split("/"))if(Arrays.asList("media",".media","skraper").contains(part))media=true;
        if(media&&!CoverMatcher.MEDIA.contains(CoverMatcher.key(leaf))){names.clear();names.add(CoverMatcher.key(leaf));}
        return names;
    }
    static boolean numberedPair(RomScanEngine.Entry a,RomScanEngine.Entry b){return CoverMatcher.parent(a.path).equals(CoverMatcher.parent(b.path))&&CoverMatcher.stem(a.name).matches("screenshot[0-9]+")&&CoverMatcher.stem(b.name).matches("screenshot[0-9]+");}
    static boolean chineseTitle(String value){return value!=null&&!value.trim().isEmpty()&&value.codePoints().anyMatch(c->Character.UnicodeScript.of(c)==Character.UnicodeScript.HAN);}
    static String displayName(String original,String localized){return chineseTitle(localized)?localized:original;}
    static class Asset {String path;int rank;Asset(String p,int r){path=p;rank=r;}}
    static class Game {String title;List<String> files=new ArrayList<>();List<Asset> assets=new ArrayList<>();List<Asset> defaults;}
    static class Document {RomScanEngine.Entry entry;List<Game> games=new ArrayList<>();List<Asset> defaults=new ArrayList<>();}
    static Document parse(RomScanEngine.Entry entry,byte[] bytes,RomScanEngine.Control control)throws IOException{
        Document doc=new Document();doc.entry=entry;Game game=null;List<Asset> defaults=new ArrayList<>();String field=null;int lineNumber=0;
        for(String line:RomReferences.decode(bytes).split("\\r?\\n")){control.checkpoint();lineNumber++;if(line.length()>65536)throw new IOException("Pegasus 字段过长，行 "+lineNumber);String trimmed=line.trim();if(trimmed.isEmpty()||trimmed.startsWith("#"))continue;
            String value;boolean continued=Character.isWhitespace(line.charAt(0));if(!continued){int colon=trimmed.indexOf(':');if(colon<=0){field=null;continue;}field=CoverMatcher.key(trimmed.substring(0,colon).trim());value=trimmed.substring(colon+1).trim();}else{if(field==null)continue;value=trimmed;}
            if(!continued&&field.equals("collection")){game=null;defaults=new ArrayList<>();continue;}
            if(!continued&&field.equals("game")){game=new Game();game.title=value;game.defaults=defaults;doc.games.add(game);continue;}
            if(value.isEmpty())continue;
            if(game!=null&&(field.equals("file")||field.equals("files")))game.files.add(value);
            else if(field.startsWith("assets.")||field.startsWith("asset.")){int rank=role(field.substring(field.indexOf('.')+1));if(rank>0){Asset asset=new Asset(value,rank);if(game==null){defaults.add(asset);doc.defaults.add(asset);}else game.assets.add(asset);}}
            // Launch commands and other app configuration are deliberately not interpreted.
        }
        return doc;
    }
    static Map<String,RomScanEngine.Entry> bind(List<RomScanEngine.Result> games,List<RomScanEngine.Entry> images,Collection<Document> documents,RomScanEngine.Control control,CoverMatcher.Diagnostic log)throws IOException{
        if(documents.isEmpty())return Collections.emptyMap();
        List<RomScanEngine.Entry> files=new ArrayList<>();Map<String,RomScanEngine.Result> byUri=new HashMap<>();for(RomScanEngine.Result game:games){files.add(game.entry);byUri.put(game.entry.uri,game);}MediaPathIndex roms=new MediaPathIndex(files,control),art=new MediaPathIndex(images,control);Map<String,RomScanEngine.Entry> bindings=new HashMap<>();Map<String,Set<String>> titles=new HashMap<>(),english=new HashMap<>();boolean hasReadPermission=images.stream().anyMatch(i->i.readable);
        for(Document doc:documents)for(Game declared:doc.games){control.checkpoint();List<Asset> candidates=new ArrayList<>(declared.assets);candidates.sort((a,b)->Integer.compare(b.rank,a.rank));List<Asset> defaults=new ArrayList<>(declared.defaults);defaults.sort((a,b)->Integer.compare(b.rank,a.rank));candidates.addAll(defaults);
            RomScanEngine.Entry cover=null;for(Asset asset:candidates){cover=art.unique(art.resolve(doc.entry,asset.path));if(cover!=null)break;}
            for(String path:declared.files){control.checkpoint();List<RomScanEngine.Entry> targets=roms.resolve(doc.entry,path);if(roms.unique(targets)==null)continue;for(RomScanEngine.Entry target:targets){RomScanEngine.Result game=byUri.get(target.uri);if(game==null)continue;if(declared.title!=null&&!declared.title.isEmpty())game.coverTitles.add(declared.title);if(chineseTitle(declared.title))titles.computeIfAbsent(target.uri,k->new LinkedHashSet<>()).add(declared.title.trim());if(declared.title!=null&&!declared.title.trim().isEmpty()&&!chineseTitle(declared.title))english.computeIfAbsent(target.uri,k->new LinkedHashSet<>()).add(declared.title.trim());if(cover!=null)bindings.put(target.uri,cover);else if(!candidates.isEmpty()&&log!=null)log.failed(game,"Pegasus 配置封面未找到、无授权或路径不唯一："+doc.entry.path,control.coverDirectories,hasReadPermission);}}
        }
        for(RomScanEngine.Result game:games){control.checkpoint();Set<String> names=titles.get(game.entry.uri);game.metadataTitle=names!=null&&names.size()==1?names.iterator().next():null;Set<String> en=english.get(game.entry.uri);game.metadataEnglishTitle=en!=null&&en.size()==1?en.iterator().next():null;}
        return bindings;
    }
}
