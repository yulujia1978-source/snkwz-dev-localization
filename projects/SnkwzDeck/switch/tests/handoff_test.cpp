#include "handoff.hpp"
#include <cassert>
#include <filesystem>
#include <fstream>
#include <cstring>
#include <iostream>
using namespace deck;
// Match libnx argvSetup's quote-at-token-start grammar, without executing a shell.
static std::vector<std::string> loaderTokens(const std::string& data){std::vector<std::string> out;size_t i=0;while(i<data.size()){while(i<data.size()&&data[i]==' ')i++;if(i==data.size())break;bool quoted=data[i]=='"';if(quoted)i++;size_t start=i;while(i<data.size()&&(quoted?data[i]!='"':data[i]!=' '))i++;if(i>start)out.push_back(data.substr(start,i-start));if(quoted&&i<data.size())i++;}return out;}
static void u32(std::vector<unsigned char>& data,size_t offset,uint32_t value){for(int i=0;i<4;i++)data[offset+i]=(value>>(i*8))&255;}
int main(){Handoff h;std::string error;const std::string core="sdmc:/retroarch/cores/fceumm_libretro_libnx.nro";const std::string rom="sdmc:/游戏/FC/中文 空格 #$&()[]!'`% ROM.nes";
 assert(buildHandoff(core,rom,"--appendconfig \"sdmc:/switch/snkwzdeck/input.cfg\" -v",h,error));auto decoded=loaderTokens(h.argv.data());assert(decoded==h.tokens&&decoded[0]==core&&decoded[1]==rom&&decoded[2]=="--appendconfig"&&decoded[3]=="sdmc:/switch/snkwzdeck/input.cfg");
 assert(!buildHandoff(core,"sdmc:/bad\".nes","",h,error));assert(!buildHandoff(core,"sdmc:/bad\n.nes","",h,error));assert(!buildHandoff(core,std::string("sdmc:/bad\0.nes",14),"",h,error));
 assert(!buildHandoff(core,rom,"--config=\"sdmc:/with space.cfg\"",h,error));assert(!buildHandoff(core,rom,"\"unterminated",h,error));assert(!buildHandoff(core,rom,"\"\"",h,error));
 std::string target="sdmc:/"+std::string(501,'a')+".nro";assert(target.size()==511&&buildHandoff(target,"sdmc:/a.nes","",h,error));target.insert(6,"a");assert(!buildHandoff(target,"sdmc:/a.nes","",h,error));
 assert(buildHandoff("/retroarch/cores/fceumm_libretro_libnx.nro","/roms/游戏.nes","",h,error));assert(std::string(h.path.data())==core&&h.tokens[1]=="sdmc:/roms/游戏.nes");
 assert(buildHandoff(core,"sdmc:/a.nes","",h,error));size_t remaining=2047-std::strlen(h.argv.data())-3; // space + two quote bytes
 assert(buildHandoff(core,"sdmc:/a.nes",std::string(remaining,'a'),h,error)&&std::strlen(h.argv.data())==2047);assert(!buildHandoff(core,"sdmc:/a.nes",std::string(remaining+1,'a'),h,error));
 assert(retroArchArgumentProblem({core,rom,"-L","bad.so"}).find("-L")!=std::string::npos);assert(!retroArchArgumentProblem({core,rom,"--libretro=bad.so"}).empty());assert(retroArchArgumentProblem({core,rom,"--appendconfig","my.cfg"}).empty());
 assert(fullApplicationMode(0)&&fullApplicationMode(4)&&!fullApplicationMode(2)&&!fullApplicationMode(1));assert(unifiedRetroArchEntry("sdmc:/switch/retroarch_switch.nro")&&!unifiedRetroArchEntry(core));
 auto root=std::filesystem::temp_directory_path()/"snkwz-handoff-tests";std::filesystem::remove_all(root);std::filesystem::create_directories(root);auto path=root/"core.nro";
 std::vector<unsigned char> image(12288,0);std::memcpy(image.data()+16,"NRO0",4);u32(image,24,image.size());for(int i=0;i<3;i++){u32(image,32+i*8,i*4096);u32(image,36+i*8,4096);}const char* version="[INFO] Version: 1.22.2";std::memcpy(image.data()+4096,version,std::strlen(version));
 auto write=[&](){std::ofstream f(path,std::ios::binary);f.write((char*)image.data(),image.size());};write();auto inspected=inspectNro(path.string());assert(inspected.valid&&inspected.version=="1.22.2");u32(image,24,0xffffffff);write();assert(!inspectNro(path.string()).valid);u32(image,24,image.size());u32(image,40,0);write();assert(!inspectNro(path.string()).valid);
 image.assign(73728,0);std::memcpy(image.data()+16,"NRO0",4);u32(image,24,image.size());u32(image,32,0);u32(image,36,4096);u32(image,40,4096);u32(image,44,65536);u32(image,48,69632);u32(image,52,4096);std::memcpy(image.data()+500,"RetroArch",9);std::memcpy(image.data()+65515,version,std::strlen(version));write();auto boundary=inspectNro(path.string());assert(boundary.valid&&boundary.retroArchBinary&&boundary.version=="1.22.2");
 LaunchLog log((root/"launch.log").string());assert(log.write("prepared",{{"rom",rom},{"argv","quoted \"value\"\n"}}));std::ifstream in(root/"launch.log");std::string line;std::getline(in,line);assert(line.find("\\\"value\\\"\\u000a")!=std::string::npos&&line.find("中文")!=std::string::npos);
 std::filesystem::remove_all(root);std::cout<<"Handoff regressions passed (buffers, libnx token roundtrip, NRO bounds, modes, log)\n";
}
