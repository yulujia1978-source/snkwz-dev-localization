package io.orbit.launcher;
import android.content.Context;
import android.os.Build;
import java.io.*;
import java.util.concurrent.*;

/** Only bounded, generated commands. Never alters SELinux, /system or input device permissions. */
final class RootInputBridge {
    static String quote(String value){return "'"+value.replace("'","'\"'\"'")+"'";}
    static File helper(Context context)throws IOException{
        boolean arm=false;for(String abi:Build.SUPPORTED_ABIS)if(abi.equals("arm64-v8a"))arm=true;if(!arm)throw new IOException("全局输入功能当前仅支持 ARM64 掌机");
        File dir=new File(context.getFilesDir(),"root-input");if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("无法创建输入服务目录");File target=new File(dir,"helper-0.1.43");
        if(!target.isFile()){File temp=File.createTempFile("helper-",".part",dir);try{try(InputStream in=context.getAssets().open("root-input/snkwz-input-arm64");OutputStream out=new FileOutputStream(temp)){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}java.nio.file.Files.move(temp.toPath(),target.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);}finally{temp.delete();}}
        if(!target.setExecutable(true,true))throw new IOException("无法设置输入助手执行权限");return target;
    }
    static Process openSu()throws IOException{IOException last=null;for(String candidate:new String[]{"su","/system/bin/su","/system/xbin/su","/sbin/su","/su/bin/su","/debug_ramdisk/su"})try{return new ProcessBuilder(candidate).start();}catch(IOException e){last=e;}throw new RootShell.RootUnavailable("未找到可执行 su，已使用普通权限模式："+(last==null?"unknown":last.getMessage()));}
    static Process spawn(String command)throws IOException{return RootShell.start(RootInputBridge::openSu,command,true,p->{});}
    static final class Command {
        volatile Process process;volatile boolean cancelled;
        void cancel(){cancelled=true;Process p=process;if(p!=null)RootShell.terminate(p);}
        String run(String command,long timeout)throws Exception{return execute(command,timeout,false);}
        String runHelper(String command,long timeout)throws Exception{return execute(command,timeout,true);}
        String execute(String command,long timeout,boolean helper)throws Exception{if(cancelled)throw new IOException("操作已取消");RootShell.Result result=RootShell.run(RootInputBridge::openSu,command,helper,timeout,p->{process=p;if(cancelled){cancel();throw new IOException("操作已取消");}});android.util.Log.i("SnkwzRootInput",result.diagnostic());return result.stdout;}
    }
    static String query(String command,long timeout)throws Exception{return new Command().run(command,timeout);}
    static void log(Context context,String text){android.util.Log.i("SnkwzRootInput",text);synchronized(RootInputBridge.class){try(FileOutputStream out=new FileOutputStream(new File(context.getFilesDir(),"root-input.log"),true)){out.write((System.currentTimeMillis()+" "+text+"\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));}catch(IOException ignored){}}}
    static void ordinaryMode(Context context,String reason){context.getSharedPreferences("orbit",0).edit().putBoolean("rootinput:enabled",false).putString("rootinput:status","普通权限模式："+reason).apply();log(context,"root_unavailable ordinary_mode "+reason);}
}
