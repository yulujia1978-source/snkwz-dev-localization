#pragma once
#include <array>
#include <string>
#include <vector>
#include <cstdint>
namespace deck {
// nx-hbloader EntryType_NextLoad buffers, including their terminating NUL.
constexpr size_t NRO_PATH_CAPACITY=512, NRO_ARGV_CAPACITY=2048;
struct Handoff {std::array<char,NRO_PATH_CAPACITY> path{};std::array<char,NRO_ARGV_CAPACITY> argv{};std::vector<std::string> tokens;};
bool buildHandoff(const std::string& nro,const std::string& rom,const std::string& extra,Handoff& result,std::string& error);
struct NroInfo {bool valid=false,retroArchBinary=false;uint32_t imageSize=0,bssSize=0;uint64_t fileSize=0;std::string version,error;};
NroInfo inspectNro(const std::string& path);
std::string retroArchArgumentProblem(const std::vector<std::string>& tokens);
bool fullApplicationMode(int appletType);
bool unifiedRetroArchEntry(const std::string& path);
class LaunchLog {
    std::string path;
public:
    explicit LaunchLog(std::string p):path(std::move(p)){}
    bool write(const std::string& stage,const std::vector<std::pair<std::string,std::string>>& fields={})const;
};
}
