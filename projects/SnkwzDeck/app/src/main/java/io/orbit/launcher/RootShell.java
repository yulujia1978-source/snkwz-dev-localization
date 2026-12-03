package io.orbit.launcher;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

/** Interactive su protocol; no su command-line option is assumed. Shared by probes and live sessions. */
final class RootShell {
    static final String ROOT_OK="SNKWZ_ROOT_OK uid=0 mode=interactive-stdin";
    interface Starter {Process start()throws IOException;}
    interface Started {void accept(Process process)throws IOException;}
    static final class RootUnavailable extends IOException {RootUnavailable(String message){super(message);}}
    static final class Result {final String stdout,stderr;final int exitCode;Result(String o,String e,int c){stdout=o;stderr=e;exitCode=c;}boolean rooted(){return stdout.contains(ROOT_OK);}String diagnostic(){return "mode=interactive-stdin exit="+exitCode+" root="+rooted()+"\nstdout:\n"+stdout+"\nstderr:\n"+stderr;}}
    static String script(String command,boolean exec){if(command==null||command.trim().isEmpty()||command.indexOf('\u0000')>=0)throw new IllegalArgumentException("Root 命令无效");String guard="snkwz_uid=$(id -u)\nif [ \"$snkwz_uid\" != \"0\" ]; then printf 'SNKWZ_ROOT_DENIED uid=%s\\n' \"$snkwz_uid\" >&2; exit 77; fi\nprintf '"+ROOT_OK+"\\n'\n";
        // A live helper inherits stdin for PING/STOP. A trailing 'exit' would corrupt that protocol.
        return guard+(exec?"exec "+command+"\n":"("+command+")\nsnkwz_status=$?\nexit \"$snkwz_status\"\n");}
    static Process start(Starter starter,String command,boolean exec,Started started)throws IOException{Process p=starter.start();try{started.accept(p);OutputStream out=p.getOutputStream();out.write(script(command,exec).getBytes(StandardCharsets.UTF_8));out.flush();if(!exec)out.close();return p;}catch(Exception e){try{if(p.waitFor(500,TimeUnit.MILLISECONDS)){FutureTask<String> stdout=drain(p.getInputStream(),"root-start-stdout"),stderr=drain(p.getErrorStream(),"root-start-stderr");Result result=new Result(stdout.get(500,TimeUnit.MILLISECONDS),stderr.get(500,TimeUnit.MILLISECONDS),p.exitValue());if(!result.rooted())throw new RootUnavailable("Root 交互启动失败，已切换普通权限模式。\n"+result.diagnostic());throw new IOException("Root 标准输入写入失败。\n"+result.diagnostic(),e);}}catch(RootUnavailable unavailable){throw unavailable;}catch(IOException failure){throw failure;}catch(Exception ignored){}finally{terminate(p);}if(e instanceof IOException)throw (IOException)e;throw new IOException("Root 标准输入写入失败",e);}}
    static FutureTask<String> drain(InputStream in,String name){FutureTask<String> task=new FutureTask<>(()->{ByteArrayOutputStream out=new ByteArrayOutputStream();boolean truncated=false;try(InputStream stream=in){byte[] b=new byte[4096];int n;while((n=stream.read(b))!=-1){int keep=Math.min(n,Math.max(0,256*1024-out.size()));out.write(b,0,keep);if(keep<n)truncated=true;}}return out.toString("UTF-8")+(truncated?"\n[output truncated at 256 KiB]":"");});Thread thread=new Thread(task,name);thread.setDaemon(true);thread.start();return task;}
    static Result run(Starter starter,String command,boolean helper,long timeout,Started started)throws Exception{Process p=null;FutureTask<String> stdout=null,stderr=null;try{
        // Start readers before writing commands, because root implementations can print banners/prompts.
        p=starter.start();started.accept(p);stdout=drain(p.getInputStream(),"root-stdout");stderr=drain(p.getErrorStream(),"root-stderr");IOException writeFailure=null;try{OutputStream out=p.getOutputStream();out.write(script(command,helper).getBytes(StandardCharsets.UTF_8));out.flush();if(!helper)out.close();}catch(IOException failure){writeFailure=failure;}

        if(!p.waitFor(timeout,TimeUnit.MILLISECONDS))throw new IOException("Root 操作超时（"+timeout+"ms），请检查授权；已停止此次输入操作");
        Result result=new Result(stdout.get(1500,TimeUnit.MILLISECONDS),stderr.get(1500,TimeUnit.MILLISECONDS),p.exitValue());if(!result.rooted())throw new RootUnavailable("未取得 Root 权限，已切换普通权限模式。\n"+result.diagnostic());if(result.exitCode!=0||writeFailure!=null)throw new IOException("Root 命令失败。\n"+result.diagnostic()+(writeFailure==null?"":"\nstdin: "+writeFailure.getMessage()));return result;
    }catch(TimeoutException e){throw new IOException("Root 输出未结束，已停止操作",e);}catch(ExecutionException e){throw new IOException("Root 输出读取失败："+e.getCause().getMessage(),e.getCause());}finally{if(p!=null)terminate(p);if(stdout!=null)stdout.cancel(true);if(stderr!=null)stderr.cancel(true);}}
    static void terminate(Process p){Thread cleanup=new Thread(()->{try{p.getOutputStream().close();}catch(IOException ignored){}p.destroy();try{p.getInputStream().close();}catch(IOException ignored){}try{p.getErrorStream().close();}catch(IOException ignored){}},"root-process-cleanup");cleanup.setDaemon(true);cleanup.start();}
}
