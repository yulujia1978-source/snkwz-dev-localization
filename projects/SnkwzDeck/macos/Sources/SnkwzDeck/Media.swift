import Foundation
import AppKit
import ImageIO

struct MediaBinding { var title: String?; var image: String? }
struct MediaIndex {
    let root: URL
    private var images: [String: [URL]] = [:]
    private var bindings: [String: MediaBinding] = [:]
    static let extensions = Set(["png", "jpg", "jpeg", "webp", "heic", "tiff"])
    static func key(_ name: String) -> String {
        ChineseNames.key(name).replacingOccurrences(of: "(?i)(?:[-_ ](?:boxfront|boxart|boxart2d|cover|image|flyer|screenshot|thumb))$", with: "", options: .regularExpression)
    }
    static func safe(_ path: String, relativeTo document: URL, root: URL) -> URL? {
        guard !path.isEmpty, !path.contains("://"), !path.hasPrefix("/"), !path.contains("\0") else { return nil }
        let url = DiskPath.canonical(document.deletingLastPathComponent().appendingPathComponent(path))
        let base = DiskPath.canonical(root).path
        return url.path.hasPrefix(base + "/") ? url : nil
    }
    init(root: URL) throws {
        self.root = root
        guard let iterator = FileManager.default.enumerator(at: root, includingPropertiesForKeys: [.isRegularFileKey, .isSymbolicLinkKey], options: [.skipsPackageDescendants]) else { throw FeatureError.invalid("无法读取封面目录") }
        var documents: [URL] = []; var imageCount = 0
        for case let url as URL in iterator {
            let values = try url.resourceValues(forKeys: [.isRegularFileKey, .isSymbolicLinkKey])
            if values.isSymbolicLink == true { iterator.skipDescendants(); continue }
            if url.lastPathComponent == ".DS_Store" { continue }
            if values.isRegularFile != true { continue }
            if Self.extensions.contains(url.pathExtension.lowercased()) {
                imageCount += 1
                let stem = url.deletingPathExtension().lastPathComponent
                var name = Self.key(stem)
                if ["boxfront", "cover", "screenshot", "poster"].contains(name) { name = Self.key(url.deletingLastPathComponent().lastPathComponent) }
                images[name, default: []].append(url)
            } else if url.lastPathComponent.lowercased() == "gamelist.xml" || url.lastPathComponent.lowercased().hasSuffix("metadata.pegasus.txt") || (url.lastPathComponent.lowercased() == "metadata.txt" || url.lastPathComponent.lowercased().hasSuffix(".metadata.txt")) { documents.append(url) }
            if imageCount > 200_000 || documents.count > 2000 { throw FeatureError.invalid("封面目录条目过多，请选择更小的目录") }
        }
        for document in documents {
            let size = try document.resourceValues(forKeys: [.fileSizeKey]).fileSize ?? 0
            guard size <= 8 * 1024 * 1024 else { throw FeatureError.invalid("元数据超过 8 MiB：\(document.lastPathComponent)") }
            let data = try Data(contentsOf: document)
            if document.pathExtension == "xml" {
                let parser = GameListParser(); let xml = XMLParser(data: data); xml.shouldResolveExternalEntities = false; xml.delegate = parser
                guard !String(decoding: data, as: UTF8.self).uppercased().contains("<!DOCTYPE"), xml.parse() else { throw FeatureError.invalid("gamelist.xml 无效或包含 DTD") }
                for record in parser.records { bind(files: [record.path], title: record.title, assets: record.assets, document: document) }
            } else { pegasus(String(decoding: data, as: UTF8.self), document: document) }
        }
    }
    private mutating func bind(files: [String], title: String?, assets: [(Int, String)], document: URL) {
        let cover = assets.sorted { $0.0 > $1.0 }.compactMap { Self.safe($0.1, relativeTo: document, root: root) }.first { Self.extensions.contains($0.pathExtension.lowercased()) && FileManager.default.fileExists(atPath: $0.path) }
        for file in files {
            if let url = Self.safe(file, relativeTo: document, root: root) {
                let new = MediaBinding(title: title, image: cover?.path)
                if let previous = bindings[url.path] {
                    // Conflicting declarations do not silently choose one title or cover.
                    bindings[url.path] = MediaBinding(title: previous.title == new.title ? new.title : nil, image: previous.image == new.image ? new.image : nil)
                } else { bindings[url.path] = new }
            }
        }
    }
    static func rank(_ role: String) -> Int {
        switch role.lowercased().replacingOccurrences(of: "-", with: "").replacingOccurrences(of: "_", with: "") {
        case "boxfront", "boxart2d", "box2dfront", "cover": return 100
        case "box", "boxfull", "box3d": return 90
        case "poster", "flyer": return 80
        case "cartridge", "disc": return 70
        case "steamgrid", "tile": return 60
        case "screenshot", "image": return 50
        case "thumb", "thumbnail", "titlescreen": return 40
        case "logo", "wheel": return 30
        case "marquee": return 20
        case "background", "fanart": return 10
        default: return 0
        }
    }
    private mutating func pegasus(_ text: String, document: URL) {
        var title: String?; var files: [String] = []; var assets: [(Int, String)] = []; var defaults: [(Int, String)] = []; var field = ""
        func flush() { if title != nil { bind(files: files, title: title, assets: assets + defaults, document: document) } }
        for line in text.components(separatedBy: .newlines) {
            let value = line.trimmingCharacters(in: .whitespaces)
            if value.isEmpty || value.hasPrefix("#") { continue }
            let continuation = line.first?.isWhitespace == true
            var content = value
            if !continuation { guard let colon = value.firstIndex(of: ":") else { field = ""; continue }; field = String(value[..<colon]).lowercased(); content = String(value[value.index(after: colon)...]).trimmingCharacters(in: .whitespaces) }
            if field == "game" && !continuation { flush(); title = content; files = []; assets = [] }
            else if field == "collection" && !continuation { flush(); title = nil; files = []; assets = []; defaults = [] }
            else if field == "file" || field == "files" { files.append(content) }
            else if field.hasPrefix("assets.") || field.hasPrefix("asset.") { let rank = Self.rank(String(field.split(separator: ".").last ?? "")); if rank > 0 { if title == nil { defaults.append((rank, content)) } else { assets.append((rank, content)) } } }
        }
        flush()
    }
    func apply(_ games: [Game]) -> [Game] {
        games.map { original in
            var game = original
            if let binding = bindings[DiskPath.canonical(URL(fileURLWithPath: game.path)).path] { game.metadataTitle = binding.title; if let image = binding.image { game.cover = image; game.coverSource = "metadata"; return game } }
            if game.coverSource == "metadata", let cover = game.cover, FileManager.default.fileExists(atPath: cover) { return game }
            var keys = [Self.key(URL(fileURLWithPath: game.path).deletingPathExtension().lastPathComponent), Self.key(game.title)]
            for title in [game.chineseTitle, game.englishTitle, game.metadataTitle].compactMap({ $0 }) { keys.append(Self.key(title)) }
            keys += keys.map { Self.key(ChineseNames.base($0)) }
            let urls = Set(keys.flatMap { images[$0] ?? [] })
            let parent = DiskPath.canonical(URL(fileURLWithPath: game.path).deletingLastPathComponent()).path
            var scores: [(URL, Int)] = []
            for url in urls {
                let folder = url.deletingLastPathComponent()
                let classified = Platform.all.filter { p in folder.pathComponents.contains { component in p.aliases.contains { Platform.normalize($0) == Platform.normalize(component) } || Platform.normalize(p.id) == Platform.normalize(component) } }.map(\.id)
                if !classified.isEmpty && !classified.contains(game.platform) { continue }
                let role = max(Self.rank(folder.lastPathComponent), Self.rank(url.deletingPathExtension().lastPathComponent.components(separatedBy: "-").last ?? ""))
                let proximity = folder.path == parent ? 300 : folder.path.hasPrefix(parent + "/") ? 200 : 0
                scores.append((url, proximity + role + (classified.contains(game.platform) ? 100 : 0)))
            }
            if let max = scores.map(\.1).max() { let best = scores.filter { $0.1 == max }; if best.count == 1 { game.cover = best[0].0.path; game.coverSource = "automatic" } }
            return game
        }
    }
}
final class GameListParser: NSObject, XMLParserDelegate {
    struct Record { var path = ""; var title: String?; var assets: [(Int, String)] = [] }
    var records: [Record] = []; var record: Record?; var field = ""; var text = ""
    func parser(_ parser: XMLParser, didStartElement elementName: String, namespaceURI: String?, qualifiedName qName: String?, attributes: [String: String]) { if elementName == "game" { record = Record() }; field = elementName; text = "" }
    func parser(_ parser: XMLParser, foundCharacters string: String) { text += string }
    func parser(_ parser: XMLParser, didEndElement elementName: String, namespaceURI: String?, qualifiedName qName: String?) {
        let value = text.trimmingCharacters(in: .whitespacesAndNewlines)
        if elementName == "path" { record?.path = value }
        else if elementName == "name" { record?.title = value }
        else if MediaIndex.rank(elementName) > 0 { record?.assets.append((MediaIndex.rank(elementName), value)) }
        else if elementName == "game", let record { records.append(record); self.record = nil }
        text = ""
    }
}

// ImageIO downsamples off the main thread; NSImage objects are constructed on the main actor.
final class ThumbnailCache: @unchecked Sendable {
    static let shared = ThumbnailCache()
    private let cache = NSCache<NSString, CGImage>()
    private let queue = DispatchQueue(label: "snkwzdeck.thumbnails", qos: .userInitiated, attributes: .concurrent)
    private let slots = DispatchSemaphore(value: 2)
    init() { cache.totalCostLimit = 32 * 1024 * 1024; cache.countLimit = 250 }
    func load(_ path: String, pixels: Int = 640) async -> CGImage? {
        let url = URL(fileURLWithPath: path)
        let modified = (try? url.resourceValues(forKeys: [.contentModificationDateKey]).contentModificationDate?.timeIntervalSince1970) ?? 0
        let key = "\(path)|\(modified)|\(pixels)"
        if let image = cache.object(forKey: key as NSString) { return image }
        return await withCheckedContinuation { continuation in
            queue.async {
                self.slots.wait(); defer { self.slots.signal() }
                guard let source = CGImageSourceCreateWithURL(url as CFURL, nil), let image = CGImageSourceCreateThumbnailAtIndex(source, 0, [kCGImageSourceCreateThumbnailFromImageAlways: true, kCGImageSourceThumbnailMaxPixelSize: pixels, kCGImageSourceCreateThumbnailWithTransform: true] as CFDictionary) else { continuation.resume(returning: nil); return }
                self.cache.setObject(image, forKey: key as NSString, cost: image.bytesPerRow * image.height); continuation.resume(returning: image)
            }
        }
    }
}
