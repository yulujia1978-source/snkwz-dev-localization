package io.orbit.launcher;
import android.content.Context;
import android.util.Log;
import java.io.*;

/** Buffered report for filename lookup and the displayed title; no ROM contents are read. */
final class ChineseNameLog implements AutoCloseable {
    final BufferedWriter writer;int success,failed;
    ChineseNameLog(Context context,String mode)throws IOException{writer=new BufferedWriter(new OutputStreamWriter(new FileOutputStream(new File(context.getFilesDir(),"rom-names.log")),java.nio.charset.StandardCharsets.UTF_8));writer.write("mode="+mode+" arcade_primary_key=MAME_Name database_index_kind=2\n");}
    static String safe(String value){return String.valueOf(value).replace('\n',' ').replace('\r',' ').replace('\t',' ');}
    void item(String uri,String platform,String file,String original,ChineseNames.Match match,String displayed,String reason)throws IOException{if(match==null)failed++;else success++;writer.write("rom="+safe(file)+" key="+safe(ChineseNames.arcadeStem(file).toLowerCase(java.util.Locale.ROOT))+" platform="+safe(platform)+" uri="+safe(uri)+" result="+(match==null?"MISS":"MATCH")+" cn="+safe(match==null?null:match.cn)+" display="+safe(displayed)+" original="+safe(original)+" source="+safe(match==null?null:match.source)+" reason="+safe(reason)+"\n");}
    public void close()throws IOException{writer.write("total="+(success+failed)+" success="+success+" failed="+failed+"\n");writer.close();Log.i("SnkwzNames","total="+(success+failed)+" success="+success+" failed="+failed);}
}
