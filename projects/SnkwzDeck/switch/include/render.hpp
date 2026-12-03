#pragma once
#include <cstdint>
#include <string>
#include <vector>
#include "library.hpp"
namespace deck {
struct Rect {int x,y,w,h;bool contains(int px,int py)const{return px>=x&&px<x+w&&py>=y&&py<y+h;}};
struct Dialog {std::string title,hint="A 确认 · B 返回";std::vector<std::string> rows,details;size_t selected=0;};
struct View {
    std::vector<size_t> visible;size_t selected=0;std::string platform,query,message;bool favorites=false,settings=false,confirm=false,scanning=false;size_t setting=0,platformIndex=0,visited=0,found=0;
    bool restrictedApplet=false;int navigation=0,headerFocus=0;
    std::vector<std::string> platforms;Dialog dialog;bool modal=false;
};
size_t gridColumns(const Config& c);Rect coverRect(const Rect& card,const Config& c);Rect titleRect(const Rect& card,const Config& c);Rect gameRect(size_t slot,const Config& c);Rect headerRect(int action);Rect platformRect(size_t slot);size_t pageSize(const Config& c);
Rect imageContentRect(const unsigned char* rgba,int width,int height);
struct TitleLayout {std::vector<std::string> lines;int size=0;bool overflow=false;};
std::vector<uint32_t> displayCodepoints(const std::string& text);
class Renderer {
public:Renderer();~Renderer();bool font(const unsigned char* data,size_t bytes);bool fontFile(const std::string& path);bool supportsText(const std::string& text)const;TitleLayout titleLayout(const std::string& text,int width,int height,int preferred=22);void skin(const Theme& theme);void releaseResources();void draw(uint32_t* pixels,unsigned stride,const std::vector<Game>& games,const Config& config,const View& view);
private:struct Impl;Impl* impl;
};
}
