package io.orbit.launcher;
import java.nio.file.*;
import java.util.zip.*;
public final class RomPlatformTest {
    static void equal(String expected,String actual){if(!java.util.Objects.equals(expected,actual))throw new AssertionError(expected+" != "+actual);}
    static String archive(String... names)throws Exception{
        Path file=Files.createTempFile("platform-test-",".zip");
        try{
            try(ZipOutputStream out=new ZipOutputStream(Files.newOutputStream(file))){for(String name:names){out.putNextEntry(new ZipEntry(name));out.closeEntry();}}
            try(ZipFile zip=new ZipFile(file.toFile())){return RomPlatform.fromZip(zip);}
        }finally{Files.delete(file);}
    }
    public static void main(String[] args)throws Exception{
        equal("SFC",RomPlatform.fromName("中文.SFC"));equal("SFC",RomPlatform.fromName("game.smc"));
        equal("MD",RomPlatform.fromName("game.smd"));equal(null,RomPlatform.fromName("game.bin"));
        equal("SFC",archive("folder/","folder/game.sfc","readme.txt"));
        equal("MD",archive("game.gen"));equal(null,archive("game.sfc","other.md"));
        equal(null,archive("readme.txt"));equal("SFC",archive("game1.smc","game2.sfc"));
        System.out.println("SFC/MD raw and ZIP classification checks passed");
    }
}
