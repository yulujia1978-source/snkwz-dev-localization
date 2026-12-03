package io.orbit.launcher;
import java.io.*;
import java.util.*;

/** Metadata references resolve only to documents enumerated in granted trees, never File guesses. */
final class MediaPathIndex {
    final Map<String,List<RomScanEngine.Entry>> index=new HashMap<>();
    static String authority(String uri){int at=uri.indexOf("://");if(at<0)return "";int end=uri.indexOf('/',at+3);return uri.substring(at+3,end<0?uri.length():end);}
    static boolean same(RomScanEngine.Entry a,RomScanEngine.Entry b){return a.uri.equals(b.uri)||(a.document!=null&&b.document!=null&&a.document.equals(b.document)&&authority(a.uri).equals(authority(b.uri)));}
    void add(String key,RomScanEngine.Entry entry){List<RomScanEngine.Entry> values=index.computeIfAbsent(key,k->new ArrayList<>());if(values.stream().noneMatch(e->e.uri.equals(entry.uri)))values.add(entry);}
    void suffixes(String path,RomScanEngine.Entry entry){String[] parts=path.split("/");for(int i=0;i<parts.length-1;i++)add("s:"+CoverMatcher.key(String.join("/",Arrays.copyOfRange(parts,i,parts.length))),entry);}
    MediaPathIndex(Collection<RomScanEngine.Entry> entries,RomScanEngine.Control control)throws IOException{
        for(RomScanEngine.Entry entry:entries){control.checkpoint();add("u:"+entry.uri,entry);add("p:"+CoverMatcher.key(entry.path),entry);suffixes(entry.path,entry);
            if(entry.document!=null){add("d:"+authority(entry.uri)+":"+CoverMatcher.key(entry.document),entry);int colon=entry.document.indexOf(':');if(colon>0){String volume=entry.document.substring(0,colon),path=entry.document.substring(colon+1);suffixes(path,entry);if(volume.equals("primary")){add("a:"+CoverMatcher.key("/storage/emulated/0/"+path),entry);add("a:"+CoverMatcher.key("/sdcard/"+path),entry);}else add("a:"+CoverMatcher.key("/storage/"+volume+"/"+path),entry);}}
        }
    }
    List<RomScanEngine.Entry> resolve(RomScanEngine.Entry metadata,String raw){
        String value=raw.trim().replace('\\','/');if(value.length()>1&&value.startsWith("\"")&&value.endsWith("\""))value=value.substring(1,value.length()-1);
        if(value.startsWith("content://"))return get("u:"+value);
        if(value.startsWith("file:"))try{value=java.net.URI.create(value).getPath();}catch(IllegalArgumentException e){return Collections.emptyList();}
        if(value==null||value.isEmpty()||value.matches("(?i)^[a-z][a-z0-9+.-]*://.*"))return Collections.emptyList();
        if(value.startsWith("/")){
            List<RomScanEngine.Entry> exact=get("a:"+CoverMatcher.key(value));if(!exact.isEmpty())return exact;
            // A relocated SD pack may still name its previous volume. Only unique scanned tails resolve.
            String tail=value.startsWith("/sdcard/")?value.substring(8):value.matches("^/storage/[^/]+/.*")?value.replaceFirst("^/storage/[^/]+/",""):null;
            if(tail!=null){String[] parts=tail.split("/");for(int i=0;i<parts.length-1;i++){List<RomScanEngine.Entry> found=get("s:"+CoverMatcher.key(String.join("/",Arrays.copyOfRange(parts,i,parts.length))));if(!found.isEmpty())return found;}}
            return Collections.emptyList();
        }
        try{
            if(metadata.document!=null&&metadata.document.contains(":")){int colon=metadata.document.indexOf(':');String volume=metadata.document.substring(0,colon+1),path=metadata.document.substring(colon+1);String folder=CoverMatcher.parent(path);String target=RomReferences.relative((folder.isEmpty()?"":folder+"/")+value);List<RomScanEngine.Entry> found=get("d:"+authority(metadata.uri)+":"+CoverMatcher.key(volume+target));if(!found.isEmpty())return found;}
            return get("p:"+CoverMatcher.key(RomReferences.relative(CoverMatcher.parent(metadata.path)+"/"+value)));
        }catch(IOException e){return Collections.emptyList();}
    }
    List<RomScanEngine.Entry> get(String key){return index.getOrDefault(key,Collections.emptyList());}
    RomScanEngine.Entry unique(List<RomScanEngine.Entry> entries){RomScanEngine.Entry found=null;for(RomScanEngine.Entry entry:entries){if(!entry.readable||ScanFilePolicy.ignoredPath(entry.path)||ScanFilePolicy.ignored(entry.name))continue;if(found!=null&&!same(found,entry))return null;found=entry;}return found;}
}
