package io.orbit.launcher;

import java.io.*;
import java.text.Normalizer;
import java.util.*;
import javax.xml.parsers.*;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;

/** Resolves artwork to enumerated documents, never converts a SAF URI to a guessed path. */
final class CoverMatcher {
    static boolean image(String name){return Arrays.asList("png","jpg","jpeg","webp","bmp","gif","apng").contains(RomReferences.extension(name));}
    static String key(String name){return Normalizer.normalize(name,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);}
    static String stem(String name){int dot=name.lastIndexOf('.');return key(dot<0?name:name.substring(0,dot));}
    static String parent(String path){int slash=path.lastIndexOf('/');return slash<0?"":path.substring(0,slash);}
    static String imageName(String name){return stem(name).replaceFirst("(?:[-_ ](?:image|cover|boxart|boxfront|box2d|box3d|mix|miximage|thumb|thumbnail|screenshot|screen|title|marquee))$","");}
    static Set<String> aliases(String name,boolean artwork){
        String full=artwork?imageName(name):key(name);Set<String> result=new LinkedHashSet<>();result.add(full);result.add(stem(name));
        // Scrapers may keep the ROM extension: Game.gba.png, Game.zip-image.jpg.
        if(PlatformCatalog.accepts(full,"AUTO")){String base=stem(full);result.add(base);if(RomReferences.extension(full).equals("gz")&&PlatformCatalog.accepts(base,"AUTO"))result.add(stem(base));}
        return result;
    }
    static final Set<String> MEDIA=new HashSet<>(Arrays.asList("media",".media","skraper","box2dfront","supporttexture","boxtexture","support","wheel","wheelcarbon","wheelsteel","screenshottitle","steamgrid","fanart","images","imgs","img","covers","cover","boxart","boxfront","box2d","box3d","miximages","mix","screenshots","screenshot","screen","titles","marquees","thumbnails","downloaded_images"));
    static String scope(String path){String[] parts=key(parent(path)).split("/");for(int i=0;i<parts.length;i++)if(MEDIA.contains(parts[i]))return String.join("/",Arrays.copyOf(parts,i));return key(parent(path));}
    static int score(RomScanEngine.Result game,RomScanEngine.Entry art){
        String folder=key(parent(game.entry.path)),base=scope(art.path);
        if(folder.equals(base))return 100+kind(art.path);
        // Shared media/<platform>/ folders are accepted only when their platform agrees.
        if(folder.startsWith(base+"/")){
            String hint=PlatformCatalog.folder(parent(art.path));
            if(hint!=null&&!hint.equals(game.platform))return -1;
            return (hint==null?10:50)+kind(art.path);
        }
        return -1;
    }
    static int kind(String path){String p=key(path);int role=PegasusMedia.role(stem(path.substring(path.lastIndexOf('/')+1)));if(role>0)return role/10;if(p.matches(".*(?:boxart|boxfront|box2dfront|supporttexture|box2d|covers?|[-_]cover)(?:/|\\.).*"))return 9;if(p.contains("box3d"))return 8;if(p.matches(".*(?:miximages?|[-_]mix)(?:/|\\.).*"))return 7;if(p.matches(".*(?:marquees?|[-_]marquee)(?:/|\\.).*"))return 0;if(p.matches(".*(?:titles?|[-_]title)(?:/|\\.).*"))return 1;if(p.matches(".*(?:thumbnails?|[-_]thumb)(?:/|\\.).*"))return 2;if(p.matches(".*(?:screenshots?|screen)(?:/|\\.).*"))return 3;if(p.matches(".*(?:images?|imgs?|[-_]image)(?:/|\\.).*"))return 6;return 4;}
    static boolean mediaDirectory(String path){for(String part:key(path).split("/"))if(MEDIA.contains(part))return true;return false;}
    static final class Batch {
        boolean defer;final Map<String,RomScanEngine.Entry> images=new LinkedHashMap<>();final Map<String,String> explicit=new HashMap<>();final Map<String,PegasusMedia.Document> metadata=new LinkedHashMap<>(),gamelists=new LinkedHashMap<>();
        Collection<PegasusMedia.Document> titleDocuments(){List<PegasusMedia.Document> all=new ArrayList<>(metadata.values());all.addAll(gamelists.values());return all;}
        void add(List<RomScanEngine.Entry> entries,Map<String,String> mappings){for(RomScanEngine.Entry entry:entries)images.put(entry.uri,entry);explicit.putAll(mappings);}
    }
    interface Diagnostic {void failed(RomScanEngine.Result game,String reason,Set<String> directories,boolean permission);}
    static String origin(RomScanEngine.Entry entry){String hint=PlatformCatalog.folder(parent(entry.path));return hint==null?entry.sourcePlatform:hint;}
    static boolean sameFolder(RomScanEngine.Entry game,RomScanEngine.Entry art){if(game.tree!=null&&art.tree!=null&&game.parent!=null&&art.parent!=null)return game.parent.equals(art.parent);return key(parent(game.path)).equals(key(parent(art.path)));}
    static int arcadeScore(RomScanEngine.Result game,RomScanEngine.Entry art){
        if(!art.readable)return -1;String own=origin(game.entry);if(own==null)own=game.platform;String target=origin(art);
        if(target!=null&&!LibraryPlatforms.fbneo(target))return -1;
        if(sameFolder(game.entry,art))return 11000+kind(art.path);
        boolean imgs=false;for(String part:key(parent(art.path)).split("/"))if(part.equals("imgs")||part.equals("img"))imgs=true;
        if(own.equals(target))return (imgs?10000:9000)+kind(art.path);
        if(target!=null)return (imgs?8000:7000)+kind(art.path);
        if(mediaDirectory(art.path))return 6000+kind(art.path);
        return -1;
    }
    static final class Pick {RomScanEngine.Entry art;boolean tie;int score=-1;}
    static Pick pick(RomScanEngine.Result game,Collection<String> keys,Map<String,List<RomScanEngine.Entry>> names,boolean arcade){
        Set<RomScanEngine.Entry> candidates=new LinkedHashSet<>();for(String key:keys){List<RomScanEngine.Entry> found=names.get(key);if(found!=null)candidates.addAll(found);}
        Pick pick=new Pick();for(RomScanEngine.Entry candidate:candidates){if(!candidate.readable)continue;int value=arcade?arcadeScore(game,candidate):score(game,candidate);if(value<0)continue;if(!arcade&&imageName(candidate.name).equals(stem(game.entry.name)))value+=20;if(value>pick.score){pick.score=value;pick.art=candidate;pick.tie=false;}else if(value==pick.score&&pick.art!=candidate&&!MediaPathIndex.same(pick.art,candidate)){if(PegasusMedia.numberedPair(pick.art,candidate)){if(candidate.name.compareToIgnoreCase(pick.art.name)<0)pick.art=candidate;}else pick.tie=true;}}return pick;
    }
    static void assign(List<RomScanEngine.Result> games,List<RomScanEngine.Entry> images,Map<String,String> explicit,RomScanEngine.Control control)throws IOException{assign(games,images,explicit,control,null,null);}
    static void assign(List<RomScanEngine.Result> games,List<RomScanEngine.Entry> images,Map<String,String> explicit,RomScanEngine.Control control,ArcadeCoverAliases aliases,Diagnostic log)throws IOException{assign(games,images,explicit,control,aliases,log,Collections.emptyMap());}
    static void assign(List<RomScanEngine.Result> games,List<RomScanEngine.Entry> images,Map<String,String> explicit,RomScanEngine.Control control,ArcadeCoverAliases aliases,Diagnostic log,Map<String,RomScanEngine.Entry> configured)throws IOException{
        Map<String,List<RomScanEngine.Entry>> names=new HashMap<>();Map<String,RomScanEngine.Entry> paths=new HashMap<>();Set<String> ambiguous=new HashSet<>();Set<String> directories=new LinkedHashSet<>(control.coverDirectories);
        for(RomScanEngine.Entry image:images){control.checkpoint();if(ScanFilePolicy.ignored(image.name)||ScanFilePolicy.ignoredPath(image.path))continue;directories.add(parent(image.path));for(String name:PegasusMedia.imageKeys(image))names.computeIfAbsent(name,k->new ArrayList<>()).add(image);String path=key(image.path);RomScanEngine.Entry prior=paths.put(path,image);if(prior!=null&&!MediaPathIndex.same(prior,image))ambiguous.add(path);}
        boolean hasPermission=images.stream().anyMatch(i->i.readable);
        Map<RomScanEngine.Result,RomScanEngine.Entry> choices=new IdentityHashMap<>();Set<RomScanEngine.Result> mapped=Collections.newSetFromMap(new IdentityHashMap<>());
        for(RomScanEngine.Result game:games){
            control.checkpoint();game.coverUri=null;game.coverStamp=null;game.coverReason=null;boolean arcade=LibraryPlatforms.fbneo(game.platform);
            RomScanEngine.Entry manual=configured.get(game.entry.uri);if(manual!=null&&manual.readable){choices.put(game,manual);mapped.add(game);continue;}
            String path=explicit.get(key(game.entry.path));RomScanEngine.Entry specified=path==null||ambiguous.contains(path)?null:paths.get(path);
            if(!arcade&&specified!=null&&specified.readable){choices.put(game,specified);mapped.add(game);continue;}
            Pick best=pick(game,aliases(game.entry.name,false),names,arcade);
            if(best.art==null&&arcade&&aliases!=null){
                // Parent ROM alias has priority over other clone aliases.
                for(String alias:aliases.names(game.entry.name)){best=pick(game,Collections.singleton(key(alias)),names,true);if(best.art!=null)break;}
            }
            if(best.art==null){Set<String> titles=new LinkedHashSet<>();if(game.title!=null)titles.add(key(game.title));if(game.displayTitle!=null)titles.add(key(game.displayTitle));for(String title:game.coverTitles)if(title!=null)titles.add(key(title));if(arcade&&aliases!=null){String title=aliases.title(game.entry.name);if(title!=null)titles.add(key(title));}best=pick(game,titles,names,arcade);}
            if(best.art!=null&&!best.tie)choices.put(game,best.art);
            else if(best.art==null&&specified!=null&&specified.readable){choices.put(game,specified);mapped.add(game);}
            else game.coverReason=best.tie?"同优先级同名图片冲突":images.isEmpty()?"授权范围内没有图片":!hasPermission?"封面目录无读取授权":"没有匹配的 ROM 短名称、数据库别名或游戏标题，或图片属于其它平台";
        }
        // Non-arcade shared names remain conservative; arcade parent/clone covers may be reused.
        Map<String,RomScanEngine.Result> owners=new HashMap<>();Set<String> conflicts=new HashSet<>();
        for(Map.Entry<RomScanEngine.Result,RomScanEngine.Entry> choice:choices.entrySet())if(!mapped.contains(choice.getKey())){RomScanEngine.Result game=choice.getKey(),prior=owners.put(choice.getValue().uri,game);if(prior!=null&&!key(parent(prior.entry.path)).equals(key(parent(game.entry.path)))&&!(LibraryPlatforms.fbneo(prior.platform)&&LibraryPlatforms.fbneo(game.platform)))conflicts.add(choice.getValue().uri);}
        for(Map.Entry<RomScanEngine.Result,RomScanEngine.Entry> choice:choices.entrySet())if(mapped.contains(choice.getKey())||!conflicts.contains(choice.getValue().uri)){RomScanEngine.Result game=choice.getKey();RomScanEngine.Entry art=choice.getValue();game.coverUri=art.uri;game.coverStamp=art.modified+":"+art.size;game.coverReason=null;}else choice.getKey().coverReason="跨平台同名图片冲突";
        if(log!=null){boolean permission=hasPermission;for(RomScanEngine.Result game:games){control.checkpoint();if(game.coverUri==null&&!game.hidden)log.failed(game,game.coverReason==null?"未匹配":game.coverReason,directories,permission);}}
    }
    static Map<String,String> gamelist(RomScanEngine.Entry xml,byte[] bytes,RomScanEngine.Control control)throws IOException{
        Map<String,String> mappings=new HashMap<>();String base=parent(xml.path)+"/";
        try{
            SAXParserFactory factory=SAXParserFactory.newInstance();factory.setNamespaceAware(false);
            try{factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);}catch(Exception ignored){}
            for(String feature:Arrays.asList("http://xml.org/sax/features/external-general-entities","http://xml.org/sax/features/external-parameter-entities","http://apache.org/xml/features/nonvalidating/load-external-dtd"))try{factory.setFeature(feature,false);}catch(Exception ignored){}
            DefaultHandler handler=new DefaultHandler(){String tag,path,art;int priority;StringBuilder text=new StringBuilder();boolean game;
                public InputSource resolveEntity(String p,String s){return new InputSource(new StringReader(""));}
                public void startElement(String u,String l,String q,Attributes a)throws SAXException{try{control.checkpoint();}catch(IOException e){throw new SAXException(e);}tag=q;text.setLength(0);if(q.equals("game")){game=true;path=art=null;priority=0;}}
                public void characters(char[] b,int s,int n)throws SAXException{if(text.length()+n>65536)throw new SAXException("封面字段过长");text.append(b,s,n);}
                public void endElement(String u,String l,String q)throws SAXException{if(!game)return;String value=text.toString().trim();if(q.equals("path"))path=value;int rank=q.equals("image")?3:q.equals("thumbnail")?1:q.equals("boxart")?4:0;if(rank>priority&&!value.isEmpty()){art=value;priority=rank;}if(q.equals("game")){game=false;if(path!=null&&art!=null)try{String rom=RomReferences.relative(base+path),cover=RomReferences.relative(base+art);String root=xml.path.substring(0,xml.path.indexOf('/'))+"/";if(rom.startsWith(root)&&cover.startsWith(root))mappings.put(key(rom),key(cover));}catch(IOException ignored){}}}
            };
            factory.newSAXParser().parse(new ByteArrayInputStream(bytes),handler);return mappings;
        }catch(Exception e){control.io.check();throw new IOException("无法读取封面清单 "+xml.path+"："+e.getMessage(),e);}
    }
}
