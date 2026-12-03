package io.orbit.launcher;

/** Resolve document-relative paths against a discovered volume mount; never infer generic provider IDs. */
final class RetroArchPaths {
    static String primaryDocumentPath(String documentId) {
        if(documentId==null||!documentId.startsWith("primary:"))return null;
        return documentPath(documentId,"/storage/emulated/0");
    }
    static String documentPath(String documentId,String mountedRoot) {
        if(documentId==null||mountedRoot==null)return null;
        int colon=documentId.indexOf(':');if(colon<1)return null;
        try{return mountedRoot+"/"+RomReferences.relative(documentId.substring(colon+1));}
        catch(java.io.IOException e){return null;}
    }
    static String corePath(String pkg, String core) {
        if (core.startsWith("/")) return core;
        return "/data/data/" + pkg + "/cores/" + core;
    }
}
