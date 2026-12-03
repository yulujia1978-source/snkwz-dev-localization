#include "library.hpp"
#include <algorithm>
#include <cctype>
#include <dirent.h>
#include <fstream>
#include <iomanip>
#include <sstream>
#include <sys/stat.h>
#include <cstdio>
namespace deck {
const std::vector<Platform>& catalog(){static const std::vector<Platform> p={
#include "catalog.inc"
};return p;}
std::string lower(std::string s){for(char& c:s)c=std::tolower((unsigned char)c);return s;}
static std::vector<std::string> words(const std::string& s){std::istringstream in(s);std::vector<std::string> out;std::string w;while(in>>w)out.push_back(w);return out;}
static bool contains(const std::string& list,const std::string& value){auto w=words(list);return std::find(w.begin(),w.end(),value)!=w.end();}
static std::string normalized(std::string s){s=lower(s);s.erase(std::remove_if(s.begin(),s.end(),[](char c){return c==' '||c=='_'||c=='-';}),s.end());return s;}
std::string filename(const std::string& s){return s.substr(s.find_last_of('/')+1);}
std::string ext(const std::string& s){auto f=filename(s);auto dot=f.find_last_of('.');return dot==std::string::npos?"":lower(f.substr(dot+1));}
std::string stem(const std::string& s){auto f=filename(s);auto dot=f.find_last_of('.');return dot==std::string::npos?f:f.substr(0,dot);}
bool regular(const std::string& path){struct stat st{};return stat(path.c_str(),&st)==0&&S_ISREG(st.st_mode);}
std::string classify(const std::string& path){
    auto e=ext(path);std::vector<std::string> candidates;
    for(auto& p:catalog())if(contains(p.formats,e))candidates.push_back(p.id);
    if(candidates.empty())return "";
    // Prefer a compatible folder label; ZIP/shared formats stay unclassified otherwise.
    std::string folder;std::istringstream parts(path.substr(0,path.find_last_of('/')));std::string part;
    while(std::getline(parts,part,'/'))for(auto& p:catalog()){
        auto n=normalized(part);bool match=n==normalized(p.id);
        for(auto& alias:words(p.aliases))match=match||n==normalized(alias);
        if(match&&std::find(candidates.begin(),candidates.end(),p.id)!=candidates.end())folder=p.id;
    }
    if(!folder.empty())return folder;
    return candidates.size()==1?candidates[0]:"待分类";
}
std::vector<std::string> installedCores(const Config& c,const std::string& system){std::vector<std::string> out;
    for(auto& p:catalog())if(p.id==system)for(auto& id:words(p.cores)){auto name=id+"_libretro_libnx.nro";if(regular(c.coreRoot+"/"+name))out.push_back(name);}
    return out;
}
std::string corePath(const Config& c,const std::string& system){auto it=c.cores.find(system);if(it==c.cores.end()&&arcade(system))it=c.cores.find("FBNeo");if(it==c.cores.end()&&arcade(system))it=c.cores.find("街机");if(it!=c.cores.end())return it->second.rfind("sdmc:/",0)==0?it->second:c.coreRoot+"/"+it->second;
    auto available=installedCores(c,system);return available.empty()?"":c.coreRoot+"/"+available.front();
}
std::string launchArguments(const std::string& core,const std::string& rom){
    // hbloader's argument grammar uses quotes, without shell-style escaping.
    if(core.empty()||rom.empty()||core.find_first_of("\"\r\n\t")!=std::string::npos||rom.find_first_of("\"\r\n\t")!=std::string::npos)return "";
    auto args="\""+core+"\" \""+rom+"\"";return args.size()<2048?args:"";
}

}
