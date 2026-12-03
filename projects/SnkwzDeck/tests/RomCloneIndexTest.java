package io.orbit.launcher;
import java.io.*;
import java.nio.charset.StandardCharsets;
public class RomCloneIndexTest {
 static int checks;
 static void check(boolean condition){checks++;if(!condition)throw new AssertionError("check "+checks);}
 public static void main(String[] args)throws Exception{
  RomCloneIndex index=new RomCloneIndex();index.load(new FileInputStream("app/src/main/assets/databases/arcade-clones.tsv"));
  check(!index.isClone("1944.zip","CPS2"));check(index.isClone("1944d.zip","CPS2"));check(index.isClone("1944j.zip","FBNeo"));check(index.isClone("1944J.ZIP","街机"));check(!index.isClone("mslug.zip","Neo Geo"));check(!index.isClone("mslug.zip","NEOGEO"));check(!index.isClone("1944d.zip","GBA"));check(!index.isClone("unknown.zip","CPS2"));check(!index.isClone(null,"FBNeo"));
  check(index.isClone("1944j.zip","MAME"));check(index.isClone("armwara.zip","CPS2"));
  RomDatabase custom=new RomDatabase();custom.xml(new ByteArrayInputStream("<datafile><game name='primary' romof='neogeo'/><game name='variant' cloneof='primary' romof='neogeo'/><game name='self' cloneof='self'/></datafile>".getBytes(StandardCharsets.UTF_8)),"FBNeo","test");
  check(!custom.clones.isClone("primary.zip","Neo Geo"));check(custom.clones.isClone("variant.zip","CPS1"));check(!custom.clones.isClone("self.zip","FBNeo"));
  // A later user DAT can explicitly override the bundled clone status to primary.
  index.add("1944j","CPS2",null);check(!index.isClone("1944j.zip","FBNeo"));check(index.isClone("1944j.zip","MAME"));
  System.out.println("PASS "+checks+" checks: exact/case-insensitive cloneof, FBNeo subgroups, MAME isolation, Neo Geo BIOS dependencies, unknown/nonarcade retained, custom DAT override. No ROM reads or record deletion.");
 }
}
