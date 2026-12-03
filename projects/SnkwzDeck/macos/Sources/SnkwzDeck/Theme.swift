import Foundation
import SwiftUI
import CoreText
import AppKit

struct DeckTheme: Codable, Equatable {
    var name = "极简深色"
    var bg = "0C121B"
    var panel = "18222F"
    var text = "DBE6F0"
    var accent = "69DBFF"
    var muted = "91A0B2"
    var focus = "FF3B30"
    var background: String?
    var font: String?
    var storage: String?
    var columns = 0
    var scale = 1.0
    var list = false
    var report = "内置主题"
    static let builtins: [DeckTheme] = [DeckTheme(), DeckTheme(name: "极简浅色", bg: "F3F4F6", panel: "FFFFFF", text: "171E28", accent: "005B91", muted: "525E6E"), DeckTheme(name: "复古琥珀", bg: "17120A", panel: "2A2115", text: "FFEDCD", accent: "FFCA66", muted: "C6B28E"), DeckTheme(name: "午夜紫", bg: "161020", panel: "281C39", text: "EEE6FF", accent: "D3AAFF", muted: "B2A2C6")]
    static func color(_ hex: String) -> Color {
        let value = UInt64(hex, radix: 16) ?? 0
        return Color(.sRGB, red: Double((value >> 16) & 255) / 255, green: Double((value >> 8) & 255) / 255, blue: Double(value & 255) / 255, opacity: hex.count == 8 ? Double((value >> 24) & 255) / 255 : 1)
    }
    mutating func validate() throws {
        for value in [bg, panel, text, accent, muted, focus] { guard value.range(of: "^[0-9a-fA-F]{6}([0-9a-fA-F]{2})?$", options: .regularExpression) != nil else { throw FeatureError.invalid("主题包含无效颜色") } }
        guard (0...7).contains(columns), scale.isFinite, (0.75...1.5).contains(scale), name.count <= 128 else { throw FeatureError.invalid("主题列数、字号或名称超出范围") }
        func brightness(_ hex: String) -> Double { let n = UInt64(hex, radix: 16)!; return Double((n >> 16) & 255) * 0.299 + Double((n >> 8) & 255) * 0.587 + Double(n & 255) * 0.114 }
        if abs(brightness(bg) - brightness(text)) < 70 { text = brightness(bg) > 128 ? "17202B" : "EDF2FA" }
        if abs(brightness(panel) - brightness(text)) < 70 { panel = bg }
        if abs(brightness(bg) - brightness(accent)) < 55 { accent = brightness(bg) > 128 ? "005B91" : "69DBFF" }
    }
    var fontName: String? { font.flatMap { ThemeFonts.shared.name($0) } }
    var isLight: Bool {
        let value = UInt64(bg, radix: 16) ?? 0
        let red = Double((value >> 16) & 255) * 0.299
        let green = Double((value >> 8) & 255) * 0.587
        let blue = Double(value & 255) * 0.114
        return red + green + blue > 160
    }

}
struct Appearance: Codable {
    var language = "zh"
    var fit = "fit"
    var columns = 0
    var showTitles = true
    var theme = DeckTheme()
    var coverRoots: [String] = []
    var importedThemes: [DeckTheme] = []
}

// ZIP paths are validated before any read. Only referenced files are read with unzip -p;
// no archive entry is extracted and no theme code or launcher command is executed.
struct ThemeSource {
    let root: URL
    let archive: Bool
    let names: [String]
    init(_ url: URL) throws {
        let url = DiskPath.canonical(url)
        root = url
        archive = url.pathExtension.lowercased() == "zip"
        if archive {
            guard (try url.resourceValues(forKeys: [.fileSizeKey]).fileSize ?? 0) <= 64 * 1024 * 1024 else { throw FeatureError.invalid("主题 ZIP 超过 64 MiB") }
            let data = try Self.command(["-Z1", url.path], max: 1024 * 1024)
            let list = String(decoding: data, as: UTF8.self).components(separatedBy: .newlines).filter { !$0.isEmpty && !$0.hasSuffix("/") }
            guard list.count <= 5000, Set(list).count == list.count else { throw FeatureError.invalid("主题 ZIP 条目过多或存在重名") }
            for path in list { guard try Self.resolve("", path) == path, !path.contains("\n"), !path.contains("\r"), !path.contains("*"), !path.contains("?"), !path.contains("["), !path.hasPrefix("-") else { throw FeatureError.invalid("主题 ZIP 包含不安全路径") } }
            names = list
        } else {
            guard let iterator = FileManager.default.enumerator(at: url, includingPropertiesForKeys: [.isRegularFileKey, .isSymbolicLinkKey], options: [.skipsHiddenFiles, .skipsPackageDescendants]) else { throw FeatureError.invalid("无法读取主题目录") }
            var files: [String] = []
            for case let file as URL in iterator {
                let properties = try file.resourceValues(forKeys: [.isRegularFileKey, .isSymbolicLinkKey])
                if properties.isSymbolicLink == true { iterator.skipDescendants(); continue }
                if properties.isRegularFile == true { files.append(String(file.path.dropFirst(url.path.count + 1))) }
                if files.count > 5000 { throw FeatureError.invalid("主题文件超过 5000 个") }
            }
            names = files
        }
    }
    static func command(_ arguments: [String], max: Int) throws -> Data {
        let process = Process(); let pipe = Pipe()
        process.executableURL = URL(fileURLWithPath: "/usr/bin/unzip"); process.arguments = arguments; process.standardOutput = pipe; process.standardError = FileHandle.nullDevice; process.standardInput = FileHandle.nullDevice
        try process.run()
        let timeout = DispatchWorkItem { if process.isRunning { process.terminate() } }
        DispatchQueue.global().asyncAfter(deadline: .now() + 15, execute: timeout)
        defer { timeout.cancel() }
        var data = Data()
        while true {
            let block = pipe.fileHandleForReading.readData(ofLength: 65536)
            if block.isEmpty { break }
            if data.count + block.count > max { process.terminate(); pipe.fileHandleForReading.closeFile(); process.waitUntilExit(); throw FeatureError.invalid("主题资源超过大小上限") }
            data.append(block)
        }
        process.waitUntilExit()
        guard process.terminationStatus == 0 else { throw FeatureError.invalid("无法读取主题 ZIP") }
        return data
    }
    static func resolve(_ from: String, _ value: String) throws -> String {
        let value = value.trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: "\\", with: "/")
        guard !value.isEmpty, value.count <= 2048, !value.hasPrefix("/"), !value.contains(":"), !value.contains("\0"), !value.contains("${") else { throw FeatureError.invalid("主题资源路径无效：\(value)") }
        var parts = from.split(separator: "/").dropLast().map(String.init)
        for part in value.split(separator: "/") {
            if part == ".." { guard !parts.isEmpty else { throw FeatureError.invalid("资源路径越出主题目录") }; parts.removeLast() }
            else if part != "." { parts.append(String(part)) }
        }
        return parts.joined(separator: "/")
    }
    func read(_ name: String, max: Int) throws -> Data {
        guard names.contains(name) else { throw FeatureError.invalid("主题资源未找到：\(name)") }
        if archive { return try Self.command(["-p", root.path, name], max: max) }
        let url = root.appendingPathComponent(name).resolvingSymlinksInPath()
        guard url.path.hasPrefix(root.resolvingSymlinksInPath().path + "/"), (try url.resourceValues(forKeys: [.fileSizeKey]).fileSize ?? 0) <= max else { throw FeatureError.invalid("主题资源过大或越出目录") }
        return try Data(contentsOf: url)
    }
}
final class ThemeImporter {
    var theme = DeckTheme()
    var source: ThemeSource?
    var visited = Set<String>()
    var variables: [String: String] = [:]
    var colors = 0
    var documents = 0
    var notes: [String] = []
    var background: (String, Data)?
    var font: (String, Data)?
    func expand(_ value: String) -> String { var text = value; for _ in 0..<8 { for (k, v) in variables { text = text.replacingOccurrences(of: "${\(k)}", with: v) } }; return text }
    static func hex(_ value: String, es: Bool = false) -> String? {
        var text = value.trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: "#", with: "")
        text = ["black": "000000", "white": "FFFFFF", "red": "FF0000", "blue": "0000FF"][text.lowercased()] ?? text
        guard text.range(of: "^[a-fA-F0-9]{6}([a-fA-F0-9]{2})?$", options: .regularExpression) != nil else { return nil }
        if es && text.count == 8 { text = String(text.suffix(2)) + String(text.prefix(6)) }
        return text.uppercased()
    }
    func palette(_ key: String, _ value: String, es: Bool = false) {
        guard let color = Self.hex(expand(value), es: es) else { return }
        switch key { case "bg": theme.bg = color; case "panel": theme.panel = color; case "accent": theme.accent = color; case "muted": theme.muted = color; case "focus": theme.focus = color; default: theme.text = color }
        colors += 1
    }
    func resource(_ from: String, _ value: String, isFont: Bool) throws {
        guard let source else { return }
        let expanded = expand(value)
        if expanded.contains("${") { notes.append("跳过动态资源：\(value)"); return }
        let path = try ThemeSource.resolve(from, expanded); let ext = URL(fileURLWithPath: path).pathExtension.lowercased()
        guard (isFont ? ["ttf", "otf"] : ["png", "jpg", "jpeg", "webp"]).contains(ext) else { notes.append("跳过不支持资源：\(path)"); return }
        guard source.names.contains(path) else { notes.append("资源未找到：\(path)"); return }
        let data = try source.read(path, max: isFont ? 16 * 1024 * 1024 : 24 * 1024 * 1024)
        if isFont { font = (ext, data) } else { background = (ext, data) }
    }
    func document(_ path: String) throws -> String {
        documents += 1; guard documents <= 128, let source else { throw FeatureError.invalid("主题配置超过 128 个") }
        return String(decoding: try source.read(path, max: 512 * 1024), as: UTF8.self).replacingOccurrences(of: "\u{feff}", with: "")
    }
    func xml(_ path: String, depth: Int = 0) throws {
        guard depth <= 12 else { throw FeatureError.invalid("主题 include 超过 12 层") }
        guard visited.insert(path).inserted else { notes.append("跳过循环 include：\(path)"); return }
        let data = try document(path)
        guard !data.uppercased().contains("<!DOCTYPE"), !data.uppercased().contains("<!ENTITY") else { throw FeatureError.invalid("主题 XML 不支持 DTD 或实体") }
        let delegate = ThemeXML(); let parser = XMLParser(data: Data(data.utf8)); parser.shouldResolveExternalEntities = false; parser.delegate = delegate
        guard parser.parse(), delegate.root == "theme" else { throw FeatureError.invalid("不是有效的 ES theme.xml") }
        variables.merge(delegate.variables) { _, new in new }
        for include in delegate.includes {
            let expanded = expand(include)
            if expanded.contains("${") { notes.append("跳过动态 include：\(include)"); continue }
            let includePath = try ThemeSource.resolve(path, expanded)
            if source?.names.contains(includePath) == true { try xml(includePath, depth: depth + 1) } else { notes.append("include 未找到：\(includePath)") }
        }
        for item in delegate.items {
            let name = item.name.lowercased(); let panel = item.parent == "textlist" || item.parent == "grid"
            switch item.tag {
            case "backgroundColor": palette(panel ? "panel" : "bg", item.value, es: true)
            case "color", "primaryColor", "textColor": palette(name.contains("background") ? "bg" : "text", item.value, es: true)
            case "selectedColor", "selectorColor": palette("focus", item.value, es: true)
            case "path" where name.contains("background"): try resource(path, item.value, isFont: false)
            case "fontPath": try resource(path, item.value, isFont: true)
            case "fontSize": if let size = Double(expand(item.value)), size > 0 { theme.scale = min(1.5, max(0.75, size < 1 ? size * 720 / 18 : size / 18)) }
            default: break
            }
        }
    }
    func qml(_ path: String) throws {
        let raw = try document(path)
        let data = raw.replacingOccurrences(of: "(?s)/\\*.*?\\*/", with: "", options: .regularExpression).replacingOccurrences(of: "(?m)//[^\\r\\n]*", with: "", options: .regularExpression)
        let regex = try NSRegularExpression(pattern: "(?:property\\s+(?:color|string)\\s+)?([A-Za-z_][A-Za-z0-9_]*)\\s*:\\s*[\"'](#[0-9a-fA-F]{6,8}|black|white|red|blue)[\"']")
        for match in regex.matches(in: data, range: NSRange(data.startIndex..., in: data)) {
            let key = (data as NSString).substring(with: match.range(at: 1)).lowercased(); let value = (data as NSString).substring(with: match.range(at: 2))
            if key.contains("background") { palette("bg", value) } else if key.contains("panel") || key.contains("card") { palette("panel", value) } else if key.contains("accent") || key.contains("highlight") { palette("accent", value) } else if key.contains("focus") || key.contains("select") { palette("focus", value) } else if key.contains("muted") || key.contains("secondary") { palette("muted", value) } else if key.contains("text") || key.contains("foreground") { palette("text", value) } else if key == "color" && colors == 0 { palette("bg", value) }
        }
        for (expression, isFont) in [("(?:source|fontPath)\\s*:\\s*[\"']([^\"']+\\.(?:ttf|otf))[\"']", true), ("(?:backgroundSource|backgroundImage)\\s*:\\s*[\"']([^\"']+)[\"']", false)] {
            let regex = try NSRegularExpression(pattern: expression, options: .caseInsensitive)
            if let match = regex.firstMatch(in: data, range: NSRange(data.startIndex..., in: data)) { try resource(path, (data as NSString).substring(with: match.range(at: 1)), isFont: isFont) }
        }
    }
    func convert(_ url: URL, destination: URL = Assets.support.appendingPathComponent("themes")) throws -> DeckTheme {
        if url.pathExtension.lowercased() == "json" {
            guard (try url.resourceValues(forKeys: [.fileSizeKey]).fileSize ?? 0) <= 32768 else { throw FeatureError.invalid("主题 JSON 过大") }
            theme = try JSONDecoder().decode(DeckTheme.self, from: Data(contentsOf: url)); theme.background = nil; theme.font = nil
            source = try ThemeSource(url.deletingLastPathComponent())
            let object = try JSONSerialization.jsonObject(with: Data(contentsOf: url)) as? [String: Any]
            for (key, isFont) in [("background", false), ("font", true)] { if let path = object?[key] as? String { try resource(url.lastPathComponent, path, isFont: isFont) } }
            theme.report = "原生 JSON 主题"
        } else {
            source = try ThemeSource(url)
            let names = source!.names.sorted { $0.count == $1.count ? $0 < $1 : $0.count < $1.count }
            if let entry = names.first(where: { $0 == "theme.xml" || $0.hasSuffix("/theme.xml") }) {
                theme.name = "ES · " + url.deletingPathExtension().lastPathComponent; try xml(entry)
                notes.append("采用原生界面布局；视频、动画、动态变体不执行。")
            } else if let entry = names.first(where: { $0 == "theme.cfg" || $0.hasSuffix("/theme.cfg") }) {
                for line in try document(entry).components(separatedBy: .newlines) { if line.hasPrefix("name:") { theme.name = String(line.dropFirst(5)).trimmingCharacters(in: .whitespaces) } }
                let main = try ThemeSource.resolve(entry, "theme.qml"); try qml(main)
                let parent = entry.split(separator: "/").dropLast().joined(separator: "/")
                if colors == 0 { for path in names where path.hasSuffix(".qml") && path != main && (parent.isEmpty || path.hasPrefix(parent + "/")) { try qml(path); if colors > 0 { break } } }
                notes.append("仅转换 QML 静态属性；不执行 QML/JavaScript 和动画。")
            } else { throw FeatureError.invalid("没有找到 theme.xml、theme.cfg 或原生 JSON 主题") }
            guard colors > 0 else { throw FeatureError.invalid("主题没有可转换的静态颜色") }
            theme.report = "读取 \(documents) 个配置 · \(colors) 项颜色\n" + notes.joined(separator: "\n")
        }
        try theme.validate()
        // Validate image/font data before keeping persistent theme files.
        if let (_, data) = background { guard NSImage(data: data) != nil else { throw FeatureError.invalid("主题背景不是有效图片") } }
        let folder = destination.appendingPathComponent(UUID().uuidString)
        do {
            try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
            if let (ext, data) = background { let file = folder.appendingPathComponent("background." + ext); try data.write(to: file); theme.background = file.path }
            if let (ext, data) = font {
                let file = folder.appendingPathComponent("font." + ext); try data.write(to: file)
                guard CTFontManagerCreateFontDescriptorsFromURL(file as CFURL) != nil else { throw FeatureError.invalid("主题字体无效") }; theme.font = file.path
            }
            theme.storage = folder.path
            try JSONEncoder().encode(theme).write(to: folder.appendingPathComponent("theme.json"), options: .atomic)
        } catch { try? FileManager.default.removeItem(at: folder); throw error }
        return theme
    }
}
final class ThemeXML: NSObject, XMLParserDelegate {
    struct Item { var tag: String; var parent: String; var name: String; var value: String }
    var root = ""; var items: [Item] = []; var includes: [String] = []; var variables: [String: String] = [:]
    private var stack: [(tag: String, name: String, text: String)] = []
    func parser(_ parser: XMLParser, didStartElement name: String, namespaceURI: String?, qualifiedName qName: String?, attributes: [String: String]) { if stack.isEmpty { root = name }; stack.append((name, attributes["name"] ?? "", "")) }
    func parser(_ parser: XMLParser, foundCharacters string: String) { if !stack.isEmpty { stack[stack.count - 1].text += string } }
    func parser(_ parser: XMLParser, didEndElement name: String, namespaceURI: String?, qualifiedName qName: String?) {
        guard let item = stack.popLast() else { return }; let value = item.text.trimmingCharacters(in: .whitespacesAndNewlines)
        if name == "include" { includes.append(value) }
        else if stack.last?.tag == "variables" { variables[name] = value }
        else { items.append(Item(tag: name, parent: stack.last?.tag ?? "", name: stack.last?.name ?? "", value: value)) }
    }
}

extension DeckTheme {
    init(from decoder: Decoder) throws {
        self.init()
        let container = try decoder.container(keyedBy: CodingKeys.self)
        name = try container.decodeIfPresent(String.self, forKey: .name) ?? name
        bg = try container.decodeIfPresent(String.self, forKey: .bg) ?? bg
        panel = try container.decodeIfPresent(String.self, forKey: .panel) ?? panel
        text = try container.decodeIfPresent(String.self, forKey: .text) ?? text
        accent = try container.decodeIfPresent(String.self, forKey: .accent) ?? accent
        muted = try container.decodeIfPresent(String.self, forKey: .muted) ?? muted
        focus = try container.decodeIfPresent(String.self, forKey: .focus) ?? focus
        columns = try container.decodeIfPresent(Int.self, forKey: .columns) ?? columns
        scale = try container.decodeIfPresent(Double.self, forKey: .scale) ?? scale
        list = try container.decodeIfPresent(Bool.self, forKey: .list) ?? list
        background = try container.decodeIfPresent(String.self, forKey: .background)
        font = try container.decodeIfPresent(String.self, forKey: .font)
        storage = try container.decodeIfPresent(String.self, forKey: .storage)
        report = try container.decodeIfPresent(String.self, forKey: .report) ?? report
    }
}


final class ThemeFonts {
    static let shared = ThemeFonts()
    private let lock = NSLock()
    private var names: [String: String] = [:]
    private var failed = Set<String>()
    func name(_ path: String) -> String? {
        lock.lock(); defer { lock.unlock() }
        if let name = names[path] { return name }; if failed.contains(path) { return nil }
        let url = URL(fileURLWithPath: path)
        CTFontManagerRegisterFontsForURL(url as CFURL, .process, nil)
        guard let descriptors = CTFontManagerCreateFontDescriptorsFromURL(url as CFURL) as? [CTFontDescriptor], let descriptor = descriptors.first, let name = CTFontDescriptorCopyAttribute(descriptor, kCTFontNameAttribute) as? String else { failed.insert(path); return nil }
        names[path] = name; return name
    }
}
