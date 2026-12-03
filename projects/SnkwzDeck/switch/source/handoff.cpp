#include "handoff.hpp"
#include "library.hpp"
#include <fstream>
#include <algorithm>
#include <cstring>
#include <cstdio>
#include <ctime>
#include <sys/stat.h>
#include <unistd.h>
namespace deck {
static bool safeText(const std::string& s){for(unsigned char c:s)if(c<32||c==127)return false;return true;}
static std::string sdPath(std::string s){if(!safeText(s)||s.find('"')!=std::string::npos)return "";std::replace(s.begin(),s.end(),'\\','/');if(s.rfind("/",0)==0)s="sdmc:"+s;if(s.rfind("sdmc:/",0)!=0)return "";return canonical(s);}
bool buildHandoff(const std::string& nro,const std::string& rom,const std::string& extra,Handoff& result,std::string& error){
    result={};auto target=sdPath(nro),content=sdPath(rom);
    if(target.empty()||content.empty()){error="需要 SD 卡路径；路径不能含双引号、NUL 或控制字符";return false;}
    if(target.size()>=NRO_PATH_CAPACITY){error="NRO 路径超过 Loader 的 511 字节限制";return false;}
    if(ext(target)!="nro"){error="启动目标不是 .nro 文件";return false;}
    if(!safeText(extra)){error="附加参数包含 NUL 或控制字符";return false;}
    std::vector<std::string> tokens={target,content};size_t i=0;
    while(i<extra.size()){
        while(i<extra.size()&&extra[i]==' ')i++;if(i==extra.size())break;
        std::string token;
        if(extra[i]=='"'){size_t end=extra.find('"',++i);if(end==std::string::npos){error="附加参数双引号未闭合";return false;}token=extra.substr(i,end-i);i=end+1;if(i<extra.size()&&extra[i]!=' '){error="引号必须包住整个参数，请把选项与路径分开填写";return false;}}
        else{size_t end=extra.find(' ',i);if(end==std::string::npos)end=extra.size();token=extra.substr(i,end-i);i=end;if(token.find('"')!=std::string::npos){error="libnx 不支持参数中间的引号或反斜杠转义";return false;}}
        if(token.empty()){error="Loader 不支持空的引号参数";return false;}tokens.push_back(std::move(token));
    }
    std::string argv;for(auto& token:tokens){if(!argv.empty())argv+=' ';argv+='"';argv+=token;argv+='"';}
    if(argv.size()>=NRO_ARGV_CAPACITY){error="启动参数超过 Loader 的 2047 字节限制";return false;}
    std::memcpy(result.path.data(),target.c_str(),target.size()+1);std::memcpy(result.argv.data(),argv.c_str(),argv.size()+1);result.tokens=std::move(tokens);return true;
}
static uint32_t u32(const unsigned char* p){return p[0]|(uint32_t(p[1])<<8)|(uint32_t(p[2])<<16)|(uint32_t(p[3])<<24);}
NroInfo inspectNro(const std::string& path){NroInfo info;struct stat st{};if(stat(path.c_str(),&st)||!S_ISREG(st.st_mode)){info.error="NRO 文件不存在或不是普通文件";return info;}info.fileSize=st.st_size;std::ifstream f(path,std::ios::binary);unsigned char header[128]{};
    if(!f.read((char*)header,sizeof(header))||std::memcmp(header+16,"NRO0",4)){info.error="NRO 头无效或文件截断";return info;}
    info.imageSize=u32(header+24);info.bssSize=u32(header+56);
    if(info.imageSize<128||info.imageSize>info.fileSize||info.imageSize%4096){info.error="NRO 镜像长度无效";return info;}
    uint64_t end=0;for(int i=0;i<3;i++){uint32_t offset=u32(header+32+i*8),size=u32(header+36+i*8);if(offset%4096||size%4096||offset>=info.imageSize||uint64_t(offset)+size>info.imageSize||offset<end){info.error="NRO 段范围 / 对齐无效";return info;}end=uint64_t(offset)+size;}
    if(u32(header+32)!=0||u32(header+36)<128){info.error="NRO text 段无效";return info;}
    // Read only executable bytes, not potentially large RomFS assets. This is diagnostic,
    // not a compatibility promise for an unrecognised emulator or version.
    f.clear();f.seekg(0);std::array<char,65536> chunk{};std::string tail;uint64_t left=std::min<uint64_t>(info.imageSize,64*1024*1024);const std::string marker="[INFO] Version: ";
    while(left&&f){size_t n=std::min<uint64_t>(left,chunk.size());f.read(chunk.data(),n);auto got=f.gcount();if(got<=0)break;left-=got;auto data=tail+std::string(chunk.data(),got);if(data.find("RetroArch")!=std::string::npos)info.retroArchBinary=true;auto at=data.find(marker);if(at!=std::string::npos){at+=marker.size();std::string candidate;while(at<data.size()&&candidate.size()<32&&((data[at]>='0'&&data[at]<='9')||data[at]=='.'))candidate+=data[at++];if(at<data.size()&&!candidate.empty())info.version=candidate;}if(!info.version.empty()&&info.retroArchBinary)break;tail=data.substr(data.size()>128?data.size()-128:0);}
    info.valid=true;return info;
}
std::string retroArchArgumentProblem(const std::vector<std::string>& tokens){
    if(tokens.size()<2)return "缺少核心 NRO 或 ROM 参数";
    if(unifiedRetroArchEntry(tokens[0]))return "公共入口不能代替指定的静态核心 NRO";
    for(size_t i=2;i<tokens.size();++i)if(tokens[i]=="-L"||tokens[i]=="--libretro"||tokens[i].rfind("--libretro=",0)==0)return "静态核心 NRO 不接受 -L / --libretro，请在核心设置中选择核心";
    return "";
}
bool fullApplicationMode(int type){return type==0||type==4;}
bool unifiedRetroArchEntry(const std::string& path){auto name=lower(filename(path));return name=="retroarch_switch.nro"||name=="retroarch.nro";}
static std::string jsonString(const std::string& s){std::string out="\"";for(unsigned char c:s){if(c=='"'||c=='\\'){out+='\\';out+=char(c);}else if(c<32){char escaped[7];std::snprintf(escaped,sizeof(escaped),"\\u%04x",c);out+=escaped;}else out+=char(c);}return out+'"';}
bool LaunchLog::write(const std::string& stage,const std::vector<std::pair<std::string,std::string>>& fields)const{struct stat st{};if(stat(path.c_str(),&st)==0&&st.st_size>1024*1024){std::remove((path+".previous").c_str());std::rename(path.c_str(),(path+".previous").c_str());}FILE* f=std::fopen(path.c_str(),"ab");if(!f)return false;std::string line="{\"time\":"+std::to_string(std::time(nullptr))+",\"stage\":"+jsonString(stage);for(auto& field:fields)line+=","+jsonString(field.first)+":"+jsonString(field.second);line+="}\n";bool ok=std::fwrite(line.data(),1,line.size(),f)==line.size()&&std::fflush(f)==0;if(ok)ok=fsync(fileno(f))==0;std::fclose(f);return ok;}
}
