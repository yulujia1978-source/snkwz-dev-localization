package io.orbit.launcher;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** A build-time SQLite index. Installation and queries run exclusively on background workers. */
final class ChineseNameStore implements ChineseNames.Index,AutoCloseable {
    final SQLiteDatabase db;final Map<String,ChineseNames.Match> cache=new HashMap<>();final Set<String> misses=new HashSet<>();
    ChineseNameStore(Context context)throws IOException{
        String version;try(InputStream in=context.getAssets().open("databases/rom-name-cn-version.txt")){version=new java.io.BufferedReader(new java.io.InputStreamReader(in,java.nio.charset.StandardCharsets.UTF_8)).readLine();if(version!=null)version=version.trim();}
        if(version==null||!version.matches("[a-f0-9]{64}-[0-9]+"))throw new IOException("中文索引版本无效");
        File dir=new File(context.getFilesDir(),"chinese-names");if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("无法创建中文索引目录");File target=new File(dir,version+".sqlite");
        if(!target.isFile()){File temp=File.createTempFile("names-",".part",dir);try{try(InputStream in=context.getAssets().open("databases/rom-name-cn.sqlite");OutputStream out=new FileOutputStream(temp)){byte[] buffer=new byte[65536];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);}Files.move(temp.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);}finally{temp.delete();}}
        try{db=SQLiteDatabase.openDatabase(target.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY|SQLiteDatabase.NO_LOCALIZED_COLLATORS);}catch(RuntimeException e){throw new IOException("无法打开中文名称索引",e);}
    }
    public ChineseNames.Match get(String platform,int kind,String key)throws IOException{
        String ck=platform+"|"+kind+"|"+key;if(cache.containsKey(ck))return cache.get(ck);if(misses.contains(ck))return null;
        try(Cursor cursor=db.rawQuery("SELECT n.cn,l.english,n.source FROM lookup l LEFT JOIN names n ON n.id=l.record_id WHERE l.platform=? AND l.kind=? AND l.key=?",new String[]{platform,String.valueOf(kind),key})){if(cursor.moveToFirst()){ChineseNames.Match result=new ChineseNames.Match(cursor.isNull(0)?null:cursor.getString(0),cursor.getString(1),cursor.getString(2));cache.put(ck,result);return result;}misses.add(ck);return null;}catch(RuntimeException e){throw new IOException("中文名称查询失败 platform="+platform+" key="+key,e);}
    }
    public void close(){db.close();}
}
