import Foundation

// Presets describe platform associations, not a guarantee of ROM-set compatibility.
enum CoreCatalog {
    static let platforms: [String: [String]] = {
        guard let url = try? Assets.url("core-platforms", "json"), let data = try? Data(contentsOf: url), let catalog = try? JSONDecoder().decode([String: [String]].self, from: data) else { return [:] }
        return catalog
    }()
    static func identifier(_ file: URL) -> String? {
        guard file.pathExtension.lowercased() == "dylib" else { return nil }
        let stem = file.deletingPathExtension().lastPathComponent.lowercased()
        guard stem.hasSuffix("_libretro") else { return nil }
        return String(stem.dropLast("_libretro".count))
    }
    static func matches(_ file: URL, platform: String) -> Bool {
        guard let id = identifier(file) else { return false }
        return platforms[platform]?.contains(id) == true
    }
    static func filter(_ files: [URL], platform: String, showAll: Bool = false) -> [URL] {
        files.filter { $0.pathExtension.lowercased() == "dylib" && (showAll || matches($0, platform: platform)) }.sorted { $0.lastPathComponent.localizedStandardCompare($1.lastPathComponent) == .orderedAscending }
    }
}
