package io.orbit.launcher;
public final class AutomaticImportTest {
    static void check(String expected,String name,String folder,String archive){String actual=RomPlatform.automatic(name,folder,archive);if(!expected.equals(actual))throw new AssertionError(expected+" != "+actual);}
    public static void main(String[] args){
        check("SFC","game.sfc","primary:Mixed",null);
        check("MD","game.zip","primary:Mixed","MD");
        check("PS1","game.chd","primary:ROMs/PS1/Subfolder",null);
        check("待分类","game.chd","primary:Mixed",null);
        check("待分类","game.7z","primary:Mixed",null);
        check("SFC","game.smc","primary:ROMs/MD",null);
        check("MD","game.zip","primary:ROMs/SFC","MD");
        check("PS1","game.pbp","primary:ROMs/PS1",null);
        check("PSP","game.pbp","primary:ROMs/PSP",null);
        check("待分类","game.cso","primary:Mixed",null);
        check("DOS","game.dosz","primary:Mixed",null);
        System.out.println("Mixed-folder classification and ambiguous-format checks passed");
    }
}
