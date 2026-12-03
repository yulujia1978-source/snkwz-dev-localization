#include <switch.h>
#include "library.hpp"
#include "render.hpp"
#include "handoff.hpp"
#include <algorithm>
#include <sys/stat.h>
#include <thread>
#include <ctime>
#include <cstdio>
#include <cstring>
#include <cerrno>
using namespace deck;
namespace {
constexpr const char* CONFIG="sdmc:/switch/snkwzdeck/config.txt";
constexpr const char* LIBRARY="sdmc:/switch/snkwzdeck/library.txt";
constexpr const char* ASSETS="romfs:/databases";
bool keyboard(std::string& value,const char* prompt){SwkbdConfig k{};if(R_FAILED(swkbdCreate(&k,0)))return false;swkbdConfigMakePresetDefault(&k);swkbdConfigSetHeaderText(&k,prompt);swkbdConfigSetInitialText(&k,value.c_str());char text[2048]{};auto rc=swkbdShow(&k,text,sizeof(text));swkbdClose(&k);if(R_FAILED(rc))return false;value=text;return true;}
using Action=std::pair<std::string,std::function<void()>>;
struct SavedMenu {Dialog dialog;std::vector<Action> actions;};
struct App {
    Config c;View v;Scan library;Renderer renderer;Framebuffer fb{};PadState pad{};u32 stride=0;bool sharedFontsReady=false;
    std::vector<Action> actions;std::vector<SavedMenu> stack;
    Control control;std::thread worker;std::atomic<bool> done{false};Scan incoming;bool scanning=false,quit=false,nextScan=false;
    std::string browsePath;std::vector<Entry> browserEntries;bool browseDirs=false;std::string browseFormats;std::function<void(std::string)> picked;
    Handoff handoff;std::string handoffRom;bool handoffPending=false;LaunchLog launchLog{"sdmc:/switch/snkwzdeck/launch.log"};
    std::string status="准备就绪";Theme theme=builtinTheme(0);u64 lastDirections=0;unsigned heldFrames=0;bool touchHeld=false,touchLong=false;unsigned touchFrames=0;int touchX=0,touchY=0;
    void save(){if(!c.save(CONFIG))v.message="保存失败，请检查 SD 卡剩余空间";}
    void rebuild(bool preserve=true){auto focused=preserve?selectedPath():std::string();applyOverrides(library.games,c);v.visible=filter(library.games,c,v.platform,v.favorites,v.query);v.selected=v.visible.empty()?0:std::min(v.selected,v.visible.size()-1);if(!focused.empty())for(size_t i=0;i<v.visible.size();i++)if(library.games[v.visible[i]].path==focused){v.selected=i;break;}}
    void palette(){theme=builtinTheme(c.theme);if(!c.themePath.empty()){std::string error;if(!importTheme(c.themePath,theme,error))v.message="皮肤读取失败："+error;}renderer.skin(theme);}
    void closeMenus(){v.modal=false;stack.clear();actions.clear();}
    void menu(const std::string& title,std::vector<Action> items,std::vector<std::string> details={},bool push=true){if(v.modal&&push)stack.push_back({v.dialog,actions});v.modal=true;v.dialog={title,"A 确认 · B 返回",{},details,0};actions=std::move(items);for(auto& item:actions)v.dialog.rows.push_back(item.first);}
    void back(){if(stack.empty())closeMenus();else{auto saved=std::move(stack.back());stack.pop_back();v.dialog=std::move(saved.dialog);actions=std::move(saved.actions);}}
    Game* game(const std::string& path){for(auto& g:library.games)if(g.path==path)return &g;return nullptr;}
    std::string selectedPath(){return v.selected>=v.visible.size()||v.visible[v.selected]>=library.games.size()?"":library.games[v.visible[v.selected]].path;}
    void beginScan(){if(scanning){control.cancelled=true;nextScan=true;return;}closeMenus();control.cancelled=false;control.visited=0;control.found=0;done=false;scanning=true;v.scanning=true;auto config=c;
        auto old=library.games;worker=std::thread([this,config,old=std::move(old)](){incoming=scan(config,&control,ASSETS,&old);done=true;});
    }
    void finishScan(){if(!scanning||!done)return;worker.join();scanning=false;v.scanning=false;if(incoming.cancelled||control.cancelled.load())v.message="扫描已取消，原游戏库保留";else{auto focus=selectedPath();library=std::move(incoming);rebuild(false);if(!focus.empty())for(size_t i=0;i<v.visible.size();i++)if(library.games[v.visible[i]].path==focus){v.selected=i;break;}bool cached=saveLibrary(LIBRARY,library.games);launchLog.write("scan_result",{{"games",std::to_string(library.games.size())},{"missing_covers",std::to_string(library.missingCovers)},{"read_errors",std::to_string(library.errors)},{"archive_errors",std::to_string(library.archiveErrors)},{"cover_root",c.coverRoot},{"cached",cached?"true":"false"}});v.message="扫描 "+std::to_string(library.games.size())+" 游戏 · 缺封面 "+std::to_string(library.missingCovers)+" · 读取失败 "+std::to_string(library.errors)+" · ZIP 异常 "+std::to_string(library.archiveErrors);if(library.truncated)v.message+=" · 达到扫描上限";if(!cached)v.message+=" · 缓存未保存";}
        if(nextScan){nextScan=false;beginScan();}
    }
    void cancelScan(){if(scanning){control.cancelled=true;nextScan=false;v.message="正在取消扫描…";}}
    void browser(const std::string& start,bool dirs,const std::string& formats,std::function<void(std::string)> callback){browsePath=directory(start)?start:"sdmc:/";browseDirs=dirs;browseFormats=formats;picked=std::move(callback);browserMenu();}
    void browserMenu(bool push=true){browserEntries=browse(browsePath,browseDirs,browseFormats);std::vector<Action> rows;auto directoryPath=browsePath;
        if(browseDirs||browseFormats=="zip xml cfg qml ini json")rows.push_back({"✓ 使用此目录",[this,directoryPath](){auto callback=picked;closeMenus();callback(directoryPath);}});
        if(browsePath!="sdmc:/")rows.push_back({"← 返回上级目录",[this](){browsePath=parentDir(browsePath);browserMenu(false);}});
        for(auto& entry:browserEntries){auto path=entry.path;if(entry.dir)rows.push_back({"▸ "+entry.name,[this,path](){browsePath=path;browserMenu(false);}});else rows.push_back({entry.name,[this,path](){auto callback=picked;closeMenus();callback(path);}});}
        if(rows.empty())rows.push_back({"此目录没有匹配的文件",[](){}});
        menu("选择 SD 卡目录 / 文件",std::move(rows),{browsePath},push);
    }
    void platformPicker(std::function<void(std::string)> callback){std::vector<Action> rows;for(auto& p:catalog()){auto id=p.id;rows.push_back({id,[this,id,callback](){closeMenus();callback(id);}});}menu("选择游戏平台",std::move(rows));}
    void imports(){cancelScan();menu("游戏与封面导入",{
        {"自动识别：选择 ROM 总目录",[this](){addRoot("");}},
        {"按平台导入：选择平台与目录",[this](){platformPicker([this](std::string s){addRoot(s);});}},
        {"设置独立封面目录",[this](){browser(c.coverRoot,true,"",[this](std::string p){c.coverRoot=p;save();beginScan();});}},
        {"导入街机 DAT / MAME XML 数据库",[this](){platformPicker([this](std::string scope){browser("sdmc:/",false,"dat xml",[this,scope](std::string path){c.datPath=path;c.datPlatform=scope;save();beginScan();});});}},
        {"检测各平台模拟器核心",[this](){detectCores();}},
        {"清除自定义 DAT 数据库",[this](){c.datPath.clear();save();beginScan();}},
        {"查看 / 移除已导入目录",[this](){rootsMenu();}},
        {"重新扫描全部目录",[this](){beginScan();}},
        {"取消当前扫描",[this](){cancelScan();closeMenus();}}},
        {"支持多个 ROM 目录；原 ROM、封面和存档不会被移动","ZIP 检查内部文件；光盘使用 CUE / M3U / GDI 入口"});}
    void addRoot(const std::string& platform){browser(c.romRoot,true,"",[this,platform](std::string path){if(c.roots.empty()&&c.romRoot!=path&&directory(c.romRoot))c.roots.push_back({canonical(c.romRoot),""});bool found=false;for(auto& r:c.roots)if(r.path==path){r.platform=platform;found=true;}if(!found)c.roots.push_back({path,platform});c.romRoot=path;save();beginScan();});}
    void rootsMenu(){auto roots=c.roots;if(roots.empty())roots.push_back({c.romRoot,""});std::vector<Action> rows;for(auto& r:roots){auto path=r.path;rows.push_back({(r.platform.empty()?"自动":r.platform)+" · "+path,[this,path](){menu("移除导入目录",{{"仅从前端移除此目录",[this,path](){if(c.roots.empty())c.roots.push_back({c.romRoot,""});c.roots.erase(std::remove_if(c.roots.begin(),c.roots.end(),[&](const Root& r){return r.path==path;}),c.roots.end());if(c.roots.empty())c.romRoot="sdmc:/switch/snkwzdeck/empty";else c.romRoot=c.roots.front().path;save();beginScan();}},{"取消",[this](){back();}}},{path,"不会删除原游戏、封面、BIOS 或存档"});}});}menu("已导入目录",std::move(rows));}
    void skins(){cancelScan();menu("皮肤与游戏库布局",{
        {"内置配色："+theme.name,[this](){c.theme=(c.theme+1)%4;c.themePath.clear();palette();save();skinsRefresh();}},
        {"导入 ES / 天马 / 原生皮肤目录或 ZIP",[this](){browser("sdmc:/",false,"zip xml cfg qml ini json",[this](std::string p){if(ext(p)=="zip"){std::string error;auto dest="sdmc:/switch/snkwzdeck/themes/import-"+std::to_string(std::time(nullptr))+"-"+std::to_string(armGetSystemTick());mkdir("sdmc:/switch/snkwzdeck/themes",0777);if(!extractThemeZip(p,dest,error)){v.message=error;return;}p=dest;}Theme converted;std::string error;if(!importTheme(p,converted,error)){v.message=error;return;}c.themePath=p;c.columns=converted.columns;c.list=converted.list;renderer.skin(converted);theme=converted;save();v.message=converted.report;rebuild();});}},
        {"显示方式："+std::string(c.list?"列表":"卡片"),[this](){c.list=!c.list;save();skinsRefresh();}},
        {"卡片尺寸：320 × 200 · 固定三列",[this](){v.message="封面 280 × 145，名称 280 × 36；卡片固定三列";}},
        {"恢复默认深色皮肤",[this](){c.theme=0;c.themePath.clear();c.columns=4;c.list=false;palette();save();skinsRefresh();}}},
        {"静态配色、背景和字体使用 NS 原生界面呈现","皮肤中的 QML / JavaScript 不执行"});}
    void skinsRefresh(){v.modal=false;skins();}
    void detectCores(){std::vector<Action> rows;for(auto& platform:catalog()){auto id=platform.id,core=corePath(c,id);auto program=c.programs.find(id);std::string label;if(program!=c.programs.end()&&regular(program->second))label="独立 NRO";else if(core.empty()||!regular(core))label="未找到";else if(c.verified.count(id+"|"+core))label="已验证";else label="有核心";rows.push_back({"["+label+"] "+id+" · "+filename(core),[this,id](){emulator(id);}});}menu("检测结果 · 文件存在不代表兼容性验证",std::move(rows),{"未手动配置的平台自动使用第一个已安装的预设核心"});}
    void emulator(const std::string& system){cancelScan();if(system.empty()||system=="待分类"||system=="最近启动"){platformPicker([this](std::string s){emulator(s);});return;}
        auto core=corePath(c,system);menu(system+" · 模拟器配置",{
        {"选择已安装的 RetroArch 核心",[this,system](){std::vector<Action> rows;for(auto& name:installedCores(c,system))rows.push_back({name,[this,system,name](){c.cores[system]=name;c.programs.erase(system);save();closeMenus();v.message=system+" 核心已保存";}});if(rows.empty())rows.push_back({"没有匹配核心，请检查核心目录",[this](){back();}});menu("已安装核心",std::move(rows));}},
        {"手动选择其他核心 NRO",[this,system](){browser(c.coreRoot,false,"nro",[this,system](std::string p){c.cores[system]=p;c.programs.erase(system);save();v.message="自定义核心已保存";});}},
        {"选择独立模拟器 NRO",[this,system](){browser("sdmc:/switch",false,"nro",[this,system](std::string p){c.programs[system]=p;save();v.message="独立模拟器已保存；ROM 参数兼容性需实机验证";});}},
        {"清除独立模拟器，恢复 RetroArch",[this,system](){c.programs.erase(system);save();closeMenus();}},
        {"编辑附加启动参数",[this,system](){auto value=c.args[system];if(keyboard(value,"Extra arguments; no shell commands")){if(value.size()>1024||value.find_first_of("\r\n\t")!=std::string::npos)v.message="参数过长或包含控制字符";else{c.args[system]=value;save();}}closeMenus();}},
        {"核心根目录："+c.coreRoot,[this](){browser(c.coreRoot,true,"",[this](std::string p){c.coreRoot=p;save();});}},
        {"BIOS 检查目录："+c.biosRoot,[this](){browser(c.biosRoot,true,"",[this](std::string p){c.biosRoot=p;save();});}}},
        {"当前核心："+core,"这里只修改前端检查路径；BIOS 实际路径仍需在模拟器里设置"});
    }
    void settings(){cancelScan();menu("通用设置",{
        {"游戏与封面导入",[this](){imports();}},
        {"当前平台模拟器 / 核心",[this](){emulator(v.platform);}},
        {"名称语言："+std::string(c.language==0?"中文":c.language==1?"英文":"原文件名"),[this](){c.language=(c.language+1)%3;save();rebuild();settingsRefresh();}},
        {"排序："+std::string(c.sort==0?"名称":c.sort==1?"平台":c.sort==2?"最近启动":"启动次数"),[this](){c.sort=(c.sort+1)%4;save();rebuild();settingsRefresh();}},
        {"皮肤、背景、字体与布局",[this](){skins();}},
        {"连发开关与按键组合",[this](){auto* g=game(selectedPath());if(g&&g->system!="待分类")padSettings(g->system);else if(!v.platform.empty()&&v.platform!="待分类"&&v.platform!="最近启动")padSettings(v.platform);else platformPicker([this](std::string s){padSettings(s);});}},
        {"手柄长按重复速度："+std::to_string(c.repeatSpeed),[this](){c.repeatSpeed=c.repeatSpeed==2?10:c.repeatSpeed-1;save();settingsRefresh();}},
        {"手柄长按延迟："+std::to_string(c.repeatDelay),[this](){c.repeatDelay=c.repeatDelay>=40?10:c.repeatDelay+5;save();settingsRefresh();}},
        {"恢复隐藏游戏",[this](){c.hidden.clear();save();rebuild();closeMenus();v.message="隐藏游戏已恢复";}},
        {"游戏库与封面诊断",[this](){diagnostics();}},
        {"重置游戏库与路径设置",[this](){resetMenu();}},
        {"查看操作帮助与平台差异",[this](){help();}}});}
    void settingsRefresh(){v.modal=false;settings();}
    void diagnostics(){size_t covers=0,unclassified=0;for(auto& g:library.games){covers+=!g.cover.empty();unclassified+=g.system=="待分类";}menu("游戏库诊断",{{"重新扫描并更新诊断",[this](){beginScan();}},{"返回",[this](){back();}}},
        {"游戏 "+std::to_string(library.games.size())+" / 已匹配封面 "+std::to_string(covers)+" / 待分类 "+std::to_string(unclassified),"目录读取失败 "+std::to_string(library.errors)+" / ZIP 异常 "+std::to_string(library.archiveErrors),"离线中文名索引：230434 条精确查询","缺失或损坏的 ZIP 会保留目录分类，不会中断整个扫描"});}
    void resetMenu(){menu("确认重置游戏库与路径",{{"确认清空前端游戏记录和目录设置",[this](){auto oldTheme=c.theme,columns=c.columns,language=c.language;auto oldPath=c.themePath;bool list=c.list;c=Config{};c.theme=oldTheme;c.themePath=oldPath;c.columns=columns;c.language=language;c.list=list;library={};std::remove(LIBRARY);save();rebuild();closeMenus();v.message="前端已重置，请重新导入目录";}},{"取消",[this](){back();}}},
        {"清空导入目录、收藏、隐藏、标题、模拟器配置和启动记录","原 ROM、封面、RetroArch 核心、BIOS 与存档保留","皮肤与名称语言保留"});}
    void help(){menu("NS 操作帮助",{{"返回",[this](){back();}}},
        {"A 启动 / 确认；B 返回 / 扫描时取消；X 收藏；Y 搜索","L/R 平台；ZL 重扫；ZR 收藏筛选；右摇杆点击 游戏管理","触屏可点击菜单与分页；长按游戏卡片打开管理菜单","游戏内连发 / 组合通过 RetroArch 配置生效，不是系统级注入","独立 NRO 启动和 RetroArch 退出返回行为需逐项目实机验证"});}
    void toggleFavorite(){auto path=selectedPath();if(path.empty())return;if(c.favorites.count(path))c.favorites.erase(path);else c.favorites.insert(path);save();rebuild();}
    void context(const std::string& path){if(path.empty())return;cancelScan();auto* g=game(path);if(!g)return;menu("游戏管理 · "+displayName(*g,c),{
        {"启动游戏",[this,path](){confirm(path);}},
        {c.favorites.count(path)?"取消收藏":"加入收藏",[this,path](){if(c.favorites.count(path))c.favorites.erase(path);else c.favorites.insert(path);save();rebuild();closeMenus();}},
        {"修改显示名称",[this,path](){auto* g=game(path);if(!g)return;auto title=displayName(*g,c);if(keyboard(title,"Display title (empty = original)")){if(title.empty())c.titles.erase(path);else c.titles[path]=title;save();rebuild();}closeMenus();}},
        {"更改游戏平台",[this,path](){platformPicker([this,path](std::string s){c.platforms[path]=s;save();beginScan();});}},
        {"手动指定封面",[this,path](){browser(c.coverRoot,false,"png jpg jpeg webp",[this,path](std::string p){c.covers[path]=p;save();rebuild();saveLibrary(LIBRARY,library.games);});}},
        {"配置此平台模拟器",[this,path](){auto* g=game(path);if(g)emulator(g->system);}},
        {"确认当前配置已正常游玩",[this,path](){auto* g=game(path);if(g){c.verified.insert(g->system+"|"+corePath(c,g->system));save();closeMenus();v.message="已记录你的实机验证结果";}}},
        {"查看游戏信息与启动记录",[this,path](){information(path);}},
        {"从前端隐藏此游戏",[this,path](){c.hidden.insert(path);save();rebuild();closeMenus();v.message="已隐藏，可在通用设置中恢复";}}});}
    void padSettings(const std::string& system,bool push=true){auto& p=c.pads[system];std::vector<Action> rows;
        const char* keys[]={"A","B","X","Y","L","R","ZL","ZR"};const int physical[]={0,1,2,3,6,7,8,9};
        for(int i=0;i<8;i++){int bit=physical[i];bool on=p.enabled&&p.turbo&&p.target==i;
            rows.push_back({std::string(keys[i])+" 连发："+(on?"开启":"关闭"),[this,system,i,bit](){auto& pad=c.pads[system];
                if(pad.enabled&&pad.turbo&&pad.target==i){pad.turbo=false;pad.enabled=false;for(auto& combo:pad.combos)if(combo.second)pad.enabled=true;}
                else{pad.enabled=true;pad.turbo=true;pad.target=i;pad.trigger=bit;
                    // A combination must not steal the selected physical turbo key.
                    for(auto& combo:pad.combos){combo.second&=~(1u<<i);if(combo.first==bit)combo.second=0;}}
                save();padSettings(system,false);}});}
        rows.push_back({"高级：连发速度与组合按键",[this,system](){padAdvanced(system);}});
        menu(system+" · 连发开关",std::move(rows),{"点按开关即可生效；按住对应按键连发，松开停止","RetroArch 每个平台支持一个连发键，开启新键会替换旧键"},push);
    }
    void padAdvanced(const std::string& system,bool push=true){auto& p=c.pads[system];
        menu(system+" · 高级按键设置",{
        {"连发周期："+std::to_string(p.period)+" 帧",[this,system](){auto& p=c.pads[system];p.period=p.period>=20?2:p.period+2;save();padAdvanced(system,false);}},
        {"L / ZL / R / ZR 组合设置",[this,system](){std::vector<Action> rows;const int bits[]={6,8,7,9};const char* names[]={"L","ZL","R","ZR"};for(int i=0;i<4;i++){int bit=bits[i];rows.push_back({names[i],[this,system,bit](){combination(system,bit);}});}menu("选择组合触发键",std::move(rows));}},
        {"清除组合映射",[this,system](){auto& p=c.pads[system];p.combos.clear();p.enabled=p.turbo;save();padAdvanced(system,false);}}},
        {"默认 6 帧，无需修改；仅玩家 1，手持 / 双 Joy-Con / Pro 手柄","组合会重绑目标键；与连发冲突时以最后设置为准"},push);
    }
    void combination(const std::string& system,int trigger,bool push=true){std::vector<Action> rows;const char* names[]={"A","B","X","Y","L","R","ZL","ZR"};auto mask=c.pads[system].combos[trigger];for(int i=0;i<8;i++){rows.push_back({std::string(mask&(1u<<i)?"✓ ":"○ ")+names[i],[this,system,trigger,i](){auto& p=c.pads[system];p.combos[trigger]^=1u<<i;if(p.combos[trigger]){p.enabled=true;if(p.turbo&&(trigger==p.trigger||(p.combos[trigger]&(1u<<p.target))))p.turbo=false;}save();combination(system,trigger,false);}});}rows.push_back({"完成",[this](){back();}});menu("组合：选择同时输出的按键",std::move(rows),{"空选择表示此触发键不启用组合；目标键有重绑限制"},push);}
    void information(const std::string& path){auto* g=game(path);if(!g)return;auto it=c.history.find(path);auto record=it==c.history.end()?Record{}:it->second;menu("游戏信息",{{"返回",[this](){back();}}},
        {"原文件名："+g->original,"平台："+g->system+" · 启动请求 "+std::to_string(record.launches)+" 次",g->path,"封面："+(g->cover.empty()?std::string("未匹配"):g->cover),"启动次数仅统计成功提交的请求，不表示游戏已实际运行"});}
    void confirm(const std::string& path){auto* g=game(path);if(!g)return;auto problem=launchProblem(*g,c,ASSETS);launchLog.write("confirm_check",{{"rom",g->path},{"core",corePath(c,g->system)},{"problem",problem}});if(!problem.empty()){v.message=problem;menu("启动检查",{{"配置此平台模拟器",[this,path](){auto* g=game(path);if(g)emulator(g->system);}},{"返回",[this](){back();}}},{problem});return;}auto warning=launchWarning(*g,c,ASSETS);auto program=c.programs.find(g->system);auto executable=program!=c.programs.end()&&!program->second.empty()?program->second:corePath(c,g->system);
        menu("启动 · "+displayName(*g,c),{{warning.empty()?"确认启动":"确认配置后继续启动",[this,path](){launch(path);}},{"配置模拟器 / 参数",[this,path](){auto* g=game(path);if(g)emulator(g->system);}},{"取消",[this](){back();}}},
        {executable,warning.empty()?"ROM 与核心 / 光盘配套文件检查通过":warning});}
    void launchFailure(const std::string& message){handoffPending=false;handoff={};launchLog.write("launch_rejected",{{"reason",message}});v.message=message;menu("启动未执行",{{"返回前端",[this](){closeMenus();}},{"安全退出到 Homebrew Menu",[this](){handoffPending=false;handoff={};quit=true;}}},{message});}
    void launch(const std::string& path){auto* selected=game(path);if(!selected)return;const Game g=*selected;auto p=c.programs.find(g.system);auto core=corePath(c,g.system);bool external=p!=c.programs.end()&&!p->second.empty();auto executable=external?p->second:core;if(external&&unifiedRetroArchEntry(executable)){external=false;executable=core;}bool retroarch=!external||lower(filename(executable)).find("_libretro_libnx.nro")!=std::string::npos;int type=appletGetAppletType();uint64_t memory=0,used=0;auto configured=c.args.find(g.system);auto configuredExtras=configured==c.args.end()?std::string():configured->second;auto memRc=svcGetInfo(&memory,InfoType_TotalMemorySize,CUR_PROCESS_HANDLE,0);auto usedRc=svcGetInfo(&used,InfoType_UsedMemorySize,CUR_PROCESS_HANDLE,0);
        if(!launchLog.write("request",{{"nro",executable},{"rom",g.path},{"applet_type",std::to_string(type)},{"mode",fullApplicationMode(type)?"application":"restricted_applet"},{"env_nextload",envHasNextLoad()?"true":"false"},{"env_nso",envIsNso()?"true":"false"},{"hos",std::to_string(hosversionGet())},{"hos_version",std::to_string((hosversionGet()>>16)&255)+"."+std::to_string((hosversionGet()>>8)&255)+"."+std::to_string(hosversionGet()&255)},{"extra_args",configuredExtras},{"memory_total",std::to_string(memory)},{"memory_used",std::to_string(used)},{"memory_result",std::to_string(memRc)},{"used_result",std::to_string(usedRc)},{"route",external?"external_nro":"retroarch_core_nro"}})){launchFailure("无法写启动日志，请检查 SD 卡空间 / 写入权限");return;}
        // The common RetroArch entry does not identify the selected core. Never guess
        // a -L shared-library argument or silently execute the last remembered core.
        if(unifiedRetroArchEntry(executable)){launchFailure("未找到该平台的 RetroArch 核心 NRO，请在模拟器设置中选择已安装核心");return;}
        if(retroarch&&!fullApplicationMode(type)){launchFailure("当前是受限 Applet 模式。按住 R 打开已安装游戏进入 hbmenu，再启动 SnkwzDeck");return;}
        if(!envHasNextLoad()||envIsNso()){launchFailure("当前环境未提供 Homebrew Loader 的 NRO 切换接口");return;}
        auto problem=launchProblem(g,c,ASSETS);if(!problem.empty()){launchFailure(problem);return;}
        Handoff base;std::string pathError;if(!buildHandoff(executable,g.path,"",base,pathError)){launchFailure(pathError);return;}executable=base.path.data();auto info=inspectNro(executable);launchLog.write("nro_check",{{"path",executable},{"valid",info.valid?"true":"false"},{"version",info.version.empty()?"unidentified":info.version},{"retroarch_marker",info.retroArchBinary?"true":"false"},{"image_bytes",std::to_string(info.imageSize)},{"bss_bytes",std::to_string(info.bssSize)},{"file_bytes",std::to_string(info.fileSize)},{"error",info.error}});
        if(!info.valid){launchFailure(info.error);return;}if(info.retroArchBinary&&!info.version.empty()&&!fullApplicationMode(type)){launchFailure("识别到 RetroArch NRO，受限 Applet 模式禁止启动");return;}if(memory&&uint64_t(info.imageSize)+info.bssSize>=memory){launchFailure("目标 NRO 镜像及 BSS 超过当前进程可用内存范围");return;}
        std::string extras;auto override=inputOverride(c,g.system);if(retroarch&&!override.empty()){const std::string overridePath="sdmc:/switch/snkwzdeck/input.cfg";std::ofstream file(overridePath);file<<override;file.flush();if(!file){launchFailure("无法保存游戏按键配置");return;}if(!extras.empty())extras+=' ';extras+="--appendconfig \""+overridePath+"\"";}auto extra=c.args.find(g.system);if(extra!=c.args.end()&&!extra->second.empty()){if(!extras.empty())extras+=' ';extras+=extra->second;}
        if(retroarch&&(info.version=="1.20.0"||info.version=="1.22.2")){if(!extras.empty())extras+=' ';extras+="--verbose --log-file \"sdmc:/switch/snkwzdeck/retroarch-launch.log\"";launchLog.write("retroarch_logging",{{"version",info.version},{"log_path","sdmc:/switch/snkwzdeck/retroarch-launch.log"}});}
        Handoff prepared;std::string error;if(!buildHandoff(executable,g.path,extras,prepared,error)){launchFailure(error);return;}
        if(retroarch){auto problem=retroArchArgumentProblem(prepared.tokens);if(!problem.empty()){launchFailure(problem);return;}}
        if(!launchLog.write("prepared",{{"nro",prepared.path.data()},{"rom",g.path},{"argv",prepared.argv.data()},{"path_bytes",std::to_string(std::strlen(prepared.path.data()))},{"argv_bytes",std::to_string(std::strlen(prepared.argv.data()))}})){launchFailure("启动日志无法落盘，切换已取消");return;}
        handoff=std::move(prepared);handoffRom=g.path;handoffPending=true;quit=true;closeMenus();
    }
    void search(){auto value=v.query;if(keyboard(value,"Search Chinese / English / original filename")){v.query=value;v.selected=0;rebuild(false);}}
    void header(int action){if(action==0)imports();else if(action==1){v.favorites=!v.favorites;rebuild();}else if(action==2)skins();else if(action==3)settings();else help();}
    void selectPlatform(size_t i){if(i>=v.platforms.size())return;v.platformIndex=i;v.platform=i==0?"":v.platforms[i];v.selected=0;rebuild(false);}
    void input(u64 down){if(down&HidNpadButton_Plus){menu("退出前端",{{"确认退出",[this](){quit=true;}},{"取消",[this](){back();}}});return;}
        if(v.modal){int top=160+std::min<size_t>(5,v.dialog.details.size())*27;size_t page=std::max(1,(596-top)/43);if(down&HidNpadButton_L)v.dialog.selected=v.dialog.selected>=page?v.dialog.selected-page:0;if((down&HidNpadButton_R)&&!actions.empty())v.dialog.selected=std::min(v.dialog.selected+page,actions.size()-1);if(down&HidNpadButton_B){back();return;}if((down&HidNpadButton_AnyUp)&&!actions.empty())v.dialog.selected=(v.dialog.selected+actions.size()-1)%actions.size();if((down&HidNpadButton_AnyDown)&&!actions.empty())v.dialog.selected=(v.dialog.selected+1)%actions.size();if((down&HidNpadButton_A)&&v.dialog.selected<actions.size()){auto action=actions[v.dialog.selected].second;action();}return;}
        if(down&HidNpadButton_Minus){settings();return;}if(down&HidNpadButton_StickL){imports();return;}
        if(down&(HidNpadButton_L|HidNpadButton_R))selectPlatform((v.platformIndex+((down&HidNpadButton_R)?1:v.platforms.size()-1))%v.platforms.size());
        if(down&HidNpadButton_ZR){v.favorites=!v.favorites;rebuild();}if(down&HidNpadButton_Y)search();if(down&HidNpadButton_ZL){if(scanning)cancelScan();else beginScan();}
        if(down&HidNpadButton_B){if(scanning)cancelScan();else{v.query.clear();v.favorites=false;rebuild();}}
        if(v.navigation==1){if(down&HidNpadButton_AnyLeft)v.headerFocus=(v.headerFocus+4)%5;if(down&HidNpadButton_AnyRight)v.headerFocus=(v.headerFocus+1)%5;if(down&HidNpadButton_AnyDown)v.navigation=0;if(down&HidNpadButton_A)header(v.headerFocus);return;}
        if(v.navigation==2){if(down&HidNpadButton_AnyUp){if(v.platformIndex)selectPlatform(v.platformIndex-1);else v.navigation=1;}if(down&HidNpadButton_AnyDown)selectPlatform(std::min(v.platformIndex+1,v.platforms.size()-1));if(down&(HidNpadButton_A|HidNpadButton_AnyRight))v.navigation=0;return;}
        if(v.visible.empty()){if(down&HidNpadButton_AnyUp)v.navigation=1;if(down&HidNpadButton_AnyLeft)v.navigation=2;return;}
        if((down&HidNpadButton_AnyUp)&&v.selected<gridColumns(c)){v.navigation=1;return;}if((down&HidNpadButton_AnyLeft)&&v.selected==0){v.navigation=2;return;}size_t step=gridColumns(c);if((down&HidNpadButton_AnyLeft)&&v.selected>0)v.selected--;if((down&HidNpadButton_AnyRight)&&v.selected+1<v.visible.size())v.selected++;if((down&HidNpadButton_AnyUp)&&v.selected>=step)v.selected-=step;if((down&HidNpadButton_AnyDown)&&v.selected+step<v.visible.size())v.selected+=step;
        if(down&HidNpadButton_X)toggleFavorite();if(down&HidNpadButton_StickR)context(selectedPath());if(down&HidNpadButton_A){if(scanning)v.message="扫描中，请等待或按 B 取消";else confirm(selectedPath());}
    }
    void touch(int x,int y){if(scanning&&Rect{26,650,1230,30}.contains(x,y)){cancelScan();return;}if(v.modal){if(Rect{970,600,130,34}.contains(x,y)){back();return;}int top=160+std::min<size_t>(5,v.dialog.details.size())*27;size_t count=std::max(1,(596-top)/43),begin=v.dialog.selected/count*count;if(Rect{680,600,130,34}.contains(x,y)){v.dialog.selected=v.dialog.selected>=count?v.dialog.selected-count:0;return;}if(Rect{825,600,130,34}.contains(x,y)){if(!actions.empty())v.dialog.selected=std::min(v.dialog.selected+count,actions.size()-1);return;}for(size_t i=begin;i<std::min(begin+count,actions.size());i++)if(Rect{171,top+int(i-begin)*43,947,40}.contains(x,y)){v.dialog.selected=i;auto action=actions[i].second;action();return;}return;}
        for(int i=0;i<5;i++)if(headerRect(i).contains(x,y)){v.navigation=0;header(i);return;}
        if(Rect{20,610,95,34}.contains(x,y)){selectPlatform(v.platformIndex>=12?v.platformIndex-12:0);return;}if(Rect{123,610,95,34}.contains(x,y)){selectPlatform(std::min(v.platformIndex+12,v.platforms.size()-1));return;}
        if(Rect{960,610,130,34}.contains(x,y)){auto count=pageSize(c);v.selected=v.selected>=count?v.selected-count:0;return;}if(Rect{1105,610,140,34}.contains(x,y)){if(!v.visible.empty())v.selected=std::min(v.selected+pageSize(c),v.visible.size()-1);return;}
        if(Rect{250,92,1000,43}.contains(x,y)){search();return;}size_t first=v.platformIndex/12*12;for(size_t i=0;i<12&&first+i<v.platforms.size();i++)if(platformRect(i).contains(x,y)){selectPlatform(first+i);return;}
        auto count=pageSize(c),begin=v.selected/count*count;for(size_t i=0;i<count&&begin+i<v.visible.size();i++)if(gameRect(i,c).contains(x,y)){bool again=v.selected==begin+i;v.navigation=0;v.selected=begin+i;if(again&&!scanning)confirm(selectedPath());return;}
    }
    int run(){auto romfsRc=romfsInit();struct stat sdStatus{};bool sdReadable=stat("sdmc:/",&sdStatus)==0;int dirRc=mkdir("sdmc:/switch/snkwzdeck",0777);bool dirReady=dirRc==0||errno==EEXIST;const char* probe="sdmc:/switch/snkwzdeck/.writecheck";FILE* probeFile=dirReady?std::fopen(probe,"wb"):nullptr;bool sdWritable=probeFile!=nullptr;if(probeFile){sdWritable=std::fputs("ok",probeFile)>=0;sdWritable=std::fclose(probeFile)==0&&sdWritable;std::remove(probe);}launchLog.write("resource_mount",{{"romfs_result",std::to_string(romfsRc)},{"sd_readable",sdReadable?"true":"false"},{"sd_writable",sdWritable?"true":"false"},{"asset_root",ASSETS}});c.load(CONFIG);v.restrictedApplet=!fullApplicationMode(appletGetAppletType());launchLog.write("frontend_start",{{"version","0.2.7"},{"applet_type",std::to_string(appletGetAppletType())},{"last_loader_result",std::to_string(envGetLastLoadResult())},{"core_root",c.coreRoot},{"name_language",std::to_string(c.language)},{"cover_root",c.coverRoot},{"cover_root_exists",directory(c.coverRoot)?"true":"false"},{"common_entry",regular("sdmc:/switch/retroarch_switch.nro")?"present":"missing"}});for(auto& platform:catalog()){auto core=corePath(c,platform.id);if(!core.empty())launchLog.write("core_inventory",{{"platform",platform.id},{"path",core},{"exists",regular(core)?"true":"false"}});}for(auto& root:c.roots)launchLog.write("scan_root",{{"path",root.path},{"exists",directory(root.path)?"true":"false"}});loadLibrary(LIBRARY,library.games);bool nameIndexReady=false;size_t repairedNames=0;{NameIndex names;nameIndexReady=R_SUCCEEDED(romfsRc)&&names.open(std::string(ASSETS)+"/names.idx");if(nameIndexReady)for(auto& g:library.games){auto translated=names.match(g);if(!translated.first.empty()||!translated.second.empty()){bool changed=g.chinese!=translated.first||g.english!=translated.second;if(!translated.first.empty())g.chinese=translated.first;if(!translated.second.empty())g.english=translated.second;if(changed)++repairedNames;}}}launchLog.write("name_index_closed");launchLog.write("name_resources",{{"index_loaded",nameIndexReady?"true":"false"},{"repaired_cached_names",std::to_string(repairedNames)}});applyOverrides(library.games,c);if(repairedNames&&sdWritable)saveLibrary(LIBRARY,library.games);v.platforms={"全部"};for(auto& p:catalog())v.platforms.push_back(p.id);v.platforms.push_back("待分类");v.platforms.push_back("最近启动");rebuild();
        padConfigureInput(1,HidNpadStyleSet_NpadStandard);padInitializeDefault(&pad);hidInitializeTouchScreen();
        bool bundledFont=R_SUCCEEDED(romfsRc)&&renderer.fontFile("romfs:/fonts/deck-cjk.otf");auto plRc=plInitialize(PlServiceType_User);sharedFontsReady=R_SUCCEEDED(plRc);
        launchLog.write("font_service",{{"pl_result",std::to_string(plRc)},{"bundled_cjk",bundledFont?"true":"false"},{"font_path","romfs:/fonts/deck-cjk.otf"}});
        if(sharedFontsReady){for(auto type:{PlSharedFontType_Standard,PlSharedFontType_ChineseSimplified,PlSharedFontType_ExtChineseSimplified,PlSharedFontType_ChineseTraditional}){PlFontData font{};auto rc=plGetSharedFontByType(&font,type);bool loaded=R_SUCCEEDED(rc)&&renderer.font(static_cast<const unsigned char*>(font.address),font.size);launchLog.write("shared_font",{{"type",std::to_string(type)},{"result",std::to_string(rc)},{"bytes",std::to_string(font.size)},{"loaded",loaded?"true":"false"}});}}
        palette();bool cjkReady=renderer.supportsText("中文游戏名称超级马里奥塞尔达传说遊戲名稱");launchLog.write("font_coverage",{{"cjk_probe",cjkReady?"true":"false"},{"nro_romfs",R_SUCCEEDED(romfsRc)?"true":"false"}});
        if(!renderer.supportsText("SnkwzDeck")){launchLog.write("resource_failure",{{"reason","no usable font"}});renderer.releaseResources();if(sharedFontsReady)plExit();if(R_SUCCEEDED(romfsRc))romfsExit();return 1;}
        if(R_FAILED(framebufferCreate(&fb,nwindowGetDefault(),1280,720,PIXEL_FORMAT_RGBA_8888,2))){if(sharedFontsReady)plExit();romfsExit();return 1;}if(R_FAILED(framebufferMakeLinear(&fb))){framebufferClose(&fb);if(sharedFontsReady)plExit();romfsExit();return 1;}
        bool coverRefresh=false;for(const auto& game:library.games)if(game.cover.empty()||!regular(game.cover)){coverRefresh=true;break;}
        if(library.games.empty()||coverRefresh)beginScan();else v.message="已加载缓存游戏库；ZL 可重新扫描";if(!sdReadable||!sdWritable)v.message="SD 卡访问异常，请检查资源目录及写入权限";else if(!cjkReady)v.message="中文字体加载失败，请检查 launch.log";else if(!nameIndexReady)v.message="中文名称数据库未加载，请检查 launch.log";
        while(!quit&&appletMainLoop()){finishScan();padUpdate(&pad);u64 down=padGetButtonsDown(&pad),directions=padGetButtons(&pad)&(HidNpadButton_AnyLeft|HidNpadButton_AnyRight|HidNpadButton_AnyUp|HidNpadButton_AnyDown);if(directions&&directions==lastDirections){heldFrames++;if(heldFrames>unsigned(c.repeatDelay)&&heldFrames%unsigned(c.repeatSpeed)==0)down|=directions;}else heldFrames=0;lastDirections=directions;input(down);if(quit)break;
            HidTouchScreenState state{};hidGetTouchScreenStates(&state,1);
            if(state.count){auto& point=state.touches[0];if(!touchHeld){touchX=point.x;touchY=point.y;touchFrames=0;touchLong=false;}else if(++touchFrames>=30&&!touchLong&&!v.modal&&std::abs(int(point.x)-touchX)<15&&std::abs(int(point.y)-touchY)<15){auto count=pageSize(c),first=v.selected/count*count;for(size_t i=0;i<count&&first+i<v.visible.size();i++)if(gameRect(i,c).contains(touchX,touchY)){v.selected=first+i;context(selectedPath());touchLong=true;break;}}}
            else if(touchHeld&&!touchLong)touch(touchX,touchY);
            touchHeld=state.count!=0;if(quit)break;
            v.visited=control.visited;v.found=control.found;auto pixels=(uint32_t*)framebufferBegin(&fb,&stride);renderer.draw(pixels,stride/4,library.games,c,v);framebufferEnd(&fb);
        }
        launchLog.write("cleanup_begin",{{"handoff",handoffPending?"true":"false"}});control.cancelled=true;if(worker.joinable())worker.join();launchLog.write("worker_joined");renderer.releaseResources();launchLog.write("renderer_released");framebufferClose(&fb);launchLog.write("graphics_closed");if(sharedFontsReady)plExit();romfsExit();launchLog.write("font_romfs_closed");
        if(handoffPending){
            // envSetNextLoad copies into hbloader-owned buffers. These bounded arrays
            // also remain alive until main returns. No function pointer executes a file.
            if(!regular(handoff.path.data())||!regular(handoffRom)){launchLog.write("handoff_cancelled",{{"reason","file disappeared during cleanup"}});return 0;}
            if(!launchLog.write("set_nextload_begin",{{"nro",handoff.path.data()},{"argv",handoff.argv.data()}}))return 0;
            auto rc=envSetNextLoad(handoff.path.data(),handoff.argv.data());launchLog.write("set_nextload_result",{{"result",std::to_string(rc)}});
            if(R_FAILED(rc)){if(envHasNextLoad())envSetNextLoad("",nullptr);launchLog.write("return_to_loader",{{"reason","nextload failed"}});return 0;}
            auto& history=c.history[handoffRom];history.launches++;history.last=std::time(nullptr);bool historySaved=c.save(CONFIG);launchLog.write("history_save",{{"success",historySaved?"true":"false"},{"errno",historySaved?"0":std::to_string(errno)}});launchLog.write("return_to_loader",{{"status","target scheduled; child result is not observable"}});
        }else launchLog.write("return_to_loader",{{"status","no target scheduled; loader default hbmenu"}});
        return 0;
    }
};
}
int main(){int result=0;{App app;result=app.run();LaunchLog("sdmc:/switch/snkwzdeck/launch.log").write("app_run_returned",{{"result",std::to_string(result)}});}LaunchLog("sdmc:/switch/snkwzdeck/launch.log").write("app_objects_destroyed");return result;}

// libnx invokes this hook before its default window/FS/HID/applet teardown.
// The final line diagnoses crashes between main's return and hbloader's next load.
extern "C" void userAppExit(){
    LaunchLog("sdmc:/switch/snkwzdeck/launch.log").write("runtime_auto_exit_begin");
}
