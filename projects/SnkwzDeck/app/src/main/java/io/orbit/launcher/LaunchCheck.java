package io.orbit.launcher;
import java.io.*;
import java.util.*;
final class LaunchCheck {
 enum Code {EMULATOR_MISSING,CORE_MISSING,BIOS_MISSING,ROM_UNREADABLE,ROM_INCOMPATIBLE,CALL_FAILED,UNVERIFIED}
 static final class Failure extends IOException {final Code code;Failure(Code code,String detail){super(detail);this.code=code;}}
 static String title(Code code){switch(code){case EMULATOR_MISSING:return "模拟器未安装";case CORE_MISSING:return "模拟器核心缺失";case BIOS_MISSING:return "指定目录缺少 BIOS";case ROM_INCOMPATIBLE:return "ROM 格式不兼容";case CALL_FAILED:return "模拟器调用失败";case UNVERIFIED:return "启动条件未验证";default:return "ROM 或配套文件不可读取";}}
 static List<String> bios(String platform,String core){String id=new File(core).getName().replace("_libretro_android.so","");if(platform.equals("PS1")&&(id.equals("swanstation")||id.startsWith("mednafen_psx")))return Arrays.asList("scph5500.bin","scph5501.bin","scph5502.bin");if(platform.equals("FDS"))return Arrays.asList("disksys.rom");if(platform.equals("PCE-CD"))return Arrays.asList("syscard3.pce");if(platform.equals("Mega-CD"))return Arrays.asList("bios_CD_E.bin","bios_CD_U.bin","bios_CD_J.bin");return Collections.emptyList();}
}
