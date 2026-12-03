package io.orbit.launcher;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Only frontend path state and explicitly named application cache directories are disposable. */
final class PathResetPolicy {
    static boolean preference(String key){return key.equals("games")||key.equals("pending")||key.equals("pending:dat")||key.equals("pending:bios")||key.startsWith("source:")||key.startsWith("bios:")||key.startsWith("emu:")||key.startsWith("scan:")||key.startsWith("fav:")||key.startsWith("ra:")||key.startsWith("pkg:");}
    static boolean shared(String path,String owner,String app){
        if(!app.equals(owner)||path==null||!path.startsWith("Download/SnkwzDeck/"))return false;
        for(String part:path.split("/"))if(part.equals("..")||part.equals(".")||part.contains("\\"))return false;
        return true;
    }
    static long deleteCache(File base,String name,RomPreparation task)throws IOException{
        if(!Arrays.asList("rom-share","rom-launch","rom-copy-index").contains(name))throw new IOException("拒绝清理非缓存目录："+name);
        File root=new File(base,name);if(!Files.exists(root.toPath(),LinkOption.NOFOLLOW_LINKS))return 0;
        // Walk without following symbolic links; a cache link can never delete its target.
        final long[] count={0};Files.walkFileTree(root.toPath(),new SimpleFileVisitor<Path>(){
            public FileVisitResult preVisitDirectory(Path path,java.nio.file.attribute.BasicFileAttributes attrs)throws IOException{task.check();task.activity=System.nanoTime();return FileVisitResult.CONTINUE;}
            public FileVisitResult visitFile(Path path,java.nio.file.attribute.BasicFileAttributes attrs)throws IOException{task.check();Files.delete(path);count[0]++;task.activity=System.nanoTime();return FileVisitResult.CONTINUE;}
            public FileVisitResult postVisitDirectory(Path path,IOException error)throws IOException{task.check();if(error!=null)throw error;Files.delete(path);task.activity=System.nanoTime();return FileVisitResult.CONTINUE;}
        });return count[0];
    }
}
