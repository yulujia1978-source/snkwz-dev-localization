package io.orbit.launcher;
import java.io.*;
import java.util.*;
public class ArcadeCategoriesTest {
 static void eq(Object expected,Object actual){if(!Objects.equals(expected,actual))throw new AssertionError(expected+" != "+actual);}
 public static void main(String[] args)throws Exception{
  RomDatabase db=new RomDatabase();db.tsv(new FileInputStream("app/src/main/assets/databases/fbneo.tsv"),"bundled");
  for(String[] game:new String[][]{{"sf2","CPS1"},{"armwar","CPS2"},{"1944d","CPS2"},{"19xxa","CPS2"},{"sfiii3","CPS3"},{"mslug","Neo Geo"},{"88games","FBNeo"}}){
   eq(game[1],LibraryPlatforms.category("FBNeo",game[0]+".zip","content://external/tree/SD/document/SD/FBNEO/"+game[0]+".zip",false,db));
   eq(game[1],LibraryPlatforms.category("街机",game[0].toUpperCase(Locale.ROOT)+".ZIP","",false,db));
  }
  eq("CPS2",LibraryPlatforms.category("FBNeo","unknown-fixture.zip","/storage/SD/CPS2/unknown-fixture.zip",false,db));
  eq("Neo Geo",LibraryPlatforms.category("FBNeo",null,"content://external/tree/SD/document/SD:NEOGEO/unknown-fixture.zip",false,db));
  eq("FBNeo",LibraryPlatforms.category("FBNeo","unknown-fixture.zip","/storage/SD/unknown-fixture.zip",false,db));
  eq("FBNeo",LibraryPlatforms.category("FBNeo","armwar.zip","/SD/CPS2/armwar.zip",true,db));
  eq("MAME",LibraryPlatforms.category("MAME","armwar.zip","/SD/MAME/armwar.zip",false,db));
  eq("GBA",LibraryPlatforms.category("GBA","armwar.gba","/SD/GBA/armwar.gba",false,db));
  eq("Neo Geo",LibraryPlatforms.display("NEOGEO"));
  for(String id:new String[]{"CPS1","CPS2","CPS3","Neo Geo","FBNeo","MAME","街机"})eq(true,Arrays.asList(LibraryPlatforms.visible()).contains(id));
  eq("FBNeo",LibraryPlatforms.launchConfig("FBNeo","CPS2",Collections.singleton("FBNeo")::contains));
  eq("街机",LibraryPlatforms.launchConfig("街机","CPS2",new HashSet<>(Arrays.asList("街机","FBNeo"))::contains));
  eq("CPS2",LibraryPlatforms.launchConfig("FBNeo","CPS2",new HashSet<>(Arrays.asList("CPS2","FBNeo"))::contains));
  eq("FBNeo",LibraryPlatforms.launchConfig("CPS3","CPS3",Collections.singleton("FBNeo")::contains));
  eq("CPS1",LibraryPlatforms.launchConfig("FBNeo","CPS1",Collections.emptySet()::contains));
  eq("MAME",LibraryPlatforms.launchConfig("MAME","MAME",Collections.singleton("FBNeo")::contains));
  System.out.println("Arcade categories PASS: bundled short-name subtypes, SD/SAF directory fallback, unknown/manual/MAME preservation, separate tabs, original config inheritance and subtype overrides.");
 }
}
