package io.orbit.launcher;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Exclusion metadata only: clone/region variants are games and are never excluded here. */
final class ArcadeSupport {
    final Map<String,Map<String,String>> names=new HashMap<>();
    void add(String filename,String platform,String reason){names.computeIfAbsent(RomDatabase.base(filename),key->new HashMap<>()).put(LibraryPlatforms.fbneo(platform)?"FBNeo":platform,reason);}
    String reason(String filename,String hint){
        if(hint!=null&&!PlatformCatalog.arcade(hint))return null;Map<String,String> reasons=names.get(RomDatabase.base(filename));if(reasons==null)return null;
        if(hint!=null)return reasons.get(LibraryPlatforms.fbneo(hint)?"FBNeo":hint);
        String reason=reasons.get("FBNeo");return reason!=null?reason:reasons.get("MAME");
    }
    void load(InputStream input,RomDatabase.Checkpoint checkpoint)throws IOException{try(BufferedReader reader=new BufferedReader(new InputStreamReader(input,StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null){checkpoint.check();String[] fields=line.split("\t",-1);if(fields.length>=3)add(fields[0],fields[1],fields[2]);}}}
    static boolean blocked(boolean support,boolean manual,String platform){return support&&!(manual&&!PlatformCatalog.arcade(platform));}
    static boolean candidate(String filename){return Arrays.asList("zip","7z").contains(RomReferences.extension(filename));}
    static void components(List<RomScanEngine.Result> results){
        for(RomScanEngine.Result game:results){String folder=CoverMatcher.origin(game.entry),ext=RomReferences.extension(game.entry.name);
            if(ext.equals("chd")&&(PlatformCatalog.arcade(game.platform)||(game.platform.equals("待分类")&&PlatformCatalog.arcade(folder)))){game.supportOnly=true;game.supportReason="街机 CHD 配套磁盘，需通过对应 ROM 集启动";}
            if(Arrays.asList("bin","rom","img","sub").contains(ext)&&PlatformCatalog.arcade(folder)&&game.platform.equals("待分类")){game.supportOnly=true;game.supportReason="街机目录里的原始 ROM/磁盘配套文件";}
            if(game.supportOnly)game.hidden=true;
        }
    }
}
