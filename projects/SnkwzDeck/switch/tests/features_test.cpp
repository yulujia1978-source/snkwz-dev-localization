#include "library.hpp"
#include <cassert>
#include <filesystem>
#include <fstream>
#include <iostream>
#include <zlib.h>
#include <algorithm>
namespace fs=std::filesystem;
using namespace deck;
static void put(const fs::path& p,const std::string& text){fs::create_directories(p.parent_path());std::ofstream f(p,std::ios::binary);f<<text;}
int main(){
 auto root=fs::temp_directory_path()/"snkwz-ns-feature-tests";fs::remove_all(root);fs::create_directories(root);
 // Replacement works even on a filesystem where rename cannot overwrite.
 Config first;first.language=1;auto configPath=(root/"replace.cfg").string();assert(first.save(configPath));first.language=2;assert(first.save(configPath));Config recovered;assert(recovered.load(configPath)&&recovered.language==2);
 fs::rename(configPath,configPath+".bak");assert(recovered.load(configPath)&&recovered.language==2);first.language=0;assert(first.save(configPath));assert(!fs::exists(configPath+".bak"));
 put(root/"keep.cfg","original");assert(!commitSavedFile((root/"missing.tmp").string(),(root/"keep.cfg").string()));assert(fs::exists(root/"keep.cfg"));
 put(root/"new.tmp","new");fs::create_directory(root/"keep.cfg.bak");put(root/"keep.cfg.bak/blocked","directory");assert(!commitSavedFile((root/"new.tmp").string(),(root/"keep.cfg").string()));std::ifstream keep(root/"keep.cfg");std::string content;keep>>content;assert(content=="original");
 std::vector<Game> savedGames(1);savedGames[0].original="旧名称";auto libraryPath=(root/"replace.lib").string();assert(saveLibrary(libraryPath,savedGames));savedGames[0].original="新名称";assert(saveLibrary(libraryPath,savedGames));std::vector<Game> loaded;assert(loadLibrary(libraryPath,loaded)&&loaded[0].original=="新名称");fs::rename(libraryPath,libraryPath+".bak");assert(loadLibrary(libraryPath,loaded)&&loaded[0].original=="新名称");
 Config snapshot;assert(snapshot.load("tests/fixtures/device-name.cfg"));assert(snapshot.language==2);std::vector<Game> actual;assert(loadLibrary("tests/fixtures/device-name.lib",actual));auto actual1941=std::find_if(actual.begin(),actual.end(),[](const Game& g){return g.original=="1941";});assert(actual1941!=actual.end());assert(displayName(*actual1941,snapshot)=="1941");snapshot.language=0;assert(displayName(*actual1941,snapshot).find("反击战")!=std::string::npos);snapshot.language=1;assert(displayName(*actual1941,snapshot).find("Counter Attack")!=std::string::npos);
 Game empty;empty.path="sdmc:/roms/FC/名称.nes";assert(displayName(empty,snapshot)=="名称");
 Config c;c.romRoot=(root/"roms").string();c.coverRoot=(root/"covers").string();c.coreRoot=(root/"cores").string();
 put(root/"roms/FC/Super Mario Bros. (World).nes","NES\x1a");put(root/"roms/PS1/合集.m3u","disc.cue\n");put(root/"roms/PS1/disc.cue","FILE \"track.bin\" BINARY\n");put(root/"roms/PS1/track.bin","fixture");put(root/"roms/FC/._ignored.nes","fixture");put(root/"roms/Neo Geo/neogeo.zip","bad BIOS");
 put(root/"covers/FC/media/Super Mario Bros. (World)/boxFront.png","fixture");put(root/"roms/FC/metadata.pegasus.txt","collection: FC\ngame: Mario metadata\nfile: Super Mario Bros. (World).nes\nassets.boxFront: ../../covers/FC/media/Super Mario Bros. (World)/boxFront.png\n");
 put(root/"cores/fceumm_libretro_libnx.nro","fixture");
 put(root/"roms/FC/Mario - 2.zip.png","image fixture");
 auto result=scan(c,nullptr,"romfs/databases");assert(result.games.size()==2);assert(scan(c,nullptr,"romfs/databases",&result.games).reused>=2);auto f=filter(result.games,c,"FC",false,"超级马里奥");assert(f.size()==1);auto& mario=result.games[f[0]];assert(mario.chinese=="超级马里奥兄弟");assert(mario.english=="Mario metadata");assert(!mario.cover.empty());assert(launchProblem(mario,c,"romfs/databases").empty());
 auto ps=filter(result.games,c,"PS1",false,"");assert(ps.size()==1&&ext(result.games[ps[0]].path)=="m3u");auto refs=references(result.games[ps[0]].path);assert(refs.size()==1&&filename(refs[0])=="disc.cue");
 c.hidden.insert(mario.path);assert(filter(result.games,c,"FC",false,"").empty());c.hidden.clear();c.titles[mario.path]="自定义标题";c.language=1;assert(displayName(mario,c)=="自定义标题");c.titles.clear();assert(displayName(mario,c)=="Mario metadata");c.language=2;assert(displayName(mario,c)==mario.original);
 c.history[mario.path]={2,1234};assert(filter(result.games,c,"最近启动",false,"").size()==1);c.roots={{c.romRoot,""},{(root/"roms/FC").string(),"FC"}};assert(scan(c).games.size()==2);
 assert(c.save((root/"config.txt").string()));Config copy;assert(copy.load((root/"config.txt").string()));assert(copy.history[mario.path].launches==2&&copy.roots.size()==2&&copy.language==2);
 assert(saveLibrary((root/"library.txt").string(),result.games));std::vector<Game> restored;assert(loadLibrary((root/"library.txt").string(),restored)&&restored.size()==2&&restored[0].chinese==result.games[0].chinese);
 put(root/"artmatch/FC/Game-ABC.nes","NES\x1a");put(root/"artmatch/FC/Imgs/Game_ABC.nes.png","fixture");Config artConfig;artConfig.romRoot=(root/"artmatch").string();artConfig.coverRoot=artConfig.romRoot;auto artScan=scan(artConfig);assert(artScan.games.size()==1); // .nes suffix is intentionally retained unless explicitly supported
 put(root/"artmatch/FC/Imgs/Game ABC.png","fixture");artScan=scan(artConfig);assert(artScan.games.size()==1&&!artScan.games[0].cover.empty());
 Control cancelled;cancelled.cancelled=true;assert(scan(c,&cancelled).cancelled);
 assert(decodeText(std::string("\xd6\xd0\xce\xc4",4))=="中文");assert(decodeText(std::string("\x82",1))=="é");assert(decodeText(std::string("\xff\xfe" "A\0",4))=="A");
 assert(nameKey("ＳＵＰＥＲ　Mario")=="super mario");assert(nameKey("Poke\u0301mon")=="pokémon");
 assert(resolve("sdmc:/roms/FC","../SFC/game.sfc")=="sdmc:/roms/SFC/game.sfc");assert(resolve("sdmc:/","../escape").empty());
 put(root/"skin/skin.ini","name=测试皮肤\nbg=#010203\npanel=#121314\ntext=#fafafa\nfocus=#ff0000\ncolumns=5\nlist=true\n");Theme theme;std::string error;assert(importTheme((root/"skin").string(),theme,error));assert(theme.name=="测试皮肤"&&theme.columns==5&&theme.list&&theme.bg==0xff030201);
 put(root/"skinxml/theme.xml","<theme><view name='system'><image name='background'><color>112233</color></image><text name='title'><color>ffffff</color></text></view></theme>");assert(importTheme((root/"skinxml").string(),theme,error)&&theme.bg==0xff332211);
 put(root/"roms/FC/gamelist.xml","<gameList><game><path>Super Mario Bros. (World).nes</path><name>马里奥 &amp; 兄弟</name></game></gameList>");auto conflict=scan(c);auto cf=filter(conflict.games,c,"FC",false,"");assert(cf.size()==1); // conflicting metadata must not choose a random title
 bool valid=true;assert(archiveNames((root/"bad.zip").string(),&valid).empty()&&!valid);
 NameIndex index;assert(index.open("romfs/databases/names.idx"));Game arcadeGame;arcadeGame.path="/roms/CPS2/kof98.zip";arcadeGame.system="Neo Geo";assert(index.match(arcadeGame).first.find("拳皇98")!=std::string::npos);arcadeGame.path="/roms/kof98_wrong.zip";assert(index.match(arcadeGame).first.empty());
 auto archives=fs::temp_directory_path()/"snkwz-archive-fixtures";bool zipOK=false;auto entries=archiveNames((archives/"rom.zip").string(),&zipOK);assert(zipOK&&entries.size()==1&&entries[0]=="nested/game.gba");
 assert(extractThemeZip((archives/"good.zip").string(),(root/"extracted").string(),error));assert(regular((root/"extracted/theme/skin.ini").string()));assert(!extractThemeZip((archives/"escape.zip").string(),(root/"bad-theme").string(),error));assert(!regular((root/"escape.txt").string()));
 fs::copy_file(archives/"rom.zip",root/"roms/FC/foreign.zip");auto autoZip=c;autoZip.roots.clear();auto zipped=scan(autoZip);auto gba=filter(zipped.games,c,"GBA",false,"");assert(gba.size()==1);fs::remove(root/"roms/FC/foreign.zip");
 put(root/"roms/PS1/another.ccd","[CloneCD]\nVersion=3\n");put(root/"roms/PS1/another.img","fixture");auto ccdScan=scan(c);size_t ccd=0,img=0;for(auto& g:ccdScan.games){ccd+=filename(g.path)=="another.ccd";img+=filename(g.path)=="another.img";}assert(ccd==1&&img==0);
 // RetroArch overrides are opt-in, persist per platform and don't alter its own config.
 assert(inputOverride(c,"FC").empty());c.pads["FC"].enabled=true;c.pads["FC"].turbo=true;c.pads["FC"].trigger=0;c.pads["FC"].target=0;c.pads["FC"].combos[6]=3;
 auto override=inputOverride(c,"FC");assert(override.find("input_turbo_mode = \"3\"")!=std::string::npos);assert(override.find("input_player1_a_btn = \"6\"")!=std::string::npos);assert(override.find("input_player1_b_btn = \"6\"")!=std::string::npos);c.pads["FC"].combos.clear();assert(inputOverride(c,"FC").find("input_player1_a_btn = \"nul\"")!=std::string::npos);
 assert(c.save((root/"config2.txt").string()));assert(copy.load((root/"config2.txt").string())&&copy.pads["FC"].enabled&&copy.pads["FC"].trigger==0);
 put(root/"roms/FC/usergame.nes","NES\x1a");put(root/"user.dat","<datafile><game name='usergame'><description>用户游戏</description></game><game name='bios' isbios='yes'><description>BIOS</description></game></datafile>");c.datPath=(root/"user.dat").string();c.datPlatform="FC";auto custom=scan(c);auto user=filter(custom.games,c,"FC",false,"用户游戏");assert(user.size()==1&&custom.games[user[0]].chinese=="用户游戏");
 put(root/"cores/pcsx_rearmed_libretro_libnx.nro","fixture");auto optical=result.games[ps[0]];assert(launchProblem(optical,c,"romfs/databases").empty());fs::remove(root/"roms/PS1/track.bin");assert(launchProblem(optical,c,"romfs/databases").find("track.bin")!=std::string::npos);put(root/"roms/PS1/loop.m3u","loop.m3u\n");optical.path=(root/"roms/PS1/loop.m3u").string();assert(launchProblem(optical,c,"romfs/databases").find("循环")!=std::string::npos);
 put(root/"jsonskin/skin.json","{\"name\":\"JSON theme\",\"bg\":\"#123456\",\"focus\":\"#ff0000\"}");assert(importTheme((root/"jsonskin").string(),theme,error)&&theme.bg==0xff563412);
 fs::remove_all(root);std::cout<<"NS feature regressions passed\n";
}
