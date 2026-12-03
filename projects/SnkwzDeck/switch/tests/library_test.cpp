#include "library.hpp"
#include <cassert>
#include <filesystem>
#include <fstream>
#include <iostream>
using namespace deck;
namespace fs=std::filesystem;
int main(){
    assert(catalog().size()==44);
    assert(classify("sdmc:/roms/FC/游戏.zip")=="FC");
    assert(classify("sdmc:/roms/SFC/游戏.zip")=="SFC");
    assert(classify("sdmc:/roms/random.zip")=="待分类");
    assert(classify("sdmc:/roms/SFC/wrong.gba")=="GBA");
    assert(classify("sdmc:/roms/native.xci").empty());
    assert(classify("sdmc:/roms/native.nsp").empty());
    assert(launchArguments("sdmc:/cores/fceumm.nro","sdmc:/roms/中文 游戏.nes")=="\"sdmc:/cores/fceumm.nro\" \"sdmc:/roms/中文 游戏.nes\"");
    assert(launchArguments("a.nro","bad\".nes").empty());
    assert(launchArguments("a.nro",std::string(2050,'a')).empty());
    auto root=fs::temp_directory_path()/"snkwzdeck-tests";fs::remove_all(root);fs::create_directories(root/"roms/FC/imgs");fs::create_directories(root/"roms/PS1");fs::create_directories(root/"cores");
    for(auto s:{"roms/FC/中文 游戏.nes","roms/FC/imgs/中文 游戏.png","roms/PS1/disc.cue","roms/PS1/disc.bin","cores/fceumm_libretro_libnx.nro","cores/snes9x_libretro_libnx.nro"})std::ofstream(root/s)<<"fixture";
    fs::create_directory_symlink(root/"roms",root/"roms/loop");
    Config c;c.romRoot=(root/"roms").string();c.coreRoot=(root/"cores").string();c.coverRoot=c.romRoot;
    auto s=scan(c);assert(s.errors==0&&!s.truncated&&s.games.size()==2);auto fc=filter(s.games,c,"FC",false,"中文");assert(fc.size()==1&&!s.games[fc[0]].cover.empty());
    auto cores=installedCores(c,"FC");assert(cores.size()==1&&cores[0]=="fceumm_libretro_libnx.nro");assert(corePath(c,"FC")==c.coreRoot+"/"+cores[0]);assert(corePath(c,"PS2").empty());
    c.favorites.insert(s.games[fc[0]].path);c.cores["FC"]=cores[0];assert(c.save((root/"config.txt").string()));Config read;assert(read.load((root/"config.txt").string()));assert(read.favorites==c.favorites&&read.cores==c.cores&&read.romRoot==c.romRoot);
    assert(filter(s.games,read,"",true,"").size()==1);
    std::ofstream(root/"broken.txt")<<"core \"FC\"";auto old=read.romRoot;assert(!read.load((root/"broken.txt").string())&&read.romRoot==old);
    c.romRoot=(root/"missing").string();assert(scan(c).errors==1);fs::remove_all(root);std::cout<<"NS library tests passed\n";
}
