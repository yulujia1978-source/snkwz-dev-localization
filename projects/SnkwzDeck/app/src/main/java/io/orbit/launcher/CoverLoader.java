package io.orbit.launcher;
import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.util.*;
import android.widget.ImageView;
import java.io.*;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;

/** Independent bounded I/O, resolution-aware thumbnails, and recycled-view binding guards. */
final class CoverLoader {
 final Context context;final Handler main=new Handler(Looper.getMainLooper());
 final ThreadPoolExecutor workers=new ThreadPoolExecutor(2,2,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(32));
 final ScheduledExecutorService timer=Executors.newSingleThreadScheduledExecutor();final Set<RomPreparation> active=new HashSet<>();
 final LruCache<String,Bitmap> cache=new LruCache<String,Bitmap>(32*1024*1024){protected int sizeOf(String k,Bitmap b){return b.getAllocationByteCount();}};
 final Map<String,String> failed=new LinkedHashMap<>();final WeakHashMap<ImageView,Binding> bindings=new WeakHashMap<>();final File thumbnails;
 volatile int generation;volatile boolean closed;
 static final class Binding {final WeakReference<ImageView> view;final String uri,key;final int page,width,height;final Runnable success;final java.util.function.Consumer<String> failure;volatile RomPreparation task;Runnable queued,retry;
  Binding(ImageView v,String uri,String key,int page,int width,int height,Runnable success,java.util.function.Consumer<String> failure){view=new WeakReference<>(v);this.uri=uri;this.key=key;this.page=page;this.width=width;this.height=height;this.success=success;this.failure=failure;}}
 CoverLoader(Context c){context=c.getApplicationContext();thumbnails=new File(context.getCacheDir(),"cover-thumbnails-v1");}
 boolean valid(Binding b){ImageView v=b.view.get();return !closed&&b.page==generation&&v!=null&&bindings.get(v)==b;}
 void clear(ImageView view){Binding b=bindings.remove(view);if(b!=null){if(b.task!=null)b.task.cancel("封面卡片已复用");if(b.queued!=null)workers.remove(b.queued);if(b.retry!=null)main.removeCallbacks(b.retry);}}
 void reset(){generation++;for(ImageView v:new ArrayList<>(bindings.keySet()))clear(v);workers.getQueue().clear();synchronized(active){for(RomPreparation task:active)task.cancel("封面页面已切换");}}
 void retry(){synchronized(failed){failed.clear();}CompletableFuture.runAsync(()->{synchronized(thumbnails){File[] files=thumbnails.listFiles();if(files!=null)for(File f:files)f.delete();}});cache.evictAll();}
 void load(ImageView view,String value,String stamp,Runnable success){load(view,value,stamp,success,error->{});}
 void load(ImageView view,String value,String stamp,Runnable success,java.util.function.Consumer<String> failure){load(view,value,stamp,512,768,success,failure);}
 void load(ImageView view,String value,String stamp,int width,int height,Runnable success,java.util.function.Consumer<String> failure){
  clear(view);if(value==null||value.isEmpty()||closed)return;int w=CoverGridPolicy.bucket(width),h=Math.max(128,Math.min(1536,CoverGridPolicy.bucket(height)));
  String key=value+"|"+stamp+"|"+w+"x"+h;Binding b=new Binding(view,value,key,generation,w,h,success,failure);bindings.put(view,b);Bitmap hit=cache.get(key);if(hit!=null){view.setImageBitmap(hit);success.run();return;}
  synchronized(failed){String reason=failed.get(key);if(reason!=null){failure.accept(reason);return;}}enqueue(b);
 }
 void enqueue(Binding b){if(!valid(b))return;b.queued=()->decode(b);try{workers.execute(b.queued);}catch(RejectedExecutionException ignored){if(!closed){b.retry=()->enqueue(b);main.postDelayed(b.retry,80);}}}
 void decode(Binding b){if(b.page!=generation||closed)return;RomPreparation task=new RomPreparation(10_000,10_000);b.task=task;CancellationSignal signal=new CancellationSignal();task.onCancel(signal::cancel);synchronized(active){active.add(task);}ScheduledFuture<?> timeout=null;
  try{task.check();timeout=timer.schedule(()->task.cancel("封面读取超过 10 秒"),10,TimeUnit.SECONDS);Bitmap bitmap=readThumbnail(b.key);if(bitmap==null){Uri uri=Uri.parse(b.uri);if(!"content".equals(uri.getScheme())&&!"file".equals(uri.getScheme()))throw new IOException("不支持的封面地址");
   ParcelFileDescriptor descriptor=context.getContentResolver().openFileDescriptor(uri,"r",signal);if(descriptor==null)throw new IOException("无法打开封面文件");byte[] bytes;
   try(InputStream input=task.input(new ParcelFileDescriptor.AutoCloseInputStream(descriptor));ByteArrayOutputStream output=new ByteArrayOutputStream()){byte[] buffer=new byte[16384];int n;while((n=input.read(buffer))!=-1){task.check();if(output.size()+n>12*1024*1024)throw new IOException("封面超过 12 MiB");output.write(buffer,0,n);}bytes=output.toByteArray();}
   BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
   if(options.outWidth<=0||options.outHeight<=0||options.outWidth>32000||options.outHeight>32000)throw new IOException("封面图片损坏、尺寸过大或格式不支持");
   options.inSampleSize=CoverGridPolicy.sample(options.outWidth,options.outHeight,b.width,b.height);while((long)(options.outWidth/options.inSampleSize)*(options.outHeight/options.inSampleSize)>8_000_000)options.inSampleSize*=2;
   task.check();options.inJustDecodeBounds=false;bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);task.check();if(bitmap==null)throw new IOException("封面解码失败");
   float scale=Math.min(1,Math.max((float)b.width/bitmap.getWidth(),(float)b.height/bitmap.getHeight()));scale=Math.min(scale,2048f/Math.max(bitmap.getWidth(),bitmap.getHeight()));if(scale<1){Bitmap resized=Bitmap.createScaledBitmap(bitmap,Math.max(1,Math.round(bitmap.getWidth()*scale)),Math.max(1,Math.round(bitmap.getHeight()*scale)),true);if(resized!=bitmap)bitmap.recycle();bitmap=resized;}task.check();writeThumbnail(b.key,bitmap,task);
  }task.check();if(b.page!=generation||closed)return;cache.put(b.key,bitmap);Bitmap ready=bitmap;main.post(()->{if(valid(b)){b.view.get().setImageBitmap(ready);b.success.run();}});
  }catch(IOException|RuntimeException e){if(task.reason==null||task.reason.equals("封面读取超过 10 秒")){String reason=task.reason==null?(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage()):task.reason;Log.w("SnkwzCover","cover_failed uri="+b.uri+" reason="+reason,e);new RomAccess(context).diagnostic("cover_load_failed uri="+b.uri+" reason="+reason);synchronized(failed){if(failed.size()>=1000)failed.clear();failed.put(b.key,reason);}main.post(()->{if(valid(b))b.failure.accept(reason);});}}
  finally{if(timeout!=null)timeout.cancel(false);synchronized(active){active.remove(task);}}
 }
 File thumbnail(String key){try{byte[] digest=MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));StringBuilder name=new StringBuilder();for(byte v:digest)name.append(String.format(Locale.ROOT,"%02x",v&255));return new File(thumbnails,name+".png");}catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}}
 Bitmap readThumbnail(String key){synchronized(thumbnails){File f=thumbnail(key);if(!f.isFile())return null;Bitmap bitmap=BitmapFactory.decodeFile(f.getPath());if(bitmap==null)f.delete();else f.setLastModified(System.currentTimeMillis());return bitmap;}}
 void writeThumbnail(String key,Bitmap bitmap,RomPreparation task){synchronized(thumbnails){File tmp=null;try{if(!thumbnails.isDirectory()&&!thumbnails.mkdirs())return;tmp=File.createTempFile("thumb-",".tmp",thumbnails);try(OutputStream out=task.output(new FileOutputStream(tmp))){if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,out))return;}task.check();File dest=thumbnail(key);if(!tmp.renameTo(dest))return;File[] files=thumbnails.listFiles();if(files==null)return;Arrays.sort(files,Comparator.comparingLong(File::lastModified));long total=0;for(File f:files)total+=f.length();for(File f:files){if(total<=64*1024*1024)break;long bytes=f.length();if(f.delete())total-=bytes;}}catch(IOException|RuntimeException e){Log.d("SnkwzCover","thumbnail_cache_write_skipped",e);}finally{if(tmp!=null&&tmp.exists())tmp.delete();}}}
 void close(){closed=true;reset();workers.shutdownNow();timer.shutdownNow();main.removeCallbacksAndMessages(null);cache.evictAll();}
}
