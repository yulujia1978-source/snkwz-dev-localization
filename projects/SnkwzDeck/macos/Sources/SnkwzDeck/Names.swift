import Foundation
import CSQLite
import Darwin

enum DiskPath {
    static func canonical(_ url: URL) -> URL {
        guard let resolved = realpath(url.path, nil) else { return url.standardizedFileURL.resolvingSymlinksInPath() }
        defer { free(resolved) }
        return URL(fileURLWithPath: String(cString: resolved))
    }
}

enum Assets {
    static var bundle: Bundle { Bundle(url: Bundle.main.resourceURL!.appendingPathComponent("SnkwzDeck_SnkwzDeck.bundle")) ?? Bundle.module }
    static func url(_ name: String, _ ext: String) throws -> URL {
        guard let url = bundle.url(forResource: name, withExtension: ext) else { throw FeatureError.invalid("缺少资源：\(name).\(ext)") }; return url
    }
    static var support: URL { FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0].appendingPathComponent("SnkwzDeck") }
}
enum FeatureError: LocalizedError {
    case invalid(String)
    var errorDescription: String? { if case let .invalid(text) = self { return text }; return nil }
}
struct NameMatch { var chinese: String?; var english: String? }
// A store belongs to one background operation; no SQLite connection is shared across queues.
final class ChineseNames {
    private var db: OpaquePointer?
    private var statement: OpaquePointer?
    init(url: URL? = nil) throws {
        let path = try url ?? Assets.url("rom-name-cn", "sqlite")
        guard sqlite3_open_v2(path.path, &db, SQLITE_OPEN_READONLY, nil) == SQLITE_OK else { sqlite3_close(db); db = nil; throw FeatureError.invalid("中文名称库无法打开") }
        guard sqlite3_prepare_v2(db, "SELECT n.cn,l.english FROM lookup l LEFT JOIN names n ON n.id=l.record_id WHERE l.platform=? AND l.kind=? AND l.key=?", -1, &statement, nil) == SQLITE_OK else { sqlite3_close(db); db = nil; throw FeatureError.invalid("中文名称库格式无效") }
    }
    deinit { sqlite3_finalize(statement); sqlite3_close(db) }
    static func key(_ text: String) -> String {
        text.precomposedStringWithCompatibilityMapping.trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression).lowercased()
    }
    static func isChinese(_ text: String) -> Bool { text.unicodeScalars.contains { (0x3400...0x9fff).contains($0.value) || (0xf900...0xfaff).contains($0.value) || (0x20000...0x323af).contains($0.value) } }
    static func scope(_ platform: String) -> String { ["街机", "MAME", "FBNeo", "CPS1", "CPS2", "CPS3", "Neo Geo"].contains(platform) ? "ARCADE" : platform }
    static func base(_ text: String) -> String {
        var value = text
        let expression = try! NSRegularExpression(pattern: "(?i)\\s+\\((?:USA|Europe|Japan|World|Asia|Korea|China|Brazil|Australia|France|Germany|Spain|Italy|Russia|Taiwan|Hong Kong|Canada|Sweden|Netherlands|En(?:,|$)|Ja(?:,|$)|Rev\\b|Disc\\b|Disk\\b|v\\d)[^()]*\\)$")
        while let match = expression.firstMatch(in: value, range: NSRange(value.startIndex..., in: value)), let range = Range(match.range, in: value) { value.removeSubrange(range) }
        return value
    }
    func lookup(scope: String, kind: Int32, key: String) throws -> NameMatch? {
        sqlite3_reset(statement); sqlite3_clear_bindings(statement)
        let transient = unsafeBitCast(-1, to: sqlite3_destructor_type.self)
        sqlite3_bind_text(statement, 1, scope, -1, transient); sqlite3_bind_int(statement, 2, kind); sqlite3_bind_text(statement, 3, key, -1, transient)
        let result = sqlite3_step(statement)
        if result == SQLITE_DONE { return nil }
        guard result == SQLITE_ROW else { throw FeatureError.invalid("中文名称查询失败") }
        func column(_ i: Int32) -> String? { guard let text = sqlite3_column_text(statement, i) else { return nil }; return String(cString: text) }
        return NameMatch(chinese: column(0), english: column(1))
    }
    func match(_ game: Game) throws -> NameMatch? {
        let scope = Self.scope(game.platform)
        guard scope != "待分类" else { return nil }
        var stem = URL(fileURLWithPath: game.path).deletingPathExtension().lastPathComponent
        if ["zip", "7z", "gz"].contains(URL(fileURLWithPath: game.path).pathExtension.lowercased()), Platform.all.contains(where: { $0.formats.contains(URL(fileURLWithPath: stem).pathExtension.lowercased()) }) { stem = URL(fileURLWithPath: stem).deletingPathExtension().lastPathComponent }
        if scope == "ARCADE" { let result = try lookup(scope: scope, kind: 2, key: stem.lowercased()); return result?.chinese == nil ? nil : result }
        var keys: [String] = []
        for text in [stem, game.title, game.metadataTitle ?? ""] { let key = Self.key(text); if !key.isEmpty && !keys.contains(key) { keys.append(key) } }
        for key in keys { if let found = try lookup(scope: scope, kind: 0, key: key) { return found.chinese == nil ? nil : found } }
        var aliases = keys
        for key in keys { let base = Self.key(Self.base(key)); if !aliases.contains(base) { aliases.append(base) } }
        for key in aliases { if let found = try lookup(scope: scope, kind: 1, key: key) { return found.chinese == nil ? nil : found } }
        return nil
    }
    func apply(_ games: [Game]) throws -> [Game] {
        try games.map { game in
            var result = game; let match = try self.match(game)
            result.chineseTitle = match?.chinese; result.englishTitle = match?.english
            if Self.scope(game.platform) != "ARCADE", result.chineseTitle == nil, let title = game.metadataTitle, Self.isChinese(title) { result.chineseTitle = title }
            if result.englishTitle == nil, let title = game.metadataTitle, !Self.isChinese(title) { result.englishTitle = title }
            return result
        }
    }
}
