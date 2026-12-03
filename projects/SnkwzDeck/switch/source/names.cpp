#include "library.hpp"
#include <algorithm>
#include <sstream>
#include <cstring>
namespace deck {
static std::string baseName(std::string s){for(;;){if(s.empty()||s.back()!=')')return s;auto at=s.find_last_of('(');if(at==std::string::npos||at==0||s[at-1]!=' ')return s;auto tag=lower(s.substr(at+1));bool region=false;for(auto prefix:{"usa","europe","japan","world","asia","korea","china","brazil","australia","france","germany","spain","italy","russia","taiwan","hong kong","canada","sweden","netherlands","en,","ja,","rev ","disc ","disk ","v1","v2"})if(tag.rfind(prefix,0)==0)region=true;if(!region)return s;s=trim(s.substr(0,at));}}
bool NameIndex::open(const std::string& path){file.open(path,std::ios::binary);char magic[8];uint32_t n=0;if(!file.read(magic,8)||std::memcmp(magic,"SNCN0001",8)||!file.read((char*)&n,4)||n>1000000)return false;offsets.resize(n);if(!file.read((char*)offsets.data(),n*4)){offsets.clear();return false;}return true;}
std::pair<std::string,std::string> NameIndex::lookup(const std::string& key){lastFound=false;size_t left=0,right=offsets.size();while(left<right){size_t mid=(left+right)/2;file.clear();file.seekg(offsets[mid]);std::string row;if(!std::getline(file,row)||row.size()>65536)return {};auto sep=row.find('\t');auto found=row.substr(0,sep);if(found<key)left=mid+1;else if(found>key)right=mid;else{lastFound=true;auto next=row.find('\t',sep+1);if(sep==std::string::npos||next==std::string::npos)return {};return {row.substr(sep+1,next-sep-1),row.substr(next+1)};}}return {};}
std::pair<std::string,std::string> NameIndex::match(const Game& g){auto scope=arcade(g.system)?"ARCADE":g.system;if(scope=="待分类")return {};if(scope=="ARCADE")return lookup(scope+"|2|"+lower(stem(g.path)));
    auto leaf=filename(g.path);auto bare=stem(leaf);if(ext(leaf)=="zip"||ext(leaf)=="7z"||ext(leaf)=="gz")leaf=bare;if(!classify(leaf).empty())leaf=bare;
    std::vector<std::string> keys;std::set<std::string> seen;for(auto& value:std::vector<std::string>{nameKey(leaf),nameKey(bare),nameKey(g.original),nameKey(g.name),nameKey(g.english),nameKey(filename(g.path))})if(!value.empty()&&seen.insert(value).second)keys.push_back(value);
    for(auto& key:keys){auto value=lookup(scope+"|0|"+key);if(lastFound)return value;}
    auto aliases=keys;for(auto& key:keys){auto base=nameKey(baseName(key));if(!base.empty()&&seen.insert(base).second)aliases.push_back(base);}
    for(auto& key:aliases){auto value=lookup(scope+"|1|"+key);if(lastFound)return value;}return {};
}
}
