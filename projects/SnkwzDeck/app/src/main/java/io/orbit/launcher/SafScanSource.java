package io.orbit.launcher;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** Works with any authorized document tree. Never converts a SAF ID into a native path. */
final class SafScanSource implements RomScanEngine.Source {
    final ContentResolver resolver;final Uri tree;final RomScanEngine.Control control;final CancellationSignal signal=new CancellationSignal();final boolean granted;final String platform;
    SafScanSource(Context context,Uri tree,RomScanEngine.Control c){resolver=context.getContentResolver();this.tree=tree;control=c;c.io.onCancel(()->signal.cancel());granted=resolver.getPersistedUriPermissions().stream().anyMatch(p->p.isReadPermission()&&p.getUri().equals(tree))||context.checkUriPermission(tree,android.os.Process.myPid(),android.os.Process.myUid(),Intent.FLAG_GRANT_READ_URI_PERMISSION)==android.content.pm.PackageManager.PERMISSION_GRANTED;platform=PlatformCatalog.folder(DocumentsContract.getTreeDocumentId(tree));control.rootPermissions.put(tree.toString(),granted);}
    public void diagnostic(String message){android.util.Log.w("SnkwzCover",message);}
    RomScanEngine.Entry root()throws IOException{
        String id=DocumentsContract.getTreeDocumentId(tree);String name="ROMs";
        control.io.stage("读取授权目录："+tree);
        Cursor raw=resolver.query(DocumentsContract.buildDocumentUriUsingTree(tree,id),new String[]{"_display_name"},null,null,null,signal);if(raw!=null){control.io.add(raw);try(Cursor c=raw){if(c.moveToFirst())name=c.getString(0);}finally{control.io.remove(raw);}}

        RomScanEngine.Entry root=new RomScanEngine.Entry(tree.toString(),name,name.replace(':','_').replace('/','_'));root.document=id;root.directory=true;root.tree=tree.toString();root.readable=granted;root.sourcePlatform=platform;return root;
    }
    public List<RomScanEngine.Entry> children(RomScanEngine.Entry directory)throws IOException{
        Uri uri=DocumentsContract.buildChildDocumentsUriUsingTree(tree,directory.document);ArrayList<RomScanEngine.Entry> entries=new ArrayList<>();control.io.stage("查询目录："+directory.path);
        Cursor raw=resolver.query(uri,new String[]{"document_id","_display_name","mime_type","_size","last_modified"},null,null,null,signal);
        if(raw==null)throw new IOException("目录提供者未返回文件列表："+directory.path);control.io.add(raw);
        try(Cursor c=raw){while(c.moveToNext()){control.checkpoint();control.io.activity=System.nanoTime();String id=c.getString(0),name=c.getString(1);if(name==null)continue;RomScanEngine.Entry entry=new RomScanEngine.Entry(DocumentsContract.buildDocumentUriUsingTree(tree,id).toString(),name,directory.path+"/"+name);entry.document=id;entry.parent=directory.document;entry.tree=tree.toString();entry.readable=granted;entry.sourcePlatform=platform;entry.directory=DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(2));if(!c.isNull(3))entry.size=c.getLong(3);if(!c.isNull(4))entry.modified=c.getLong(4);entries.add(entry);}}
        finally{control.io.remove(raw);}return entries;
    }
    ParcelFileDescriptor.AutoCloseInputStream stream(RomScanEngine.Entry file)throws IOException{
        control.io.stage("打开文件："+file.path);ParcelFileDescriptor fd=resolver.openFileDescriptor(Uri.parse(file.uri),"r",signal);if(fd==null)throw new IOException("无法打开文件："+file.path);ParcelFileDescriptor.AutoCloseInputStream stream=new ParcelFileDescriptor.AutoCloseInputStream(fd);control.io.add(stream);return stream;
    }
    public byte[] head(RomScanEngine.Entry file,int limit)throws IOException{
        ParcelFileDescriptor.AutoCloseInputStream raw=stream(file);
        try(InputStream tracked=control.io.input(raw);InputStream input=RomReferences.extension(file.name).equals("gz")?new GZIPInputStream(new BoundedInputStream(tracked,256*1024)):tracked){control.io.stage("读取文件头："+file.path);ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[4096];while(out.size()<limit){control.checkpoint();int n=input.read(buffer,0,Math.min(buffer.length,limit-out.size()));if(n<0)break;out.write(buffer,0,n);}return out.toByteArray();}
        finally{control.io.remove(raw);}
    }
    public List<String> archiveNames(RomScanEngine.Entry file)throws IOException{List<String> names=new ArrayList<>();for(ZipDirectory.Record record:archiveRecords(file))names.add(record.name);return names;}
    List<ZipDirectory.Record> archiveRecords(RomScanEngine.Entry file)throws IOException{
        ParcelFileDescriptor.AutoCloseInputStream raw=stream(file);
        try(ParcelFileDescriptor.AutoCloseInputStream input=raw){FileChannel channel=input.getChannel();long size=channel.size();control.io.stage("读取 ZIP 目录："+file.path);return ZipDirectory.records((offset,count)->{control.checkpoint();channel.position(offset);ByteBuffer buffer=ByteBuffer.allocate(count);while(buffer.hasRemaining()){control.checkpoint();int n=channel.read(buffer);if(n<0)throw new EOFException("ZIP 目录被截断");control.io.moved(n);}return buffer.array();},size);}
        finally{control.io.remove(raw);}
    }
    public String checksum(RomScanEngine.Entry file)throws IOException{
        ParcelFileDescriptor.AutoCloseInputStream raw=stream(file);try(InputStream input=control.io.input(raw)){control.io.stage("数据库 CRC 校验（读取、不复制）："+file.path);control.io.expected=file.size;java.util.zip.CRC32 crc=new java.util.zip.CRC32();byte[] bytes=new byte[32768];int n;long total=0;while((n=input.read(bytes))!=-1){control.checkpoint();crc.update(bytes,0,n);total+=n;}if(file.size>=0&&total!=file.size)throw new IOException("校验期间 ROM 大小改变");return String.format(java.util.Locale.ROOT,"%08x",crc.getValue());}finally{control.io.remove(raw);}
    }
    public RomDatabase.Match archiveMatch(RomScanEngine.Entry file,RomDatabase database,String hint)throws IOException{
        RomDatabase.Match found=null;for(ZipDirectory.Record record:archiveRecords(file)){if(ScanFilePolicy.ignoredPath(record.name))continue;RomDatabase.Match match=database.checksum(record.crc,record.size,hint);if(match!=null){if(found!=null&&!found.platform.equals(match.platform))return null;found=match;}}return found;
    }
    public String discPlatform(RomScanEngine.Entry file)throws IOException{
        ParcelFileDescriptor.AutoCloseInputStream raw=stream(file);
        try(ParcelFileDescriptor.AutoCloseInputStream input=raw){FileChannel channel=input.getChannel();long size=channel.size();control.io.stage("检查光盘入口："+file.path);return DiscProbe.detect(file.name,(offset,count)->{control.checkpoint();if(offset<0||offset>=size)return new byte[0];int length=(int)Math.min(count,size-offset);channel.position(offset);ByteBuffer buffer=ByteBuffer.allocate(length);while(buffer.hasRemaining()){control.checkpoint();int n=channel.read(buffer);if(n<0)break;control.io.moved(n);}return java.util.Arrays.copyOf(buffer.array(),buffer.position());});}
        finally{control.io.remove(raw);}
    }
    static final class BoundedInputStream extends FilterInputStream {long remaining;BoundedInputStream(InputStream raw,long max){super(raw);remaining=max;}public int read()throws IOException{if(remaining<=0)throw new IOException("压缩文件头检查超限");int b=in.read();if(b>=0)remaining--;return b;}public int read(byte[] b,int o,int n)throws IOException{if(remaining<=0)throw new IOException("压缩文件头检查超限");int count=in.read(b,o,(int)Math.min(n,remaining));if(count>0)remaining-=count;return count;}}
}
