package io.orbit.launcher;
import android.content.Context;
import android.util.Log;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Buffered per-scan diagnostics; game database and launch code remain untouched. */
final class CoverScanReport implements CoverMatcher.Diagnostic,Closeable {
    Writer output;
    CoverScanReport(Context context,RomScanEngine.Control control,List<String> roots){
        try{output=new BufferedWriter(new OutputStreamWriter(new FileOutputStream(new File(context.getFilesDir(),"rom-cover.log")),StandardCharsets.UTF_8));JSONObject header=new JSONObject();header.put("event","cover_scan");header.put("roots",new JSONArray(roots));header.put("read_grants",new JSONObject(control.rootPermissions));Set<String> dirs=new LinkedHashSet<>(control.coverDirectories);for(RomScanEngine.Entry image:control.covers.images.values())dirs.add(CoverMatcher.parent(image.path));header.put("image_dirs",new JSONArray(dirs));header.put("images",control.covers.images.size());header.put("pegasus_metadata_files",control.covers.metadata.size());write(header.toString());}catch(Exception e){Log.w("SnkwzCover","cover_report_open_failed",e);}
    }
    public void failed(RomScanEngine.Result game,String reason,Set<String> dirs,boolean permission){
        try{JSONObject entry=new JSONObject();entry.put("event","cover_match_failed");entry.put("rom",game.entry.name);entry.put("rom_uri",game.entry.uri);entry.put("platform",game.platform);entry.put("original_folder_platform",CoverMatcher.origin(game.entry));entry.put("rom_read_granted",game.entry.readable);entry.put("image_read_granted",permission);entry.put("scanned_image_dirs_ref","cover_scan.image_dirs");entry.put("reason",reason);String value=entry.toString();Log.w("SnkwzCover",value);write(value);}catch(JSONException e){Log.w("SnkwzCover","cover_report_encode_failed",e);}
    }
    void write(String value){if(output!=null)try{output.write(value);output.write('\n');}catch(IOException e){Log.w("SnkwzCover","cover_report_write_failed",e);}}
    public void close(){if(output!=null)try{output.close();}catch(IOException e){Log.w("SnkwzCover","cover_report_close_failed",e);}}
}
