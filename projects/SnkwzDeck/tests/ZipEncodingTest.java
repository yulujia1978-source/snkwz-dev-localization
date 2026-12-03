package io.orbit.launcher;
import java.nio.file.*;
import java.nio.charset.Charset;
import java.util.zip.*;
public final class ZipEncodingTest {
    static void check(String encoding,String name,String expected)throws Exception{
        Path file=Files.createTempFile("zip-encoding-",".zip");
        try{
            try(ZipOutputStream out=new ZipOutputStream(Files.newOutputStream(file),Charset.forName(encoding))){out.putNextEntry(new ZipEntry(name));out.closeEntry();}
            String result=RomPlatform.fromFile(file.toFile());if(!expected.equals(result))throw new AssertionError(encoding+": "+result);
        }finally{Files.delete(file);}
    }
    public static void main(String[] args)throws Exception{
        check("UTF-8","中文 游戏.sfc","SFC");
        check("GB18030","中文 游戏.smc","SFC");
        check("CP437","café.gen","MD");
        Path bad=Files.createTempFile("zip-invalid-",".zip");
        try{Files.write(bad,new byte[]{0,1,2});try{RomPlatform.fromFile(bad.toFile());throw new AssertionError("Corrupt zip accepted");}catch(java.io.IOException expected){}}
        finally{Files.delete(bad);}
        System.out.println("UTF-8, GB18030, CP437 and corrupt ZIP checks passed");
    }
}
