import SwiftUI
import AppKit
import UniformTypeIdentifiers
struct ConfigurationView: View {
    @EnvironmentObject var library: Library
    @State private var platform = "FC"
    @State private var previousPlatform = "FC"
    @State private var config = LaunchConfig()
    @State private var drafts: [String: LaunchConfig] = [:]
    @State private var loaded = false
    @State private var control = 0
    @State private var status = ""
    @State private var saved = false
    @State private var savedConfig: LaunchConfig?
    @State private var installedCores: [URL] = []
    @State private var coreDirectory: URL?
    @State private var showAllCores = false
    init(platform: String = "FC") {
        let valid = Platform.all.contains(where: { $0.id == platform }) ? platform : "FC"
        _platform = State(initialValue: valid)
        _previousPlatform = State(initialValue: valid)
    }
    var visibleCores: [URL] { CoreCatalog.filter(installedCores, platform: platform, showAll: showAllCores) }
    var unrelatedCore: Bool { !config.core.isEmpty && !CoreCatalog.matches(URL(fileURLWithPath: (config.core as NSString).expandingTildeInPath), platform: platform) }

    func load() {
        config = drafts[platform] ?? library.data.configurations[platform] ?? LaunchConfig()
        savedConfig = config
        showAllCores = config.allowUnlistedCore == true
        status = ""; saved = false; refreshCores()
        var isDirectory: ObjCBool = false
        if !config.core.isEmpty && FileManager.default.fileExists(atPath: config.core, isDirectory: &isDirectory) && isDirectory.boolValue {
            status = "核心路径是文件夹，请在下方选择具体的 .dylib 核心。"
        }
    }
    func refreshCores() {
        let supplied = URL(fileURLWithPath: (config.core as NSString).expandingTildeInPath)
        var isDirectory: ObjCBool = false
        let exists = FileManager.default.fileExists(atPath: supplied.path, isDirectory: &isDirectory)
        let folder = !config.core.isEmpty && exists ? (isDirectory.boolValue ? supplied : supplied.deletingLastPathComponent()) : (coreDirectory ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0].appendingPathComponent("RetroArch/cores"))
        coreDirectory = folder
        installedCores = ((try? FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: [.isRegularFileKey])) ?? []).filter { $0.pathExtension.lowercased() == "dylib" && (try? $0.resourceValues(forKeys: [.isRegularFileKey]).isRegularFile) == true }.sorted { $0.lastPathComponent < $1.lastPathComponent }
    }
    func choose(core: Bool) {
        let panel = NSOpenPanel(); panel.canChooseDirectories = false; panel.canChooseFiles = true; panel.allowsMultipleSelection = false
        if core {
            if let type = UTType(filenameExtension: "dylib") { panel.allowedContentTypes = [type] }
            panel.message = "选择适用于 \(platform) 的 .dylib 核心文件。下方列表会自动按平台筛选。"
            panel.directoryURL = coreDirectory
        }
        guard panel.runModal() == .OK, let url = panel.url else { return }
        if core {
            coreDirectory = url.deletingLastPathComponent()
            if !showAllCores && !CoreCatalog.matches(url, platform: platform) {
                refreshCoresInChosenDirectory()
                status = "所选核心不在 \(platform) 的预设列表中，请从筛选列表选择；自定义核心可开启显示全部。"; saved = false; return
            }
            config.core = url.path; refreshCores()
        }
        else if url.pathExtension == "app", let executable = Bundle(url: url)?.executableURL { config.executable = executable.path }
        else { config.executable = url.path }
        status = ""; saved = false
    }
    func refreshCoresInChosenDirectory() {
        guard let coreDirectory else { return }
        installedCores = ((try? FileManager.default.contentsOfDirectory(at: coreDirectory, includingPropertiesForKeys: [.isRegularFileKey])) ?? []).filter { $0.pathExtension.lowercased() == "dylib" && (try? $0.resourceValues(forKeys: [.isRegularFileKey]).isRegularFile) == true }
    }
    func refreshCoreList() { refreshCores(); status = "已刷新核心目录，\(platform) 匹配 \(visibleCores.count) 个核心。"; saved = false }
    func save() {
        if !showAllCores && unrelatedCore && URL(fileURLWithPath: config.core).pathExtension.lowercased() == "dylib" { saved = false; status = "此核心不在 \(platform) 的预设列表中，请重新选择。自定义核心可开启显示全部。"; return }
        config.allowUnlistedCore = showAllCores
        do { config = try library.saveConfiguration(platform: platform, config: config); drafts[platform] = config; savedConfig = config; saved = true; status = "已保存 \(platform) 的模拟器配置，重新打开仍会保留。" }
        catch { saved = false; status = "保存失败：\(error.localizedDescription)" }
    }
    var body: some View {
        VStack(spacing: 0) {
            ScrollViewReader { proxy in
                ScrollView {
                    VStack(alignment: .leading, spacing: 14) {
                        Text("模拟器设置").font(.title2.bold())
                        Picker("游戏平台", selection: $platform) { ForEach(Platform.all) { Text($0.id).tag($0.id) } }.gamepadOutline(control == 0).id(0)
                        Text("选择模拟器应用；RetroArch 额外选择 macOS .dylib 核心文件。").font(.callout).foregroundStyle(.secondary)
                        HStack { TextField("模拟器应用或可执行文件", text: $config.executable); Button("选择应用…") { choose(core: false) }.gamepadOutline(control == 1) }.id(1)
                        HStack { TextField("核心文件路径（不能是文件夹）", text: $config.core); Button("选择核心…") { choose(core: true) }.gamepadOutline(control == 2) }.id(2)
                        HStack { Text("核心目录：\(coreDirectory?.path ?? "未选择")").font(.caption).foregroundStyle(.secondary).lineLimit(2); Spacer(); Button("刷新核心") { refreshCoreList() }.gamepadOutline(control == 3) }.id(3)
                        Toggle("显示全部核心（自定义）", isOn: $showAllCores).font(.caption)
                        if !visibleCores.isEmpty {
                            Picker("已安装核心 · \(platform)", selection: Binding(get: { visibleCores.contains(where: { $0.path == config.core }) ? config.core : "" }, set: { if !$0.isEmpty { config.core = $0; status = ""; saved = false } })) {
                                Text("请选择具体核心文件").tag("")
                                ForEach(visibleCores, id: \.path) { Text($0.lastPathComponent).tag($0.path) }
                            }
                        }
                        Text("此目录已安装 \(installedCores.count) 个核心，适用于 \(platform) 的预设核心 \(CoreCatalog.filter(installedCores, platform: platform).count) 个。").font(.caption).foregroundStyle(.secondary)
                        if visibleCores.isEmpty { Text("未找到适用于当前平台的核心。请选择其他核心目录，或先在 RetroArch 安装对应核心。").font(.caption).foregroundStyle(.orange) }
                        if unrelatedCore && !showAllCores { Text("当前路径不属于 \(platform) 的预设核心，请重新选择。").font(.caption).foregroundStyle(.orange) }
                        Button("清除核心（使用独立模拟器）") { config.core = "" }.gamepadOutline(control == 4).id(4)
                        Text("独立模拟器参数：每行一个，{rom} 表示 ROM 路径。填写核心时自动使用 -L 核心 ROM。").font(.caption).foregroundStyle(.secondary)
                        TextEditor(text: $config.arguments).font(.system(.body, design: .monospaced)).frame(height: 82)
                    }.padding(18)
                }.onChange(of: control) { if $0 < 5 { proxy.scrollTo($0, anchor: .center) } }
            }
            Divider()
            HStack(spacing: 12) {
                Text(status.isEmpty ? "修改后点击保存此平台" : status).font(.caption).foregroundStyle(status.isEmpty ? Color.secondary : saved ? .green : .red).fixedSize(horizontal: false, vertical: true).frame(maxWidth: .infinity, alignment: .leading)
                Button("保存此平台") { save() }.buttonStyle(.borderedProminent).gamepadOutline(control == 5).keyboardShortcut("s", modifiers: .command)
            }.padding(16)
        }
        .onAppear { if !loaded { loaded = true; load() } }
        .onChange(of: platform) { _ in drafts[previousPlatform] = config; previousPlatform = platform; showAllCores = false; load() }
        .onChange(of: config) { value in if value != savedConfig { saved = false; status = "" }; refreshCores() }
        .onReceive(NotificationCenter.default.publisher(for: .deckSettingsAction)) { notification in
            guard let event = notification.object as? SettingsAction, event.tab == 0 else { return }
            if event.action == .up || event.action == .down { control = min(5, max(0, control + (event.action == .down ? 1 : -1))) }
            else if [.left, .right, .confirm].contains(event.action) {
                switch control {
                case 0: let ids = Platform.all.map(\.id); let index = ids.firstIndex(of: platform) ?? 0; platform = ids[(index + (event.action == .left ? ids.count - 1 : 1)) % ids.count]
                case 1: choose(core: false)
                case 2: choose(core: true)
                case 3: refreshCoreList()
                case 4: config.core = ""
                default: save()
                }
            }
        }
    }
}
