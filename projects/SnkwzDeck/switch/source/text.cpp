#include "library.hpp"
#include "utf8proc.h"

#include <cstdlib>
#include <vector>
namespace deck {
#include "encoding.inc"
static void appendCode(std::string& output,uint32_t code){unsigned char bytes[4];auto n=utf8proc_encode_char(code,bytes);output.append((char*)bytes,n);}
static std::string gbDecode(const std::string& input){std::string out;for(size_t i=0;i<input.size();){unsigned char a=input[i++];if(a<128){out+=char(a);continue;}if(a==128){appendCode(out,0x20ac);continue;}if(a<0x81||a>0xfe||i>=input.size())return "";unsigned char b=input[i++];uint32_t code=0;
    if(b>=0x30&&b<=0x39){if(i+2>input.size())return "";unsigned char c=input[i++],d=input[i++];if(c<0x81||c>0xfe||d<0x30||d>0x39)return "";uint32_t pointer=(((a-0x81)*10+(b-0x30))*126+(c-0x81))*10+d-0x30;size_t index=0;while(index+1<sizeof(gbRanges)/sizeof(gbRanges[0])&&gbRanges[index+1][0]<=pointer)index++;code=gbRanges[index][1]+pointer-gbRanges[index][0];if((pointer>39419&&pointer<189000)||pointer>1237575||code>0x10ffff||(code>=0xd800&&code<=0xdfff))return "";
    }else{if(b<0x40||b>0xfe||b==0x7f)return "";unsigned pointer=(a-0x81)*190+b-(b<0x7f?0x40:0x41);if(pointer>=sizeof(gbTable)/sizeof(gbTable[0])||!gbTable[pointer])return "";code=gbTable[pointer];}appendCode(out,code);
}return out;}
std::string decodeText(const std::string& input){if(input.size()>=2&&(((unsigned char)input[0]==0xff&&(unsigned char)input[1]==0xfe)||((unsigned char)input[0]==0xfe&&(unsigned char)input[1]==0xff))){bool little=(unsigned char)input[0]==0xff;std::string out;auto word=[&](size_t i){return little?uint32_t((unsigned char)input[i]|((unsigned char)input[i+1]<<8)):uint32_t(((unsigned char)input[i]<<8)|(unsigned char)input[i+1]);};for(size_t i=2;i+1<input.size();i+=2){uint32_t code=word(i);if(code>=0xd800&&code<=0xdbff){if(i+3>=input.size())return "";auto next=word(i+2);if(next<0xdc00||next>0xdfff)return "";code=0x10000+((code-0xd800)<<10)+next-0xdc00;i+=2;}else if(code>=0xdc00&&code<=0xdfff)return "";appendCode(out,code);}return out;}
    size_t offset=0;bool valid=true;while(offset<input.size()){utf8proc_int32_t code;auto count=utf8proc_iterate((const utf8proc_uint8_t*)input.data()+offset,input.size()-offset,&code);if(count<=0){valid=false;break;}offset+=count;}if(valid)return input.rfind("\xef\xbb\xbf",0)==0?input.substr(3):input;auto gb=gbDecode(input);if(!gb.empty())return gb;std::string cp;for(unsigned char c:input)appendCode(cp,c<128?c:cp437Table[c-128]);return cp;
}
std::string nameKey(const std::string& s){auto normalized=utf8proc_NFKC((const utf8proc_uint8_t*)s.c_str());if(!normalized)return lower(trim(s));std::string out;size_t size=std::char_traits<char>::length((const char*)normalized),offset=0;bool space=false;
    while(offset<size){utf8proc_int32_t code;auto count=utf8proc_iterate(normalized+offset,size-offset,&code);if(count<=0)break;offset+=count;auto category=utf8proc_category(code);if((code>=9&&code<=13)||code==0x85||category==UTF8PROC_CATEGORY_ZS||category==UTF8PROC_CATEGORY_ZL||category==UTF8PROC_CATEGORY_ZP){space=!out.empty();continue;}if(space){out+=' ';space=false;}unsigned char encoded[4];auto n=utf8proc_encode_char(utf8proc_tolower(code),encoded);out.append((char*)encoded,n);
    }std::free(normalized);return out;
}
}
