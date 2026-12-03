#include "library.hpp"
#include <zlib.h>
#include <cstring>
#include <sys/stat.h>
#include <algorithm>
namespace deck {
struct ZipEntry {std::string name;uint32_t offset=0,compressed=0,size=0,crc=0;uint16_t method=0,flags=0;};
static uint16_t u16(const unsigned char* p){return p[0]|(p[1]<<8);}static uint32_t u32(const unsigned char* p){return p[0]|(p[1]<<8)|(p[2]<<16)|(uint32_t(p[3])<<24);}
static bool entries(const std::string& path,std::vector<ZipEntry>& out){std::ifstream in(path,std::ios::binary);if(!in)return false;in.seekg(0,std::ios::end);auto size=in.tellg();if(size<22)return false;size_t tail=std::min<long long>(65557,size);std::vector<unsigned char> buf(tail);in.seekg(size-std::streamoff(tail));if(!in.read((char*)buf.data(),tail))return false;size_t pos=tail-22;bool found=false;for(;;){if(u32(&buf[pos])==0x06054b50&&pos+22+u16(&buf[pos+20])==tail){found=true;break;}if(pos==0)break;--pos;}if(!found)return false;
    auto* e=&buf[pos];uint32_t cdsize=u32(e+12),offset=u32(e+16);uint16_t count=u16(e+10);if(count==65535||u16(e+4)||u16(e+6)||count!=u16(e+8)||cdsize>8*1024*1024||uint64_t(offset)+cdsize>uint64_t(size))return false;
    buf.resize(cdsize);in.seekg(offset);if(!in.read((char*)buf.data(),cdsize))return false;pos=0;
    for(unsigned i=0;i<count;i++){if(pos+46>buf.size()||u32(&buf[pos])!=0x02014b50)return false;auto* p=&buf[pos];size_t n=u16(p+28),extra=u16(p+30),comment=u16(p+32);if(pos+46+n+extra+comment>buf.size())return false;
        ZipEntry entry;entry.name=decodeText(std::string((char*)p+46,n));entry.flags=u16(p+8);entry.method=u16(p+10);entry.crc=u32(p+16);entry.compressed=u32(p+20);entry.size=u32(p+24);entry.offset=u32(p+42);if(entry.name.find('\0')!=std::string::npos||entry.offset==0xffffffff)return false;out.push_back(std::move(entry));pos+=46+n+extra+comment;
    }return true;
}
std::vector<std::string> archiveNames(const std::string& path,bool* valid){std::vector<ZipEntry> es;bool ok=entries(path,es);if(valid)*valid=ok;std::vector<std::string> out;if(ok)for(auto& e:es)if(!e.name.empty()&&e.name.back()!='/')out.push_back(e.name);return out;}
static bool mkdirs(std::string path){if(directory(path))return true;auto parent=parentDir(path);if(!parent.empty()&&!directory(parent)&&!mkdirs(parent))return false;return mkdir(path.c_str(),0777)==0||directory(path);}
bool extractThemeZip(const std::string& path,const std::string& destination,std::string& error){std::vector<ZipEntry> es;if(!entries(path,es)){error="不支持或损坏的 ZIP（不支持 ZIP64）";return false;}std::ifstream in(path,std::ios::binary);size_t total=0;auto root=canonical(destination);
    for(auto& e:es){auto target=resolve(root,e.name);if(target.empty()||target.rfind(root+"/",0)!=0||e.name.empty()||e.name[0]=='/'||e.name.find(':')!=std::string::npos){error="ZIP 内含越界路径";return false;}if(e.name.back()=='/')continue;
        if((e.flags&1)||e.size>16*1024*1024||e.compressed>16*1024*1024||(total+=e.size)>64*1024*1024||(e.method!=0&&e.method!=8)){error="主题 ZIP 加密、过大或压缩方式不支持";return false;}
        unsigned char h[30];in.clear();in.seekg(e.offset);if(!in.read((char*)h,30)||u32(h)!=0x04034b50){error="ZIP 文件头无效";return false;}in.seekg(u16(h+26)+u16(h+28),std::ios::cur);std::vector<unsigned char> input(e.compressed),output(std::max(1u,e.size));if(!in.read((char*)input.data(),e.compressed)){error="ZIP 内容截断";return false;}
        if(e.method==0){if(e.compressed!=e.size){error="ZIP 长度无效";return false;}output=input;}else{z_stream z{};z.next_in=input.data();z.avail_in=input.size();z.next_out=output.data();z.avail_out=output.size();if(inflateInit2(&z,-MAX_WBITS)!=Z_OK){error="无法解压主题";return false;}int status=inflate(&z,Z_FINISH);auto produced=z.total_out;inflateEnd(&z);if(status!=Z_STREAM_END||produced!=e.size){error="主题解压失败";return false;}}
        if(crc32(0,output.data(),e.size)!=e.crc){error="ZIP 校验失败";return false;}if(!mkdirs(parentDir(target))){error="无法创建主题目录";return false;}std::ofstream file(target,std::ios::binary);if(!file.write((char*)output.data(),e.size)){error="无法保存主题文件";return false;}
    }return true;
}
}
