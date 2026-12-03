#include "library.hpp"
#include <regex>
#include <sstream>
#include <algorithm>
#include <cmath>
#include "tinyxml2.h"
namespace deck {
static uint32_t rgb(unsigned r,unsigned g,unsigned b){return r|(g<<8)|(b<<16)|0xff000000;}
Theme builtinTheme(int id){Theme t{rgb(12,18,27),rgb(24,34,47),rgb(219,230,240),rgb(105,219,255),rgb(145,160,178),rgb(255,59,48),"极简深色","","","",4,1,false};
    if(id==1){t.name="极简浅色";t.bg=rgb(243,244,246);t.panel=rgb(255,255,255);t.text=rgb(23,30,40);t.accent=rgb(0,91,145);t.muted=rgb(82,94,110);}else if(id==2){t.name="复古琥珀";t.bg=rgb(23,18,10);t.panel=rgb(42,33,21);t.text=rgb(255,237,205);t.accent=rgb(255,202,102);t.muted=rgb(198,178,158);}else if(id==3){t.name="午夜紫";t.bg=rgb(22,16,32);t.panel=rgb(40,28,57);t.text=rgb(238,230,255);t.accent=rgb(211,170,255);t.muted=rgb(178,162,198);}return t;
}
static bool color(std::string value,uint32_t& out,bool alphaLast=false){value=trim(value);if(value=="black")value="#000000";else if(value=="white")value="#ffffff";else if(value=="red")value="#ff0000";else if(value=="blue")value="#0000ff";if(value.empty())return false;bool prefixed=value[0]=='#';if(prefixed)value.erase(0,1);if(value.size()!=6&&value.size()!=8)return false;unsigned result=0;for(char c:value){int n=c>='0'&&c<='9'?c-'0':c>='a'&&c<='f'?c-'a'+10:c>='A'&&c<='F'?c-'A'+10:-1;if(n<0)return false;result=(result<<4)|n;}if(value.size()==8){if(prefixed||alphaLast)result>>=8;else result&=0xffffff;}out=rgb(result>>16,(result>>8)&255,result&255);return true;}
static std::string textFile(const std::string& path){std::ifstream f(path,std::ios::binary);if(!f)return "";f.seekg(0,std::ios::end);auto n=f.tellg();if(n<0||n>512*1024)return "";f.seekg(0);std::string text(size_t(n),'\0');f.read(&text[0],n);return decodeText(text); }
static void listFiles(const std::string& path,unsigned depth,std::vector<std::string>& files){if(depth>8||files.size()>512)return;for(auto& e:browse(path)){if(e.dir)listFiles(e.path,depth+1,files);else files.push_back(e.path);}}
bool importTheme(const std::string& path,Theme& out,std::string& error){Theme t=builtinTheme(0);auto root=directory(path)?canonical(path):parentDir(path);std::vector<std::string> files;if(directory(path))listFiles(path,0,files);else files.push_back(path);std::string entry;
    for(auto name:{"skin.ini","skin.json","theme.xml","theme.cfg","theme.qml"}){for(auto& file:files)if(lower(filename(file))==name){entry=file;break;}if(!entry.empty())break;}
    if(entry.empty()){error="目录中没有 skin.ini、skin.json、theme.xml 或 theme.cfg";return false;}t.name=filename(root);unsigned colors=0,documents=0;std::set<std::string> visited;std::map<std::string,std::string> variables;
    auto expand=[&](std::string value){for(int pass=0;pass<8;pass++){bool changed=false;for(auto& p:variables){auto token="${"+p.first+"}";size_t position=0;while((position=value.find(token,position))!=std::string::npos){value.replace(position,token.size(),p.second);position+=p.second.size();changed=true;if(value.size()>8192)return std::string();}}if(!changed)break;}return value;};
    auto resource=[&](const std::string& from,std::string value,std::string& target){value=expand(trim(value));auto r=resolve(parentDir(from),value);if(!r.empty()&&r.rfind(root+"/",0)==0&&regular(r))target=r;};
    auto palette=[&](std::string key,const std::string& value,bool alphaLast=false){key=lower(key);auto expanded=expand(value);uint32_t* p=nullptr;if(key=="bg"||key.find("background")!=std::string::npos)p=&t.bg;else if(key=="panel"||key.find("card")!=std::string::npos)p=&t.panel;else if(key=="focus"||key.find("select")!=std::string::npos)p=&t.focus;else if(key=="accent"||key.find("highlight")!=std::string::npos)p=&t.accent;else if(key=="muted"||key.find("secondary")!=std::string::npos)p=&t.muted;else if(key=="text"||key.find("foreground")!=std::string::npos||key=="color")p=&t.text;if(p&&color(expanded,*p,alphaLast))colors++;};
    std::function<void(const std::string&,unsigned)> read=[&](const std::string& file,unsigned depth){if(depth>8||documents>=128||!visited.insert(file).second)return;auto data=textFile(file);if(data.empty())return;documents++;
        if(ext(file)=="xml"){
            if(data.find("<!DOCTYPE")!=std::string::npos||data.find("<!ENTITY")!=std::string::npos)return;
            tinyxml2::XMLDocument document;if(document.Parse(data.c_str(),data.size())!=tinyxml2::XML_SUCCESS)return;
            std::function<void(tinyxml2::XMLElement*)> collect=[&](tinyxml2::XMLElement* element){for(auto node=element;node;node=node->NextSiblingElement()){if(std::string(node->Name())=="variables")for(auto variable=node->FirstChildElement();variable;variable=variable->NextSiblingElement())if(variable->GetText())variables[variable->Name()]=variable->GetText();collect(node->FirstChildElement());}};collect(document.RootElement());
            std::function<void(tinyxml2::XMLElement*)> visit=[&](tinyxml2::XMLElement* element){for(auto node=element;node;node=node->NextSiblingElement()){auto key=lower(node->Name());auto value=node->GetText()?trim(node->GetText()):std::string();auto parent=node->Parent()?node->Parent()->ToElement():nullptr;std::string context=parent&&parent->Attribute("name")?lower(parent->Attribute("name")):"";
                if(key=="include"){auto inc=resolve(parentDir(file),expand(value));if(inc.rfind(root+"/",0)==0)read(inc,depth+1);}
                else if(key=="fontpath")resource(file,value,t.font);
                else if(key=="path"&&context.find("background")!=std::string::npos)resource(file,value,t.background);
                else if(key=="backgroundcolor")palette(parent&&std::string(parent->Name())=="textlist"?"panel":"bg",value,true);
                else if(key=="selectedcolor"||key=="selectorcolor")palette("focus",value,true);
                else if(key=="color"||key=="primarycolor"||key=="textcolor")palette(context.find("background")!=std::string::npos?"bg":"text",value,true);
                else if(key=="fontsize"){char* end=nullptr;auto size=std::strtof(value.c_str(),&end);if(end!=value.c_str()&&std::isfinite(size)&&size>0)t.scale=std::max(.75f,std::min(1.5f,size<1?size*720/18:size/18));}
                visit(node->FirstChildElement());}};visit(document.RootElement());
        }else{
            static const std::regex properties("([A-Za-z_][A-Za-z0-9_]*)[\"']?\\s*[:=]\\s*[\"']?([^\"'\\r\\n;,}]+)");
            for(std::sregex_iterator i(data.begin(),data.end(),properties),end;i!=end;++i){auto key=lower((*i)[1]),value=trim((*i)[2]);if(key=="name")t.name=value;else if(key=="backgroundimage"||key=="backgroundsource"||key=="background")resource(file,value,t.background);else if(key=="fontpath"||key=="font")resource(file,value,t.font);else if(key=="columns"){if(value=="3"||value=="4"||value=="5"||value=="6")t.columns=value[0]-'0';}else if(key=="list")t.list=value=="true";else palette(key,value);}
        }
    };read(entry,0);if(lower(filename(entry))=="theme.cfg")for(auto& file:files)if(ext(file)=="qml")read(file,0);
    if(!colors){error="没有识别到静态配色；动态 QML / 条件 XML 需要专门适配";return false;}
    auto brightness=[](uint32_t color){return int(((color&255)*299+((color>>8)&255)*587+((color>>16)&255)*114)/1000);};if(std::abs(brightness(t.bg)-brightness(t.text))<70)t.text=brightness(t.bg)>128?rgb(23,30,40):rgb(237,242,250);if(std::abs(brightness(t.panel)-brightness(t.text))<70)t.panel=t.bg;if(std::abs(brightness(t.bg)-brightness(t.accent))<55)t.accent=brightness(t.bg)>128?rgb(0,91,145):rgb(105,219,255);
    t.report="转换 "+std::to_string(documents)+" 个配置 / "+std::to_string(colors)+" 项颜色；使用 NS 原生布局，未执行 QML/脚本";out=std::move(t);return true;
}
}
