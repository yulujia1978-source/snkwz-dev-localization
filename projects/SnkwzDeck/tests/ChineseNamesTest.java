package io.orbit.launcher;
import java.util.*;
import java.nio.file.*;
import java.nio.charset.*;

public class ChineseNamesTest {
    static void equal(Object expected,Object actual){if(!Objects.equals(expected,actual))throw new AssertionError(expected+" != "+actual);}
    static final Map<String,ChineseNames.Match> rows=new HashMap<>();
    static final ChineseNames.Index index=(p,k,n)->rows.get(p+"|"+k+"|"+n);
    static ChineseNames.Match match(String p,String name,String title)throws Exception{return ChineseNames.match(index,p,name,title,null);}
    public static void main(String[] args)throws Exception{
        // This fixture is exported by the validation script from the real compiled SQLite asset.
        for(String line:Files.readAllLines(Paths.get(".tools/cn-name-query-fixture.tsv"),StandardCharsets.UTF_8)){String[] c=line.split("\t",-1);rows.put(c[0]+"|"+c[1]+"|"+c[2],new ChineseNames.Match(c[3].isEmpty()?null:c[3],c[4].isEmpty()?null:c[4],c[5]));}
        for(String p:Arrays.asList("FBNeo","CPS1","CPS2","CPS3","Neo Geo","NEOGEO","MAME","街机"))equal("机甲勇士（941024 欧版）",match(p,"armwar.zip","Old name").cn);
        equal("19XX - 命运否决战（960104 亚洲版）",match("FBNeo","19xxa.zip","x").cn);
        equal("1944 - 征服世界（000620 美版 凤凰版）",match("CPS2","1944d.zip","x").cn);
        equal("口袋妖怪 - 绿宝石",match("GBA","Pokemon - Emerald Version (USA, Europe).gba.gz","original").cn);
        equal("超级马里奥兄弟",match("FC","Super Mario Bros. (World).nes","original").cn);
        equal("索尼克",match("MD","Sonic The Hedgehog (USA, Europe).md","original").cn);
        equal(null,match("GB","armwar.zip","x"));equal(null,match("PS2","Unknown.iso","Unknown"));equal(null,match("待分类","armwar.zip","Unknown"));
        rows.put("GBA|0|exact",new ChineseNames.Match("精确名","Exact","test"));rows.put("GBA|1|exact",new ChineseNames.Match("别名","Alias","test"));equal("精确名",match("GBA","exact.gba","other").cn);
        rows.put("GBA|0|conflict",new ChineseNames.Match(null,null,"ambiguous"));rows.put("GBA|1|conflict",new ChineseNames.Match("错误回退",null,"test"));equal(null,match("GBA","conflict.gba","x"));
        equal("口袋妖怪 - 绿宝石",ChineseNames.display("original","口袋妖怪 - 绿宝石","Pokemon","cn",Locale.ENGLISH));equal("Pokemon",ChineseNames.display("original","中文","Pokemon","en",Locale.CHINA));equal("中文",ChineseNames.display("original","中文","English","auto",Locale.CHINA));equal("English",ChineseNames.display("original","中文","English","auto",Locale.ENGLISH));equal("original",ChineseNames.display("original",null,null,"cn",Locale.CHINA));
        String[][] required={{"1944.zip","1944 - 征服世界（000620 美版）"},{"1944d.zip","1944 - 征服世界（000620 美版 凤凰版）"},{"1944j.zip","1944 - 征服世界（000620 日版）"},{"19xx.zip","19XX - 命运否决战（951207 美版）"}};
        List<String> logs=new ArrayList<>();int success=0;
        for(String[] test:required){ChineseNames.Match result=match("FBNeo",test[0],"Old EN Name");equal(test[1],result.cn);
            String shown=ChineseNames.display("Old EN Name",ChineseNames.preferredChinese("FBNeo",result.cn,"旧的错误中文标题"),result.en,"cn",Locale.CHINA);equal(test[1],shown);success++;
            logs.add("MATCH rom="+test[0]+" key="+ChineseNames.arcadeStem(test[0])+" source="+result.source+" CN_Name="+result.cn+" display_function="+shown);
            equal(test[1],match("FBNeo",test[0].toUpperCase(Locale.ROOT),"Different old title").cn);
        }
        logs.add("required_cases total=4 success="+success+" failed="+(4-success));
        Files.write(Paths.get("releases/SnkwzDeck-0.1.34-name-test.log"),logs,StandardCharsets.UTF_8);
        // No EN/CN fallback can turn an unrelated short name into an arcade match.
        equal(null,ChineseNames.match(index,"FBNeo","missing.zip","Armored Warriors (Euro 941024)","机甲勇士（941024 欧版）"));
        equal(null,match("FBNeo","1944_extra.zip","1944"));equal(null,match("FBNeo","１９４４.zip","1944"));
        rows.put("ARCADE|2|test+1_a-2",new ChineseNames.Match("有效字符","Test","test"));equal("有效字符",match("FBNeo","TEST+1_A-2.ZIP","x").cn);
        equal(null,ChineseNames.preferredChinese("FBNeo",null,"旧中文名"));equal("Original",ChineseNames.display("Original",null,null,"cn",Locale.CHINA));
        equal("1944.zip",RomNameFile.fromUri("content://com.android.externalstorage.documents/tree/4A6D-2392%3A/document/4A6D-2392%3A1944.zip"));
        equal("1944d.zip",RomNameFile.fromUri("content://com.android.externalstorage.documents/tree/4A6D-2392%3A/document/4A6D-2392%3ACPS2%2F1944d.zip"));
        equal("19xx.zip",RomNameFile.fromUri("file:///storage/4A6D-2392/CPS2/19xx.zip"));
        equal(null,RomNameFile.fromUri("content://com.android.providers.downloads.documents/document/1944"));
        // ES names bind by actual paths, including SD document IDs. No image is needed.
        RomScanEngine.Entry xml=CoverMatcherTest.entry("CPS2/gamelist.xml");RomScanEngine.Result r=CoverMatcherTest.game("CPS2/armwar.zip","CPS2");String original=r.title,uri=r.entry.uri;
        PegasusMedia.Document doc=EmulationStationNames.parse(xml,"<gameList><game><path>./armwar.zip</path><name>机甲战士 自定义</name></game><game><path>../Other/missing.zip</path><name>错误游戏</name></game></gameList>".getBytes(StandardCharsets.UTF_8),new RomScanEngine.Control());
        PegasusMedia.bind(Arrays.asList(r),Collections.emptyList(),Arrays.asList(doc),new RomScanEngine.Control(),null);equal("机甲战士 自定义",r.metadataTitle);equal(original,r.title);equal(uri,r.entry.uri);
        try{EmulationStationNames.parse(xml,"<!DOCTYPE x [<!ENTITY e SYSTEM 'file:///etc/passwd'>]><gameList/>".getBytes(StandardCharsets.UTF_8),new RomScanEngine.Control());throw new AssertionError("XXE must reject");}catch(java.io.IOException expected){}
        try{EmulationStationNames.parse(xml,"<!DOCTYPE gameList><gameList/>".getBytes(StandardCharsets.UTF_16),new RomScanEngine.Control());throw new AssertionError("UTF16 DTD must reject");}catch(java.io.IOException expected){}
        System.out.println("Chinese names passed: real database examples, 8 arcade scopes, exact priority, conflict rejection, platform isolation, compressed ROM names, language fallback, ES URI bindings and XXE rejection.");
    }
}
