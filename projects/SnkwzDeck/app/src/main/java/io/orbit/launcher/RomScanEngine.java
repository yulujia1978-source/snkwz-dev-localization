package io.orbit.launcher;
import java.io.*;
import java.util.*;

/** Iterative, incremental metadata scanner. Source bytes are only read, never copied. */
final class RomScanEngine {
    static final class Entry {String uri,parent,path,name,document,sourcePlatform,tree;long size=-1,modified=-1;boolean directory,readable=true;Entry(String u,String n,String p){uri=u;name=n;path=p;}}
    static final class Result {Entry entry;String platform,title,evidence,coverUri,coverStamp,displayTitle,coverReason,metadataTitle,metadataEnglishTitle,databaseTitle,databaseEnglish;List<String> references=new ArrayList<>(),coverTitles=new ArrayList<>();boolean hidden,supportOnly;String supportReason;}
    interface Source {default void diagnostic(String message){} List<Entry> children(Entry directory)throws IOException;byte[] head(Entry file,int limit)throws IOException;List<String> archiveNames(Entry file)throws IOException;default String checksum(Entry file)throws IOException{return null;}default RomDatabase.Match archiveMatch(Entry file,RomDatabase database,String hint)throws IOException{return null;}default String discPlatform(Entry file)throws IOException{return null;}}
    interface Cache {Result get(Entry entry,String signature)throws IOException;void put(Result result,String signature)throws IOException;}
    static final class Control {
        final RomPreparation io=new RomPreparation(30_000,Long.MAX_VALUE);volatile boolean paused;volatile long examined,reused,identified,warnings,images,coverMatches,skipped,supportFiles,titleMatches;volatile String current="";final List<String> imageSamples=new ArrayList<>();final Set<String> coverDirectories=new LinkedHashSet<>();final Map<String,Boolean> rootPermissions=new LinkedHashMap<>();final CoverMatcher.Batch covers=new CoverMatcher.Batch();
        synchronized void pause(boolean value){paused=value;io.activity=System.nanoTime();notifyAll();}
        synchronized void checkpoint()throws IOException{while(paused&&io.reason==null)try{wait(500);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new InterruptedIOException("扫描已取消");}io.check();}
        void cancel(){io.cancel("扫描已取消");pause(false);}
    }
    final Source source;final Cache cache;final RomDatabase database;final Control control;final String databaseVersion;
    RomScanEngine(Source s,Cache c,RomDatabase db,Control ct,String version){source=s;cache=c;database=db;control=ct;databaseVersion=version;}
    List<Result> scan(Entry root,String selected)throws IOException{
        ArrayList<Result> results=new ArrayList<>();ArrayList<Entry> images=new ArrayList<>();Map<String,String> covers=new HashMap<>();ArrayDeque<Entry> folders=new ArrayDeque<>();HashSet<String> visited=new HashSet<>();folders.add(root);
        while(!folders.isEmpty()){
            control.checkpoint();Entry folder=folders.removeFirst();if(ScanFilePolicy.ignored(folder.name)||ScanFilePolicy.ignoredPath(folder.path))continue;if(!visited.add(folder.uri))continue;
            if(folder.path.split("/").length>128){control.warnings++;continue;}
            control.current=folder.path;control.io.stage("扫描目录："+folder.path);
            if(CoverMatcher.mediaDirectory(folder.path))control.coverDirectories.add(folder.path);
            List<Entry> children=source.children(folder);boolean preferredMetadata=children.stream().anyMatch(e->e.name.equalsIgnoreCase("metadata.pegasus.txt"));
            for(Entry entry:children){
                control.checkpoint();if(ScanFilePolicy.ignored(entry.name)||ScanFilePolicy.ignoredPath(entry.path)){control.skipped++;continue;}if(entry.directory){folders.addLast(entry);continue;}
                if(PegasusMedia.metadata(entry.name)){if(preferredMetadata&&entry.name.equalsIgnoreCase("metadata.txt"))continue;control.io.stage("读取天马封面配置："+entry.path);try{byte[] text=source.head(entry,8*1024*1024+1);if(text.length>8*1024*1024)throw new IOException("天马封面配置超过 8 MiB");control.covers.metadata.put(entry.uri,PegasusMedia.parse(entry,text,control));}catch(IOException|RuntimeException e){control.io.check();control.warnings++;source.diagnostic("pegasus_metadata_failed uri="+entry.uri+" reason="+e.getMessage());}continue;}
                if(CoverMatcher.image(entry.name)){images.add(entry);control.images++;if(control.imageSamples.size()<5)control.imageSamples.add(entry.path);continue;}
                if(entry.name.equalsIgnoreCase("gamelist.xml")){control.io.stage("读取封面清单："+entry.path);try{byte[] xml=source.head(entry,8*1024*1024+1);if(xml.length>8*1024*1024)throw new IOException("封面清单超过 8 MiB");control.covers.gamelists.put(entry.uri,EmulationStationNames.parse(entry,xml,control));covers.putAll(CoverMatcher.gamelist(entry,xml,control));}catch(IOException|RuntimeException e){control.io.check();control.warnings++;source.diagnostic("cover_metadata_failed uri="+entry.uri+" reason="+e.getMessage());}continue;}
                if(!PlatformCatalog.accepts(entry.name,selected))continue;
                control.current=entry.path;control.examined++;control.io.stage("识别："+entry.path);
                String signature=PlatformCatalog.VERSION+"|"+databaseVersion+"|"+selected+"|"+entry.path+"|"+entry.size+"|"+entry.modified;
                String hint=selected.equals("AUTO")?CoverMatcher.origin(entry):selected;String support=ArcadeSupport.candidate(entry.name)?database.support.reason(entry.name,hint):null;Result result=null;if(support!=null){result=new Result();result.entry=entry;result.platform=hint!=null?hint:"FBNeo";result.title=entry.name.substring(0,entry.name.lastIndexOf('.'));result.evidence=support;result.supportOnly=true;result.supportReason=support;}
                if(result==null&&entry.size>=0&&entry.modified>0)try{result=cache.get(entry,signature);}catch(IOException|RuntimeException e){control.io.check();control.warnings++;}
                if(result!=null){result.entry=entry;if(!result.supportOnly)control.reused++;}
                else {
                    try{result=identify(entry,selected);}catch(InterruptedIOException e){throw e;}catch(IOException|RuntimeException e){control.io.check();control.warnings++;result=new Result();result.entry=entry;result.platform=selected.equals("AUTO")?"待分类":selected;result.title=entry.name.replaceFirst("\\.[^.]+$","");result.evidence="读取失败："+e.getMessage();}
                    control.checkpoint();if(entry.size>=0&&entry.modified>0&&!result.evidence.startsWith("读取失败"))try{cache.put(result,signature);}catch(IOException|RuntimeException e){control.io.check();control.warnings++;}
                }
                if(!result.platform.equals("待分类"))control.identified++;results.add(result);
            }
        }
        group(results);ArcadeSupport.components(results);control.io.stage("关联游戏封面");control.covers.add(images,covers);if(!control.covers.defer){Map<String,Entry> configured=PegasusMedia.bind(results,images,control.covers.titleDocuments(),control,null);CoverMatcher.assign(results,images,covers,control,new ArcadeCoverAliases(database,control),null,configured);}return results;
    }
    Result identify(Entry entry,String selected)throws IOException{
        Result result=new Result();result.entry=entry;result.title=entry.name.replaceFirst("\\.[^.]+$","");
        String hint=selected.equals("AUTO")?PlatformCatalog.folder(entry.path.substring(0,Math.max(0,entry.path.lastIndexOf('/')))):selected;
        String ext=RomReferences.extension(entry.name);String detected=null,evidence=null;boolean ambiguousArchive=false;
        if(ext.equals("zip")||ext.equals("7z")){
            RomDatabase.Match match=database.match(entry.name,hint);
            if(match!=null&&(hint==null||PlatformCatalog.arcade(hint)||hint.equals(match.platform))){detected=match.platform;result.title=match.title;evidence="数据库短名称："+match.source;}
            if(detected==null&&ext.equals("zip")&&!database.checksums.isEmpty()){RomDatabase.Match zipMatch=source.archiveMatch(entry,database,hint);if(zipMatch!=null){detected=zipMatch.platform;result.title=zipMatch.title;evidence="数据库 ZIP 条目 CRC32："+zipMatch.source;}}
            if(detected==null&&ext.equals("zip")){
                List<String> members=source.archiveNames(entry);String one=null;boolean mixed=false;
                for(String member:members){if(ScanFilePolicy.ignoredPath(member))continue;String platform=RomPlatform.fromName(member);if(platform!=null){if(one!=null&&!one.equals(platform))mixed=true;one=platform;}}
                ambiguousArchive=mixed;if(!mixed&&one!=null){detected=one;evidence="ZIP 目录";}
            }
        }else{
            if(RomReferences.descriptor(entry.name)){
                byte[] text=source.head(entry,1024*1024+1);if(text.length>1024*1024)throw new IOException("光盘清单超过 1 MiB");
                result.references.addAll(RomReferences.parse(entry.name,text));
            }else{
                byte[] header=source.head(entry,ext.equals("smc")||ext.equals("sfc")||ext.equals("bin")||ext.equals("rom")?66048:32768);
                detected=RomHeaders.detect(header);if(detected==null&&(ext.equals("iso")||ext.equals("pbp")))detected=source.discPlatform(entry);if(detected!=null)evidence="文件头";
                if(ext.equals("gz")){String underlying=RomPlatform.fromName(entry.name.substring(0,entry.name.length()-3));if(detected==null){detected=underlying;evidence="GZIP 内层扩展名";}}
            }
            if(detected==null&&!ext.equals("gz")&&database.checksumSizes.contains(entry.size)){String crc=source.checksum(entry);RomDatabase.Match match=crc==null?null:database.checksum(crc,entry.size,hint);if(match!=null){detected=match.platform;result.title=match.title;evidence="数据库 CRC32："+match.source;}}
            if(detected==null){detected=RomPlatform.fromName(entry.name);if(detected!=null)evidence="唯一扩展名";}
            if(detected==null){RomDatabase.Match match=database.match(entry.name,hint);if(match!=null&&!PlatformCatalog.arcade(match.platform)){detected=match.platform;result.title=match.title;evidence="数据库名称："+match.source;}}
        }
        if(!selected.equals("AUTO")){
            result.platform=selected;result.evidence="手动指定"+(detected!=null&&!detected.equals(selected)?"（识别证据指向 "+detected+"）":"");
        }else if(ambiguousArchive){result.platform="待分类";result.evidence="压缩包包含多个平台的 ROM，请拆分或手动确认";}else if(detected!=null&&(PlatformCatalog.accepts(entry.name,detected)||"文件头".equals(evidence))){result.platform=detected;result.evidence=evidence;}
        else if(hint!=null&&PlatformCatalog.accepts(entry.name,hint)){result.platform=hint;result.evidence="目录名称";}
        else {result.platform="待分类";result.evidence="共享格式或证据不足，请手动指定平台";}
        return result;
    }
    static void group(List<Result> results){
        Map<String,Result> paths=new HashMap<>(),folded=new HashMap<>();Set<String> ambiguous=new HashSet<>();Map<Result,List<Result>> edges=new IdentityHashMap<>();Set<Result> referred=Collections.newSetFromMap(new IdentityHashMap<>());
        for(Result r:results){r.hidden=r.supportOnly;paths.put(r.entry.path,r);String key=r.entry.path.toLowerCase(Locale.ROOT);if(folded.containsKey(key))ambiguous.add(key);folded.put(key,r);}
        for(Result owner:results){List<Result> targets=new ArrayList<>();String path=owner.entry.path;String base=path.substring(0,path.lastIndexOf('/')+1);
            for(String reference:owner.references)try{String key=RomReferences.relative(base+reference);Result target=paths.get(key);if(target==null&&!ambiguous.contains(key.toLowerCase(Locale.ROOT)))target=folded.get(key.toLowerCase(Locale.ROOT));if(target!=null&&target!=owner){targets.add(target);referred.add(target);}}catch(IOException ignored){}
            edges.put(owner,targets);
        }
        for(Result r:results)if(RomReferences.extension(r.entry.name).equals("chd")&&PlatformCatalog.arcade(r.platform)){
            String path=r.entry.path;int slash=path.lastIndexOf('/');if(slash>0){String folder=path.substring(0,slash);int parent=folder.lastIndexOf('/');String set=folder.substring(parent+1);String prefix=parent<0?"":folder.substring(0,parent+1);Result owner=paths.get(prefix+set+".zip");if(owner==null)owner=paths.get(prefix+set+".7z");if(owner!=null&&PlatformCatalog.arcade(owner.platform)){edges.get(owner).add(r);referred.add(r);}}
        }
        // Cycles with no entry point remain visible. Only descendants of a real root are suppressed.
        Set<Result> visited=Collections.newSetFromMap(new IdentityHashMap<>());ArrayDeque<Result> queue=new ArrayDeque<>();
        for(Result r:results)if(!referred.contains(r))queue.add(r);
        while(!queue.isEmpty()){Result owner=queue.removeFirst();if(!visited.add(owner))continue;for(Result target:edges.get(owner)){target.hidden=true;if(target.platform.equals("待分类")&&!owner.platform.equals("待分类")){target.platform=owner.platform;target.evidence="光盘入口引用";}queue.addLast(target);}}
        // A playlist inherits one unambiguous disc platform from its children, never guesses across systems.
        for(int pass=0;pass<4;pass++)for(Result owner:results)if(owner.platform.equals("待分类")){String one=null;boolean conflict=false;for(Result target:edges.get(owner))if(!target.platform.equals("待分类")){if(one!=null&&!one.equals(target.platform))conflict=true;one=target.platform;}if(one!=null&&!conflict){owner.platform=one;owner.evidence="引用的光盘平台";}}
    }
}
