package io.orbit.launcher;
import java.io.*;
import java.util.*;
/** Read-only cover metadata derived from the existing DAT; never changes identification records. */
final class ArcadeCoverAliases {
    final Map<String,RomDatabase.Match> records=new HashMap<>();
    final Map<String,Set<String>> families=new HashMap<>();
    ArcadeCoverAliases(RomDatabase database,RomScanEngine.Control control)throws IOException{
        for(Map.Entry<String,List<RomDatabase.Match>> entry:database.names.entrySet()){control.checkpoint();for(RomDatabase.Match match:entry.getValue())if(LibraryPlatforms.fbneo(match.platform)){records.put(entry.getKey(),match);break;}}
        for(String name:records.keySet()){control.checkpoint();families.computeIfAbsent(parent(name),key->new TreeSet<>()).add(name);}
    }
    String parent(String name){Set<String> visited=new HashSet<>();while(visited.size()<128&&visited.add(name)){RomDatabase.Match record=records.get(name);if(record==null||record.parent.isEmpty()||!records.containsKey(record.parent.toLowerCase(Locale.ROOT)))break;name=record.parent.toLowerCase(Locale.ROOT);}return name;}
    List<String> names(String filename){String name=RomDatabase.base(filename);LinkedHashSet<String> result=new LinkedHashSet<>();RomDatabase.Match record=records.get(name);Set<String> visited=new HashSet<>();while(record!=null&&!record.parent.isEmpty()&&records.containsKey(record.parent.toLowerCase(Locale.ROOT))&&visited.size()<128&&visited.add(record.parent)){result.add(record.parent.toLowerCase(Locale.ROOT));record=records.get(record.parent.toLowerCase(Locale.ROOT));}Set<String> family=families.get(parent(name));if(family!=null)result.addAll(family);result.remove(name);return new ArrayList<>(result);}
    String title(String filename){RomDatabase.Match record=records.get(RomDatabase.base(filename));return record==null?null:record.title;}
}
