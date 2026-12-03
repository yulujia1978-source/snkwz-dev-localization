import SwiftUI
import AppKit

@main struct DeckApp: App {
    @StateObject private var library = Library()
    var body: some Scene {
        WindowGroup { DeckView().environmentObject(library).frame(minWidth: 950, minHeight: 620) }
        .commands { CommandGroup(after: .newItem) { Button("导入 ROM 文件夹…") { library.importFolder(platform: nil) }.keyboardShortcut("o"); Button("刷新游戏库") { library.refreshLibrary() }.keyboardShortcut("r"); Button("重扫封面") { library.refreshMedia() }.disabled(library.scanning || library.featureBusy) } }
    }
}
struct DeckView: View {
    @EnvironmentObject var library: Library
    @StateObject private var input = DeckInput()
    @State private var platform = "全部"
    @State private var query = ""
    @State private var favorites = false
    @State private var settings = false
    @State private var detail: Game?
    @State private var selected: String?
    @State private var sort = "name"
    @State private var gridColumns = 4
    var theme: DeckTheme { library.appearance.theme }
    var games: [Game] {
        let language = library.appearance.language
        return library.data.games.filter { game in
            library.romVisibility.includes(game, index: library.cloneIndex) && (platform == "全部" || game.platform == platform) && (!favorites || game.favorite) && (query.isEmpty || [game.title, game.chineseTitle ?? "", game.englishTitle ?? "", game.metadataTitle ?? ""].contains { $0.localizedCaseInsensitiveContains(query) })
        }.sorted { a, b in
            if sort == "recent" && a.lastPlayed != b.lastPlayed { return (a.lastPlayed ?? .distantPast) > (b.lastPlayed ?? .distantPast) }
            let result = a.displayTitle(language).localizedStandardCompare(b.displayTitle(language))
            return result == .orderedSame ? a.path < b.path : result == .orderedAscending
        }
    }
    var gameIDs: [String] { games.map(\.id) }
    var selectedGame: Game? { games.first { $0.id == selected } }
    var body: some View {
        NavigationSplitView {
            VStack(alignment: .leading, spacing: 16) {
                HStack { if let icon = NSImage(named: NSImage.Name("SnkwzDeck")) ?? NSImage(contentsOf: Bundle.main.resourceURL!.appendingPathComponent("SnkwzDeck.icns")) { Image(nsImage: icon).resizable().scaledToFit().frame(width: 38, height: 38) }; Text("SNKWZ DECK").font(.headline).foregroundStyle(DeckTheme.color(theme.accent)) }.padding(.top)
                Text("macOS 游戏空间").foregroundStyle(DeckTheme.color(theme.muted))
                Toggle("仅显示收藏", isOn: $favorites)
                Toggle("显示主 ROM", isOn: $library.romVisibility.showMain)
                Toggle("显示副 ROM（克隆版）", isOn: $library.romVisibility.showClones)
                List(selection: $platform) {
                    ForEach(["全部"] + Platform.all.map(\.id) + ["待分类"], id: \.self) { id in
                        HStack { Text(id); Spacer(); Text("\(library.data.games.filter { library.romVisibility.includes($0, index: library.cloneIndex) && (id == "全部" || $0.platform == id) }.count)").font(.caption).foregroundStyle(.secondary) }.tag(id)
                    }
                }
                Label(input.controllers, systemImage: "gamecontroller").font(.caption).foregroundStyle(DeckTheme.color(theme.muted)).lineLimit(2)
            }.padding(.horizontal, 12).navigationSplitViewColumnWidth(210)
        } detail: {
            VStack(alignment: .leading, spacing: 18) {
                HStack {
                    VStack(alignment: .leading, spacing: 6) { Text(platform == "全部" ? "我的游戏库" : platform).font(.largeTitle.bold()); Text("\(games.count) 个游戏 · \(library.data.games.filter { $0.coverPath != nil }.count) 个封面").foregroundStyle(DeckTheme.color(theme.muted)) }
                    Spacer(); if library.scanning || library.featureBusy { ProgressView() }
                    Picker("排序", selection: $sort) { Text("名称").tag("name"); Text("最近游玩").tag("recent") }.frame(width: 130)
                }
                if games.isEmpty {
                    Spacer()
                    VStack(spacing: 16) {
                        Image(systemName: "gamecontroller").font(.system(size: 58)).foregroundStyle(DeckTheme.color(theme.accent))
                        Text(library.data.games.isEmpty ? "准备好下一场冒险" : "没有匹配的游戏").font(.title2.bold())
                        Text(library.data.games.isEmpty ? "导入 ROM 文件夹，并在设置中关联 macOS 模拟器。" : "调整搜索、平台或收藏筛选。").foregroundStyle(DeckTheme.color(theme.muted))
                        Button("导入游戏文件夹") { importFolder() }.buttonStyle(.borderedProminent).disabled(library.scanning)
                    }.frame(maxWidth: .infinity)
                    Spacer()
                } else {
                    GeometryReader { geometry in
                        let columns = columnCount(geometry.size.width)
                        ScrollViewReader { proxy in
                            ScrollView {
                                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 12), count: columns), spacing: 18) {
                                    ForEach(games) { game in
                                        GameCard(game: game, selected: selected == game.id, theme: theme, appearance: library.appearance)
                                            .id(game.id).contentShape(Rectangle())
                                            .onTapGesture(count: 2) { selected = game.id; library.launch(game) }
                                            .onTapGesture { selected = game.id }
                                            .contextMenu { gameMenu(game) }
                                    }
                                }.padding(4)
                            }
                            .onAppear { gridColumns = columns }
                            .onChange(of: columns) { gridColumns = $0 }
                            .onChange(of: selected) { id in if let id { withAnimation(.easeOut(duration: 0.12)) { proxy.scrollTo(id, anchor: .center) } } }
                        }
                    }
                }
                HStack(spacing: 16) {
                    Text("键盘 / 手柄映射可在设置中调整 · 双击封面或确认键启动")
                    Spacer()
                    if let game = selectedGame { Button("详情") { detail = game }; Button("启动") { library.launch(game) }.buttonStyle(.borderedProminent) }
                }.font(.caption).foregroundStyle(DeckTheme.color(theme.muted))
            }.padding(24).background {
                ZStack { DeckTheme.color(theme.bg); if let path = theme.background { ThemeBackground(path: path).opacity(0.24) } }.clipped()
            }.foregroundStyle(DeckTheme.color(theme.text))
        }
        .tint(DeckTheme.color(theme.accent)).preferredColorScheme(theme.isLight ? .light : .dark)
        .searchable(text: $query, prompt: "搜索中文、英文或原始文件名")
        .toolbar {
            Button { library.refreshLibrary() } label: { Label("刷新", systemImage: "arrow.clockwise") }.disabled(library.scanning || library.featureBusy)
            Menu { Button("自动识别平台") { library.importFolder(platform: nil) }; ForEach(Platform.all) { p in Button(p.id) { library.importFolder(platform: p.id) } } } label: { Label("导入", systemImage: "folder.badge.plus") }.disabled(library.scanning || library.featureBusy)
            Menu { Button("添加封面目录…") { library.addCoverRoot() }; Button("重扫封面与元数据") { library.refreshMedia() } } label: { Label("封面", systemImage: "photo.on.rectangle") }.disabled(library.scanning || library.featureBusy)
            Button { settings = true } label: { Label("设置", systemImage: "gearshape") }
        }
        .sheet(isPresented: $settings) { SettingsView(initialPlatform: selectedGame?.platform ?? platform).environmentObject(library).environmentObject(input) }
        .sheet(item: $detail) { game in GameDetail(gameID: game.id).environmentObject(library) }
        .alert("SnkwzDeck", isPresented: Binding(get: { !library.message.isEmpty }, set: { if !$0 { library.message = "" } })) { Button("确定") { library.message = "" }.keyboardShortcut(.defaultAction) } message: { Text(library.message) }
        .onAppear { input.settings = library.inputSettings; input.action = handle; input.start(); reconcileSelection() }
        .onDisappear { input.stop() }
        .onChange(of: library.inputSettings) { input.settings = $0 }
        .onChange(of: library.romVisibility) { _ in library.saveRomVisibility() }
        .onChange(of: gameIDs) { _ in reconcileSelection() }
        .onChange(of: platform) { _ in selected = games.first?.id }
        .onChange(of: settings) { _ in input.action = handle }
        .onChange(of: selected) { _ in input.action = handle }
        .onChange(of: detail?.id) { _ in input.action = handle }
        .onChange(of: query) { _ in input.action = handle }
        .onChange(of: favorites) { _ in input.action = handle }
        .onChange(of: gridColumns) { _ in input.action = handle }
        .onChange(of: library.message) { _ in input.action = handle }
        .onChange(of: library.themePreview) { _ in input.action = handle }
    }
    func columnCount(_ width: CGFloat) -> Int {
        if theme.list { return 1 }; let desired = library.appearance.columns > 0 ? library.appearance.columns : theme.columns
        return desired > 0 ? min(7, max(1, desired)) : min(7, max(2, Int((width + 12) / 182)))
    }
    func reconcileSelection() { if !games.contains(where: { $0.id == selected }) { selected = games.first?.id }; input.action = handle }
    func importFolder() { library.importFolder(platform: platform == "全部" || platform == "待分类" ? nil : platform) }
    func handle(_ action: DeckAction) {
        if !library.message.isEmpty { if action == .confirm || action == .back { library.message = "" }; return }
        if library.themePreview != nil { if action == .confirm { library.applyPreview() } else if action == .back { library.discardPreview() } else { DeckInput.sheetAction(action) }; return }
        if settings { if action == .back { settings = false } else { NotificationCenter.default.post(name: .deckModalAction, object: action) }; return }
        if detail != nil { if action == .back { detail = nil } else { NotificationCenter.default.post(name: .deckDetailAction, object: action) }; return }
        switch action {
        case .up, .down, .left, .right:
            let index = games.firstIndex { $0.id == selected } ?? 0
            let next = NavigationPolicy.move(index: index, count: games.count, columns: gridColumns, action: action)
            if !games.isEmpty { selected = games[next].id }
        case .confirm: if let game = selectedGame { library.launch(game) }
        case .favorite: if let game = selectedGame { library.favorite(game) }
        case .back: if !query.isEmpty { query = "" } else if favorites { favorites = false } else { platform = "全部" }
        case .previousPlatform, .nextPlatform:
            let available = ["全部"] + Platform.all.map(\.id).filter { id in library.data.games.contains { $0.platform == id } } + (library.data.games.contains { $0.platform == "待分类" } ? ["待分类"] : [])
            let current = available.firstIndex(of: platform) ?? 0; platform = available[(current + (action == .nextPlatform ? 1 : available.count - 1)) % available.count]
        case .settings: settings = true
        case .importGames: if let game = selectedGame { detail = game } else { importFolder() }
        }
    }
    @ViewBuilder func gameMenu(_ game: Game) -> some View {
        Button("启动游戏") { library.launch(game) }
        Button("游戏详情") { detail = game }
        Button(game.favorite ? "取消收藏" : "收藏") { library.favorite(game) }
        Button("选择封面…") { library.selectCover(game) }
        Button("恢复自动封面") { library.resetCover(game) }.disabled(game.manualCover == nil)
        Menu("更改平台") { ForEach(Platform.all) { p in Button(p.id) { library.changePlatform(game, to: p.id) } } }
        Button("在 Finder 中显示") { NSWorkspace.shared.activateFileViewerSelecting([URL(fileURLWithPath: game.path)]) }
        Button("从游戏库移除", role: .destructive) { library.data.games.removeAll { $0.id == game.id }; library.save() }
    }
}
struct CoverImage: View {
    let path: String?
    let fit: String
    @State private var image: CGImage?
    @State private var failed = false
    var body: some View {
        GeometryReader { geometry in
            Group {
                if let image { Image(decorative: image, scale: 1).resizable().aspectRatio(contentMode: fit == "crop" ? .fill : .fit) }
                else { VStack(spacing: 10) { Image(systemName: "gamecontroller.fill").font(.system(size: 40)); if failed { Text("封面无法读取").font(.caption) } }.frame(maxWidth: .infinity, maxHeight: .infinity) }
            }.frame(width: geometry.size.width, height: geometry.size.height).clipped()
        }.task(id: path) {
            image = nil; failed = false; guard let path else { return }
            let loaded = await ThumbnailCache.shared.load(path)
            guard !Task.isCancelled else { return }; image = loaded; failed = loaded == nil
        }
    }
}
struct GameCard: View {
    let game: Game; let selected: Bool; let theme: DeckTheme; let appearance: Appearance
    var body: some View {
        VStack(alignment: .leading, spacing: 9) {
            ZStack(alignment: .bottomLeading) {
                DeckTheme.color(theme.panel)
                CoverImage(path: game.coverPath, fit: appearance.fit)
                if game.coverPath == nil { Text(game.platform).font(.headline).padding(12).foregroundStyle(DeckTheme.color(theme.muted)) }
            }.aspectRatio(theme.list ? 4 : 2.0 / 3.0, contentMode: .fit).clipShape(RoundedRectangle(cornerRadius: 10))
            if appearance.showTitles { HStack { Text(game.displayTitle(appearance.language)).font(theme.fontName.map { .custom($0, size: 14 * theme.scale) } ?? .system(size: 14 * theme.scale, weight: .semibold)).lineLimit(1); Spacer(minLength: 2); if game.favorite { Image(systemName: "star.fill").foregroundStyle(.yellow) } } }
            HStack { Text(game.platform); if game.missing == true { Text("文件缺失").foregroundStyle(.orange) } }.font(.caption).foregroundStyle(DeckTheme.color(theme.muted))
        }.padding(6).background(selected ? DeckTheme.color(theme.panel) : .clear).clipShape(RoundedRectangle(cornerRadius: 13))
        .overlay(RoundedRectangle(cornerRadius: 13).stroke(selected ? DeckTheme.color(theme.focus) : .clear, lineWidth: 3))
        .accessibilityElement(children: .combine).accessibilityLabel(game.displayTitle(appearance.language) + ", " + game.platform).accessibilityAddTraits(selected ? [.isSelected] : [])
    }
}
struct ThemeBackground: View {
    let path: String
    @State private var image: CGImage?
    var body: some View { GeometryReader { g in if let image { Image(decorative: image, scale: 1).resizable().scaledToFill().frame(width: g.size.width, height: g.size.height).clipped() } }.task(id: path) { let result = await ThumbnailCache.shared.load(path, pixels: 1920); if !Task.isCancelled { image = result } } }
}
