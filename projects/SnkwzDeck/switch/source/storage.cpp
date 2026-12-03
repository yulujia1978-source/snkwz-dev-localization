#include "library.hpp"
#include <algorithm>
#include <dirent.h>
#include <iomanip>
#include <sstream>
#include <sys/stat.h>
#include <cstdio>
#include <cerrno>
namespace deck {
// Horizon RenameFile cannot replace an existing destination. Keep a recoverable
// backup until the new, fully closed file has been renamed successfully.
bool commitSavedFile(const std::string& temporary,const std::string& destination){
    struct stat temp{},old{};if(stat(temporary.c_str(),&temp)||!S_ISREG(temp.st_mode))return false;
    bool present=stat(destination.c_str(),&old)==0;if(!present&&errno!=ENOENT)return false;if(present&&!S_ISREG(old.st_mode))return false;
    auto backup=destination+".bak";
    if(present){if(std::remove(backup.c_str())&&errno!=ENOENT)return false;if(std::rename(destination.c_str(),backup.c_str()))return false;}
    if(std::rename(temporary.c_str(),destination.c_str())==0){std::remove(backup.c_str());return true;}
    int saved=errno;if(present)std::rename(backup.c_str(),destination.c_str());errno=saved;return false;
}
std::string trim(std::string s){auto first=s.find_first_not_of(" \t\r\n");if(first==std::string::npos)return "";return s.substr(first,s.find_last_not_of(" \t\r\n")-first+1);}
std::string parentDir(const std::string& s){auto pos=s.find_last_of('/');if(pos==std::string::npos)return "";return pos==5&&s.rfind("sdmc:/",0)==0?"sdmc:/":s.substr(0,pos);}
bool directory(const std::string& path){struct stat st{};return stat(path.c_str(),&st)==0&&S_ISDIR(st.st_mode);}
bool arcade(const std::string& s){return s=="街机"||s=="MAME"||s=="FBNeo"||s=="CPS1"||s=="CPS2"||s=="CPS3"||s=="Neo Geo";}
std::string canonical(const std::string& path){bool sd=path.rfind("sdmc:/",0)==0,absolute=!path.empty()&&path[0]=='/';std::vector<std::string> parts;std::istringstream in(sd?path.substr(6):path);std::string part;
    while(std::getline(in,part,'/')){if(part.empty()||part==".")continue;if(part==".."){if(parts.empty())return "";parts.pop_back();}else{if(part.find_first_of("\r\n\t\"")!=std::string::npos||part.find('\0')!=std::string::npos)return "";parts.push_back(part);}}
    std::string out=sd?"sdmc:/":absolute?"/":"";for(auto& p:parts){if(!out.empty()&&out.back()!='/')out+='/';out+=p;}return out;
}
std::string resolve(const std::string& base,const std::string& relative){auto s=relative;std::replace(s.begin(),s.end(),'\\','/');if(s.rfind("sdmc:/",0)==0||(!s.empty()&&s[0]=='/'))return canonical(s);if(s.find(':')!=std::string::npos)return "";return canonical(base+"/"+s);}
bool Config::load(const std::string& path){std::ifstream in(path);if(!in){in.clear();in.open(path+".bak");}if(!in)return false;Config next;std::string line;size_t count=0;
    while(std::getline(in,line)){if(++count>200000||line.size()>16384)return false;std::istringstream row(line);std::string key,a,b;row>>key;if(key.empty()||key[0]=='#')continue;
        if(key=="language"||key=="sort"||key=="columns"||key=="theme"||key=="list"||key=="repeatDelay"||key=="repeatSpeed"){int n;if(!(row>>n))return false;if(key=="language")next.language=n;else if(key=="sort")next.sort=n;else if(key=="columns")next.columns=n;else if(key=="theme")next.theme=n;else if(key=="list")next.list=n!=0;else if(key=="repeatDelay")next.repeatDelay=n;else next.repeatSpeed=n;continue;}
        if(!(row>>std::quoted(a)))return false;
        if(key=="pad"){PadConfig p;int enabled,turbo;if(!(row>>enabled>>turbo>>p.trigger>>p.target>>p.period)||p.trigger<0||p.trigger>15||p.target<0||p.target>7||p.period<2||p.period>30)return false;p.enabled=enabled!=0;p.turbo=turbo!=0;next.pads[a]=p;}
        else if(key=="combo"){int trigger;unsigned mask;if(!(row>>trigger>>mask)||trigger<0||trigger>15||mask>255)return false;next.pads[a].combos[trigger]=mask;}
        else if(key=="datPath")next.datPath=a;else if(key=="datPlatform")next.datPlatform=a;
        else if(key=="romRoot")next.romRoot=a;else if(key=="coreRoot")next.coreRoot=a;else if(key=="coverRoot")next.coverRoot=a;else if(key=="biosRoot")next.biosRoot=a;else if(key=="themePath")next.themePath=a;
        else if(key=="favorite")next.favorites.insert(a);else if(key=="hidden")next.hidden.insert(a);else if(key=="verified")next.verified.insert(a);
        else if(key=="history"){Record r;if(!(row>>r.launches>>r.last))return false;next.history[a]=r;}
        else if(key=="root"||key=="core"||key=="program"||key=="args"||key=="title"||key=="platform"||key=="cover"){if(!(row>>std::quoted(b)))return false;if(key=="root")next.roots.push_back({a,b});else if(key=="core")next.cores[a]=b;else if(key=="program")next.programs[a]=b;else if(key=="args")next.args[a]=b;else if(key=="title")next.titles[a]=b;else if(key=="platform")next.platforms[a]=b;else next.covers[a]=b;}
        // Unknown records are ignored for forwards compatibility.
    }if(!in.eof())return false;
    next.language=std::max(0,std::min(2,next.language));next.sort=std::max(0,std::min(3,next.sort));next.columns=std::max(3,std::min(6,next.columns));next.theme=std::max(0,std::min(3,next.theme));next.repeatDelay=std::max(8,std::min(40,next.repeatDelay));next.repeatSpeed=std::max(2,std::min(12,next.repeatSpeed));*this=std::move(next);return true;
}
bool Config::save(const std::string& path)const{std::ofstream out(path+".tmp");if(!out)return false;
    for(auto& p:std::vector<std::pair<std::string,std::string>>{{"romRoot",romRoot},{"coreRoot",coreRoot},{"coverRoot",coverRoot},{"biosRoot",biosRoot},{"themePath",themePath},{"datPath",datPath},{"datPlatform",datPlatform}})out<<p.first<<' '<<std::quoted(p.second)<<'\n';
    for(auto& p:std::vector<std::pair<std::string,int>>{{"language",language},{"sort",sort},{"columns",columns},{"theme",theme},{"list",list},{"repeatDelay",repeatDelay},{"repeatSpeed",repeatSpeed}})out<<p.first<<' '<<p.second<<'\n';
    for(auto& r:roots)out<<"root "<<std::quoted(r.path)<<' '<<std::quoted(r.platform)<<'\n';
    for(auto& table:std::vector<std::pair<std::string,const std::map<std::string,std::string>*>>{{"core",&cores},{"program",&programs},{"args",&args},{"title",&titles},{"platform",&platforms},{"cover",&covers}})for(auto& p:*table.second)out<<table.first<<' '<<std::quoted(p.first)<<' '<<std::quoted(p.second)<<'\n';
    for(auto& table:std::vector<std::pair<std::string,const std::set<std::string>*>>{{"favorite",&favorites},{"hidden",&hidden},{"verified",&verified}})for(auto& value:*table.second)out<<table.first<<' '<<std::quoted(value)<<'\n';
    for(auto& p:history)out<<"history "<<std::quoted(p.first)<<' '<<p.second.launches<<' '<<p.second.last<<'\n';
    for(auto& pair:pads){auto& p=pair.second;out<<"pad "<<std::quoted(pair.first)<<' '<<p.enabled<<' '<<p.turbo<<' '<<p.trigger<<' '<<p.target<<' '<<p.period<<'\n';for(auto& combo:p.combos)out<<"combo "<<std::quoted(pair.first)<<' '<<combo.first<<' '<<combo.second<<'\n';}
    out.flush();if(!out)return false;out.close();return commitSavedFile(path+".tmp",path);
}
std::string displayName(const Game& g,const Config& c){auto it=c.titles.find(g.path);if(it!=c.titles.end()&&!it->second.empty())return it->second;if(c.language==0){if(!g.chinese.empty())return g.chinese;if(!g.english.empty())return g.english;}else if(c.language==1){if(!g.english.empty())return g.english;if(!g.chinese.empty())return g.chinese;}if(!trim(g.original).empty())return g.original;if(!trim(g.name).empty())return g.name;return stem(g.path);}
void applyOverrides(std::vector<Game>& games,const Config& c){for(auto& g:games){auto p=c.platforms.find(g.path);if(p!=c.platforms.end())g.system=p->second;auto cover=c.covers.find(g.path);if(cover!=c.covers.end())g.cover=cover->second;g.name=displayName(g,c);}}
std::vector<size_t> filter(const std::vector<Game>& games,const Config& c,const std::string& system,bool favorites,const std::string& query){std::vector<size_t> out;auto q=lower(query);
    for(size_t i=0;i<games.size();i++){auto& g=games[i];auto history=c.history.find(g.path);bool recent=system=="最近启动"&&history!=c.history.end();if(!c.hidden.count(g.path)&&(system.empty()||g.system==system||recent)&&(!favorites||c.favorites.count(g.path))&&(lower(displayName(g,c)).find(q)!=std::string::npos||lower(g.original).find(q)!=std::string::npos||lower(g.english).find(q)!=std::string::npos||lower(g.chinese).find(q)!=std::string::npos))out.push_back(i);}
    auto stat=[&](size_t i){auto it=c.history.find(games[i].path);return it==c.history.end()?Record{}:it->second;};
    std::stable_sort(out.begin(),out.end(),[&](size_t a,size_t b){if(c.sort==2||system=="最近启动"){if(stat(a).last!=stat(b).last)return stat(a).last>stat(b).last;}if(c.sort==3&&stat(a).launches!=stat(b).launches)return stat(a).launches>stat(b).launches;if(c.sort==1&&games[a].system!=games[b].system)return games[a].system<games[b].system;return lower(displayName(games[a],c))<lower(displayName(games[b],c));});return out;
}
bool saveLibrary(const std::string& path,const std::vector<Game>& games){std::ofstream out(path+".tmp");if(!out)return false;out<<"SNKWZLIB3\n";for(auto& g:games)out<<std::quoted(g.original.empty()?g.name:g.original)<<' '<<std::quoted(g.system)<<' '<<std::quoted(g.path)<<' '<<std::quoted(g.cover)<<' '<<std::quoted(g.english)<<' '<<std::quoted(g.chinese)<<' '<<std::quoted(g.parent)<<' '<<std::quoted(g.detected)<<' '<<g.bytes<<' '<<g.modified<<'\n';out.flush();if(!out)return false;out.close();return commitSavedFile(path+".tmp",path);}
bool loadLibrary(const std::string& path,std::vector<Game>& games){std::ifstream in(path);if(!in){in.clear();in.open(path+".bak");}std::string line;if(!std::getline(in,line)||(line!="SNKWZLIB2"&&line!="SNKWZLIB3"))return false;bool version3=line=="SNKWZLIB3";std::vector<Game> next;
    while(std::getline(in,line)){if(next.size()>=50000||line.size()>32768)return false;std::istringstream row(line);Game g;if(!(row>>std::quoted(g.original)>>std::quoted(g.system)>>std::quoted(g.path)>>std::quoted(g.cover)>>std::quoted(g.english)>>std::quoted(g.chinese)>>std::quoted(g.parent)))return false;if(version3&&!(row>>std::quoted(g.detected)>>g.bytes>>g.modified))return false;g.name=g.original;next.push_back(std::move(g));}if(!in.eof())return false;games=std::move(next);return true;
}
std::vector<Entry> browse(const std::string& path,bool dirsOnly,const std::string& formats){std::vector<Entry> out;DIR* d=opendir(path.c_str());if(!d)return out;while(auto* e=readdir(d)){std::string n=e->d_name;if(n.empty()||n[0]=='.'||n=="__MACOSX")continue;auto p=resolve(path,n);struct stat st{};if(lstat(p.c_str(),&st)||S_ISLNK(st.st_mode))continue;bool dir=S_ISDIR(st.st_mode);if(dir||(!dirsOnly&&S_ISREG(st.st_mode)&&(formats.empty()||(" "+formats+" ").find(" "+ext(n)+" ")!=std::string::npos)))out.push_back({n,p,dir});if(out.size()>=20000)break;}closedir(d);std::sort(out.begin(),out.end(),[](const Entry& a,const Entry& b){return a.dir!=b.dir?a.dir>b.dir:lower(a.name)<lower(b.name);});return out;}
}
