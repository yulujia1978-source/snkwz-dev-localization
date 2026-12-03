package io.orbit.launcher;
import java.io.*;
import java.nio.file.*;

public class PathResetPolicyTest {
    static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        for(String key:new String[]{"games","scan:roots","scan:recoverGrants","fav:content://game","pending","pending:dat","ra:MD","ra:pkg:GBA","ra:customCore:CPS2","pkg:PSP"})check(PathResetPolicy.preference(key));
        for(String key:new String[]{"platformImages","theme","unrelated","database","other:ra:MD"})check(!PathResetPolicy.preference(key));
        String pkg="io.orbit.launcher";check(PathResetPolicy.shared("Download/SnkwzDeck/key/uuid/",pkg,pkg));
        for(String path:new String[]{"Download/SnkwzDeck2/","Download/SnkwzDeck/../CPS2/","Download/SnkwzDeck/./","DCIM/SharedFolder/","CPS2/imgs/"})check(!PathResetPolicy.shared(path,pkg,pkg));check(!PathResetPolicy.shared("Download/SnkwzDeck/","other.app",pkg));
        Path base=Files.createTempDirectory("snkwz-reset-test"),outside=Files.createTempDirectory("snkwz-reset-originals");
        try{
            Files.write(outside.resolve("armwar.zip"),new byte[]{1});Files.createDirectories(outside.resolve("imgs"));Files.write(outside.resolve("imgs/armwar.png"),new byte[]{2});
            Files.createDirectories(base.resolve("rom-share/key"));Files.write(base.resolve("rom-share/key/copy.zip"),new byte[]{1});Files.createSymbolicLink(base.resolve("rom-share/key/originals"),outside);Files.createDirectories(base.resolve("rom-dat"));Files.write(base.resolve("rom-dat/CPS2.xml"),new byte[]{3});
            check(PathResetPolicy.deleteCache(base.toFile(),"rom-share",new RomPreparation())==2);check(!Files.exists(base.resolve("rom-share")));check(Files.exists(outside.resolve("armwar.zip")));check(Files.exists(outside.resolve("imgs/armwar.png")));check(Files.exists(base.resolve("rom-dat/CPS2.xml")));
            try{PathResetPolicy.deleteCache(base.toFile(),"rom-dat",new RomPreparation());throw new AssertionError();}catch(IOException expected){}
            try{PathResetPolicy.deleteCache(base.toFile(),"../originals",new RomPreparation());throw new AssertionError();}catch(IOException expected){}
            Files.createDirectories(base.resolve("rom-share"));Files.write(base.resolve("rom-share/copy.zip"),new byte[]{1});RomPreparation canceled=new RomPreparation();canceled.cancel("test");try{PathResetPolicy.deleteCache(base.toFile(),"rom-share",canceled);throw new AssertionError();}catch(InterruptedIOException expected){}check(Files.exists(base.resolve("rom-share/copy.zip")));
            check(PathResetPolicy.deleteCache(base.toFile(),"rom-share",new RomPreparation())==1);check(PathResetPolicy.deleteCache(base.toFile(),"rom-share",new RomPreparation())==0);
        }finally{for(Path root:new Path[]{base,outside})try(java.util.stream.Stream<Path> paths=Files.walk(root)){for(Path path:paths.sorted(java.util.Comparator.reverseOrder()).toArray(Path[]::new))Files.delete(path);}}
        System.out.println("Path reset policy passed: preference scope, app ownership, cache whitelist, original ROM/cover preservation, symbolic-link isolation, cancellation and repeat cleanup.");
    }
}
