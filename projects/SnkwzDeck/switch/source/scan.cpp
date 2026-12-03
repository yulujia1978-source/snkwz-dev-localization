#include "library.hpp"
#include <algorithm>
#include <dirent.h>
#include <sstream>
#include <sys/stat.h>
#include <unordered_map>
#include <cstring>
#include "tinyxml2.h"
#include "utf8proc.h"
namespace deck {
static bool stopped(Control* c){return c&&c->cancelled.load();}
static bool han(const std::string& s){for(unsigned char c:s)if(c>=0xe4&&c<=0xe9)return true;return false;}
static std::vector<std::string> fields(const std::string& s){std::vector<std::string> out;std::istringstream in(s);std::string value;while(std::getline(in,value,'\t'))out.push_back(value);return out;}
static std::string headerPlatform(const std::string& path){std::ifstream f(path,std::ios::binary);std::vector<char> buffer(131072,0);auto bytes=buffer.data();f.read(bytes,buffer.size());auto n=f.gcount();auto at=[&](size_t p,const std::string& s){return p+s.size()<=size_t(n)&&std::equal(s.begin(),s.end(),bytes+p);};
    if(at(0,std::string("NES\x1a",4))||at(0,"UNIF"))return "FC";if(at(0,std::string("FDS\x1a",4)))return "FDS";
    if(at(0x100,"SEGA 32X"))return "32X";if(at(0x100,"SEGA"))return "MD";
    if(n>0x149&&at(0x104,std::string("\xce\xed\x66\x66\xcc\x0d\x00\x0b\x03\x73\x00\x83",12)))return (bytes[0x143]&0x80)?"GBC":"GB";
    if(at(0,"SEGA SEGASATURN"))return "SS";if(at(0,"SEGA SEGAKATANA"))return "DC";if(at(0,"SEGADISCSYSTEM"))return "Mega-CD";
    auto magic=[&](size_t offset,std::initializer_list<unsigned char> values){if(offset+values.size()>size_t(n))return false;size_t pos=offset;for(auto value:values)if((unsigned char)bytes[pos++]!=value)return false;return true;};
    if(magic(0,{0x80,0x37,0x12,0x40})||magic(0,{0x37,0x80,0x40,0x12})||magic(0,{0x40,0x12,0x37,0x80}))return "N64";
    if(magic(4,{0x24,0xff,0xae,0x51,0x69,0x9a,0xa2,0x21})&&n>0xbd&&(unsigned char)bytes[0xb2]==0x96)return "GBA";
    if(magic(0xc0,{0x24,0xff,0xae,0x51,0x69,0x9a,0xa2,0x21})&&n>=0x160)return "NDS";
    if(at(0x100,"NCSD")||at(0x100,"NCCH"))return "3DS";if(magic(0x18,{0x5d,0x1c,0x9e,0xa3})||at(0,"WBFS"))return "Wii";if(magic(0x1c,{0xc2,0x33,0x9f,0x3d}))return "GC";
    for(auto offset:{0x1ff0,0x3ff0,0x7ff0})if(at(offset,"TMR SEGA")&&n>offset+15){auto region=(unsigned char)bytes[offset+15]>>4;return region>=5&&region<=7?"GG":"SMS";}
    for(auto offset:{0x7fc0,0x81c0,0xffc0,0x101c0})if(n>=offset+32){auto word=[&](int pos){return (unsigned char)bytes[pos]|((unsigned char)bytes[pos+1]<<8);};auto mode=(unsigned char)bytes[offset+21];auto sum=word(offset+30);if(sum&&((sum^word(offset+28))==65535)&&(mode==0x20||mode==0x21||mode==0x30||mode==0x31||mode==0x23||mode==0x25))return "SFC";}
    if(at(0,"LYNX"))return "Atari Lynx";if(at(1,"ATARI7800"))return "Atari 7800";return "";
}
std::vector<std::string> references(const std::string& path){std::vector<std::string> out;auto type=ext(path);if(type=="ccd"||type=="mds"){out.push_back(resolve(parentDir(path),stem(path)+(type=="ccd"?".img":".mdf")));return out;}if(type!="cue"&&type!="m3u"&&type!="gdi")return out;std::ifstream source(path,std::ios::binary);std::string buffer;char chunk[4096];while(source.read(chunk,sizeof(chunk))||source.gcount()){buffer.append(chunk,source.gcount());if(buffer.size()>1024*1024)return {}; }std::istringstream in(decodeText(buffer));std::string line;size_t bytes=0;
    while(std::getline(in,line)){if((bytes+=line.size())>1024*1024||out.size()>=4096)break;line=trim(line);std::string target;
        if(type=="m3u"){if(line.empty()||line[0]=='#')continue;target=line;if(target.size()>1&&target.front()=='"'&&target.back()=='"')target=target.substr(1,target.size()-2);}
        else if(type=="cue"){if(lower(line).rfind("file ",0)!=0)continue;auto quote=line.find('"');if(quote!=std::string::npos){auto end=line.find('"',quote+1);if(end!=std::string::npos)target=line.substr(quote+1,end-quote-1);}else{std::istringstream row(line);std::string word;row>>word>>target;}}
        else{std::istringstream row(line);std::string a,b,c,d;row>>a>>b>>c>>d;row>>std::ws;if(!row||d.empty())continue;if(row.peek()=='"'){row.get();std::getline(row,target,'"');}else row>>target;}
        if(!target.empty()){auto resolved=resolve(parentDir(path),target);if(!resolved.empty())out.push_back(resolved);}
    }return out;
}
static std::string artKey(const std::string& value){auto s=nameKey(value);std::string out;size_t i=0;while(i<s.size()){utf8proc_int32_t code;auto n=utf8proc_iterate(reinterpret_cast<const utf8proc_uint8_t*>(s.data()+i),s.size()-i,&code);if(n<=0){++i;continue;}auto category=utf8proc_category(code);if(category>=UTF8PROC_CATEGORY_LU&&category<=UTF8PROC_CATEGORY_NO)out.append(s,i,n);i+=n;}return out;}
struct Artwork {std::string path,system,scope;int rank=0;};
static int artRole(std::string key){key=lower(key);if(key=="boxfront"||key=="boxart2d"||key=="box2dfront"||key=="box3d"||key=="supporttexture")return 100;if(key=="poster"||key=="flyer")return 80;if(key=="screenshot"||key=="screen")return 50;if(key=="logo"||key=="wheel")return 30;return 0;}
static void gather(const std::string& path,unsigned depth,bool games,Scan& out,Control* ctl,std::vector<std::string>& roms,std::vector<std::string>& images,std::vector<std::string>& metadata,std::set<std::string>& visited){
    if(stopped(ctl))return;if(depth>16){out.truncated=true;return;}auto normalized=canonical(path);if(!visited.insert(normalized).second)return;DIR* dir=opendir(path.c_str());if(!dir){out.errors++;return;}
    while(auto* entry=readdir(dir)){if(stopped(ctl))break;std::string name=entry->d_name;if(name.empty()||(name[0]=='.'&&lower(name)!=".media")||lower(name)=="__macosx")continue;auto child=resolve(path,name);struct stat st{};if(lstat(child.c_str(),&st)){out.errors++;continue;}if(S_ISLNK(st.st_mode))continue;
        if(S_ISDIR(st.st_mode)){auto key=lower(name);if(key=="saves"||key=="savestates"||key=="bios"||key=="system"||key=="cheats")continue;bool media=key=="imgs"||key=="media"||key==".media"||key=="covers"||key=="skraper"||key=="images";gather(child,depth+1,games&&!media,out,ctl,roms,images,metadata,visited);continue;}
        if(!S_ISREG(st.st_mode))continue;if(ctl)ctl->visited++;auto type=ext(name);if(type=="png"||type=="jpg"||type=="jpeg"||type=="webp"){if(images.size()<100000)images.push_back(child);else out.truncated=true;}
        else if(lower(name)=="metadata.txt"||lower(name)=="metadata.pegasus.txt"||lower(name)=="gamelist.xml"){if(metadata.size()<512)metadata.push_back(child);}
        else if(games&&!classify(child).empty()){if(roms.size()<50000){roms.push_back(child);if(ctl)ctl->found++;}else{out.truncated=true;break;}}
    }closedir(dir);
}
static std::string limitedText(const std::string& path){std::ifstream in(path,std::ios::binary);if(!in)return "";in.seekg(0,std::ios::end);auto size=in.tellg();if(size<0||size>4*1024*1024)return "";in.seekg(0);std::string out(size_t(size),'\0');if(size&&!in.read(&out[0],size))return "";return decodeText(out);}
static void metadataDocument(const std::string& path,std::unordered_map<std::string,std::vector<std::pair<std::string,std::string>>>& bindings){
    if(ext(path)=="xml"){auto content=limitedText(path);tinyxml2::XMLDocument document;if(document.Parse(content.c_str(),content.size())!=tinyxml2::XML_SUCCESS)return;auto root=document.FirstChildElement("gameList");if(!root)return;
        for(auto item=root->FirstChildElement("game");item;item=item->NextSiblingElement("game")){auto get=[&](const char* key){auto value=item->FirstChildElement(key);return value&&value->GetText()?std::string(value->GetText()):std::string();};auto file=resolve(parentDir(path),get("path"));if(file.empty()||!regular(file))continue;std::string cover;for(auto key:{"image","thumbnail","marquee"}){auto image=resolve(parentDir(path),get(key));if(regular(image)){cover=image;break;}}bindings[file].push_back({get("name"),cover});}return;
    }
    std::istringstream in(limitedText(path));std::string line,title,field,best,defaultCover;int rank=-1,defaultRank=-1;std::vector<std::string> files;bool declared=false;
    auto flush=[&](){for(auto& file:files)bindings[resolve(parentDir(path),file)].push_back({title,best.empty()?defaultCover:best});files.clear();best.clear();rank=-1;};
    while(std::getline(in,line)){auto value=trim(line);if(value.empty()||value[0]=='#')continue;bool continued=line[0]==' '||line[0]=='\t';if(!continued){auto colon=value.find(':');if(colon==std::string::npos)continue;field=lower(trim(value.substr(0,colon)));value=trim(value.substr(colon+1));}
        if(!continued&&field=="collection"){flush();title.clear();declared=false;defaultCover.clear();defaultRank=-1;}
        else if(!continued&&field=="game"){flush();title=value;declared=true;}
        else if(declared&&(field=="file"||field=="files"))files.push_back(value);
        else if(field.rfind("assets.",0)==0||field.rfind("asset.",0)==0){auto score=artRole(field.substr(field.find('.')+1));auto asset=resolve(parentDir(path),value);if(regular(asset)){if(declared&&score>rank){best=asset;rank=score;}else if(!declared&&score>defaultRank){defaultCover=asset;defaultRank=score;}}}
    }flush();
}
Scan scan(const Config& c,Control* ctl,const std::string& assets,const std::vector<Game>* previous){Scan out;std::unordered_map<std::string,const Game*> cached;if(previous)for(auto& g:*previous)cached[g.path]=&g;std::vector<std::string> roms,images,metadata;std::set<std::string> visited;auto roots=c.roots;if(roots.empty())roots.push_back({c.romRoot,""});
    for(auto& root:roots)gather(root.path,0,true,out,ctl,roms,images,metadata,visited);
    if(directory(c.coverRoot))gather(c.coverRoot,0,false,out,ctl,roms,images,metadata,visited);
    if(c.coreRoot.rfind("sdmc:/",0)==0){auto thumbnails=parentDir(c.coreRoot)+"/thumbnails";if(directory(thumbnails))gather(thumbnails,0,false,out,ctl,roms,images,metadata,visited);}
    if(stopped(ctl)){out.cancelled=true;return out;}
    std::set<std::string> companions;for(auto& path:roms){if(stopped(ctl)){out.cancelled=true;return out;}for(auto& r:references(path))companions.insert(r);}
    std::unordered_map<std::string,std::vector<Artwork>> art;for(auto& path:images){auto key=lower(stem(path));auto scope=parentDir(path);int rank=artRole(key);if(rank>0){key=lower(filename(scope));scope=parentDir(scope);}else rank=95;
        for(auto role:{".boxfront","-boxfront",".boxart2d","-image","-thumb",".screenshot","-screenshot"}){auto at=key.rfind(role);if(at!=std::string::npos&&at+std::strlen(role)==key.size()){rank=std::string(role).find("screen")!=std::string::npos?50:100;key=key.substr(0,at);break;}}
        auto system=classify(path.substr(0,path.find_last_of('.'))+".zip");if(system=="待分类")system.clear();if(ext(key)=="zip"||ext(key)=="7z"||ext(key)=="gz")key=stem(key);auto id=artKey(key);if(!id.empty())art[id].push_back({path,system,scope,rank});}
    std::unordered_map<std::string,std::vector<std::pair<std::string,std::string>>> bindings;for(auto& file:metadata)metadataDocument(file,bindings);
    struct ArcadeRecord {std::string system,parent,description;};std::unordered_map<std::string,ArcadeRecord> arcadeData;std::ifstream index(assets+"/fbneo.tsv");std::string row;while(std::getline(index,row)){auto f=fields(row);if(f.size()>=3)arcadeData[f[0]]={f[2],f.size()>3?f[3]:"",f[1]};}
    struct DatRecord {std::string description,parent;bool support=false;};std::unordered_map<std::string,DatRecord> userData;
    if(!c.datPath.empty()){std::ifstream input(c.datPath,std::ios::binary);input.seekg(0,std::ios::end);auto size=input.tellg();if(size>0&&size<=16*1024*1024){input.seekg(0);std::string data(size_t(size),'\0');input.read(&data[0],size);tinyxml2::XMLDocument doc;if(doc.Parse(decodeText(data).c_str())==tinyxml2::XML_SUCCESS&&doc.RootElement()){auto root=doc.RootElement();size_t records=0;for(auto node=root->FirstChildElement();node&&records<50000;node=node->NextSiblingElement()){if(stopped(ctl)){out.cancelled=true;return out;}auto type=lower(node->Name());if(type!="game"&&type!="machine")continue;auto name=node->Attribute("name");if(!name)continue;auto description=node->FirstChildElement("description");auto parent=node->Attribute("cloneof");auto bios=node->Attribute("isbios");auto device=node->Attribute("isdevice");auto key=std::string(name);if(!classify(key).empty())key=stem(key);userData[lower(key)]={description&&description->GetText()?description->GetText():"",parent?parent:"",(bios&&std::string(bios)=="yes")||(device&&std::string(device)=="yes")};records++;}}else out.errors++;}else out.errors++;}
    NameIndex names;if(!assets.empty())names.open(assets+"/names.idx");
    for(auto& path:roms){if(stopped(ctl)){out.cancelled=true;return out;}if(companions.count(path))continue;struct stat status{};if(stat(path.c_str(),&status)){out.errors++;continue;}auto old=cached.find(path);bool reuse=old!=cached.end()&&!old->second->detected.empty()&&old->second->bytes==uint64_t(status.st_size)&&old->second->modified==status.st_mtime;
        auto system=reuse?old->second->detected:classify(path);auto leaf=filename(path);if(reuse)out.reused++;
        if(!reuse){if(ext(path)=="gz"){auto inner=classify(stem(path));if(!inner.empty()&&inner!="待分类")system=inner;}if(system=="待分类") {auto header=headerPlatform(path);if(!header.empty())system=header;}
        if(ext(path)=="zip"){bool valid=false;auto members=archiveNames(path,&valid);if(!valid)out.archiveErrors++;else{std::set<std::string> inside;for(auto& member:members){auto guessed=classify(member);if(!guessed.empty()&&guessed!="待分类")inside.insert(guessed);}if(inside.size()==1)system=*inside.begin();}}
}
        auto detected=system;
        for(auto& root:roots)if(!root.platform.empty()&&canonical(path).rfind(canonical(root.path)+"/",0)==0)system=root.platform;
        auto manual=c.platforms.find(path);if(manual!=c.platforms.end())system=manual->second;
        // Hide BIOS/support archives and loose optical tracks, retaining actual ROM versions.
        auto shortname=lower(stem(path));if((ext(path)=="zip"&&(arcade(system)||system=="待分类")&&(shortname=="neogeo"||shortname=="pgm"||shortname=="skns"||shortname=="namcoc69"))||(ext(path)=="bin"&&(shortname=="dc_boot"||shortname=="dc_flash"||shortname=="scph5500"||shortname=="scph5501"||shortname=="scph5502"||shortname=="scph1001")))continue;
        if(ext(path)=="bin"&&(system=="PS1"||system=="SS"||system=="DC"||system=="Mega-CD"||system=="PCE-CD"))continue;
        auto user=userData.find(shortname);bool applicable=system==c.datPlatform||(arcade(system)&&arcade(c.datPlatform));if(applicable&&user!=userData.end()&&user->second.support)continue;
        Game game;game.path=path;game.system=system;game.detected=detected;game.bytes=status.st_size;game.modified=status.st_mtime;game.original=stem(leaf);game.name=game.original;
        auto db=arcadeData.find(shortname);if(arcade(system)&&db!=arcadeData.end()){if(system=="FBNeo"||system=="街机")game.system=db->second.system;game.parent=db->second.parent;game.english=db->second.description;}
        if(applicable&&user!=userData.end()){if(han(user->second.description))game.chinese=user->second.description;else game.english=user->second.description;game.parent=user->second.parent;}
        auto metadata=bindings.find(path);if(metadata!=bindings.end()){std::set<std::string> titles,covers;for(auto& pair:metadata->second){if(!pair.first.empty())titles.insert(pair.first);if(!pair.second.empty())covers.insert(pair.second);}if(titles.size()==1){if(han(*titles.begin()))game.chinese=*titles.begin();else game.english=*titles.begin();}if(covers.size()==1)game.cover=*covers.begin();}
        auto localized=names.match(game);if(!localized.first.empty())game.chinese=localized.first;if(game.english.empty())game.english=localized.second;
        if(game.cover.empty()){std::vector<std::string> keys={lower(stem(path)),lower(game.original),lower(game.chinese),lower(game.english)};int score=-1;std::string chosen;bool tie=false;
            for(auto& key:keys){auto id=artKey(key);if(id.empty())continue;auto found=art.find(id);if(found==art.end())continue;for(auto& image:found->second){if(!image.system.empty()&&image.system!=game.system&&!(arcade(image.system)&&arcade(game.system)))continue;int weight=image.rank+((image.scope==parentDir(path)||image.scope.rfind(parentDir(path)+"/",0)==0)?300:0)+(!image.system.empty()?100:0);if(weight>score){score=weight;chosen=image.path;tie=false;}else if(weight==score&&image.path!=chosen)tie=true;}}
            if(!tie)game.cover=chosen;
        }if(game.cover.empty())out.missingCovers++;out.games.push_back(std::move(game));
    }applyOverrides(out.games,c);std::sort(out.games.begin(),out.games.end(),[](const Game& a,const Game& b){return lower(a.name)<lower(b.name);});return out;
}
}
