package io.orbit.launcher;
import java.io.*;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Platform-scoped exact lookups; never modifies a game's original identity or files. */
final class ChineseNames {
    static class Match {final String cn,en,source;Match(String c,String e,String s){cn=c;en=e;source=s;}}
    interface Index {Match get(String platform,int kind,String key)throws IOException;}
    static String key(String value){return Normalizer.normalize(value==null?"":value,Normalizer.Form.NFKC).trim().replaceAll("(?U)\\s+"," ").toLowerCase(Locale.ROOT);}
    static String platform(String value){return PlatformCatalog.arcade(value)||LibraryPlatforms.fbneo(value)?"ARCADE":value;}
    static String fileStem(String value){String name=value==null?"":value.substring(value.lastIndexOf('/')+1);String ext=RomReferences.extension(name);if(Arrays.asList("zip","7z","gz").contains(ext))name=name.substring(0,name.length()-ext.length()-1);ext=RomReferences.extension(name);if(PlatformCatalog.accepts(name,"AUTO"))name=name.substring(0,name.length()-ext.length()-1);return name;}
    static String base(String value){String result=value;while(true){Matcher m=Pattern.compile("\\s+\\(([^()]*)\\)$").matcher(result);if(!m.find()||!m.group(1).matches("(?i)^(USA|Europe|Japan|World|Asia|Korea|China|Brazil|Australia|France|Germany|Spain|Italy|Russia|Taiwan|Hong Kong|Canada|Sweden|Netherlands|En(?:,|$)|Ja(?:,|$)|Rev\\b|Disc\\b|Disk\\b|v\\d).*"))return result;result=result.substring(0,m.start());}}
    static String arcadeStem(String filename){String leaf=filename==null?"":filename.substring(filename.lastIndexOf('/')+1);int dot=leaf.lastIndexOf('.');return dot>0?leaf.substring(0,dot):leaf;}
    static String preferredChinese(String system,String database,String configured){return "ARCADE".equals(platform(system))?database:PegasusMedia.chineseTitle(database)?database:configured;}
    static Match match(Index index,String platform,String filename,String original,String configured)throws IOException{
        String scope=platform(platform);if(scope==null||scope.equals("待分类"))return null;
        if(scope.equals("ARCADE")){String stem=arcadeStem(filename);if(stem.isEmpty())return null;Match found=index.get(scope,2,stem.toLowerCase(Locale.ROOT));return found!=null&&found.cn!=null?found:null;}
        LinkedHashSet<String> exact=new LinkedHashSet<>();exact.add(key(fileStem(filename)));exact.add(key(original));exact.add(key(configured));exact.remove("");
        for(String value:exact){Match found=index.get(scope,0,value);if(found!=null)return found.cn==null?null:found;}
        LinkedHashSet<String> aliases=new LinkedHashSet<>(exact);for(String value:exact)aliases.add(key(base(value)));
        for(String value:aliases){Match found=index.get(scope,1,value);if(found!=null)return found.cn==null?null:found;}return null;
    }
    static String display(String original,String cn,String en,String language,Locale locale){boolean chinese=!"en".equals(language)&&(!"auto".equals(language)||locale.getLanguage().equals("zh"));if(chinese&&PegasusMedia.chineseTitle(cn))return cn;if(!chinese&&en!=null&&!en.isEmpty())return en;return original;}
}
