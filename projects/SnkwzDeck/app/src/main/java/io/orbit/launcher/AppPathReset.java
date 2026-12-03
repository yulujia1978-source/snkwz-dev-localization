package io.orbit.launcher;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import java.io.*;
import java.util.*;

/** Does not traverse, delete or write into any granted ROM source tree. */
final class AppPathReset {
    final Context context;final SharedPreferences prefs;final RomPreparation task;
    volatile boolean committed;volatile long files,grants;final List<String> errors=new ArrayList<>();
    AppPathReset(Context c,SharedPreferences p,RomPreparation t){context=c.getApplicationContext();prefs=p;task=t;}
    interface Step {void run()throws Exception;}
    void step(String label,Step step)throws IOException{task.stage(label);try{step.run();}catch(Exception e){task.check();errors.add(label+"："+e.getMessage());android.util.Log.w("SnkwzReset",label,e);}}
    void run()throws IOException{
        task.stage("清除目录和模拟器路径配置");SharedPreferences.Editor edit=prefs.edit();for(String key:prefs.getAll().keySet())if(PathResetPolicy.preference(key))edit.remove(key);
        // Failed grant releases must not be rediscovered by legacy automatic recovery.
        edit.putBoolean("scan:recoverGrants",false);if(!edit.commit())throw new IOException("路径设置保存失败，尚未清理缓存");committed=true;
        step("释放旧目录授权",()->{for(UriPermission permission:new ArrayList<>(context.getContentResolver().getPersistedUriPermissions())){task.check();int flags=(permission.isReadPermission()?Intent.FLAG_GRANT_READ_URI_PERMISSION:0)|(permission.isWritePermission()?Intent.FLAG_GRANT_WRITE_URI_PERMISSION:0);try{context.getContentResolver().releasePersistableUriPermission(permission.getUri(),flags);grants++;}catch(SecurityException e){errors.add("释放授权失败："+permission.getUri());}task.activity=System.nanoTime();}});
        step("撤销旧启动副本授权",()->context.revokeUriPermission(Uri.parse("content://"+context.getPackageName()+".roms/"),Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION));
        if(Build.VERSION.SDK_INT>=29)step("清理应用生成的共享 ROM 副本",this::shared);
        step("清理应用内部 ROM 副本",()->files+=PathResetPolicy.deleteCache(context.getCacheDir(),"rom-share",task));
        step("清理应用外部 ROM 副本",()->{File root=context.getExternalFilesDir(null);if(root!=null)files+=PathResetPolicy.deleteCache(root,"rom-launch",task);});
        step("清理 ROM 缓存索引",()->files+=PathResetPolicy.deleteCache(context.getFilesDir(),"rom-copy-index",task));
        step("清理扫描路径索引",()->{if(context.getDatabasePath("rom-scan-index.db").exists()&&!context.deleteDatabase("rom-scan-index.db"))throw new IOException("扫描索引未删除，请重试");});
        task.check();
    }
    @android.annotation.TargetApi(29)
    void shared()throws IOException{
        ContentResolver resolver=context.getContentResolver();CancellationSignal signal=new CancellationSignal();task.onCancel(signal::cancel);
        Uri collection=MediaStore.setIncludePending(MediaStore.Downloads.EXTERNAL_CONTENT_URI);
        Cursor raw=resolver.query(collection,new String[]{"_id","relative_path","owner_package_name"},"relative_path LIKE ? AND owner_package_name=?",new String[]{"Download/SnkwzDeck/%",context.getPackageName()},null,signal);
        if(raw==null)throw new IOException("系统共享缓存查询没有返回结果");task.add(raw);
        try(Cursor cursor=raw){while(cursor.moveToNext()){
            task.check();String path=cursor.getString(1),owner=cursor.getString(2);if(!PathResetPolicy.shared(path,owner,context.getPackageName()))continue;
            Uri uri=ContentUris.withAppendedId(collection,cursor.getLong(0));try{task.check();int deleted=resolver.delete(uri,"relative_path=? AND owner_package_name=?",new String[]{path,context.getPackageName()});if(deleted==1)files++;else errors.add("共享副本未删除："+uri);}catch(RuntimeException e){task.check();errors.add("共享副本清理失败："+uri+" · "+e.getMessage());}task.activity=System.nanoTime();
        }}finally{task.remove(raw);}
    }
    String summary(){return "路径配置已重置，释放 "+grants+" 项授权，清理 "+files+" 个副本/缓存文件。\n请重新导入游戏目录并配置模拟器。"+(errors.isEmpty()?"":"\n\n部分缓存或授权未清理，可再次执行：\n"+String.join("\n",errors.subList(0,Math.min(8,errors.size()))));}
}
