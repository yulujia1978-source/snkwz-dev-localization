import Foundation
struct Platform: Codable, Identifiable {
    let id: String
    let formats: [String]
    let aliases: [String]
    static let all: [Platform] = (try? JSONDecoder().decode([Platform].self, from: Data(contentsOf: (Bundle(url: Bundle.main.resourceURL!.appendingPathComponent("SnkwzDeck_SnkwzDeck.bundle")) ?? Bundle.module).url(forResource: "platforms", withExtension: "json")!))) ?? []
    static func normalize(_ value: String) -> String { value.lowercased().filter { !$0.isWhitespace && $0 != "-" && $0 != "_" } }
    static func detect(_ url: URL) -> String? {
        let ext = url.pathExtension.lowercased()
        let candidates = all.filter { $0.formats.contains(ext) }
        guard !candidates.isEmpty else { return nil }
        if ext == "gb" || ext == "dmg" { return "GB" }
        if candidates.count == 1 { return candidates[0].id }
        for part in url.deletingLastPathComponent().pathComponents.reversed() {
            let key = normalize(part)
            if let match = candidates.first(where: { normalize($0.id) == key || $0.aliases.contains(where: { normalize($0) == key }) }) { return match.id }
        }
        return "待分类"
    }
}
struct Game: Codable, Identifiable {
    var id: String { path }
    var path: String
    var title: String
    var platform: String
    var favorite = false
    var lastPlayed: Date?
    var cover: String?
    var coverSource: String?
    var manualCover: String?
    var chineseTitle: String?
    var englishTitle: String?
    var metadataTitle: String?
    var missing: Bool?
    func displayTitle(_ language: String) -> String {
        if language == "original" { return title }
        let chinese = language == "zh" || (language == "auto" && Locale.current.language.languageCode?.identifier == "zh")
        return chinese ? (chineseTitle ?? title) : (englishTitle ?? title)
    }
    var coverPath: String? { manualCover ?? cover }
}
struct LaunchConfig: Codable, Equatable {
    var executable = ""
    var core = ""
    var arguments = "{rom}"
    var allowUnlistedCore: Bool?
}
struct LibraryData: Codable {
    var games: [Game] = []
    var roots: [String] = []
    var configurations: [String: LaunchConfig] = [:]
}
struct Scanner {
    static func scan(_ root: URL, platform: String?, includeMedia: Bool = true) throws -> [Game] {
        var failure: Error?
        guard let enumerator = FileManager.default.enumerator(at: root, includingPropertiesForKeys: [.isRegularFileKey], options: [.skipsHiddenFiles, .skipsPackageDescendants], errorHandler: { _, error in failure = error; return true }) else { throw CocoaError(.fileReadNoPermission) }
        var games: [Game] = []
        for case let file as URL in enumerator {
            guard (try? file.resourceValues(forKeys: [.isRegularFileKey]).isRegularFile) == true, let detected = Platform.detect(file) else { continue }
            if let platform, !Platform.all.contains(where: { $0.id == platform && $0.formats.contains(file.pathExtension.lowercased()) }) { continue }
            // Referenced disc tracks are not separate launch entries.
            if file.pathExtension.lowercased() == "bin", FileManager.default.fileExists(atPath: file.deletingPathExtension().appendingPathExtension("cue").path) { continue }
            let base = file.deletingPathExtension()
            let cover = [base.appendingPathExtension("png"), base.appendingPathExtension("jpg"), file.deletingLastPathComponent().appendingPathComponent("media/" + base.lastPathComponent + ".png")].first { FileManager.default.fileExists(atPath: $0.path) }
            games.append(Game(path: file.standardizedFileURL.path, title: base.lastPathComponent, platform: platform ?? detected, cover: cover?.path))
        }
        if let failure { throw failure }
        return includeMedia ? try MediaIndex(root: root).apply(games) : games
    }
    static func arguments(_ config: LaunchConfig, rom: String) -> [String] {
        if !config.core.isEmpty { return ["-L", config.core, rom] }
        return config.arguments.split(separator: "\n").map { $0.replacingOccurrences(of: "{rom}", with: rom) }
    }
}


extension LaunchConfig {
    func validated() throws -> LaunchConfig {
        var result = self
        func path(_ value: String) -> String { (value.trimmingCharacters(in: .whitespacesAndNewlines) as NSString).expandingTildeInPath }
        result.executable = path(executable); result.core = path(core)
        guard !result.executable.isEmpty else { throw FeatureError.invalid("请选择模拟器应用或可执行文件") }
        let application = URL(fileURLWithPath: result.executable)
        if application.pathExtension.lowercased() == "app" {
            guard let executable = Bundle(url: application)?.executableURL else { throw FeatureError.invalid("无法找到该应用的可执行文件") }
            result.executable = executable.path
        }
        var directory: ObjCBool = false
        guard FileManager.default.fileExists(atPath: result.executable, isDirectory: &directory), !directory.boolValue, FileManager.default.isExecutableFile(atPath: result.executable) else { throw FeatureError.invalid("模拟器路径不存在或不是可执行文件") }
        if !result.core.isEmpty {
            guard FileManager.default.fileExists(atPath: result.core, isDirectory: &directory) else { throw FeatureError.invalid("核心文件不存在，请重新选择") }
            guard !directory.boolValue else { throw FeatureError.invalid("核心路径是文件夹，请选择其中具体的 .dylib 文件，例如 fbneo_libretro.dylib") }
            guard URL(fileURLWithPath: result.core).pathExtension.lowercased() == "dylib" else { throw FeatureError.invalid("macOS 核心必须是 .dylib 文件，不能使用安卓 .so 核心") }
        } else if !result.arguments.contains("{rom}") { throw FeatureError.invalid("独立模拟器参数需要包含 {rom}，每行一个参数") }
        return result
    }
}
