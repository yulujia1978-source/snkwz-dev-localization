package io.orbit.launcher;
import java.util.*;
import java.util.function.Predicate;
/** Library categories are independent of persisted ROM identities and launch configuration scopes. */
final class LibraryPlatforms {
    static boolean fbneo(String id){return Arrays.asList("FBNeo","CPS1","CPS2","CPS3","Neo Geo","NEOGEO","街机").contains(id);}
    static String display(String id){return "NEOGEO".equals(id)?"Neo Geo":id;}
    static boolean subgroup(String id){return Arrays.asList("CPS1","CPS2","CPS3","Neo Geo").contains(display(id));}
    static String category(String original,String filename,String path,boolean manual,RomDatabase database){
        String id=display(original);if(manual||!Arrays.asList("FBNeo","街机").contains(id))return id;
        if(database!=null&&filename!=null){RomDatabase.Match match=database.match(filename,"FBNeo");if(match!=null&&fbneo(match.platform))return display(match.platform);}
        String folder=PlatformCatalog.folder(path==null?"":path.replace('\\','/').substring(0,Math.max(0,path.replace('\\','/').lastIndexOf('/'))));
        return subgroup(folder)?display(folder):id;
    }
    static String launchConfig(String original,String category,Predicate<String> configured){
        if(configured.test(category))return category;if(configured.test(original))return original;
        if(fbneo(original))for(String shared:new String[]{"FBNeo","街机"})if(configured.test(shared))return shared;
        return category;
    }
    static String[] visible(){LinkedHashSet<String> result=new LinkedHashSet<>();for(String id:PlatformCatalog.platforms())result.add(display(id));return result.toArray(new String[0]);}
}
