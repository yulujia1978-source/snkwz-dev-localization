import Foundation

struct DeckKey: Identifiable {
    let code: Int; let name: String; let retro: String
    var id: Int { code }
    static let all: [DeckKey] = [
        .init(code: -1, name: "未绑定", retro: "nul"),
        .init(code: 126, name: "↑", retro: "up"), .init(code: 125, name: "↓", retro: "down"), .init(code: 123, name: "←", retro: "left"), .init(code: 124, name: "→", retro: "right"),
        .init(code: 36, name: "Enter", retro: "enter"), .init(code: 49, name: "Space", retro: "space"), .init(code: 53, name: "Esc", retro: "escape"), .init(code: 48, name: "Tab", retro: "tab"),
        .init(code: 0, name: "A", retro: "a"), .init(code: 1, name: "S", retro: "s"), .init(code: 2, name: "D", retro: "d"), .init(code: 3, name: "F", retro: "f"), .init(code: 6, name: "Z", retro: "z"), .init(code: 7, name: "X", retro: "x"), .init(code: 8, name: "C", retro: "c"), .init(code: 9, name: "V", retro: "v"), .init(code: 12, name: "Q", retro: "q"), .init(code: 13, name: "W", retro: "w"), .init(code: 14, name: "E", retro: "e"), .init(code: 15, name: "R", retro: "r"), .init(code: 17, name: "T", retro: "t"), .init(code: 16, name: "Y", retro: "y"), .init(code: 4, name: "H", retro: "h"), .init(code: 38, name: "J", retro: "j"), .init(code: 40, name: "K", retro: "k"), .init(code: 37, name: "L", retro: "l"), .init(code: 18, name: "1", retro: "num1"), .init(code: 19, name: "2", retro: "num2"), .init(code: 20, name: "3", retro: "num3"), .init(code: 21, name: "4", retro: "num4"), .init(code: 23, name: "5", retro: "num5"),
        .init(code: 11, name: "B", retro: "b"), .init(code: 5, name: "G", retro: "g"), .init(code: 34, name: "I", retro: "i"), .init(code: 46, name: "M", retro: "m"), .init(code: 45, name: "N", retro: "n"), .init(code: 31, name: "O", retro: "o"), .init(code: 35, name: "P", retro: "p"), .init(code: 32, name: "U", retro: "u"),
        .init(code: 22, name: "6", retro: "num6"), .init(code: 26, name: "7", retro: "num7"), .init(code: 28, name: "8", retro: "num8"), .init(code: 25, name: "9", retro: "num9"), .init(code: 29, name: "0", retro: "num0"),
        .init(code: 122, name: "F1", retro: "f1"), .init(code: 120, name: "F2", retro: "f2"), .init(code: 99, name: "F3", retro: "f3"), .init(code: 118, name: "F4", retro: "f4"), .init(code: 96, name: "F5", retro: "f5"), .init(code: 97, name: "F6", retro: "f6"), .init(code: 98, name: "F7", retro: "f7"), .init(code: 100, name: "F8", retro: "f8"), .init(code: 101, name: "F9", retro: "f9"), .init(code: 109, name: "F10", retro: "f10"), .init(code: 103, name: "F11", retro: "f11"), .init(code: 111, name: "F12", retro: "f12"), .init(code: 51, name: "Backspace", retro: "backspace")
    ]
}
extension DeckAction {
    var title: String {
        switch self { case .up: return "向上"; case .down: return "向下"; case .left: return "向左"; case .right: return "向右"; case .confirm: return "确认 / 启动"; case .back: return "返回"; case .favorite: return "收藏"; case .previousPlatform: return "上一平台 / 设置页"; case .nextPlatform: return "下一平台 / 设置页"; case .settings: return "设置"; case .importGames: return "详情 / 导入" }
    }
}
struct GameBind: Codable, Equatable {
    var key: Int = -1
    var button: Int = -1 // -1 inherits RetroArch; -2 explicitly unbound
}
struct InputSettings: Codable, Equatable {
    var keys: [String: Int] = ["up":126,"down":125,"left":123,"right":124,"confirm":36,"back":53,"favorite":8,"previousPlatform":12,"nextPlatform":14,"settings":3,"importGames":2]
    var buttons: [String: String] = ["confirm":"a","back":"b","favorite":"x","importGames":"y","previousPlatform":"l","nextPlatform":"r","settings":"menu"]
    var deadzone: Double = 0.55
    var repeatDelay: Double = 0.38
    var repeatInterval: Double = 0.11
    var leftStick: Bool = true
    var applyGameBindings = false
    var gameBinds: [String: GameBind] = [:]
    var playerIndex = 0
    var turboEnabled = false
    var turboMode = 3
    var turboTrigger = 0
    var turboTarget = 0
    var turboPeriod = 6
    // Optional fields decode the previous advanced settings without losing the library.
    var simpleTurboButtons: [Int]?
    var simpleComboL2: Int?
    var simpleComboR2: Int?
    static let simpleButtons: [(String,Int)] = [("A",8),("B",0),("X",9),("Y",1),("L1",10),("R1",11)]
    static let simpleCombos: [(String,Int)] = [("关闭",0),("A+B",257),("A+X",768),("B+Y",3),("X+Y",514),("A+B+X",769),("A+B+X+Y",771)]
    var turboMask: Int { (simpleTurboButtons ?? []).reduce(0) { $0 | (1 << $1) } }
    var hasInputAssist: Bool { turboMask != 0 || (simpleComboL2 ?? 0) != 0 || (simpleComboR2 ?? 0) != 0 }
    func simplified() -> InputSettings {
        var result = InputSettings()
        result.simpleTurboButtons = simpleTurboButtons ?? (turboEnabled && Self.simpleButtons.contains(where: { $0.1 == turboTarget }) ? [turboTarget] : [])
        result.simpleComboL2 = simpleComboL2 ?? 0
        result.simpleComboR2 = simpleComboR2 ?? 0
        return result
    }
    static let padButtons: [(String,String)] = [("none","未绑定"),("a","A / ×"),("b","B / ○"),("x","X / □"),("y","Y / △"),("l","L1"),("r","R1"),("lt","L2"),("rt","R2"),("menu","Menu / Start"),("options","Options / Select")]
    static let retroButtons: [(String,Int)] = [("B",0),("Y",1),("Select",2),("Start",3),("↑",4),("↓",5),("←",6),("→",7),("A",8),("X",9),("L",10),("R",11),("L2",12),("R2",13),("L3",14),("R3",15)]
    static let gameControls = ["up","down","left","right","a","b","x","y","l","r","l2","r2","select","start"]
    static let defaultGameKeys: [String:Int] = ["up":126,"down":125,"left":123,"right":124,"a":7,"b":6,"x":1,"y":0,"l":12,"r":13,"select":49,"start":36]
    func validated() throws -> InputSettings {
        guard (0.15...0.9).contains(deadzone), (0.15...0.8).contains(repeatDelay), (0.04...0.3).contains(repeatInterval), (0...7).contains(playerIndex), [0,1,2,3].contains(turboMode), (0...15).contains(turboTrigger), (0...15).contains(turboTarget), [2,3,4,6,12].contains(turboPeriod) else { throw FeatureError.invalid("输入设置数值无效") }
        if let values = simpleTurboButtons { guard Set(values).count == values.count && values.allSatisfy({ value in Self.simpleButtons.contains { $0.1 == value } }) else { throw FeatureError.invalid("连发按键无效") } }
        for mask in [simpleComboL2, simpleComboR2].compactMap({ $0 }) { guard Self.simpleCombos.contains(where: { $0.1 == mask }) else { throw FeatureError.invalid("组合键无效") } }
        let allowedKeys = Set(DeckKey.all.map(\.code))
        for value in keys.values where !allowedKeys.contains(value) { throw FeatureError.invalid("键盘按键无效") }
        let assigned = keys.values.filter { $0 >= 0 }
        guard Set(assigned).count == assigned.count else { throw FeatureError.invalid("前端键盘绑定重复，请为每个操作选择不同按键") }
        let assignedButtons = buttons.values.filter { $0 != "none" }
        guard assignedButtons.allSatisfy({ value in Self.padButtons.contains { $0.0 == value } }), Set(assignedButtons).count == assignedButtons.count else { throw FeatureError.invalid("前端手柄绑定无效或重复") }
        for bind in gameBinds.values { guard allowedKeys.contains(bind.key), (-2...63).contains(bind.button) else { throw FeatureError.invalid("游戏按键绑定无效") } }
        return self
    }
    func action(keyCode: Int) -> DeckAction? { DeckAction.allCases.first { keys[$0.rawValue] == keyCode && keyCode >= 0 } }
    func actions(buttons pressed: Set<String>) -> Set<DeckAction> { Set(DeckAction.allCases.filter { pressed.contains(buttons[$0.rawValue] ?? "none") }) }
    func retroArchOverrides() throws -> String? {
        _ = try validated()
        guard simplified().hasInputAssist else { return nil }
        return "# SnkwzDeck input assist\nconfig_save_on_exit = \"false\"\ninput_turbo_enable = \"false\"\nrun_ahead_enabled = \"false\"\nrun_ahead_secondary_instance = \"false\"\npreemptive_frames_enable = \"false\"\n"
    }

}
struct RomVisibility: Codable, Equatable {
    var showMain = true
    var showClones = true
    func includes(_ game: Game, index: RomCloneIndex) -> Bool { index.isClone(game) ? showClones : showMain }
}
struct RomCloneIndex {
    var parents: [String:String] = [:]
    init(text: String) {
        for line in text.split(separator: "\n") {
            let fields = line.split(separator: "\t", omittingEmptySubsequences: false)
            if fields.count >= 3 {
                let platform = String(fields[1])
                let scope = ["FBNeo","CPS1","CPS2","CPS3","Neo Geo"].contains(platform) ? "FBNeo" : platform
                parents[scope + ":" + fields[0].lowercased()] = fields[2].lowercased()
            }
        }
    }
    static func load() -> RomCloneIndex { (try? String(contentsOf: Assets.url("arcade-clones", "tsv"), encoding: .utf8)).map(RomCloneIndex.init(text:)) ?? RomCloneIndex(text: "") }
    func isClone(_ game: Game) -> Bool {
        guard ChineseNames.scope(game.platform) == "ARCADE" else { return false }
        let name = URL(fileURLWithPath: game.path).deletingPathExtension().lastPathComponent.lowercased()
        let scopes = game.platform == "MAME" ? ["MAME"] : (game.platform == "街机" ? ["FBNeo","MAME"] : ["FBNeo"])
        let known = scopes.compactMap { parents[$0 + ":" + name] }
        // Conflicting generic arcade entries remain visible as main/unknown.
        return !known.isEmpty && known.allSatisfy { !$0.isEmpty && $0 != name }
    }
}

struct InputAssistLaunch {
    let core: String
    let directory: URL
    let environment: [String:String]
    static func prepare(config: LaunchConfig, settings: InputSettings, directory: URL) throws -> InputAssistLaunch? {
        let simple = try settings.validated().simplified()
        guard LaunchPolicy.isRetroArch(config), simple.hasInputAssist else { return nil }
        let folder = directory.appendingPathComponent("input-" + UUID().uuidString)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        do {
            let wrapper = folder.appendingPathComponent(URL(fileURLWithPath: config.core).lastPathComponent)
            try FileManager.default.copyItem(at: Assets.url("deck-input", "dylib"), to: wrapper)
            return InputAssistLaunch(core: wrapper.path, directory: folder, environment: ["SNKWZ_DECK_CORE":config.core, "SNKWZ_DECK_TURBO":String(simple.turboMask), "SNKWZ_DECK_L2":String(simple.simpleComboL2 ?? 0), "SNKWZ_DECK_R2":String(simple.simpleComboR2 ?? 0)])
        } catch { try? FileManager.default.removeItem(at: folder); throw error }
    }
}
