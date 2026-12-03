#include "library.hpp"
#include <sstream>
#include <algorithm>
namespace deck {
std::string launchProblem(const Game& g,const Config& c,const std::string& assets){if(g.system=="待分类")return "请先在游戏管理中设置平台";if(!regular(g.path))return "游戏文件不存在，请重新扫描";auto program=c.programs.find(g.system);if(program!=c.programs.end()&&!program->second.empty())return regular(program->second)?"":"独立模拟器 NRO 不存在";
    auto core=corePath(c,g.system);if(core.empty()||!regular(core))return "该平台没有可用的已安装核心，请设置核心或独立模拟器";
    std::set<std::string> active,checked;
    std::function<std::string(const std::string&,unsigned)> check=[&](const std::string& path,unsigned depth)->std::string{if(depth>16)return "光盘引用层级过深";if(active.count(path))return "光盘入口存在循环引用";if(checked.count(path))return "";active.insert(path);auto deps=references(path);if(deps.empty()&&(ext(path)=="m3u"||ext(path)=="cue"||ext(path)=="gdi"))return "光盘入口未包含有效的配套文件";for(auto& child:deps){if(!regular(child))return "缺少光盘配套文件："+filename(child);auto error=check(child,depth+1);if(!error.empty())return error;}active.erase(path);checked.insert(path);return "";};auto dependencyError=check(g.path,0);if(!dependencyError.empty())return dependencyError;
    auto id=stem(core);auto suffix=id.find("_libretro_libnx");if(suffix!=std::string::npos)id.resize(suffix);std::ifstream f(assets+"/core-formats.tsv");std::string line;
    while(std::getline(f,line)){std::istringstream in(line);std::string key,formats,compressed;std::getline(in,key,'\t');std::getline(in,formats,'\t');std::getline(in,compressed,'\t');if(key!=id)continue;auto extension=ext(g.path);if(extension=="zip"||extension=="7z"||extension=="gz")return "";
        if(("|"+formats+"|").find("|"+extension+"|")==std::string::npos)return "所选核心不接受 ."+extension+"；请更换核心";break;
    }return launchArguments(core,g.path).empty()?"路径太长或包含不支持的引号 / 控制字符":"";
}
std::string launchWarning(const Game& g,const Config& c,const std::string& assets){(void)assets;auto program=c.programs.find(g.system);if(program!=c.programs.end()&&!program->second.empty())return "独立模拟器参数依项目而异；此次会传入 ROM 路径，需实机确认";
    if(arcade(g.system)&&lower(g.path).find("/fbneo/")!=std::string::npos&&lower(corePath(c,g.system)).find("mame")!=std::string::npos)return "当前 ROM 来自 FBNeo 目录，却选择了 MAME 核心；请确认 ROM 集合兼容，建议选择 FBNeo";
    if(!g.parent.empty()&&!regular(parentDir(g.path)+"/"+g.parent+".zip"))return "没有找到街机父集 "+g.parent+".zip；完整独立集合可继续测试";
    std::vector<std::string> expected;if(g.system=="Neo Geo")expected={"neogeo.zip"};else if(g.system=="PS1")expected={"scph5500.bin","scph5501.bin","scph5502.bin","scph1001.bin"};else if(g.system=="SS")expected={"sega_101.bin","mpr-17933.bin","saturn_bios.bin"};else if(g.system=="DC")expected={"dc/dc_boot.bin","dc_boot.bin"};else if(g.system=="PCE-CD")expected={"syscard3.pce"};
    if(!expected.empty()){bool found=false;for(auto& e:expected)found=found||regular(c.biosRoot+"/"+e)||regular(parentDir(g.path)+"/"+e);if(!found)return "未在 BIOS 检查目录发现常见 BIOS；请确认模拟器实际配置，可继续尝试";}return "";
}
std::string inputOverride(const Config& c,const std::string& system){auto it=c.pads.find(system);if(it==c.pads.end()&&arcade(system))it=c.pads.find("FBNeo");if(it==c.pads.end()||!it->second.enabled)return "";auto& p=it->second;
    const char* keys[]={"a","b","x","y","l","r","l2","r2"};const int physical[]={0,1,2,3,6,7,8,9};const int retro[]={8,0,9,1,10,11,12,13};int bindings[8];std::copy(physical,physical+8,bindings);
    for(auto& combo:p.combos)if(combo.second){for(int i=0;i<8;i++)if(physical[i]==combo.first)bindings[i]=-1;for(int i=0;i<8;i++)if(combo.second&(1u<<i))bindings[i]=combo.first;}
    if(p.turbo&&bindings[p.target]==p.trigger)bindings[p.target]=-1;
    std::ostringstream out;out<<"# SnkwzDeck player 1 overrides; dual Joy-Con / handheld / Pro Controller\nconfig_save_on_exit = \"false\"\n";
    for(int i=0;i<8;i++)out<<"input_player1_"<<keys[i]<<"_btn = \""<<(bindings[i]<0?std::string("nul"):std::to_string(bindings[i]))<<"\"\n";
    out<<"input_turbo_enable = \""<<(p.turbo?"true":"false")<<"\"\ninput_turbo_mode = \"3\"\ninput_turbo_bind = \"-1\"\ninput_turbo_button = \""<<retro[p.target]<<"\"\ninput_turbo_period = \""<<p.period<<"\"\ninput_turbo_duty_cycle = \""<<p.period/2<<"\"\ninput_player1_turbo_btn = \""<<p.trigger<<"\"\n";return out.str();
}

}
