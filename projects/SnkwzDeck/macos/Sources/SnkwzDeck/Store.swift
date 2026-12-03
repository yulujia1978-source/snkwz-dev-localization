import SwiftUI
import AppKit
import UniformTypeIdentifiers
@MainActor final class Library: ObservableObject {
    @Published var data = LibraryData()
    @Published var message = ""
    @Published var scanning = false
    @Published var emulatorRunning = false
    @Published var appearance = Appearance()
    @Published var featureBusy = false
    @Published var themePreview: DeckTheme?
    @Published var launchLogs: [LaunchLog] = []
    @Published var lastLaunchSummary = ""
    @Published var inputSettings = InputSettings()
    @Published var romVisibility = RomVisibility()
    let cloneIndex = RomCloneIndex.load()
    private(set) var processes: [Process] = []
    private let directory: URL
    private let file: URL
    private var libraryReadable = true
    init(directory: URL = Assets.support, loadNames: Bool = true) {
        self.directory = directory
        file = directory.appendingPathComponent("library.json")
        do { if FileManager.default.fileExists(atPath: file.path) { data = try JSONDecoder().decode(LibraryData.self, from: Data(contentsOf: file)) } }
        catch { libraryReadable = false; message = "游戏库读取失败，原文件已保留：\(error.localizedDescription)" }
        if let bytes = try? Data(contentsOf: directory.appendingPathComponent("appearance.json")) {
            do { appearance = try JSONDecoder().decode(Appearance.self, from: bytes); try appearance.theme.validate() } catch { appearance = Appearance(); message = "外观配置读取失败：\(error.localizedDescription)" }
        }
        if let bytes = try? Data(contentsOf: directory.appendingPathComponent("input.json")) {
            do { inputSettings = try JSONDecoder().decode(InputSettings.self, from: bytes).validated().simplified() }
            catch { message = "输入设置读取失败，已使用默认设置：\(error.localizedDescription)" }
        }
        if let bytes = try? Data(contentsOf: directory.appendingPathComponent("rom-visibility.json")), let value = try? JSONDecoder().decode(RomVisibility.self, from: bytes) { romVisibility = value }
        launchLogs = LaunchLog.recent(in: directory.appendingPathComponent("logs"))
        if loadNames { Task { await refreshNames() } }
    }
    private func persist() throws {
        guard libraryReadable else { throw FeatureError.invalid("原游戏库无法读取，保存已停止，请先恢复 library.json；原文件已保留。") }
        try FileManager.default.createDirectory(at: file.deletingLastPathComponent(), withIntermediateDirectories: true)
        try JSONEncoder().encode(data).write(to: file, options: .atomic)
    }
    @discardableResult func save() -> Bool {
        do { try persist(); return true }
        catch { message = "保存失败：\(error.localizedDescription)"; return false }
    }
    func saveConfiguration(platform: String, config: LaunchConfig) throws -> LaunchConfig {
        guard Platform.all.contains(where: { $0.id == platform }) else { throw FeatureError.invalid("请选择有效游戏平台") }
        let validated = try config.validated()
        let previous = data.configurations[platform]
        data.configurations[platform] = validated
        do { try persist() }
        catch { data.configurations[platform] = previous; throw error }
        return validated
    }
    func saveInputSettings(_ value: InputSettings) throws {
        let valid = try value.validated().simplified()
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        try JSONEncoder().encode(valid).write(to: directory.appendingPathComponent("input.json"), options: .atomic)
        inputSettings = valid
    }
    func saveRomVisibility() {
        do { try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true); try JSONEncoder().encode(romVisibility).write(to: directory.appendingPathComponent("rom-visibility.json"), options: .atomic) }
        catch { message = "ROM 显示设置保存失败：\(error.localizedDescription)" }
    }
    func importFolder(platform: String?) {
        let panel = NSOpenPanel(); panel.canChooseDirectories = true; panel.canChooseFiles = false
        guard panel.runModal() == .OK, let root = panel.url else { return }
        scan(root, platform: platform)
    }
    func scan(_ root: URL, platform: String?) {
        guard !scanning else { return }; scanning = true
        Task {
            do {
                let coverRoots = appearance.coverRoots
                let found = try await Task.detached {
                    let names = try ChineseNames()
                    let index = try MediaIndex(root: root)
                    var games = index.apply(try Scanner.scan(root, platform: platform, includeMedia: false))
                    games = try names.apply(games)
                    games = index.apply(games)
                    for path in coverRoots { games = try MediaIndex(root: URL(fileURLWithPath: path)).apply(games) }
                    return games
                }.value
                var positions = Dictionary(uniqueKeysWithValues: data.games.enumerated().map { ($0.element.path, $0.offset) })
                for game in found {
                    if let i = positions[game.path] { if game.platform != "待分类" { data.games[i].platform = game.platform }; data.games[i].cover = game.cover; data.games[i].coverSource = game.coverSource; data.games[i].metadataTitle = game.metadataTitle; data.games[i].chineseTitle = game.chineseTitle; data.games[i].englishTitle = game.englishTitle }
                    else { positions[game.path] = data.games.count; data.games.append(game) }
                }
                if !data.roots.contains(root.path) { data.roots.append(root.path) }; save(); message = "扫描完成：发现 \(found.count) 个游戏，游戏库共 \(data.games.count) 个。"
            } catch { message = "扫描失败：\(error.localizedDescription)" }
            scanning = false
        }
    }
    func launch(_ game: Game, retroarchConfiguration: URL? = nil) {
        guard !processes.contains(where: { $0.isRunning }) else { message = "前端启动的模拟器仍在运行，请先退出该游戏后再启动。"; return }
        var output: FileHandle?
        var assistToClean: URL?
        do {
            guard FileManager.default.isReadableFile(atPath: game.path) else { throw FeatureError.invalid("ROM 已移动或无法读取：\(game.path)") }
            let resolved = try LaunchPolicy.resolve(game, configurations: data.configurations)
            let config = resolved.config
            let logs = directory.appendingPathComponent("logs")
            try FileManager.default.createDirectory(at: logs, withIntermediateDirectories: true)
            let log = logs.appendingPathComponent(UUID().uuidString).appendingPathExtension("log")
            let assist = try InputAssistLaunch.prepare(config: config, settings: inputSettings, directory: logs)
            assistToClean = assist?.directory
            var launchConfig = config
            if let assist { launchConfig.core = assist.core }
            var arguments = LaunchPolicy.arguments(launchConfig, rom: game.path, retroarchConfiguration: retroarchConfiguration ?? LaunchPolicy.retroArchConfiguration())
            var inputOverride: URL?
            if LaunchPolicy.isRetroArch(config), let overrides = try inputSettings.retroArchOverrides() {
                let path = logs.appendingPathComponent(UUID().uuidString + "-input.cfg")
                try Data(overrides.utf8).write(to: path, options: .atomic)
                inputOverride = path
                arguments.insert(contentsOf: ["--appendconfig", path.path], at: 0)
            }
            let header = "SnkwzDeck launch\nGame: \(game.title)\nGame platform: \(game.platform)\nConfiguration: \(resolved.platform)\nExecutable: \(config.executable)\nCore: \(config.core)\nArguments: \(arguments)\n\n"
            try Data(header.utf8).write(to: log)
            let handle = try FileHandle(forWritingTo: log); output = handle; try handle.seekToEnd()
            let process = Process(); process.executableURL = URL(fileURLWithPath: config.executable); process.arguments = arguments; process.currentDirectoryURL = URL(fileURLWithPath: game.path).deletingLastPathComponent()
            process.standardOutput = handle; process.standardError = handle; process.standardInput = FileHandle.nullDevice
            if let assist { process.environment = ProcessInfo.processInfo.environment.merging(assist.environment) { _, new in new } }
            let record = LaunchLog(date: Date(), title: game.title, platform: resolved.platform, core: config.core, path: log.path)
            let overrideToRemove = inputOverride
            let assistDirectory = assist?.directory
            process.terminationHandler = { process in
                try? handle.close()
                if let assistDirectory { try? FileManager.default.removeItem(at: assistDirectory) }
                if let overrideToRemove { try? FileManager.default.removeItem(at: overrideToRemove) }
                let reason = LaunchPolicy.failure(log: LaunchPolicy.tail(log), status: process.terminationStatus, signaled: process.terminationReason == .uncaughtSignal)
                Task { @MainActor in
                    self.processes.removeAll { $0 === process }; self.emulatorRunning = !self.processes.isEmpty
                    if let i = self.launchLogs.firstIndex(where: { $0.id == record.id }) { self.launchLogs[i].failure = reason }
                    if let reason { self.message = "启动失败：\(reason)\n\n游戏分类：\(game.platform) · 使用配置：\(resolved.platform)\n核心：\(URL(fileURLWithPath: config.core).lastPathComponent)\n日志：\(log.path)" }
                }
            }
            do { try process.run() } catch { if let inputOverride { try? FileManager.default.removeItem(at: inputOverride) }; throw error }; processes.append(process); emulatorRunning = true
            launchLogs.insert(record, at: 0); if launchLogs.count > 20 { launchLogs.removeLast() }
            lastLaunchSummary = "\(game.title) · \(resolved.platform) · \(URL(fileURLWithPath: config.core).lastPathComponent)"
            Task {
                for _ in 0..<5 {
                    try? await Task.sleep(nanoseconds: 1_000_000_000)
                    guard process.isRunning else { break }
                    if let reason = LaunchPolicy.failure(log: LaunchPolicy.tail(log), status: 0, startup: true) {
                        if let i = self.launchLogs.firstIndex(where: { $0.id == record.id }) { self.launchLogs[i].failure = reason }
                        self.message = "模拟器报告启动错误：\(reason)\n配置：\(resolved.platform)\n日志：\(log.path)"; break
                    }
                }
            }

            if let i = data.games.firstIndex(where: { $0.id == game.id }) { data.games[i].lastPlayed = Date(); save() }
        } catch { try? output?.close(); if let assistToClean { try? FileManager.default.removeItem(at: assistToClean) }; message = "启动失败：\(error.localizedDescription)" }
    }
    func refreshLibrary() {
        guard !scanning && !featureBusy else { return }; scanning = true
        let snapshot = data.games; let roots = data.roots; let coverRoots = appearance.coverRoots
        Task {
            defer { scanning = false }
            do {
                let result = try await Task.detached { try LibraryRefresh.collect(existing: snapshot, roots: roots, coverRoots: coverRoots) }.value
                let current = Dictionary(uniqueKeysWithValues: data.games.map { ($0.id, $0) })
                let original = Set(snapshot.map(\.id))
                var merged: [Game] = []
                for scanned in result.games {
                    // A game removed during refresh stays removed; concurrent favorite edits survive.
                    if original.contains(scanned.id) && current[scanned.id] == nil { continue }
                    var game = scanned
                    if let latest = current[scanned.id] { game.favorite = latest.favorite; game.manualCover = latest.manualCover; game.lastPlayed = latest.lastPlayed; if latest.platform != scanned.platform { game.platform = latest.platform; game.chineseTitle = latest.chineseTitle; game.englishTitle = latest.englishTitle } }
                    merged.append(game)
                }
                let mergedIDs = Set(merged.map(\.id)); merged += data.games.filter { !mergedIDs.contains($0.id) && !original.contains($0.id) }
                let newCount = merged.filter { !original.contains($0.id) }.count
                data.games = merged
                guard save() else { return }
                let missing = data.games.filter { $0.missing == true }.count
                message = "刷新完成：新增 \(newCount) 个游戏，游戏库共 \(data.games.count) 个，文件缺失 \(missing) 个。\n收藏、手动封面和平台设置已保留。" + (result.issues.isEmpty ? "" : "\n\n未能读取：\n" + result.issues.joined(separator: "\n"))
            } catch { message = "刷新失败：\(error.localizedDescription)" }
        }
    }
    func saveAppearance() {
        do { try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true); try JSONEncoder().encode(appearance).write(to: directory.appendingPathComponent("appearance.json"), options: .atomic) }
        catch { message = "外观保存失败：\(error.localizedDescription)" }
    }
    func refreshNames() async {
        let snapshot = data.games
        do {
            let updated = try await Task.detached { try ChineseNames().apply(snapshot) }.value
            let byID = Dictionary(uniqueKeysWithValues: updated.map { ($0.id, $0) })
            for i in data.games.indices { if let game = byID[data.games[i].id], game.platform == data.games[i].platform { data.games[i].chineseTitle = game.chineseTitle; data.games[i].englishTitle = game.englishTitle } }
            save()
        } catch { message = "中文名称加载失败：\(error.localizedDescription)" }
    }
    func favorite(_ game: Game) { if let i = data.games.firstIndex(where: { $0.id == game.id }) { data.games[i].favorite.toggle(); save() } }
    func changePlatform(_ game: Game, to platform: String) {
        if let i = data.games.firstIndex(where: { $0.id == game.id }) { data.games[i].platform = platform; data.games[i].chineseTitle = nil; data.games[i].englishTitle = nil; save(); Task { await refreshNames() } }
    }
    func selectCover(_ game: Game) {
        let panel = NSOpenPanel(); panel.allowedContentTypes = MediaIndex.extensions.compactMap { UTType(filenameExtension: $0) }
        guard panel.runModal() == .OK, let url = panel.url else { return }
        do {
            guard let size = try url.resourceValues(forKeys: [.fileSizeKey]).fileSize, size <= 32 * 1024 * 1024, NSImage(contentsOf: url) != nil else { throw FeatureError.invalid("请选择有效且小于 32 MiB 的封面图片") }
            let directory = directory.appendingPathComponent("covers"); try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
            let target = directory.appendingPathComponent(UUID().uuidString).appendingPathExtension(url.pathExtension)
            try FileManager.default.copyItem(at: url, to: target)
            if let i = data.games.firstIndex(where: { $0.id == game.id }) { data.games[i].manualCover = target.path; save() }
        } catch { message = "封面设置失败：\(error.localizedDescription)" }
    }
    func resetCover(_ game: Game) { if let i = data.games.firstIndex(where: { $0.id == game.id }) { data.games[i].manualCover = nil; save() } }
    func addCoverRoot() {
        let panel = NSOpenPanel(); panel.canChooseFiles = false; panel.canChooseDirectories = true
        guard panel.runModal() == .OK, let url = panel.url else { return }
        if !appearance.coverRoots.contains(url.path) { appearance.coverRoots.append(url.path); saveAppearance() }
        refreshMedia()
    }
    func refreshMedia() {
        guard !featureBusy && !scanning else { return }; featureBusy = true
        let snapshot = data.games; let roots = data.roots + appearance.coverRoots
        Task {
            defer { featureBusy = false }
            do {
                let result = try await Task.detached {
                    var games = snapshot
                    for i in games.indices { games[i].cover = nil; games[i].coverSource = nil; games[i].metadataTitle = nil }
                    let indexes = try roots.map { try MediaIndex(root: URL(fileURLWithPath: $0)) }
                    for index in indexes { games = index.apply(games) }
                    games = try ChineseNames().apply(games)
                    // A second pass also matches images named after the translated title.
                    for index in indexes { games = index.apply(games) }
                    return games
                }.value
                let updated = Dictionary(uniqueKeysWithValues: result.map { ($0.id, $0) })
                for i in data.games.indices { if let game = updated[data.games[i].id], game.platform == data.games[i].platform { data.games[i].cover = game.cover; data.games[i].coverSource = game.coverSource; data.games[i].metadataTitle = game.metadataTitle; data.games[i].chineseTitle = game.chineseTitle; data.games[i].englishTitle = game.englishTitle } }
                save(); let matched = data.games.filter { $0.coverPath != nil }.count; message = "封面重扫完成：\(matched)/\(data.games.count) 个游戏已匹配封面。"
            } catch { message = "封面扫描失败：\(error.localizedDescription)" }
        }
    }
    func importTheme(folder: Bool) {
        let panel = NSOpenPanel(); panel.canChooseDirectories = folder; panel.canChooseFiles = !folder
        if !folder { panel.allowedContentTypes = [.zip, .json] }
        guard panel.runModal() == .OK, let url = panel.url, !featureBusy else { return }
        featureBusy = true
        let destination = directory.appendingPathComponent("themes")
        Task {
            defer { featureBusy = false }
            do { themePreview = try await Task.detached { try ThemeImporter().convert(url, destination: destination) }.value }
            catch { message = "主题导入失败：\(error.localizedDescription)" }
        }
    }
    func applyPreview() {
        guard let theme = themePreview else { return }
        appearance.importedThemes.append(theme); appearance.theme = theme; saveAppearance(); themePreview = nil
    }
    func discardPreview() {
        if let storage = themePreview?.storage { let folder = URL(fileURLWithPath: storage); if folder.path.hasPrefix(directory.appendingPathComponent("themes").path + "/") { try? FileManager.default.removeItem(at: folder) } }
        themePreview = nil
    }

}
