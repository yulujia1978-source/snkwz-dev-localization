#pragma once
#include <string>
#include <vector>
#include <map>
#include <set>
#include <atomic>
#include <functional>
#include <fstream>
#include <cstdint>
namespace deck {
bool commitSavedFile(const std::string& temporary,const std::string& destination);
struct Platform { std::string id,formats,aliases,cores; };
const std::vector<Platform>& catalog();
struct Game { std::string name,system,path,cover,original,english,chinese,parent,detected;uint64_t bytes=0;int64_t modified=0; };
struct Root {std::string path,platform;};
struct PadConfig {bool enabled=false,turbo=false;int trigger=8,target=0,period=6;std::map<int,unsigned> combos;};
struct Record {unsigned launches=0;long long last=0;};
struct Config {
    std::string romRoot="sdmc:/roms",coreRoot="sdmc:/retroarch/cores",coverRoot="sdmc:/roms",biosRoot="sdmc:/retroarch/system";
    std::vector<Root> roots;
    std::map<std::string,std::string> cores,programs,args,titles,platforms,covers;
    std::map<std::string,Record> history;
    std::map<std::string,PadConfig> pads;
    std::string datPath,datPlatform="FBNeo";
    std::set<std::string> favorites,hidden,verified;
    int language=0,sort=0,columns=4,theme=0,repeatDelay=20,repeatSpeed=5;bool list=false;
    std::string themePath;
    bool load(const std::string& path);bool save(const std::string& path) const;
};
struct Control {std::atomic<bool> cancelled{false};std::atomic<size_t> visited{0},found{0};};
struct Scan {std::vector<Game> games;size_t errors=0,archiveErrors=0,missingCovers=0,reused=0;bool truncated=false,cancelled=false;};
std::string nameKey(const std::string& s),decodeText(const std::string& s);
std::string lower(std::string s),stem(const std::string& s),filename(const std::string& s),ext(const std::string& s),parentDir(const std::string& s),trim(std::string s);
std::string canonical(const std::string& path),resolve(const std::string& base,const std::string& relative);
bool regular(const std::string& path),directory(const std::string& path),arcade(const std::string& system);
std::string classify(const std::string& path);
Scan scan(const Config& config,Control* control=nullptr,const std::string& assets="",const std::vector<Game>* previous=nullptr);
std::vector<std::string> installedCores(const Config& config,const std::string& system);
std::string corePath(const Config& config,const std::string& system);
std::string launchArguments(const std::string& core,const std::string& rom);
std::string launchProblem(const Game& game,const Config& config,const std::string& assets);
std::string launchWarning(const Game& game,const Config& config,const std::string& assets);
std::vector<size_t> filter(const std::vector<Game>& games,const Config& config,const std::string& system,bool favorites,const std::string& query);
std::string displayName(const Game& game,const Config& c);void applyOverrides(std::vector<Game>& games,const Config& c);
bool saveLibrary(const std::string& path,const std::vector<Game>& games);bool loadLibrary(const std::string& path,std::vector<Game>& games);
std::vector<std::string> references(const std::string& path);
struct Entry {std::string name,path;bool dir=false;};
std::vector<Entry> browse(const std::string& path,bool dirsOnly=false,const std::string& formats="");
std::vector<std::string> archiveNames(const std::string& path,bool* valid=nullptr);
bool extractThemeZip(const std::string& path,const std::string& destination,std::string& error);
class NameIndex {
    std::ifstream file;std::vector<uint32_t> offsets;bool lastFound=false;
public:bool open(const std::string& path);std::pair<std::string,std::string> match(const Game& game);
private:std::pair<std::string,std::string> lookup(const std::string& key);
};
struct Theme {uint32_t bg,panel,text,accent,muted,focus;std::string name,background,font,report;int columns=4;float scale=1;bool list=false;};
std::string inputOverride(const Config& c,const std::string& system);
Theme builtinTheme(int id);bool importTheme(const std::string& path,Theme& theme,std::string& error);
}
