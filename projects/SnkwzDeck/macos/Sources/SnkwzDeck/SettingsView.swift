import SwiftUI
import AppKit
struct SettingsView: View {
    @EnvironmentObject var library: Library
    @Environment(\.dismiss) var dismiss
    let initialPlatform: String
    init(initialPlatform: String = "FC") { self.initialPlatform = initialPlatform }
    @State private var tab = 0
    var body: some View {
        VStack(spacing: 0) {
            TabView(selection: $tab) {
                ConfigurationView(platform: initialPlatform).tabItem { Label("模拟器", systemImage: "gamecontroller") }.tag(0)
                AppearanceView().tabItem { Label("外观与名称", systemImage: "paintpalette") }.tag(1)
                CoverSettings().tabItem { Label("封面", systemImage: "photo") }.tag(2)
                LaunchDiagnosticsView().tabItem { Label("启动日志", systemImage: "doc.text.magnifyingglass") }.tag(3)
                InputSettingsView().tabItem { Label("手柄", systemImage: "gamecontroller") }.tag(4)
            }.padding(12)
            HStack { Text("手柄：L/R 切换页 · 方向键选择 · A 操作 · B 关闭").font(.caption).foregroundStyle(.secondary); Spacer(); Button("关闭设置") { dismiss() }.keyboardShortcut(.cancelAction) }.padding(16)
        }.frame(width: 740, height: 590)
        .onReceive(NotificationCenter.default.publisher(for: .deckModalAction)) { event in
            guard let action = event.object as? DeckAction else { return }
            if action == .previousPlatform { tab = (tab + 4) % 5 }
            else if action == .nextPlatform { tab = (tab + 1) % 5 }
            else { NotificationCenter.default.post(name: .deckSettingsAction, object: SettingsAction(tab: tab, action: action)) }
        }
        .sheet(isPresented: Binding(get: { library.themePreview != nil }, set: { if !$0 { library.discardPreview() } })) { if let theme = library.themePreview { ThemePreview(theme: theme).environmentObject(library) } }
        .alert("SnkwzDeck", isPresented: Binding(get: { !library.message.isEmpty }, set: { if !$0 { library.message = "" } })) { Button("确定") { library.message = "" } } message: { Text(library.message) }
    }
}
struct AppearanceView: View {
    @EnvironmentObject var library: Library
    @State private var control = 0
    var body: some View {
        ScrollViewReader { proxy in ScrollView { Form {
            Picker("显示名称", selection: $library.appearance.language) { Text("中文优先").tag("zh"); Text("英文优先").tag("en"); Text("跟随系统").tag("auto"); Text("原始文件名").tag("original") }.gamepadOutline(control == 0).id(0)
            Text("使用与安卓相同的 ROM Name CN 名称库。搜索同时匹配中文、英文和文件名；有歧义的名称保留原名。").font(.caption).foregroundStyle(.secondary)
            Button("重新匹配中文名称") { Task { await library.refreshNames() } }.gamepadOutline(control == 1).id(1)
            Picker("封面显示", selection: $library.appearance.fit) { Text("完整显示").tag("fit"); Text("填充裁切").tag("crop") }.gamepadOutline(control == 2).id(2)
            Picker("封面列数", selection: $library.appearance.columns) { Text("自动 / 使用主题").tag(0); ForEach(2...7, id: \.self) { Text("\($0) 列").tag($0) } }.gamepadOutline(control == 3).id(3)
            Toggle("显示游戏名称", isOn: $library.appearance.showTitles).gamepadOutline(control == 4).id(4)
            Text("当前主题：\(library.appearance.theme.name)").font(.headline)
            HStack { ForEach(DeckTheme.builtins, id: \.name) { theme in Button(theme.name) { library.appearance.theme = theme; library.saveAppearance() } } }.gamepadOutline(control == 5).id(5)
            if !library.appearance.importedThemes.isEmpty {
                Menu("已导入主题") { ForEach(Array(library.appearance.importedThemes.enumerated()), id: \.offset) { _, theme in Button(theme.name) { library.appearance.theme = theme; library.saveAppearance() } } }.gamepadOutline(control == 8).id(8)
            }
            HStack { Button("导入主题 ZIP / JSON…") { library.importTheme(folder: false) }.gamepadOutline(control == 6).id(6); Button("导入主题文件夹…") { library.importTheme(folder: true) }.gamepadOutline(control == 7).id(7) }.disabled(library.featureBusy)
            Text(library.appearance.theme.report).font(.caption).foregroundStyle(.secondary).textSelection(.enabled)
            Button("查看中文名称库来源与许可") { if let url = try? Assets.url("rom-name-cn-NOTICE", "txt") { NSWorkspace.shared.open(url) } }.gamepadOutline(control == 9).id(9)
        }.padding(22) }.onChange(of: control) { proxy.scrollTo($0, anchor: .center) } }.onReceive(NotificationCenter.default.publisher(for: .deckSettingsAction)) { event in
            guard let event = event.object as? SettingsAction, event.tab == 1 else { return }
            if event.action == .up || event.action == .down { control = min(9, max(0, control + (event.action == .down ? 1 : -1))); if control == 8 && library.appearance.importedThemes.isEmpty { control = event.action == .down ? 9 : 7 } }
            else if [.confirm, .left, .right].contains(event.action) { operate(reverse: event.action == .left) }
        }.onChange(of: library.appearance.language) { _ in library.saveAppearance() }.onChange(of: library.appearance.fit) { _ in library.saveAppearance() }.onChange(of: library.appearance.columns) { _ in library.saveAppearance() }.onChange(of: library.appearance.showTitles) { _ in library.saveAppearance() }
    }
    func operate(reverse: Bool) {
        func cycle<T: Equatable>(_ values: [T], _ current: T) -> T { let index = values.firstIndex(of: current) ?? 0; return values[(index + (reverse ? values.count - 1 : 1)) % values.count] }
        switch control {
        case 0: library.appearance.language = cycle(["zh", "en", "auto", "original"], library.appearance.language)
        case 1: Task { await library.refreshNames() }
        case 2: library.appearance.fit = cycle(["fit", "crop"], library.appearance.fit)
        case 3: library.appearance.columns = cycle([0, 2, 3, 4, 5, 6, 7], library.appearance.columns)
        case 4: library.appearance.showTitles.toggle()
        case 5: library.appearance.theme = cycle(DeckTheme.builtins, library.appearance.theme)
        case 6: if !library.featureBusy { library.importTheme(folder: false) }
        case 7: if !library.featureBusy { library.importTheme(folder: true) }
        case 8: if !library.appearance.importedThemes.isEmpty { library.appearance.theme = cycle(library.appearance.importedThemes, library.appearance.theme) }
        case 9: if let url = try? Assets.url("rom-name-cn-NOTICE", "txt") { NSWorkspace.shared.open(url) }
        default: break
        }
        library.saveAppearance()
    }

}
struct CoverSettings: View {
    @EnvironmentObject var library: Library
    @State private var control = 0
    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text("封面目录").font(.title2.bold())
            Text("自动读取 ROM 目录中的同名图片、media / images / boxfront，以及 ES gamelist.xml、天马 metadata.txt。额外封面目录可按平台分类；同分重名不会随意匹配。").foregroundStyle(.secondary)
            List { ForEach(library.appearance.coverRoots, id: \.self) { path in HStack { Text(path).lineLimit(2); Spacer(); Button("移除") { library.appearance.coverRoots.removeAll { $0 == path }; library.saveAppearance(); library.refreshMedia() } } } }
            HStack { Button("添加目录…") { library.addCoverRoot() }.gamepadOutline(control == 0); Button("重扫所有封面") { library.refreshMedia() }.gamepadOutline(control == 1); if library.featureBusy { ProgressView().controlSize(.small) } }.disabled(library.featureBusy || library.scanning)
            HStack { Button("导入 ROM 文件夹…") { library.importFolder(platform: nil) }.gamepadOutline(control == 2); Button("刷新游戏库") { library.refreshLibrary() }.gamepadOutline(control == 3) }.disabled(library.scanning || library.featureBusy)
            Text("手动封面优先，并复制到应用数据目录。可在游戏详情或右键菜单选择封面、恢复自动匹配。").font(.caption).foregroundStyle(.secondary)
        }.padding(22).onReceive(NotificationCenter.default.publisher(for: .deckSettingsAction)) { notification in
            guard let event = notification.object as? SettingsAction, event.tab == 2 else { return }
            if [.up, .down, .left, .right].contains(event.action) { control = min(3, max(0, control + ([.down, .right].contains(event.action) ? 1 : -1))) }
            else if event.action == .confirm && !library.featureBusy && !library.scanning { if control == 0 { library.addCoverRoot() } else if control == 1 { library.refreshMedia() } else if control == 2 { library.importFolder(platform: nil) } else { library.refreshLibrary() } }
        }
    }
}
struct ThemePreview: View {
    @EnvironmentObject var library: Library
    let theme: DeckTheme
    var body: some View {
        VStack(alignment: .leading, spacing: 18) {
            Text("主题预览 · \(theme.name)").font(.title2.bold())
            HStack(spacing: 18) {
                ForEach(["FC", "SFC", "PS1"], id: \.self) { p in
                    GameCard(game: Game(path: "demo/" + p, title: "游戏名称", platform: p), selected: p == "FC", theme: theme, appearance: Appearance()).frame(width: 130)
                }
            }.padding(20).background { ZStack { DeckTheme.color(theme.bg); if let path = theme.background { ThemeBackground(path: path).opacity(0.24) } } }.foregroundStyle(DeckTheme.color(theme.text))
            ScrollView { Text(theme.report).font(.callout).frame(maxWidth: .infinity, alignment: .leading).textSelection(.enabled) }.frame(maxHeight: 100)
            HStack { Button("取消") { library.discardPreview() }.keyboardShortcut(.cancelAction); Spacer(); Button("应用主题") { library.applyPreview() }.keyboardShortcut(.defaultAction).buttonStyle(.borderedProminent) }
        }.padding(24).frame(width: 600)
    }
}
struct GameDetail: View {
    @EnvironmentObject var library: Library
    @Environment(\.dismiss) var dismiss
    let gameID: String
    @State private var control = 0
    var game: Game? { library.data.games.first { $0.id == gameID } }
    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            if let game {
                HStack(alignment: .top, spacing: 22) {
                    CoverImage(path: game.coverPath, fit: library.appearance.fit).frame(width: 180, height: 270).background(DeckTheme.color(library.appearance.theme.panel)).clipShape(RoundedRectangle(cornerRadius: 10))
                    VStack(alignment: .leading, spacing: 12) {
                        Text(game.displayTitle(library.appearance.language)).font(.title2.bold()).textSelection(.enabled)
                        Text("原名：\(game.title)").textSelection(.enabled)
                        if let cn = game.chineseTitle { Text("中文：\(cn)") }
                        if let en = game.englishTitle { Text("英文：\(en)") }
                        Picker("平台", selection: Binding(get: { game.platform }, set: { library.changePlatform(game, to: $0) })) { ForEach(Platform.all) { Text($0.id).tag($0.id) }; Text("待分类").tag("待分类") }
                        if let played = game.lastPlayed { Text("最近游玩：\(played.formatted())").font(.caption) }
                        Button(game.favorite ? "取消收藏" : "收藏游戏") { library.favorite(game) }.gamepadOutline(control == 0)
                        HStack { Button("选择封面…") { library.selectCover(game) }.gamepadOutline(control == 1); Button("恢复自动") { library.resetCover(game) }.disabled(game.manualCover == nil).gamepadOutline(control == 2) }
                    }
                }
                if let resolved = try? LaunchPolicy.resolve(game, configurations: library.data.configurations) { Text("启动配置：\(resolved.platform) · 核心：\(URL(fileURLWithPath: resolved.config.core).lastPathComponent)").font(.caption).foregroundStyle(.secondary) }
                Text(game.path).font(.caption).foregroundStyle(.secondary).textSelection(.enabled)
                if let cover = game.coverPath { Text("封面：\(cover)").font(.caption).foregroundStyle(.secondary).textSelection(.enabled) }
                HStack { Button("关闭") { dismiss() }.keyboardShortcut(.cancelAction); Button("在 Finder 中显示") { NSWorkspace.shared.activateFileViewerSelecting([URL(fileURLWithPath: game.path)]) }.gamepadOutline(control == 3); Spacer(); Button("启动游戏") { dismiss(); library.launch(game) }.keyboardShortcut(.defaultAction).buttonStyle(.borderedProminent).gamepadOutline(control == 4) }
            } else { Text("游戏已移除"); Button("关闭") { dismiss() } }
        }.padding(26).frame(width: 700)
        .onReceive(NotificationCenter.default.publisher(for: .deckDetailAction)) { event in
            guard let action = event.object as? DeckAction, let game else { return }
            if [.up, .down, .left, .right].contains(action) { control = min(4, max(0, control + ([.down, .right].contains(action) ? 1 : -1))) }
            else if action == .favorite { library.favorite(game) }
            else if action == .previousPlatform || action == .nextPlatform {
                let platforms = Platform.all.map(\.id); let index = platforms.firstIndex(of: game.platform) ?? 0
                library.changePlatform(game, to: platforms[(index + (action == .nextPlatform ? 1 : platforms.count - 1)) % platforms.count])
            } else if action == .confirm {
                switch control { case 0: library.favorite(game); case 1: library.selectCover(game); case 2: library.resetCover(game); case 3: NSWorkspace.shared.activateFileViewerSelecting([URL(fileURLWithPath: game.path)]); default: dismiss(); library.launch(game) }
            }
        }
        .alert("SnkwzDeck", isPresented: Binding(get: { !library.message.isEmpty }, set: { if !$0 { library.message = "" } })) { Button("确定") { library.message = "" } } message: { Text(library.message) }
    }
}


extension View {
    func gamepadOutline(_ selected: Bool) -> some View {
        self.padding(3).overlay(RoundedRectangle(cornerRadius: 5).stroke(selected ? Color.accentColor : .clear, lineWidth: 2))
    }
}


struct LaunchDiagnosticsView: View {
    @EnvironmentObject var library: Library
    @State private var selected: String?
    @State private var text = ""
    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("启动日志").font(.title2.bold())
            Text(library.lastLaunchSummary.isEmpty ? "每次启动自动记录模拟器输出，用于定位核心、BIOS、ROM 和架构问题。" : library.lastLaunchSummary).font(.caption).foregroundStyle(.secondary)
            if !library.launchLogs.isEmpty {
                Picker("最近启动", selection: $selected) { Text("请选择").tag(String?.none); ForEach(library.launchLogs) { log in Text(log.title + " · " + log.platform).tag(Optional(log.id)) } }
            }
            ScrollView { Text(text.isEmpty ? "尚无日志，启动游戏后可查看。" : text).font(.system(size: 11, design: .monospaced)).textSelection(.enabled).frame(maxWidth: .infinity, alignment: .leading) }.background(Color.secondary.opacity(0.06))
            HStack {
                Button("刷新日志") { reload() }
                Button("在 Finder 中显示") { if let selected { NSWorkspace.shared.activateFileViewerSelecting([URL(fileURLWithPath: selected)]) } }.disabled(selected == nil)
            }
        }.padding(20).onAppear { selected = library.launchLogs.first?.id; reload() }.onChange(of: selected) { _ in reload() }
        .onReceive(NotificationCenter.default.publisher(for: .deckSettingsAction)) { notification in
            guard let event = notification.object as? SettingsAction, event.tab == 3 else { return }
            if event.action == .confirm { reload() }
            else if [.up, .down, .left, .right].contains(event.action), !library.launchLogs.isEmpty {
                let logs = library.launchLogs; let index = logs.firstIndex(where: { $0.id == selected }) ?? 0
                selected = logs[(index + ([.down, .right].contains(event.action) ? 1 : logs.count - 1)) % logs.count].id
            }
        }
    }
    func reload() { guard let selected else { text = ""; return }; let url = URL(fileURLWithPath: selected); text = LaunchPolicy.tail(url); if let record = library.launchLogs.first(where: { $0.id == selected }), let failure = record.failure { text = "失败原因：" + failure + "\n\n" + text } }
}
