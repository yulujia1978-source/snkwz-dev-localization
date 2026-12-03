package io.orbit.launcher;
import java.net.URI;

/** Only known native paths and external-storage document IDs can expose a filename directly. */
final class RomNameFile {
    static String fromUri(String value){try{URI uri=URI.create(value);String path=uri.getPath();if(path==null)return null;
        if("file".equals(uri.getScheme())||uri.getScheme()==null)return leaf(path);
        if(!"content".equals(uri.getScheme())||!"com.android.externalstorage.documents".equals(uri.getAuthority()))return null;
        int doc=path.indexOf("/document/");if(doc<0)return null;String id=path.substring(doc+10);int colon=id.indexOf(':');if(colon<0)return null;return leaf(id.substring(colon+1));
    }catch(Exception invalid){return null;}}
    static String leaf(String path){String name=path.substring(path.lastIndexOf('/')+1);return name.isEmpty()?null:name;}
}
