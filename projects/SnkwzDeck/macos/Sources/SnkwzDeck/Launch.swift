import Foundation

struct ResolvedLaunch {
    let platform: String
    let config: LaunchConfig
}
enum LaunchPolicy {
    static let arcade = Set(["街机", "MAME", "FBNeo", "CPS1", "CPS2", "CPS3", "Neo Geo"])
    static func folderHint(_ path: String) -> String? {
        for part in URL(fileURLWithPath: path).deletingLastPathComponent().pathComponents.reversed() {
            let tokens = part.lowercased().components(separatedBy: CharacterSet.alphanumerics.inverted).filter { !$0.isEmpty }
            if tokens.contains("fbneo") || tokens.contains("fbn") { return "FBNeo" }
            if tokens.contains("mame") || tokens.contains(where: { ["mame2000", "mame2003", "mame2003plus", "mame2010", "mame2016"].contains($0) }) { return "MAME" }
        }
        return nil
    }
    static func isRetroArch(_ config: LaunchConfig) -> Bool { URL(fileURLWithPath: config.executable).lastPathComponent.lowercased().hasPrefix("retroarch") }
    static func resolve(_ game: Game, configurations: [String: LaunchConfig]) throws -> ResolvedLaunch {
        guard game.platform != "待分类" else { throw FeatureError.invalid("请先在游戏详情中选择游戏平台") }
        var exactError: Error?
        if let config = configurations[game.platform] {
            do { return ResolvedLaunch(platform: game.platform, config: try validate(config, platform: game.platform)) }
            catch { exactError = error }
        }
        // Only generic arcade games may use another arcade profile automatically.
        // Explicit MAME/FBNeo and console classifications keep their own configuration.
        if game.platform == "街机" {
            let hint = folderHint(game.path)
            let profiles = hint.map { [$0] } ?? ["FBNeo", "MAME", "CPS1", "CPS2", "CPS3", "Neo Geo"]
            var candidates: [ResolvedLaunch] = []
            for platform in profiles {
                guard let config = configurations[platform], !config.core.isEmpty, CoreCatalog.matches(URL(fileURLWithPath: config.core), platform: "街机"), let validated = try? validate(config, platform: platform) else { continue }
                if let hint, !engineMatches(validated.core, platform: hint) { continue }
                candidates.append(ResolvedLaunch(platform: platform, config: validated))
            }
            if let hint, let candidate = candidates.first(where: { $0.platform == hint }) { return candidate }
            let unique = Dictionary(grouping: candidates, by: { $0.config.executable + "|" + $0.config.core })
            if unique.count == 1, let candidate = candidates.first { return candidate }
            if candidates.count > 1 { throw FeatureError.invalid("街机有多个可用配置，请在设置中为“街机”选择明确的核心") }
        }
        if let exactError { throw FeatureError.invalid("\(game.platform) 配置无效：\(exactError.localizedDescription)") }
        throw FeatureError.invalid("请在设置中配置 \(game.platform) 的模拟器和核心")
    }
    static func engineMatches(_ core: String, platform: String) -> Bool {
        guard let id = CoreCatalog.identifier(URL(fileURLWithPath: core)) else { return false }
        if platform == "FBNeo" { return id == "fbneo" || id.hasPrefix("fbalpha") }
        if platform == "MAME" { return id == "mame" || id.hasPrefix("mame20") || id == "hbmame" }
        return true
    }
    static func validate(_ config: LaunchConfig, platform: String) throws -> LaunchConfig {
        let result = try config.validated()
        if isRetroArch(result) && result.core.isEmpty { throw FeatureError.invalid("RetroArch 尚未选择 .dylib 核心文件") }
        if !result.core.isEmpty && result.allowUnlistedCore != true && !CoreCatalog.matches(URL(fileURLWithPath: result.core), platform: platform) {
            throw FeatureError.invalid("核心 \(URL(fileURLWithPath: result.core).lastPathComponent) 不在 \(platform) 的预设列表中，请重新选择；自定义核心请开启显示全部")
        }
        return result
    }
    static func retroArchConfiguration(home: URL = FileManager.default.homeDirectoryForCurrentUser) -> URL? {
        let candidates = ["Library/Application Support/RetroArch/config/retroarch.cfg", "Library/Application Support/RetroArch/retroarch.cfg", ".config/retroarch/retroarch.cfg", ".retroarch.cfg"]
        return candidates.map { home.appendingPathComponent($0) }.first { FileManager.default.isReadableFile(atPath: $0.path) }
    }
    static func arguments(_ config: LaunchConfig, rom: String, retroarchConfiguration: URL?) -> [String] {
        var arguments = Scanner.arguments(config, rom: rom)
        if isRetroArch(config) {
            var prefix = ["--verbose"]
            if let retroarchConfiguration { prefix += ["--config", retroarchConfiguration.path] }
            arguments = prefix + arguments
        }
        return arguments
    }
    static func failure(log: String, status: Int32, signaled: Bool = false, startup: Bool = false) -> String? {
        let lines = log.components(separatedBy: .newlines)
        let lowered = log.lowercased()
        if lowered.contains("required files are missing") || lowered.contains("rom at index") || lowered.contains("romset is known but") || lowered.contains("doesn't match this emulator") {
            return "ROM 缺少核心要求的文件，或 ROM 集合与核心版本不匹配。FBNeo 和 MAME 各版本的 ROM 集合不同，请使用对应核心；克隆游戏还可能需要父 ROM。"
        }
        if lowered.contains("incompatible architecture") || lowered.contains("no suitable image found") { return "核心与模拟器的处理器架构不一致，请使用匹配的 Apple Silicon / Intel 核心。" }
        if lines.contains(where: { line in let text = line.lowercased(); return text.contains("bios") && (text.contains("missing") || text.contains("not found")) && (text.contains("error") || text.contains("required") || text.contains("failed")) }) { return "核心报告 BIOS 缺失，请检查 RetroArch 设置中的系统/BIOS 目录。" }
        let successfulRuntime = lowered.contains("successfully started") || lowered.contains("[runtime] content ran")
        let errors = lines.filter { line in
            let text = line.lowercased()
            let error = text.contains("[error]") || text.contains("[libretro error]") || text.contains("failed to load content") || text.contains("failed to open libretro") || text.contains("[core] failed") || text.contains("严重错误")
            guard error else { return false }
            if startup || successfulRuntime { return text.contains("[core]") || text.contains("[libretro error]") || text.contains("failed to load content") || text.contains("failed to open libretro") || text.contains("严重错误") }
            return true
        }
        if let line = errors.first { return String(line.prefix(700)) }
        if status != 0 { return signaled ? "模拟器异常终止（信号 \(status)）" : "模拟器退出，状态码 \(status)" }
        return nil
    }
    static func tail(_ url: URL, maxBytes: UInt64 = 128 * 1024) -> String {
        guard let handle = try? FileHandle(forReadingFrom: url) else { return "" }; defer { try? handle.close() }
        guard let end = try? handle.seekToEnd() else { return "" }
        try? handle.seek(toOffset: end > maxBytes ? end - maxBytes : 0)
        return String(decoding: (try? handle.readToEnd()) ?? Data(), as: UTF8.self)
    }
}
struct LaunchLog: Identifiable {
    var id: String { path }
    let date: Date
    let title: String
    let platform: String
    let core: String
    let path: String
    var failure: String?
}
struct LibraryRefresh {
    let games: [Game]
    let issues: [String]
    static func collect(existing: [Game], roots: [String], coverRoots: [String]) throws -> LibraryRefresh {
        var found: [String: Game] = [:]; var indexes: [MediaIndex] = []; var issues: [String] = []
        for path in Array(Set(roots)).sorted() {
            do {
                let root = URL(fileURLWithPath: path)
                let scanned = try Scanner.scan(root, platform: nil, includeMedia: false)
                let index = try MediaIndex(root: root); indexes.append(index)
                for game in scanned { found[game.id] = game }
            } catch { issues.append("\(path)：\(error.localizedDescription)") }
        }
        if !roots.isEmpty && indexes.isEmpty { throw FeatureError.invalid("游戏目录均无法读取：\n" + issues.joined(separator: "\n")) }
        for path in Array(Set(coverRoots)).sorted() {
            do { indexes.append(try MediaIndex(root: URL(fileURLWithPath: path))) }
            catch { issues.append("封面目录 \(path)：\(error.localizedDescription)") }
        }
        var games = existing
        var positions = Dictionary(uniqueKeysWithValues: games.enumerated().map { ($0.element.id, $0.offset) })
        for game in found.values.sorted(by: { $0.path < $1.path }) {
            if let i = positions[game.id] { if games[i].platform == "待分类" { games[i].platform = game.platform } }
            else { positions[game.id] = games.count; games.append(game) }
        }
        for i in games.indices { games[i].missing = !FileManager.default.isReadableFile(atPath: games[i].path); games[i].cover = nil; games[i].coverSource = nil; games[i].metadataTitle = nil }
        for index in indexes { games = index.apply(games) }
        games = try ChineseNames().apply(games)
        for index in indexes { games = index.apply(games) }
        return LibraryRefresh(games: games, issues: issues)
    }
}


extension LaunchLog {
    static func recent(in directory: URL) -> [LaunchLog] {
        let files = ((try? FileManager.default.contentsOfDirectory(at: directory, includingPropertiesForKeys: [.contentModificationDateKey, .isRegularFileKey])) ?? []).filter { $0.pathExtension == "log" && (try? $0.resourceValues(forKeys: [.isRegularFileKey]).isRegularFile) == true }.sorted { ((try? $0.resourceValues(forKeys: [.contentModificationDateKey]).contentModificationDate) ?? .distantPast) > ((try? $1.resourceValues(forKeys: [.contentModificationDateKey]).contentModificationDate) ?? .distantPast) }
        return files.prefix(20).compactMap { file in
            guard let handle = try? FileHandle(forReadingFrom: file) else { return nil }; defer { try? handle.close() }
            let header = String(decoding: (try? handle.read(upToCount: 4096)) ?? Data(), as: UTF8.self)
            func field(_ name: String) -> String { header.components(separatedBy: .newlines).first(where: { $0.hasPrefix(name + ": ") }).map { String($0.dropFirst(name.count + 2)) } ?? "" }
            let date = (try? file.resourceValues(forKeys: [.contentModificationDateKey]).contentModificationDate) ?? Date()
            // Metadata is displayed only; paths/arguments from log text are never executed.
            return LaunchLog(date: date, title: field("Game"), platform: field("Configuration"), core: field("Core"), path: file.path, failure: LaunchPolicy.failure(log: LaunchPolicy.tail(file), status: 0))
        }
    }
}
