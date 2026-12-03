package io.orbit.launcher;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import java.io.*;
import org.json.*;
/** Independent disposable metadata cache; never migrates or deletes the user's games/preferences. */
final class ScanIndex extends SQLiteOpenHelper implements RomScanEngine.Cache {
    ScanIndex(Context context){super(context,"rom-scan-index.db",null,1);}
    public void onCreate(SQLiteDatabase db){db.execSQL("CREATE TABLE entries(uri TEXT PRIMARY KEY, signature TEXT NOT NULL, result TEXT NOT NULL)");}
    public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){}
    public RomScanEngine.Result get(RomScanEngine.Entry entry,String signature)throws IOException{
        try(Cursor cursor=getReadableDatabase().query("entries",new String[]{"result"},"uri=? AND signature=?",new String[]{entry.uri,signature},null,null,null)){
            if(!cursor.moveToFirst())return null;JSONObject data=new JSONObject(cursor.getString(0));RomScanEngine.Result result=new RomScanEngine.Result();result.entry=entry;result.platform=data.getString("platform");result.title=data.getString("title");result.evidence=data.getString("evidence");JSONArray refs=data.getJSONArray("refs");for(int i=0;i<refs.length();i++)result.references.add(refs.getString(i));return result;
        }catch(JSONException e){return null;}
    }
    public void put(RomScanEngine.Result result,String signature)throws IOException{
        try{JSONObject data=new JSONObject();data.put("platform",result.platform);data.put("title",result.title);data.put("evidence",result.evidence);data.put("refs",new JSONArray(result.references));ContentValues values=new ContentValues();values.put("uri",result.entry.uri);values.put("signature",signature);values.put("result",data.toString());if(getWritableDatabase().insertWithOnConflict("entries",null,values,SQLiteDatabase.CONFLICT_REPLACE)<0)throw new IOException("无法写入扫描元数据缓存");}catch(JSONException e){throw new IOException(e);}
    }
}
