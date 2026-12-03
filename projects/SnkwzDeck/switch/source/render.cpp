#include "render.hpp"
#define STB_IMAGE_IMPLEMENTATION
#define STBI_MAX_DIMENSIONS 4096
#include "stb_image.h"
#define STB_TRUETYPE_IMPLEMENTATION
#include "stb_truetype.h"
#include <map>
#include <algorithm>
#include <cstring>
#include <deque>
#include "utf8proc.h"
#ifdef __SWITCH__
#include <webp/decode.h>
#endif
namespace deck {
static uint32_t rgb(unsigned r,unsigned g,unsigned b){return r|(g<<8)|(b<<16)|0xff000000;}
std::vector<uint32_t> displayCodepoints(const std::string& text){
    std::vector<uint32_t> out;size_t offset=0;
    while(offset<text.size()){utf8proc_int32_t code=0;auto count=utf8proc_iterate(reinterpret_cast<const utf8proc_uint8_t*>(text.data()+offset),text.size()-offset,&code);
        if(count<=0){out.push_back(0xfffd);++offset;continue;}offset+=size_t(count);
        if(code==0xfeff)continue;out.push_back(code<32||code==127?' ':uint32_t(code));
    }return out;
}
static std::string codeText(uint32_t code){unsigned char bytes[4];auto n=utf8proc_encode_char(code,bytes);return std::string(reinterpret_cast<char*>(bytes),n);}
Rect imageContentRect(const unsigned char* rgba,int width,int height){
    Rect full{0,0,width,height};if(!rgba||width<1||height<1)return full;
    int left=width,top=height,right=-1,bottom=-1;
    for(int y=0;y<height;y++)for(int x=0;x<width;x++){auto p=rgba+(size_t(y)*width+x)*4;
        if(p[3]>8&&std::max({p[0],p[1],p[2]})>12){left=std::min(left,x);right=std::max(right,x);top=std::min(top,y);bottom=std::max(bottom,y);}}
    if(right<left||bottom<top)return full;int w=right-left+1,h=bottom-top+1;
    // Only remove a substantial, near-black/transparent outer canvas.
    // Keep ordinary artwork borders, tiny marks and entirely dark covers intact.
    if(w<16||h<16||int64_t(w)*h>int64_t(width)*height*3/4)return full;
    left=std::max(0,left-2);top=std::max(0,top-2);right=std::min(width-1,right+2);bottom=std::min(height-1,bottom+2);
    return {left,top,right-left+1,bottom-top+1};
}
struct Glyph{int w=0,h=0,x=0,y=0,advance=0;std::vector<unsigned char> bits;};
struct Renderer::Impl{
    uint32_t* pixels=nullptr;unsigned stride=0;std::vector<stbtt_fontinfo> fonts;std::deque<std::vector<unsigned char>> ownedFonts;unsigned frame=0;std::string scrollText;unsigned scrollStart=0;std::map<std::pair<int,int>,Glyph> glyphs;
    struct Image{int w=0,h=0;std::vector<unsigned char> pixels;};std::map<std::string,Image> images;Theme theme=builtinTheme(0);std::vector<unsigned char> customFont;stbtt_fontinfo customInfo{};bool hasCustom=false;std::string customPath;
    void rect(int x,int y,int w,int h,uint32_t color){for(int yy=std::max(0,y);yy<std::min(720,y+h);yy++)for(int xx=std::max(0,x);xx<std::min(1280,x+w);xx++)pixels[yy*stride+xx]=color;}
    Glyph& glyph(int code,int size){auto key=std::make_pair(code,size);auto found=glyphs.find(key);if(found!=glyphs.end())return found->second;
        if(glyphs.size()>=4096)glyphs.clear();
        Glyph g;const stbtt_fontinfo* f=nullptr;
        if(hasCustom&&stbtt_FindGlyphIndex(&customInfo,code))f=&customInfo;
        else for(auto& font:fonts)if(stbtt_FindGlyphIndex(&font,code)){f=&font;break;}
        if(f){float scale=stbtt_ScaleForMappingEmToPixels(f,size);int advance,bearing;stbtt_GetCodepointHMetrics(f,code,&advance,&bearing);g.advance=std::max(1,int(advance*scale+0.5f));
            unsigned char* bitmap=stbtt_GetCodepointBitmap(f,0,scale,code,&g.w,&g.h,&g.x,&g.y);if(bitmap){g.bits.assign(bitmap,bitmap+g.w*g.h);stbtt_FreeBitmap(bitmap,nullptr);}}
        else{g.advance=std::max(1,size*3/4);g.w=std::max(3,g.advance-2);g.h=std::max(3,size*3/4);g.y=-g.h;g.bits.resize(g.w*g.h);for(int y=0;y<g.h;y++)for(int x=0;x<g.w;x++)g.bits[y*g.w+x]=(x==0||x==g.w-1||y==0||y==g.h-1)?180:0;}
        return glyphs.emplace(key,std::move(g)).first->second;
    }
    int textWidth(const std::string& text,int size){int width=0;for(auto code:displayCodepoints(text))width+=glyph(code,size).advance;return width;}
    void text(int x,int y,const std::string& s,int size,uint32_t color,int maxWidth=1200,Rect clip={0,0,1280,720}){int start=x;
        for(auto code:displayCodepoints(s)){auto& g=glyph(code,size);if(x+g.advance>start+maxWidth)break;
            for(int yy=0;yy<g.h;yy++)for(int xx=0;xx<g.w;xx++){int px=x+g.x+xx,py=y+int(size*0.88f)+g.y+yy;if(px<0||px>=1280||py<0||py>=720||!clip.contains(px,py))continue;
                auto a=g.bits[yy*g.w+xx];auto& dst=pixels[py*stride+px];uint32_t blend=0xff000000;for(int shift:{0,8,16})blend|=(((((color>>shift)&255)*a+((dst>>shift)&255)*(255-a))/255)<<shift);dst=blend;}
            x+=g.advance;
        }
    }
    TitleLayout titleLayout(const std::string& text,int width,int height,int preferred){TitleLayout result;if(width<=0||height<1)return result;auto codes=displayCodepoints(text);
        for(int size=std::clamp(preferred,15,26);size>=15;--size){result={};result.size=size;std::string line;int used=0;size_t i=0;int rows=std::min(2,height/size);if(!rows)continue;
            for(;i<codes.size();++i){auto code=codes[i];int advance=glyph(code,size).advance;
                if(used+advance>width){if(int(result.lines.size())+1>=rows)break;result.lines.push_back(line);line.clear();used=0;}
                if(advance>width)break;line+=codeText(code);used+=advance;}
            if(!line.empty())result.lines.push_back(line);result.overflow=i<codes.size();if(!result.overflow)return result;
        }
        if(result.overflow){if(result.lines.empty())result.lines.emplace_back();auto& last=result.lines.back();auto cp=displayCodepoints(last);const auto dots=codeText(0x2026);while(!cp.empty()&&textWidth(last+dots,result.size)>width){cp.pop_back();last.clear();for(auto code:cp)last+=codeText(code);}if(textWidth(dots,result.size)<=width)last+=dots;}
        return result;
    }
    void title(const std::string& s,Rect box,int preferred,uint32_t color){auto layout=titleLayout(s,box.w,box.h,preferred);int y=box.y;for(auto& line:layout.lines){text(box.x,y,line,layout.size,color,box.w,box);y+=layout.size;}}
    void marquee(const std::string& s,Rect box,int size,uint32_t color){if(scrollText!=s){scrollText=s;scrollStart=frame;}int width=textWidth(s,size),offset=0;
        if(width>box.w){unsigned age=frame-scrollStart,travel=(width-box.w)*2;unsigned cycle=age%(travel+180);if(cycle>90)offset=std::min(width-box.w,int((cycle-90)/2));}
        text(box.x-offset,box.y,s,size,color,std::max(width,box.w),box);
    }
    bool image(const std::string& path,int x,int y,int width,int height,bool fill=false){if(path.empty()||width<=0||height<=0)return false;const auto cacheKey=path+(fill?"|cover":"|background");auto it=images.find(cacheKey);
        if(it==images.end()){Image image;int n;unsigned char* data=stbi_load(path.c_str(),&image.w,&image.h,&n,4);
#ifdef __SWITCH__
            bool webp=false;
#endif
#ifdef __SWITCH__
            if(!data&&ext(path)=="webp"){std::ifstream file(path,std::ios::binary);file.seekg(0,std::ios::end);auto size=file.tellg();if(size>0&&size<16*1024*1024){file.seekg(0);std::vector<unsigned char> bytes(size);file.read((char*)bytes.data(),size);if(WebPGetInfo(bytes.data(),bytes.size(),&image.w,&image.h)&&image.w<=4096&&image.h<=4096){data=WebPDecodeRGBA(bytes.data(),bytes.size(),&image.w,&image.h);webp=true;}}}
#endif
            if(data){int sourceW=image.w,sourceH=image.h;auto content=fill?imageContentRect(data,sourceW,sourceH):Rect{0,0,sourceW,sourceH};float scale=std::min(1.f,std::min((fill?512.f:1280.f)/content.w,(fill?512.f:720.f)/content.h));image.w=std::max(1,int(content.w*scale));image.h=std::max(1,int(content.h*scale));image.pixels.resize(image.w*image.h*4);
                for(int y=0;y<image.h;y++)for(int x=0;x<image.w;x++)std::memcpy(&image.pixels[(y*image.w+x)*4],data+((content.y+std::min(content.h-1,int(y/scale)))*sourceW+content.x+std::min(content.w-1,int(x/scale)))*4,4);
                
#ifdef __SWITCH__
                if(webp)WebPFree(data);else
#endif
                stbi_image_free(data);}if(images.size()>=12)images.clear();it=images.emplace(cacheKey,std::move(image)).first;}
        auto& img=it->second;if(img.pixels.empty())return false;
        float scale=fill?std::max(float(width)/img.w,float(height)/img.h):std::min(float(width)/img.w,float(height)/img.h);
        int w=fill?width:std::max(1,int(img.w*scale)),h=fill?height:std::max(1,int(img.h*scale));
        float cropX=fill?(img.w-width/scale)*0.5f:0.f,cropY=fill?(img.h-height/scale)*0.5f:0.f;
        if(!fill){x+=(width-w)/2;y+=(height-h)/2;}
        // Draw only inside the destination frame, including for portrait covers.
        for(int yy=0;yy<h;yy++)for(int xx=0;xx<w;xx++){
            int sx=std::clamp(int(cropX+(xx+0.5f)/scale),0,img.w-1),sy=std::clamp(int(cropY+(yy+0.5f)/scale),0,img.h-1);
            auto* src=&img.pixels[(sy*img.w+sx)*4];int px=x+xx,py=y+yy;if(px>=0&&px<1280&&py>=0&&py<720){auto& dst=pixels[py*stride+px];auto a=src[3];dst=rgb((src[0]*a+(dst&255)*(255-a))/255,(src[1]*a+((dst>>8)&255)*(255-a))/255,(src[2]*a+((dst>>16)&255)*(255-a))/255);}}
        return true;
    }
};
Renderer::Renderer():impl(new Impl){}Renderer::~Renderer(){delete impl;}
bool Renderer::font(const unsigned char* data,size_t bytes){if(!data||bytes<12)return false;int offset=stbtt_GetFontOffsetForIndex(data,0);stbtt_fontinfo info{};if(offset<0||size_t(offset)+12>bytes||!stbtt_InitFont(&info,data,offset))return false;impl->fonts.push_back(info);impl->glyphs.clear();return true;}
bool Renderer::fontFile(const std::string& path){std::ifstream file(path,std::ios::binary);file.seekg(0,std::ios::end);auto size=file.tellg();if(size<12||size>32*1024*1024)return false;file.seekg(0);std::vector<unsigned char> bytes(size);if(!file.read(reinterpret_cast<char*>(bytes.data()),size))return false;impl->ownedFonts.push_back(std::move(bytes));auto& owned=impl->ownedFonts.back();if(!font(owned.data(),owned.size())){impl->ownedFonts.pop_back();return false;}return true;}
bool Renderer::supportsText(const std::string& text)const{for(auto code:displayCodepoints(text)){bool found=impl->hasCustom&&stbtt_FindGlyphIndex(&impl->customInfo,code);for(auto& font:impl->fonts)found=found||stbtt_FindGlyphIndex(&font,code);if(!found)return false;}return true;}
TitleLayout Renderer::titleLayout(const std::string& text,int width,int height,int preferred){return impl->titleLayout(text,width,height,preferred);}
void Renderer::skin(const Theme& t){impl->theme=t;impl->images.clear();impl->glyphs.clear();
    if(t.font!=impl->customPath){impl->hasCustom=false;impl->customPath=t.font;impl->customFont.clear();if(!t.font.empty()){std::ifstream file(t.font,std::ios::binary);file.seekg(0,std::ios::end);auto size=file.tellg();if(size>=4096&&size<=16*1024*1024){file.seekg(0);impl->customFont.resize(size);if(file.read((char*)impl->customFont.data(),size)){int offset=stbtt_GetFontOffsetForIndex(impl->customFont.data(),0);if(offset>=0&&offset<size)impl->hasCustom=stbtt_InitFont(&impl->customInfo,impl->customFont.data(),offset);}}}}
}
void Renderer::releaseResources(){impl->images.clear();impl->glyphs.clear();impl->fonts.clear();impl->ownedFonts.clear();impl->customFont.clear();impl->hasCustom=false;}
size_t gridColumns(const Config& c){return c.list?1:3;}
size_t pageSize(const Config& c){return c.list?8:6;}
Rect gameRect(size_t slot,const Config& c){if(c.list)return {250,146+int(slot)*56,1000,50};return {250+int(slot%3)*340,146+int(slot/3)*216,320,200};}
Rect coverRect(const Rect& card,const Config& c){return c.list?Rect{card.x+4,card.y+3,82,44}:Rect{card.x+20,card.y+8,280,145};}
Rect titleRect(const Rect& card,const Config& c){return c.list?Rect{card.x+98,card.y+3,580,44}:Rect{card.x+20,card.y+160,280,36};}
Rect headerRect(int action){return {510+action*146,20,136,42};}
Rect platformRect(size_t slot){return {20,148+int(slot)*37,200,34};}
void Renderer::draw(uint32_t* pixels,unsigned stride,const std::vector<Game>& games,const Config& c,const View& v){auto& r=*impl;auto& t=r.theme;r.pixels=pixels;r.stride=stride;++r.frame;r.rect(0,0,1280,720,t.bg);
    if(!t.background.empty())r.image(t.background,0,0,1280,720);
    r.text(26,18,"SnkwzDeck",34,t.accent);r.text(263,31,v.restrictedApplet?"NS · 0.2.7 · Applet":"NS · 0.2.7",16,v.restrictedApplet?t.accent:t.muted,235);
    const char* actions[]={"导入","收藏","皮肤","设置","帮助"};
    for(int i=0;i<5;i++){auto box=headerRect(i);if(v.navigation==1&&v.headerFocus==i)r.rect(box.x-3,box.y-3,box.w+6,box.h+6,t.focus);r.rect(box.x,box.y,box.w,box.h,t.panel);r.text(box.x+18,box.y+5,actions[i],24,i==1&&v.favorites?t.accent:t.text);}
    r.rect(20,92,200,43,t.panel);r.text(34,97,"游戏平台",25,t.accent);
    auto platforms=v.platforms;if(platforms.empty())platforms={"全部","FC","SFC","MD","GBA","PS1","FBNeo","最近启动"};size_t start=v.platformIndex/12*12;
    for(size_t i=start;i<std::min(start+12,platforms.size());i++){auto box=platformRect(i-start);bool active=i==v.platformIndex;r.rect(box.x,box.y,box.w,box.h,active?t.accent:t.panel);r.text(box.x+14,box.y+2,platforms[i].empty()?"全部":platforms[i],21,active?t.bg:t.text,170);}
    r.rect(20,610,95,34,t.panel);r.rect(123,610,95,34,t.panel);r.text(25,614,"上一组",19,t.text);r.text(128,614,"下一组",19,t.text);
    r.rect(250,92,1000,43,t.panel);r.text(268,98,"搜索："+(v.query.empty()?std::string("按 Y 输入名称"):v.query),22,t.text,700);r.text(1100,100,std::to_string(v.visible.size())+" 个",20,t.muted,130);
    auto count=pageSize(c),first=v.selected/count*count;
    for(size_t pos=first;pos<std::min(first+count,v.visible.size());pos++){if(v.visible[pos]>=games.size())continue;auto& game=games[v.visible[pos]];auto box=gameRect(pos-first,c);bool active=pos==v.selected&&v.navigation==0;
        r.rect(box.x-3,box.y-3,box.w+6,box.h+6,active?t.focus:t.bg);r.rect(box.x,box.y,box.w,box.h,t.panel);
        auto name=displayName(game,c);auto it=c.history.find(game.path);std::string subtitle=game.system+(c.favorites.count(game.path)?"   ★":"");if(it!=c.history.end())subtitle+="   启动 "+std::to_string(it->second.launches)+" 次";
        auto cover=coverRect(box,c),title=titleRect(box,c);
        r.rect(cover.x,cover.y,cover.w,cover.h,t.bg);bool loaded=r.image(game.cover,cover.x,cover.y,cover.w,cover.h,true);
        if(!loaded)r.text(cover.x+12,cover.y+48,game.cover.empty()?"封面未匹配":"封面读取失败",20,t.muted,cover.w-24);
        r.title(name,title,c.list?int(22*t.scale):18,t.text);
        if(c.list)r.text(box.x+700,box.y+8,subtitle,20,t.muted,270);else if(c.favorites.count(game.path))r.text(box.x+3,box.y+170,"★",14,t.accent,16);

    }
    if(v.visible.empty()){r.text(284,245,"游戏库为空",34,t.text);r.text(284,300,"点「导入」选择 SD 卡目录，支持按平台或自动识别。",23,t.muted,900);}
    r.text(252,616,"第 "+std::to_string(v.visible.empty()?0:first/count+1)+" / "+std::to_string((v.visible.size()+count-1)/count)+" 页",18,t.muted,250);
    r.rect(960,610,130,34,t.panel);r.text(977,614,"上一页",20,t.text);r.rect(1105,610,140,34,t.panel);r.text(1125,614,"下一页",20,t.text);
    auto message=v.scanning?"扫描中 · 检查 "+std::to_string(v.visited)+" 文件 / "+std::to_string(v.found)+" 游戏 · B / 点此取消":v.message;
    if(!v.scanning&&!v.visible.empty()&&v.selected<v.visible.size()&&v.visible[v.selected]<games.size())r.marquee(displayName(games[v.visible[v.selected]],c)+"   ·   "+message,{26,650,1230,28},21,t.accent);else r.text(26,653,message,19,t.accent,1230);r.text(26,684,"A 启动   X 收藏   Y 搜索   L/R 平台   ZL 扫描   ZR 收藏筛选   按右摇杆 管理   − 设置   + 退出",18,t.muted,1230);
    if(v.modal){auto& d=v.dialog;r.rect(144,94,1000,548,t.bg);r.rect(148,98,992,540,t.panel);r.text(176,109,d.title,28,t.accent,930);
        int top=160;for(auto& line:d.details){r.text(178,top,line,20,t.muted,922);top+=27;if(top>280)break;}
        size_t shown=std::max(1,(596-top)/43);size_t begin=d.selected/shown*shown;
        for(size_t i=begin;i<std::min(begin+shown,d.rows.size());i++){int y=top+int(i-begin)*43;if(i==d.selected)r.rect(171,y,947,40,t.accent);r.text(185,y+3,d.rows[i],22,i==d.selected?t.bg:t.text,906);}
        r.text(178,604,d.hint,19,t.muted,420);r.text(530,607,std::to_string(d.rows.empty()?0:d.selected/shown+1)+"/"+std::to_string((d.rows.size()+shown-1)/shown),17,t.muted,120);
        for(int i=0;i<3;i++){int x=i==0?680:i==1?825:970;r.rect(x,600,130,34,t.bg);r.text(x+20,603,i==0?"上页":i==1?"下页":"返回",21,t.text,100);}
    }
}
}
