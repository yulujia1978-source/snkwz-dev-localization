package io.orbit.launcher;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.os.storage.*;
import android.provider.*;
import java.io.*;
import java.util.*;

/** SAF is the source of truth; native paths are only an optimization. */
final class RomAccess {
    String platform;
    final Context context;final ContentResolver resolver;final RomPreparation task;final CancellationSignal signal=new CancellationSignal();
    RomAccess(Context c){this(c,new RomPreparation());}
    RomAccess(Context c,RomPreparation t){context=c.getApplicationContext();resolver=context.getContentResolver();task=t;task.onCancel(()->signal.cancel());}
    void stage(String value)throws IOException{task.stage(value);diagnostic("stage_start stage="+value+" elapsed_ms="+task.elapsed());}
    Cursor query(Uri uri,String[] columns,String where,String[] args,String order)throws IOException{stage("查询文件信息："+uri);Cursor cursor=resolver.query(uri,columns,where,args,order,signal);try{task.check();if(cursor!=null)task.add(cursor);}catch(IOException e){if(cursor!=null)RomPreparation.async(()->{try{cursor.close();}catch(Exception ignored){}});throw e;}diagnostic("query_complete uri="+uri+" elapsed_ms="+task.elapsed());return cursor==null?null:new android.database.CursorWrapper(cursor){public void close(){try{super.close();}finally{task.remove(cursor);}}};}
    static final class Prepared {final String path;final Uri uri;final List<Uri> grants;Prepared(String p,Uri u){this(p,u,Collections.singletonList(u));}Prepared(String p,Uri u,List<Uri> g){path=p;uri=u;grants=g;}}
    static final class Node {Uri uri;String name,parent,relative;long size=-1,modified=-1;}
    String direct(Uri uri){
        if("file".equals(uri.getScheme()))return readable(uri.getPath());
        if(!"com.android.externalstorage.documents".equals(uri.getAuthority()))return null;
        try{
            String id=DocumentsContract.getDocumentId(uri);int colon=id.indexOf(':');if(colon<0)return null;
            String volume=id.substring(0,colon),relative=id.substring(colon+1),root=null;
            if(volume.equals("primary"))root=Environment.getExternalStorageDirectory().getAbsolutePath();
            else {
                StorageManager manager=(StorageManager)context.getSystemService(Context.STORAGE_SERVICE);
                if(Build.VERSION.SDK_INT>=30)for(StorageVolume v:manager.getStorageVolumes())if(volume.equalsIgnoreCase(v.getUuid())&&v.getDirectory()!=null)root=v.getDirectory().getAbsolutePath();
                if(root==null&&volume.matches("[A-Za-z0-9-]+"))root="/storage/"+volume;
            }
            if(root==null)return null;
            return readable(RetroArchPaths.documentPath(id,root));
        }catch(Exception e){return null;}
    }
    private String readable(String path){return path!=null&&new File(path).isFile()&&new File(path).canRead()?path:null;}
    Node node(Uri uri,String parent,String relative)throws IOException {
        Node n=new Node();n.uri=uri;n.parent=parent;n.relative=relative;
        if("file".equals(uri.getScheme())){File f=new File(uri.getPath());n.name=f.getName();n.size=f.length();n.modified=f.lastModified();return n;}
        try(Cursor c=query(uri,new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_SIZE,DocumentsContract.Document.COLUMN_LAST_MODIFIED},null,null,null)){
            if(c==null||!c.moveToFirst())throw new IOException("无法读取 ROM，请重新授权原目录");
            n.name=c.getString(0);if(!c.isNull(1))n.size=c.getLong(1);if(!c.isNull(2))n.modified=c.getLong(2);
        }
        if(n.name==null)throw new IOException("ROM 文件名不可用");return n;
    }
    Node resolve(Node base,String reference)throws IOException {
        String relative=RomReferences.relative((base.relative.contains("/")?base.relative.substring(0,base.relative.lastIndexOf('/')+1):"")+reference);
        if("file".equals(base.uri.getScheme())){
            File actual=new File(new File(base.uri.getPath()).getParentFile(),reference.replace('\\','/'));
            if(!actual.isFile())throw new IOException("缺少配套文件："+reference);
            return node(Uri.fromFile(actual),null,relative);
        }
        if(base.parent==null||base.parent.isEmpty())throw new IOException("此游戏包含配套文件，请重新导入其文件夹以保存目录信息");
        // Resolve descendant references by querying names, never guessing document IDs.
        String parent=base.parent;String ref=reference.replace('\\','/');
        if(ref.startsWith("../")||ref.contains("/../"))throw new IOException("配套文件引用上级目录，请将入口与配套文件整理到同一目录");
        String[] parts=RomReferences.relative(ref).split("/");Uri target=null;
        for(int i=0;i<parts.length;i++){
            String found=null,mime=null,foldedId=null,foldedMime=null;int foldedCount=0;
            try(Cursor c=query(DocumentsContract.buildChildDocumentsUriUsingTree(base.uri,parent),new String[]{"document_id","_display_name","mime_type"},null,null,null)){
                if(c!=null)while(c.moveToNext()){task.check();if(parts[i].equals(c.getString(1))){found=c.getString(0);mime=c.getString(2);break;}if(parts[i].equalsIgnoreCase(c.getString(1))){foldedId=c.getString(0);foldedMime=c.getString(2);foldedCount++;}}
            }
            if(found==null&&foldedCount==1){found=foldedId;mime=foldedMime;}if(found==null&&foldedCount>1)throw new IOException("配套文件大小写名称不唯一："+reference);
            if(found==null)throw new IOException("缺少配套文件："+reference);
            target=DocumentsContract.buildDocumentUriUsingTree(base.uri,found);
            if(i==parts.length-1){if(DocumentsContract.Document.MIME_TYPE_DIR.equals(mime))throw new IOException("游戏引用了目录："+reference);return node(target,parent,relative);}
            if(!DocumentsContract.Document.MIME_TYPE_DIR.equals(mime))throw new IOException("配套文件路径不是目录："+reference);
            parent=found;
        }
        throw new IOException("无效配套文件路径");
    }
    LinkedHashMap<String,Node> plan(Node entry)throws IOException {
        LinkedHashMap<String,Node> result=new LinkedHashMap<>();visit(entry,result,0);return result;
    }
    void visit(Node node,LinkedHashMap<String,Node> result,int depth)throws IOException {
        if(result.containsKey(node.relative))return;
        if(depth>16||result.size()>=1024)throw new IOException("游戏配套文件数量或嵌套过多");
        result.put(node.relative,node);if(!RomReferences.descriptor(node.name))return;
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(InputStream in=open(node)){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(bytes.size()+n>1024*1024)throw new IOException("游戏清单过大");bytes.write(b,0,n);}}
        for(String reference:RomReferences.parse(node.name,bytes.toByteArray()))try{visit(resolve(node,reference),result,depth+1);}catch(IOException e){task.check();if(!RomReferences.extension(node.name).equals("ccd")||!reference.endsWith(".sub")||!String.valueOf(e.getMessage()).startsWith("缺少配套文件"))throw e;diagnostic("optional_subchannel_absent source="+node.uri+" reference="+reference);}
    }
    InputStream open(Uri uri)throws IOException {stage("打开文件："+uri);ParcelFileDescriptor descriptor=resolver.openFileDescriptor(uri,"r",signal);if(descriptor==null)throw new IOException("无法读取 ROM："+uri);InputStream in=task.input(new ParcelFileDescriptor.AutoCloseInputStream(descriptor));try{task.check();stage("读取文件："+uri);return in;}catch(IOException e){RomPreparation.async(()->{try{in.close();}catch(IOException ignored){}});throw e;}}
    InputStream open(Node node)throws IOException{InputStream in=open(node.uri);task.expected=node.size;return in;}
    Prepared prepare(Uri source,String parent,boolean shared,boolean forceCopy,String system)throws IOException{platform=system;return prepare(source,parent,shared,forceCopy);}
    Prepared prepare(Uri source,String parent,boolean shared,boolean forceCopy)throws IOException {
        task.check();
        Node entry=node(source,parent,null);entry.relative=RomReferences.relative(entry.name.replace(':','_').replace('/','_').replace('\\','_'));
        String direct=direct(source);
        if(direct!=null&&!"file".equals(source.getScheme())&&!forceCopy&&!RomReferences.descriptor(entry.name)){try(InputStream permission=open(source)){}return new Prepared(direct,source);}
        if(entry.parent==null&&"com.android.externalstorage.documents".equals(source.getAuthority())){
            String id=DocumentsContract.getDocumentId(source);int slash=id.lastIndexOf('/');if(slash>=0)entry.parent=id.substring(0,slash);
        }
        LinkedHashMap<String,Node> files=plan(entry);if(PlatformCatalog.arcade(platform))arcadeFiles(entry,files);
        StringBuilder stamp=new StringBuilder(source.toString());if(PlatformCatalog.arcade(platform))stamp.append("|arcade-shortnames-v1");boolean stable=true;long total=0;
        for(Node n:files.values()){stamp.append('|').append(n.uri).append(':').append(n.size).append(':').append(n.modified);if(n.size<0||n.modified<=0)stable=false;if(n.size>0)total+=n.size;}
        if(!stable)for(Node n:files.values())try(InputStream in=open(n)){stamp.append("|content:").append(SharedRomCache.digest(in));}
        String key;
        try{byte[] hash=java.security.MessageDigest.getInstance("SHA-256").digest(stamp.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));StringBuilder s=new StringBuilder();for(byte b:hash)s.append(String.format(Locale.ROOT,"%02x",b&255));key=s.toString();}catch(Exception e){throw new IOException(e);}
        File storage=shared&&Build.VERSION.SDK_INT<29?context.getExternalFilesDir("rom-launch"):new File(context.getCacheDir(),"rom-share");
        if(storage==null)throw new IOException("启动副本存储不可用");
        storage.mkdirs();
        if(shared&&Build.VERSION.SDK_INT>=29)return publicCopy(files,entry,key);
        File directory=new File(storage,key);directory.mkdirs();ArrayList<Uri> grants=new ArrayList<>();
        for(Node n:files.values()){
            File output=new File(directory,n.relative);output.getParentFile().mkdirs();
            grants.add(shareUri(key,n.relative,shared));
            File verified=index("private-"+key+"-"+SharedRomCache.hash(n.relative));
            if(output.isFile()&&verified.isFile()&&(n.size<0||output.length()==n.size)){
                task.check();String recorded=new String(java.nio.file.Files.readAllBytes(verified.toPath()),java.nio.charset.StandardCharsets.UTF_8);
                if(recorded.equals(output.length()+":"+output.lastModified())){diagnostic("private_cache_metadata_reused output="+output);continue;}
            }
            if(output.isFile()&&(n.size<0||output.length()==n.size)){
                try(InputStream sourceStream=open(n);InputStream cacheStream=task.input(new FileInputStream(output))){
                    if(SharedRomCache.digest(sourceStream).equals(SharedRomCache.digest(cacheStream))){diagnostic("private_cache_reused source="+n.uri+" output="+output+" bytes="+output.length());java.nio.file.Files.write(verified.toPath(),(output.length()+":"+output.lastModified()).getBytes(java.nio.charset.StandardCharsets.UTF_8));continue;}
                    diagnostic("private_cache_invalid source="+n.uri+" output="+output);
                }
            }
            if(n.size>storage.getUsableSpace())throw new IOException("内部存储空间不足，无法准备 ROM 副本");
            File temp=File.createTempFile("rom-copy-",".part",output.getParentFile());
            try{
                java.security.MessageDigest digest;
                try{digest=java.security.MessageDigest.getInstance("SHA-256");}catch(java.security.NoSuchAlgorithmException e){throw new IOException(e);}
                long copied;try(InputStream in=new java.security.DigestInputStream(open(n),digest);FileOutputStream out=new FileOutputStream(temp)){copied=RomReferences.copy(in,task.output(out),n.size);out.getFD().sync();}
                String expected=SharedRomCache.hex(digest.digest());
                try(InputStream verify=task.input(new FileInputStream(temp))){if(!expected.equals(SharedRomCache.digest(verify)))throw new IOException("ROM 副本校验失败");}
                task.check();java.nio.file.Files.move(temp.toPath(),output.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                java.nio.file.Files.write(verified.toPath(),(output.length()+":"+output.lastModified()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                diagnostic("private_copy_complete source="+n.uri+" output="+output+" bytes="+copied+" sha256="+expected);
            }finally{if(temp.exists()&&!temp.delete())diagnostic("private_temp_cleanup_failed file="+temp);}
        }
        File file=new File(directory,entry.relative);
        Uri uri=shareUri(key,entry.relative,shared);
        return new Prepared(file.getAbsolutePath(),uri,grants);
    }
    void arcadeFiles(Node entry,LinkedHashMap<String,Node> files)throws IOException{
        RomDatabase database=new RomDatabase();database.tsv(context.getAssets().open("databases/fbneo.tsv"),"FBNeo");database.tsv(context.getAssets().open("databases/mame2003-plus.tsv"),"MAME2003+");java.io.File[] dats=new java.io.File(context.getFilesDir(),"rom-dat").listFiles();if(dats!=null)for(java.io.File dat:dats)if(dat.getName().endsWith(".xml"))try(InputStream input=task.input(new FileInputStream(dat))){database.xml(input,dat.getName().substring(0,dat.getName().length()-4),"用户 DAT");}
        String name=RomDatabase.base(entry.name);Set<String> visited=new HashSet<>();RomDatabase.Match match=database.match(entry.name,platform);boolean neo="Neo Geo".equals(platform)||(match!=null&&match.platform.equals("Neo Geo"));
        if(neo)optionalArcade(entry,"neogeo.zip",files);
        for(int depth=0;match!=null&&depth<32&&visited.add(name);depth++){
            for(String disk:match.disks){String relative=name+"/"+disk+(disk.toLowerCase(Locale.ROOT).endsWith(".chd")?"":".chd");Node node=resolve(entry,relative);files.put(node.relative,node);}
            if(match.parent.isEmpty())break;name=match.parent;optionalArcade(entry,name+".zip",files);match=database.match(name+".zip",platform);
        }
    }
    void optionalArcade(Node entry,String name,LinkedHashMap<String,Node> files)throws IOException{if(files.containsKey(name))return;if(entry.parent==null&&!"file".equals(entry.uri.getScheme())){diagnostic("arcade_optional_archive_parent_unknown name="+name);return;}try{Node node=resolve(entry,name);files.put(node.relative,node);}catch(IOException e){task.check();if(!String.valueOf(e.getMessage()).startsWith("缺少配套文件"))throw e;diagnostic("arcade_optional_archive_absent name="+name+" (may be non-merged set or emulator system BIOS)");}}
    Uri shareUri(String key,String relative,boolean external){
        Uri.Builder builder=new Uri.Builder().scheme("content").authority(context.getPackageName()+".roms");if(external)builder.appendPath("external");builder.appendPath(key);for(String part:relative.split("/"))builder.appendPath(part);return builder.build();
    }
    void diagnostic(String event){
        android.util.Log.i("SnkwzRomCopy",event);
        if(Looper.myLooper()==Looper.getMainLooper()){RomPreparation.async(()->diagnostic(event));return;}
        synchronized(RomAccess.class){
            File file=new File(context.getFilesDir(),"rom-launch.log");
            try{if(file.length()>512*1024){File old=new File(context.getFilesDir(),"rom-launch.previous.log");if(old.exists())old.delete();file.renameTo(old);}
                try(Writer writer=new OutputStreamWriter(new FileOutputStream(file,true),java.nio.charset.StandardCharsets.UTF_8)){writer.write(new java.util.Date()+" "+event+"\n");}
            }catch(IOException e){android.util.Log.w("SnkwzRomCopy","Unable to write diagnostic log",e);}
        }
    }
    File index(String key){File dir=new File(context.getFilesDir(),"rom-copy-index");dir.mkdirs();return new File(dir,key+".json");}
    Map<String,SharedRomCache.Item> loadIndex(File file){
        try{
            org.json.JSONArray array=new org.json.JSONArray(new String(java.nio.file.Files.readAllBytes(file.toPath()),java.nio.charset.StandardCharsets.UTF_8));
            Map<String,SharedRomCache.Item> items=new LinkedHashMap<>();
            for(int i=0;i<array.length();i++){org.json.JSONObject o=array.getJSONObject(i);SharedRomCache.Item item=new SharedRomCache.Item(o.getString("uri"),o.getString("path"),o.getString("name"));item.size=o.getLong("size");item.digest=o.getString("sha256");item.modified=o.optLong("modified",0);items.put(o.getString("relative"),item);}return items;
        }catch(Exception e){if(file.exists())diagnostic("index_invalid file="+file+" exception="+e);return null;}
    }
    void saveIndex(File file,Map<String,SharedRomCache.Item> items)throws IOException {
        File temp=File.createTempFile("index-",".part",file.getParentFile());
        try{
            org.json.JSONArray array=new org.json.JSONArray();
            for(Map.Entry<String,SharedRomCache.Item> entry:items.entrySet()){
                SharedRomCache.Item item=entry.getValue();org.json.JSONObject o=new org.json.JSONObject();o.put("relative",entry.getKey());o.put("uri",item.id);o.put("path",item.path);o.put("name",item.name);o.put("size",item.size);o.put("sha256",item.digest);o.put("modified",item.modified);array.put(o);
            }
            try(FileOutputStream out=new FileOutputStream(temp)){out.write(array.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));out.getFD().sync();}
            task.check();java.nio.file.Files.move(temp.toPath(),file.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }catch(Exception e){throw new IOException("无法保存 ROM 缓存索引",e);}finally{temp.delete();}
    }
    @android.annotation.TargetApi(29)
    final class MediaStoreBackend implements SharedRomCache.Store {
        final Uri collection=MediaStore.Downloads.EXTERNAL_CONTENT_URI;final String folder;
        MediaStoreBackend(String key){folder="Download/SnkwzDeck/"+key+"/"+UUID.randomUUID()+"/";}
        public boolean hierarchy(){return PlatformCatalog.arcade(platform);}
        public void log(String event){diagnostic("destination="+folder+" "+event);}
        public SharedRomCache.Item create(String name)throws IOException {
            Uri uri=null;
            try{
                ContentValues values=new ContentValues();String normalized=RomReferences.relative(name);String parentPath=normalized.contains("/")?normalized.substring(0,normalized.lastIndexOf('/')+1):"";values.put(MediaStore.MediaColumns.DISPLAY_NAME,new File(normalized).getName());
                String mime=android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(RomReferences.extension(name));
                values.put(MediaStore.MediaColumns.MIME_TYPE,mime==null?"application/octet-stream":mime);values.put(MediaStore.MediaColumns.RELATIVE_PATH,folder+parentPath);values.put(MediaStore.MediaColumns.IS_PENDING,1);
                log("insert requested="+name+" mime="+values.getAsString(MediaStore.MediaColumns.MIME_TYPE));
                stage("创建共享副本："+name);uri=resolver.insert(collection,values);task.check();if(uri==null)throw new IOException("系统无法创建共享启动副本");
                try(Cursor c=query(uri,new String[]{"_data","_display_name","relative_path","is_pending","_size"},null,null,null)){
                    if(c==null||!c.moveToFirst())throw new IOException("系统无法返回副本信息");
                    log("insert_result uri="+uri+" path="+c.getString(0)+" actual_name="+c.getString(1)+" relative_path="+c.getString(2)+" pending="+c.getInt(3)+" size="+c.getString(4));
                    String path=c.getString(0),actual=c.getString(1);
                    if(path==null||actual==null)throw new IOException("系统返回无效的共享副本路径");
                    return new SharedRomCache.Item(uri.toString(),path,actual);
                }
            }catch(Exception e){log("insert_failed uri="+uri+" exception="+android.util.Log.getStackTraceString(e));if(uri!=null)try{resolver.delete(uri,null,null);}catch(Exception cleanup){log("insert_cleanup_failed uri="+uri+" exception="+cleanup);e.addSuppressed(cleanup);}throw new IOException("创建启动副本失败："+e.getMessage(),e);}
        }
        public OutputStream write(SharedRomCache.Item item)throws IOException {long expected=task.expected;stage("打开副本写入："+item.id);ParcelFileDescriptor fd=resolver.openFileDescriptor(Uri.parse(item.id),"w",signal);if(fd==null)throw new IOException("无法写入启动副本");OutputStream out=task.output(new ParcelFileDescriptor.AutoCloseOutputStream(fd));stage("复制 ROM："+item.name);task.expected=expected;return out;}
        public InputStream read(SharedRomCache.Item item)throws IOException {
            Uri uri=Uri.parse(item.id);
            try(Cursor c=query(uri,new String[]{"_data","_display_name"},null,null,null)){
                if(c==null||!c.moveToFirst()||!item.path.equals(c.getString(0))||!item.name.equals(c.getString(1)))throw new IOException("缓存记录指向不存在或已移动的副本");
            }
            InputStream input=open(uri);task.expected=item.size;return input;
        }
        public boolean unchanged(SharedRomCache.Item item)throws IOException {
            if(item.modified<=0)return false;
            stage("检查已缓存 ROM："+item.name);
            try(Cursor c=query(Uri.parse(item.id),new String[]{"_data","_display_name","is_pending"},null,null,null)){
                if(c==null||!c.moveToFirst()||c.getInt(2)!=0||!item.path.equals(c.getString(0))||!item.name.equals(c.getString(1)))return false;
            }
            File f=new File(item.path);return f.isFile()&&f.canRead()&&f.length()==item.size&&f.lastModified()==item.modified;
        }
        public void publish(SharedRomCache.Item item)throws IOException {
            stage("发布共享副本："+item.name);ContentValues done=new ContentValues();done.put(MediaStore.MediaColumns.IS_PENDING,0);
            if(resolver.update(Uri.parse(item.id),done,null,null)!=1)throw new IOException("无法完成共享副本写入");
            // MediaProvider renames .pending-* files at publication; query the final native path.
            String previous=item.path;
            try(Cursor c=query(Uri.parse(item.id),new String[]{"_data","_display_name","is_pending"},null,null,null)){
                if(c==null||!c.moveToFirst()||c.getInt(2)!=0||c.isNull(0))throw new IOException("共享副本尚未完成发布");
                if(!item.name.equals(c.getString(1)))throw new IOException("系统在发布时改变了副本名称："+c.getString(1));
                item.path=c.getString(0);
            }
            log("publish_path pending_path="+previous+" final_path="+item.path);
            File actual=new File(item.path);
            if(!actual.getName().equals(item.name)||!actual.isFile()||!actual.canRead()||actual.length()!=item.size)throw new IOException("共享副本的文件路径不可读，请检查系统存储权限");
            item.modified=actual.lastModified();log("published uri="+item.id+" native_path="+item.path+" readable=true bytes="+actual.length());
        }
        public void delete(SharedRomCache.Item item)throws IOException {if(resolver.delete(Uri.parse(item.id),null,null)!=1)throw new IOException("系统未清理临时副本："+item.id);}
    }
    @android.annotation.TargetApi(29)
    Map<String,SharedRomCache.Item> legacyCache(Node source,String key,MediaStoreBackend backend)throws IOException {
        String sourceDigest=null;String folder="Download/SnkwzDeck/"+key+"/";
        try(Cursor c=query(MediaStore.Downloads.EXTERNAL_CONTENT_URI,new String[]{"_id","_data","_display_name","is_pending"},"relative_path=?",new String[]{folder},null)){
            int inspected=0;
            while(c!=null&&c.moveToNext()&&inspected++<32){
                if(c.getInt(3)!=0||c.isNull(1)||c.isNull(2))continue;
                String path=c.getString(1),name=c.getString(2);if(!RomReferences.extension(name).equals(RomReferences.extension(source.name))||!new File(path).canRead())continue;
                if(sourceDigest==null)try(InputStream in=open(source.uri)){sourceDigest=SharedRomCache.digest(in);}
                Uri uri=ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI,c.getLong(0));SharedRomCache.Item item=new SharedRomCache.Item(uri.toString(),path,name);
                try(InputStream raw=backend.read(item)){
                    SharedRomCache.CountingInputStream in=new SharedRomCache.CountingInputStream(raw);String digest=SharedRomCache.digest(in);
                    if(sourceDigest.equals(digest)&&(source.size<0||source.size==in.count)){
                        item.size=in.count;item.digest=digest;item.modified=new File(item.path).lastModified();Map<String,SharedRomCache.Item> adopted=new LinkedHashMap<>();adopted.put(source.relative,item);diagnostic("legacy_cache_adopted source="+source.uri+" actual_name="+name+" path="+path+" bytes="+item.size);return adopted;
                    }
                    diagnostic("legacy_cache_rejected uri="+uri+" expected_size="+source.size+" actual_size="+in.count+" digest_match="+sourceDigest.equals(digest));
                }catch(IOException e){task.check();diagnostic("legacy_cache_unreadable uri="+uri+" exception="+e);}
            }
        }catch(RuntimeException e){task.check();diagnostic("legacy_cache_query_failed exception="+e);}
        return null;
    }
    @android.annotation.TargetApi(29)
    Prepared publicCopy(LinkedHashMap<String,Node> files,Node entry,String key)throws IOException {
        { // Each transaction has an isolated destination; a stalled provider cannot hold a global lock.
            diagnostic("prepare source="+entry.uri+" name="+entry.name+" expected_size="+entry.size+" modified="+entry.modified+" cache_key="+key+" files="+files.size());
            ArrayList<SharedRomCache.Source> sources=new ArrayList<>();long required=0;
            for(Node node:files.values()){
                byte[] descriptor=null;
                if(RomReferences.descriptor(node.name))try(InputStream in=open(node);ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(out.size()+n>1024*1024)throw new IOException("游戏清单过大");out.write(b,0,n);}descriptor=out.toByteArray();
                }
                String outputName=null;if(PlatformCatalog.arcade(platform)){outputName=node.relative.toLowerCase(Locale.ROOT);if(!outputName.matches("[a-z0-9_.\\/-]+")||outputName.contains(".."))throw new IOException("街机 ROM 请保留官方短名称，如 sf2.zip、mslug.zip");}
                sources.add(new SharedRomCache.Source(node.relative,node.size,()->open(node),descriptor,outputName));if(node.size>0)required+=node.size;
            }
            File index=index(key);MediaStoreBackend backend=new MediaStoreBackend(key);
            Map<String,SharedRomCache.Item> items=loadIndex(index);boolean upgrade=false;if(items!=null)for(SharedRomCache.Item item:items.values())if(item.modified<=0)upgrade=true;
            if(SharedRomCache.valid(sources,items,backend)){
                for(SharedRomCache.Item item:items.values())if(!new File(item.path).canRead()){items=null;break;}
                if(items!=null&&upgrade){for(SharedRomCache.Item item:items.values())item.modified=new File(item.path).lastModified();saveIndex(index,items);}
            }else items=null;
            if(items==null&&files.size()==1&&!RomReferences.descriptor(entry.name)){
                items=legacyCache(entry,key,backend);if(items!=null)saveIndex(index,items);
            }
            if(items==null){
                if(required>Environment.getExternalStorageDirectory().getUsableSpace())throw new IOException("内部存储空间不足，无法准备 ROM 副本");
                items=SharedRomCache.create(sources,backend);
                try{saveIndex(index,items);}catch(IOException e){backend.log("index_save_failed exception="+e);for(SharedRomCache.Item item:items.values())try{backend.delete(item);}catch(Exception cleanup){e.addSuppressed(cleanup);}throw e;}
            }
            SharedRomCache.Item main=items.get(entry.relative);ArrayList<Uri> grants=new ArrayList<>();for(SharedRomCache.Item item:items.values())grants.add(Uri.parse(item.id));
            diagnostic("launch_ready ROM="+main.path+" uri="+main.id+" actual_name="+main.name+" cache_key="+key);
            task.check();return new Prepared(main.path,Uri.parse(main.id),grants);
        }
    }
}
