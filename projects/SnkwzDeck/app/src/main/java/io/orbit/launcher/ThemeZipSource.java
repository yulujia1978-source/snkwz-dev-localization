package io.orbit.launcher;
import java.io.*;
import java.util.*;
import java.util.zip.*;
/** Read bounded, referenced resources directly from a ZIP; never extracts archive paths. */
final class ThemeZipSource implements ThemeImport.Source,Closeable {
 final ZipFile zip;final RomPreparation task;final Map<String,ZipEntry> entries=new LinkedHashMap<>();
 ThemeZipSource(File file,RomPreparation task)throws IOException{this.task=task;zip=new ZipFile(file);task.add(zip);try{Enumeration<? extends ZipEntry> iterator=zip.entries();while(iterator.hasMoreElements()){task.check();ZipEntry entry=iterator.nextElement();if(entry.isDirectory()||ScanFilePolicy.ignoredPath(entry.getName()))continue;if(entries.size()>=5000)throw new IOException("主题文件超过 5000 个");String path=ThemeImport.resolve("",entry.getName());if(entries.put(path,entry)!=null)throw new IOException("主题 ZIP 存在重名路径");}}catch(IOException|RuntimeException e){close();throw e;}}
 public List<String> names(){return new ArrayList<>(entries.keySet());}
 public byte[] read(String path,int max)throws IOException{task.check();ZipEntry entry=entries.get(path);if(entry==null)throw new IOException("文件不存在："+path);if(entry.getSize()>max)throw new IOException("资源过大："+path);try(InputStream in=task.input(zip.getInputStream(entry))){ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){task.check();if(out.size()+n>max)throw new IOException("主题资源超过大小上限");out.write(buffer,0,n);}return out.toByteArray();}}
 public void close()throws IOException{try{zip.close();}finally{task.remove(zip);}}
}
