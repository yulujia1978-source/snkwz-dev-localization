package io.orbit.launcher;

import java.io.*;
import java.util.*;

/** One launch owns its cancellation state and streams; no provider I/O runs on the UI. */
final class RomPreparation {
    static final long IDLE_TIMEOUT_MS=30_000, TOTAL_TIMEOUT_MS=10*60_000;
    final long idleLimit,totalLimit;
    RomPreparation(){this(IDLE_TIMEOUT_MS,TOTAL_TIMEOUT_MS);}
    RomPreparation(long idle,long total){idleLimit=idle;totalLimit=total;}
    final long started=System.nanoTime();
    volatile long activity=started, bytes, expected=-1;volatile String stage="读取 ROM 信息", reason;
    private final Set<Closeable> streams=Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<Runnable> cancellation=new ArrayList<>();
    long elapsed(){return (System.nanoTime()-started)/1_000_000;}
    String timeout(){return timeout(System.nanoTime());}
    String timeout(long now){if((now-started)/1_000_000>=totalLimit)return "准备游戏超过 10 分钟："+stage;if((now-activity)/1_000_000>=idleLimit)return "30 秒没有读取或写入进展："+stage;return null;}
    void check()throws InterruptedIOException{if(reason!=null||Thread.currentThread().isInterrupted())throw new InterruptedIOException(reason==null?"准备已取消":reason);String timeout=timeout();if(timeout!=null)throw new InterruptedIOException(timeout);}
    void stage(String value)throws IOException{check();stage=value;bytes=0;expected=-1;activity=System.nanoTime();}
    void moved(int n)throws IOException{check();if(n>0){bytes+=n;activity=System.nanoTime();}}
    synchronized void onCancel(Runnable action){if(reason==null)cancellation.add(action);else async(action);}
    synchronized void cancel(String message){if(reason!=null)return;reason=message;for(Runnable action:cancellation)async(action);for(Closeable stream:new ArrayList<>(streams))async(()->{try{stream.close();}catch(IOException ignored){}});}
    static void async(Runnable action){Thread thread=new Thread(action,"rom-cancel");thread.setDaemon(true);thread.start();}
    synchronized void add(Closeable stream)throws IOException{if(reason!=null){async(()->{try{stream.close();}catch(IOException ignored){}});check();}streams.add(stream);}
    synchronized void remove(Closeable stream){streams.remove(stream);}
    InputStream input(InputStream raw)throws IOException{add(raw);return new FilterInputStream(raw){public int read(byte[] b,int o,int n)throws IOException{check();int count=in.read(b,o,n);moved(count);return count;}public int read()throws IOException{check();int n=in.read();moved(n<0?0:1);return n;}public void close()throws IOException{try{super.close();}finally{remove(raw);}}};}
    OutputStream output(OutputStream raw)throws IOException{add(raw);return new FilterOutputStream(raw){public void write(byte[] b,int o,int n)throws IOException{check();out.write(b,o,n);check();activity=System.nanoTime();}public void write(int n)throws IOException{check();out.write(n);check();activity=System.nanoTime();}public void close()throws IOException{try{super.close();}finally{remove(raw);}}};}
}
