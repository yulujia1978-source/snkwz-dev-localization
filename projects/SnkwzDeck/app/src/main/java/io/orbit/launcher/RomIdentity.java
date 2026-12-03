package io.orbit.launcher;
import java.net.*;
import java.util.Locale;
/** SAF document identity is independent of which ancestor tree was authorized. */
final class RomIdentity {
 static String key(String value){try{URI uri=URI.create(value);String path=uri.getRawPath();if("content".equals(uri.getScheme())&&path!=null){int marker=path.lastIndexOf("/document/");if(marker>=0){String id=URLDecoder.decode(path.substring(marker+10).replace("+","%2B"),"UTF-8");return "document:"+uri.getAuthority().toLowerCase(Locale.ROOT)+":"+id;}}if("file".equals(uri.getScheme()))return "file:"+new java.io.File(uri).toPath().normalize();}catch(Exception ignored){}return value;}
}
