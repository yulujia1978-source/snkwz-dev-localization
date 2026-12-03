package io.orbit.launcher;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
public class RomPreparationTest {
    static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args)throws Exception {
        RomPreparation active=new RomPreparation();
        check(active.timeout(active.started+29_000_000_000L)==null);
        check(active.timeout(active.started+31_000_000_000L).contains("30 秒"));
        active.activity=active.started+599_000_000_000L;
        check(active.timeout(active.started+601_000_000_000L).contains("10 分钟"));
        RomPreparation count=new RomPreparation();count.stage("复制");
        try(InputStream in=count.input(new ByteArrayInputStream(new byte[100]));OutputStream out=count.output(new ByteArrayOutputStream())){RomReferences.copy(in,out,100);}
        check(count.bytes==100); // Writes must not double count copy progress.
        CountDownLatch entered=new CountDownLatch(1),closed=new CountDownLatch(1);
        RomPreparation canceled=new RomPreparation();
        InputStream blocking=canceled.input(new InputStream(){public int read()throws IOException{entered.countDown();try{closed.await();}catch(InterruptedException e){throw new IOException(e);}return 1;}public void close(){closed.countDown();}});
        FutureTask<Boolean> read=new FutureTask<>(()->{try{blocking.read();return false;}catch(InterruptedIOException expected){return true;}});
        Thread thread=new Thread(read);thread.start();check(entered.await(2,TimeUnit.SECONDS));
        canceled.cancel("用户取消");check(read.get(2,TimeUnit.SECONDS));
        check(closed.getCount()==0);
        try{canceled.stage("不能继续发布");throw new AssertionError();}catch(InterruptedIOException expected){}
        CountDownLatch late=new CountDownLatch(1);canceled.onCancel(()->late.countDown());check(late.await(2,TimeUnit.SECONDS));
        SharedRomCacheTest.Backend backend=new SharedRomCacheTest.Backend(){public boolean unchanged(SharedRomCache.Item item){return true;}public InputStream read(SharedRomCache.Item item)throws IOException{throw new InterruptedIOException("校验取消");}};
        SharedRomCache.Source source=SharedRomCacheTest.source("game.gba","abc",false);
        SharedRomCache.Item item=new SharedRomCache.Item("1","/cache/game.gba","game.gba");item.size=3;item.digest="verified";
        Map<String,SharedRomCache.Item> items=new HashMap<>();items.put(source.relative,item);
        check(SharedRomCache.valid(Arrays.asList(source),items,backend));check(backend.counter==0);
        SharedRomCacheTest.Backend canceledValidation=new SharedRomCacheTest.Backend(){public InputStream read(SharedRomCache.Item i)throws IOException{throw new InterruptedIOException("校验取消");}};
        try{SharedRomCache.valid(Arrays.asList(source),items,canceledValidation);throw new AssertionError("Cancellation swallowed");}catch(InterruptedIOException expected){}
        SharedRomCacheTest.Backend failedCopy=new SharedRomCacheTest.Backend();
        SharedRomCache.Source blocked=new SharedRomCache.Source("game.gba",3,()->{throw new InterruptedIOException("读取超时");},null);
        try{SharedRomCache.create(Arrays.asList(blocked),failedCopy);throw new AssertionError();}catch(InterruptedIOException expected){}
        check(failedCopy.data.isEmpty()&&failedCopy.deleted==1);
        for(String extension:new String[]{"gba","sfc","md","nes"}){
            SharedRomCacheTest.Backend platform=new SharedRomCacheTest.Backend();
            SharedRomCache.Source game=SharedRomCacheTest.source("同名游戏."+extension,"rom-data",false);
            Map<String,SharedRomCache.Item> prepared=SharedRomCache.create(Arrays.asList(game),platform);
            check(prepared.get(game.relative).path.endsWith("."+extension));check(SharedRomCache.valid(Arrays.asList(game),prepared,platform));
        }
        System.out.println("RomPreparationTest passed: deadlines, blocking stream cancellation, progress, fast reuse, canceled validation and cleanup");
    }
}
