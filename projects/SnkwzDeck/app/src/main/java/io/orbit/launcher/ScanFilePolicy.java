package io.orbit.launcher;
import java.util.*;

/** macOS sidecar/system entries are metadata, not games or artwork. */
final class ScanFilePolicy {
    static boolean ignored(String name){if(name==null)return false;String value=name.toLowerCase(Locale.ROOT);return value.startsWith("._")||Arrays.asList(".ds_store","__macosx",".spotlight-v100",".trashes",".fseventsd",".temporaryitems").contains(value);}
    static boolean ignoredPath(String path){if(path==null)return false;for(String part:path.replace('\\','/').split("/"))if(ignored(part))return true;return false;}
}
