#include "render.hpp"
#include <cassert>
#include <fstream>
#include <iostream>
#include <algorithm>
using namespace deck;
int main(){
    assert((displayCodepoints("中文 A 😀")==std::vector<uint32_t>{0x4e2d,0x6587,32,65,32,0x1f600}));
    assert((displayCodepoints(std::string("\xe4\xb8",2)+"A")==std::vector<uint32_t>{0xfffd,0xfffd,65}));
    assert((displayCodepoints(std::string("\xc0\xaf",2)+"中")==std::vector<uint32_t>{0xfffd,0xfffd,0x4e2d}));
    assert((displayCodepoints("\xef\xbb\xbf中文\n")==std::vector<uint32_t>{0x4e2d,0x6587,32}));
    std::vector<unsigned char> padded(640*480*4,0);for(size_t i=3;i<padded.size();i+=4)padded[i]=255;for(int y=140;y<335;y++)for(int x=20;x<300;x++){auto at=(y*640+x)*4;padded[at]=30;padded[at+1]=110;padded[at+2]=210;}auto crop=imageContentRect(padded.data(),640,480);assert(crop.x==18&&crop.y==138&&crop.w==284&&crop.h==199);std::vector<unsigned char> black(100*100*4,0);assert(imageContentRect(black.data(),100,100).w==100);std::fill(black.begin(),black.end(),255);assert(imageContentRect(black.data(),100,100).w==100);
    Renderer r;assert(r.fontFile("romfs/fonts/deck-cjk.otf"));assert(r.supportsText("超级马里奥兄弟塞尔达传说遊戲名稱"));
    assert(!r.supportsText("\xf4\x8f\xbf\xbf"));
    auto layout=r.titleLayout("超级马里奥兄弟三代完整中文名称",220,44,22);assert(!layout.overflow&&layout.lines.size()==2);
    std::string longTitle;for(int i=0;i<20;i++)longTitle+="塞尔达传说";
    auto longLayout=r.titleLayout(longTitle,138,44,22);assert(longLayout.overflow&&longLayout.lines.size()<=2);assert(longLayout.lines.back().find("…")!=std::string::npos);
    {std::ofstream f("build-host/portrait.ppm",std::ios::binary);f<<"P6\n240 600\n255\n";for(int y=0;y<600;y++)for(int x=0;x<240;x++){const char rgb[]={char(y<150?210:30),char(110),char(y>=150&&y<450?210:30)};f.write(rgb,3);}}
    const uint32_t cover=0xffd26e1e,sentinel=0x12345678;
    for(bool list:{false,true})for(int columns:{3,4,5,6}){
        Config c;c.list=list;c.columns=columns;View v;Game g;g.original="超级马里奥兄弟三代完整中文名称";g.cover="build-host/portrait.ppm";g.system="FC";g.path="test";v.visible={0};
        const unsigned stride=1296;std::vector<uint32_t> pixels(stride*720+32,sentinel);r.skin(builtinTheme(0));r.draw(pixels.data(),stride,{g},c,v);auto box=gameRect(0,c);
        auto coverBox=coverRect(box,c),nameBox=titleRect(box,c);int x=coverBox.x,y=coverBox.y,w=coverBox.w,h=coverBox.h;if(!list){assert(box.w==320&&box.h==200);assert(w==280&&h==145);assert(nameBox.w==280&&nameBox.h==36);assert(pageSize(c)==6&&gridColumns(c)==3);assert(gameRect(2,c).x+320==1250);assert(gameRect(5,c).y+200<610);}
        // Portrait is cropped from its blue middle, filling every destination pixel.
        for(int yy=y;yy<y+h;yy++)for(int xx=x;xx<x+w;xx++)assert(pixels[yy*stride+xx]==cover);
        assert(pixels[(y+h)*stride+x]!=cover);size_t textPixels=0;int top=nameBox.y;
        for(int yy=top;yy<top+nameBox.h;yy++)for(int xx=nameBox.x;xx<nameBox.x+nameBox.w;xx++)if(pixels[yy*stride+xx]!=builtinTheme(0).panel)++textPixels;
        assert(textPixels>100);
        for(int yy=0;yy<720;yy++)for(unsigned xx=1280;xx<stride;xx++)assert(pixels[yy*stride+xx]==sentinel);
        for(size_t i=stride*720;i<pixels.size();i++)assert(pixels[i]==sentinel);
        g.original=longTitle+std::string("\xf0\x80",2);for(int frame=0;frame<(columns==3?95:1);frame++)r.draw(pixels.data(),stride,{g},c,v);
    }
    r.releaseResources();assert(!r.supportsText("中文"));assert(r.fontFile("romfs/fonts/deck-cjk.otf"));
    std::cout<<"Framebuffer regressions passed (UTF-8, bundled CJK glyphs, wrapping, crop, stride, long titles)\n";
}
