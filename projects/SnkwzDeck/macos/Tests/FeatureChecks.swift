import Foundation
import AppKit
import CSQLite
extension Bundle { static var module: Bundle { Bundle(path: CommandLine.arguments[1])! } }
@main struct FeatureChecks {
    static var count = 0
    static func check(_ condition: @autoclosure () -> Bool, _ label: String) {
        count += 1
        guard condition() else { fatalError("FAIL: " + label) }
    }
    static func rejects(_ label: String, _ work: () throws -> Void) {
        count += 1
        do { try work(); fatalError("FAIL: expected rejection: " + label) } catch { }
    }
    @MainActor static func main() async throws {
        let root = URL(fileURLWithPath: CommandLine.arguments[2])
        let library = root.appendingPathComponent("roms")
        let fc = library.appendingPathComponent("FC")
        let ps1 = library.appendingPathComponent("PS1")
        let names = try ChineseNames()
        check(Platform.all.count == 44, "platform catalog")
        check(Platform.detect(fc.appendingPathComponent("中文.nes")) == "FC", "unique platform")
        check(Platform.detect(root.appendingPathComponent("game.iso")) == "待分类", "ambiguous optical format")
        check(Platform.detect(root.appendingPathComponent("PSP/game.iso")) == "PSP", "folder hint")
        check(Platform.detect(root.appendingPathComponent("readme.txt")) == nil, "non ROM")
        let translated = try names.apply([Game(path: fc.appendingPathComponent("10-Yard Fight (Japan) (En).nes").path, title: "10-Yard Fight (Japan) (En)", platform: "FC"), Game(path: root.appendingPathComponent("1941.zip").path, title: "1941", platform: "CPS1")])
        check(translated[0].chineseTitle == "十码大战", "exact console Chinese name")
        check(translated[1].chineseTitle?.contains("反击战") == true, "arcade identifier Chinese name")
        check(translated[0].title == "10-Yard Fight (Japan) (En)", "ROM identity preserved")
        check(translated[0].displayTitle("zh") == "十码大战", "Chinese display")
        check(translated[0].displayTitle("original") == translated[0].title, "original display")
        check(translated[0].displayTitle("en").contains("10-Yard"), "English display")
        check(ChineseNames.key(" ＡＢＣ　 Name  ") == "abc name", "NFKC whitespace")
        check(ChineseNames.base("Game (Japan) (Rev 1)") == "Game", "region stripping")
        check(ChineseNames.base("Game (Special Edition)") == "Game (Special Edition)", "significant suffix preserved")
        let unknown = try names.match(Game(path: fc.appendingPathComponent("10-Yard Fight invented.nes").path, title: "10-Yard Fight invented", platform: "FC"))
        check(unknown == nil, "no fuzzy name lookup")
        let conflicts = try ChineseNames(url: root.appendingPathComponent("conflicts.sqlite"))
        let collision = try conflicts.match(Game(path: fc.appendingPathComponent("Collision (Japan).nes").path, title: "Collision (Japan)", platform: "FC"))
        check(collision == nil, "conflicting exact name does not fall through to alias")
        let rom = "/游戏/hello world;$(echo).nes"
        check(Scanner.arguments(LaunchConfig(core: "/cores/my core.dylib"), rom: rom) == ["-L", "/cores/my core.dylib", rom], "RetroArch safe paths")
        check(Scanner.arguments(LaunchConfig(arguments: "--fullscreen\n{rom}"), rom: rom) == ["--fullscreen", rom], "standalone arguments")
        let scanned = try Scanner.scan(library, platform: nil)
        check(scanned.count == 5, "scan ROMs excluding cue companion")
        check(scanned.first { $0.title == "Disc" }?.cover?.hasSuffix("Disc.png") == true, "same-name cover")
        check(scanned.first { $0.title == "Pegasus" }?.metadataTitle == "天马游戏", "Pegasus continuation metadata")
        check(scanned.first { $0.title == "Pegasus" }?.cover?.hasSuffix("pegasus-cover.png") == true, "Pegasus boxfront role priority")
        check(scanned.first { $0.title == "XML" }?.metadataTitle == "ES 游戏", "gamelist title")
        check(scanned.first { $0.title == "XML" }?.cover?.hasSuffix("xml-cover.png") == true, "gamelist image")
        let external = try MediaIndex(root: root.appendingPathComponent("covers"))
        let scoped = external.apply([Game(path: fc.appendingPathComponent("Common.nes").path, title: "Common", platform: "FC"), Game(path: ps1.appendingPathComponent("Common.cue").path, title: "Common", platform: "PS1")])
        check(scoped[0].cover?.contains("covers/FC") == true, "cover platform isolation FC")
        check(scoped[1].cover?.contains("covers/PS1") == true, "cover platform isolation PS1")
        let duplicates = external.apply([Game(path: fc.appendingPathComponent("Duplicate.nes").path, title: "Duplicate", platform: "FC")])
        check(duplicates[0].cover == nil, "ambiguous cover rejected")
        check(MediaIndex.safe("../../outside.png", relativeTo: fc.appendingPathComponent("metadata.txt"), root: library) == nil, "metadata traversal rejected")
        var custom = scoped[0]; custom.manualCover = "/custom/manual.png"
        check(custom.coverPath == "/custom/manual.png", "manual cover wins")
        let old = Data("{\"games\":[{\"path\":\"/rom/game.nes\",\"title\":\"Game\",\"platform\":\"FC\",\"favorite\":true}],\"roots\":[],\"configurations\":{}}".utf8)
        let migrated = try JSONDecoder().decode(LibraryData.self, from: old)
        check(migrated.games[0].favorite && migrated.games[0].chineseTitle == nil, "0.1.0 migration")
        let roundtrip = try JSONDecoder().decode(LibraryData.self, from: JSONEncoder().encode(LibraryData(games: [custom])))
        check(roundtrip.games[0].manualCover == "/custom/manual.png", "manual cover persistence")
        check(NavigationPolicy.move(index: 3, count: 10, columns: 4, action: .right) == 3, "no row wrapping right")
        check(NavigationPolicy.move(index: 4, count: 10, columns: 4, action: .left) == 4, "no row wrapping left")
        check(NavigationPolicy.move(index: 7, count: 10, columns: 4, action: .down) == 9, "incomplete last row")
        check(NavigationPolicy.move(index: 1, count: 10, columns: 4, action: .up) == 1, "first row")
        check(NavigationPolicy.move(index: 9, count: 10, columns: 4, action: .down) == 9, "last row")
        check(NavigationPolicy.move(index: 0, count: 0, columns: 0, action: .down) == 0, "empty library")
        var repeaters = InputRepeater()
        check(repeaters.poll([.down, .confirm], time: 0) == [.down, .confirm], "press edge")
        check(repeaters.poll([.down, .confirm], time: 0.2).isEmpty, "initial repeat delay")
        check(repeaters.poll([.down, .confirm], time: 0.4) == [.down], "held confirm never repeats")
        check(repeaters.poll([.down], time: 0.45).isEmpty, "repeat rate limit")
        _ = repeaters.poll([], time: 0.5)
        check(repeaters.poll([.confirm], time: 0.6) == [.confirm], "release rearms")
        let destination = root.appendingPathComponent("installed-themes")
        let es = try ThemeImporter().convert(root.appendingPathComponent("es"), destination: destination)
        check(es.bg == "102030", "ES static background")
        check(es.focus == "80FF0000", "ES RGBA alpha conversion")
        check(es.text == "F0F0F0", "ES variable include")
        check(es.background?.hasPrefix(destination.path) == true, "theme resource copied locally")
        check(FileManager.default.fileExists(atPath: es.background ?? ""), "installed background exists")
        check(es.report.contains("循环"), "cyclic include bounded")
        let zip = try ThemeImporter().convert(root.appendingPathComponent("es.zip"), destination: destination)
        check(zip.bg == es.bg && zip.focus == es.focus, "ZIP matches directory import")
        let pegasus = try ThemeImporter().convert(root.appendingPathComponent("pegasus-theme"), destination: destination)
        check(pegasus.name == "天马测试", "Pegasus cfg name")
        check(pegasus.bg == "121212" && pegasus.accent == "00AAFF", "Pegasus static palette")
        let fontTheme = try ThemeImporter().convert(root.appendingPathComponent("font-theme/theme.json"), destination: destination)
        check(fontTheme.font != nil && fontTheme.fontName != nil, "custom font installed and registered")
        check(fontTheme.background != nil, "native background installed")
        check(fontTheme.storage?.hasPrefix(destination.path) == true, "theme ownership stored")
        let native = try ThemeImporter().convert(root.appendingPathComponent("native/theme.json"), destination: destination)
        check(native.name == "Native" && native.columns == 5 && native.bg == "112233", "partial JSON theme")
        rejects("unsafe include") { _ = try ThemeImporter().convert(root.appendingPathComponent("unsafe"), destination: destination) }
        rejects("DTD theme") { _ = try ThemeImporter().convert(root.appendingPathComponent("dtd"), destination: destination) }
        rejects("ZIP path traversal") { _ = try ThemeSource(root.appendingPathComponent("unsafe.zip")) }
        rejects("ZIP wildcard path") { _ = try ThemeSource(root.appendingPathComponent("wildcard.zip")) }
        rejects("theme resource cap") { _ = try ThemeImporter().convert(root.appendingPathComponent("oversize"), destination: destination) }
        rejects("dynamic-only QML") { _ = try ThemeImporter().convert(root.appendingPathComponent("dynamic"), destination: destination) }
        rejects("theme scale bound") { var theme = DeckTheme(scale: 10); try theme.validate() }
        let decodedTheme = try JSONDecoder().decode(DeckTheme.self, from: JSONEncoder().encode(es))
        check(decodedTheme == es, "theme persistence")
        let appearance = Appearance(theme: es, importedThemes: [es, pegasus])
        let decodedAppearance = try JSONDecoder().decode(Appearance.self, from: JSONEncoder().encode(appearance))
        check(decodedAppearance.theme == es && decodedAppearance.importedThemes.count == 2, "settings persistence")
        let thumbnail = await ThumbnailCache.shared.load(root.appendingPathComponent("large.png").path, pixels: 320)
        check(thumbnail?.width == 320 && thumbnail?.height == 160, "background thumbnail downsampling")
        let broken = await ThumbnailCache.shared.load(root.appendingPathComponent("broken.png").path)
        check(broken == nil, "invalid cover fallback")

        let sandbox = root.appendingPathComponent("isolated-app-data")
        let store = Library(directory: sandbox, loadNames: false)
        store.scan(library, platform: nil)
        while store.scanning { try await Task.sleep(nanoseconds: 10_000_000) }
        let importedCount = store.data.games.count
        check(importedCount == 5, "store imports game library")
        await MainActor.run {
            store.data.games[0].favorite = true
            store.data.games[0].manualCover = "/manual/cover.png"
            store.save()
            store.scan(library, platform: nil)
        }
        while store.scanning { try await Task.sleep(nanoseconds: 10_000_000) }
        let rescanned = store.data
        check(rescanned.games.count == 5, "duplicate import deduplicates")
        check(rescanned.games[0].favorite && rescanned.games[0].manualCover == "/manual/cover.png", "rescan preserves favorites and custom covers")
        let relaunched = Library(directory: sandbox, loadNames: false)
        let reloadedCount = relaunched.data.games.count
        check(reloadedCount == 5, "game library reload")
        await MainActor.run { store.appearance.language = "en"; store.appearance.theme = es; store.saveAppearance() }
        let restored = Library(directory: sandbox, loadNames: false)
        let restoredTheme = restored.appearance.theme
        check(restoredTheme == es, "appearance reload")
        let corrupt = root.appendingPathComponent("corrupt-app-data")
        try FileManager.default.createDirectory(at: corrupt, withIntermediateDirectories: true)
        let original = Data("invalid-existing-library".utf8)
        try original.write(to: corrupt.appendingPathComponent("library.json"))
        let brokenStore = Library(directory: corrupt, loadNames: false)
        brokenStore.save()
        let preserved = try Data(contentsOf: corrupt.appendingPathComponent("library.json"))
        check(preserved == original, "corrupt existing library is never overwritten")

        let core = root.appendingPathComponent("valid_libretro.dylib")
        try Data().write(to: core)
        let validConfig = LaunchConfig(executable: "/usr/bin/true", core: core.path)
        _ = try store.saveConfiguration(platform: "街机", config: validConfig)
        let configReload = Library(directory: sandbox, loadNames: false)
        check(configReload.data.configurations["街机"] == validConfig, "emulator config persists across reopen")
        rejects("core directory must not save") { _ = try store.saveConfiguration(platform: "街机", config: LaunchConfig(executable: "/usr/bin/true", core: root.path)) }
        check(store.data.configurations["街机"] == validConfig, "invalid core preserves previous config")
        let persistedConfig = Library(directory: sandbox, loadNames: false)
        check(persistedConfig.data.configurations["街机"] == validConfig, "rejected config never reaches disk")
        rejects("missing emulator") { _ = try LaunchConfig(executable: "/missing/emulator", core: core.path).validated() }
        rejects("empty emulator") { _ = try LaunchConfig().validated() }
        rejects("Android so core") { _ = try LaunchConfig(executable: "/usr/bin/true", core: root.appendingPathComponent("broken.png").path).validated() }
        rejects("corrupt library reports config save failure") { _ = try brokenStore.saveConfiguration(platform: "FC", config: validConfig) }
        let unwritable = root.appendingPathComponent("not-a-directory")
        try Data("file".utf8).write(to: unwritable)
        let failureStore = Library(directory: unwritable, loadNames: false)
        rejects("write failure is reported") { _ = try failureStore.saveConfiguration(platform: "FC", config: validConfig) }
        check(failureStore.data.configurations["FC"] == nil, "failed write rolls back in-memory config")

        let files = ["mame_libretro.dylib", "mame2000_libretro.dylib", "mame2003_plus_libretro.dylib", "fbneo_libretro.dylib", "snes9x_libretro.dylib", "ppsspp_libretro.dylib", "mednafen_psx_hw_libretro.dylib", "libswiftCore.dylib", "mame_libretro.so"].map { root.appendingPathComponent($0) }
        check(CoreCatalog.platforms.count == 44, "all platforms have core presets")
        check(Set(CoreCatalog.filter(files, platform: "MAME").map(\.lastPathComponent)) == Set(["mame_libretro.dylib", "mame2000_libretro.dylib", "mame2003_plus_libretro.dylib"]), "MAME hides unrelated console and FBNeo cores")
        check(CoreCatalog.filter(files, platform: "PSP").map(\.lastPathComponent) == ["ppsspp_libretro.dylib"], "PSP core filter")
        check(CoreCatalog.filter(files, platform: "SFC").map(\.lastPathComponent) == ["snes9x_libretro.dylib"], "SFC core filter")
        check(CoreCatalog.filter(files, platform: "PS1").map(\.lastPathComponent) == ["mednafen_psx_hw_libretro.dylib"], "macOS PS1 hardware variant")
        check(CoreCatalog.filter(files, platform: "FC").isEmpty, "no matching installed core leaves empty list")
        check(CoreCatalog.filter(files, platform: "MAME", showAll: true).count == 8, "custom mode shows dylibs only")
        check(!CoreCatalog.matches(root.appendingPathComponent("not_mame_libretro.dylib"), platform: "MAME"), "MAME matching is exact, not substring")
        check(CoreCatalog.filter([], platform: "MAME").isEmpty, "empty core directory")

        let fbCore = root.appendingPathComponent("fbneo_libretro.dylib")
        let mameCore = root.appendingPathComponent("mame2000_libretro.dylib")
        let nesCore = root.appendingPathComponent("fceumm_libretro.dylib")
        for core in [fbCore, mameCore, nesCore] { try Data().write(to: core) }
        let fbConfig = LaunchConfig(executable: "/usr/bin/true", core: fbCore.path)
        let mameConfig = LaunchConfig(executable: "/usr/bin/true", core: mameCore.path)
        let arcadeGame = Game(path: root.appendingPathComponent("Arcade/FBNEO ACT HOT/captcomm.zip").path, title: "captcomm", platform: "街机")
        let resolved = try LaunchPolicy.resolve(arcadeGame, configurations: ["街机": LaunchConfig(executable: "/usr/bin/true", core: root.path), "FBNeo": fbConfig, "MAME": mameConfig])
        check(resolved.platform == "FBNeo" && resolved.config == fbConfig, "generic arcade with invalid directory uses explicit FBNeo folder profile")
        check(LaunchPolicy.folderHint(arcadeGame.path) == "FBNeo", "FBNEO named ROM directory")
        check(LaunchPolicy.folderHint("/games/MAME 2003/game.zip") == "MAME", "MAME named ROM directory")
        let explicitMAME = try LaunchPolicy.resolve(Game(path: arcadeGame.path, title: "Game", platform: "MAME"), configurations: ["MAME": mameConfig, "FBNeo": fbConfig])
        check(explicitMAME.platform == "MAME", "explicit MAME classification never silently changes emulator")
        rejects("console wrong core blocked") { _ = try LaunchPolicy.resolve(Game(path: "/game.nes", title: "Game", platform: "FC"), configurations: ["FC": fbConfig]) }
        rejects("no unrelated console fallback") { _ = try LaunchPolicy.resolve(Game(path: "/game.nes", title: "Game", platform: "FC"), configurations: ["FBNeo": fbConfig]) }
        rejects("ambiguous arcade profiles require choice") { _ = try LaunchPolicy.resolve(Game(path: "/games/game.zip", title: "Game", platform: "街机"), configurations: ["FBNeo": fbConfig, "MAME": mameConfig]) }
        check(LaunchPolicy.failure(log: "[ERROR] [Core] Failed to load content.", status: 0) != nil, "RetroArch exit zero with core error is failure")
        check(LaunchPolicy.failure(log: "ERROR: required files are missing, the game cannot be run.", status: 11, signaled: true)?.contains("ROM 集合") == true, "ROM-set failure explained before crash signal")
        check(LaunchPolicy.failure(log: "dlopen incompatible architecture", status: 1)?.contains("架构") == true, "architecture error explained")
        check(LaunchPolicy.failure(log: "[INFO] Driver successfully started", status: 0) == nil, "successful emulator run is not error")
        check(LaunchPolicy.failure(log: "", status: 11, signaled: true)?.contains("信号") == true, "uncaught signal recorded")
        let home = root.appendingPathComponent("fake-home")
        let configFile = home.appendingPathComponent("Library/Application Support/RetroArch/config/retroarch.cfg")
        try FileManager.default.createDirectory(at: configFile.deletingLastPathComponent(), withIntermediateDirectories: true)
        try Data().write(to: configFile)
        check(LaunchPolicy.retroArchConfiguration(home: home) == configFile, "macOS RetroArch config discovery")
        let retroConfig = LaunchConfig(executable: "/Applications/RetroArch.app/Contents/MacOS/RetroArch", core: fbCore.path)
        check(LaunchPolicy.arguments(retroConfig, rom: rom, retroarchConfiguration: configFile) == ["--verbose", "--config", configFile.path, "-L", fbCore.path, rom], "actual RetroArch CLI gets config and separate safe paths")
        let newROM = fc.appendingPathComponent("New.nes")
        try Data().write(to: newROM)
        var originalGames = store.data.games
        originalGames[0].favorite = true; originalGames[0].manualCover = "/custom.png"
        originalGames[0].platform = "GBA"
        let missingGame = Game(path: fc.appendingPathComponent("Gone.nes").path, title: "Gone", platform: "FC", favorite: true)
        let refreshed = try LibraryRefresh.collect(existing: originalGames + [missingGame], roots: [library.path], coverRoots: [])
        check(refreshed.games.count == 7, "refresh adds new ROM and retains missing record")
        check(refreshed.games.first(where: { $0.id == originalGames[0].id })?.favorite == true && refreshed.games.first(where: { $0.id == originalGames[0].id })?.manualCover == "/custom.png", "refresh preserves favorites and manual cover")
        check(refreshed.games.first(where: { $0.id == originalGames[0].id })?.platform == "GBA", "refresh does not overwrite manual platform")
        check(refreshed.games.first(where: { $0.id == missingGame.id })?.missing == true, "refresh marks missing ROM")
        rejects("unavailable roots do not replace library") { _ = try LibraryRefresh.collect(existing: originalGames, roots: [root.appendingPathComponent("missing-directory").path], coverRoots: []) }
        store.refreshLibrary()
        while store.scanning { try await Task.sleep(nanoseconds: 10_000_000) }
        check(store.data.games.contains(where: { $0.id == newROM.standardizedFileURL.path }), "refresh button persists newly scanned game")
        let refreshReload = Library(directory: sandbox, loadNames: false)
        check(refreshReload.data.games.count == store.data.games.count, "refresh persisted library reload")

        check(LaunchPolicy.failure(log: "[INFO] BIOS directory: /bios\n[WARN] optional artwork not found\n[INFO] Driver successfully started", status: 0) == nil, "BIOS path plus unrelated missing file is not failure")
        check(LaunchPolicy.failure(log: "[libretro ERROR] required BIOS not found", status: 0)?.contains("BIOS 缺失") == true, "actual required BIOS failure detected")

        var inputConfig = InputSettings()
        let defaultOverrides = try inputConfig.retroArchOverrides()
        check(defaultOverrides == nil, "default input preserves RetroArch configuration")
        check(inputConfig.action(keyCode: 36) == .confirm && inputConfig.action(keyCode: 55) == nil, "frontend keyboard dispatch uses configured binding")
        inputConfig.keys["confirm"] = 38
        check(inputConfig.action(keyCode: 38) == .confirm && inputConfig.action(keyCode: 36) == nil, "remapped confirm replaces old key")
        inputConfig.buttons["confirm"] = "rt"
        check(inputConfig.actions(buttons: ["rt"]) == [.confirm] && inputConfig.actions(buttons: ["a"]).isEmpty, "controller remapping replaces original button")
        var invalidInput = inputConfig; invalidInput.keys["back"] = 38
        rejects("duplicate navigation keys rejected") { _ = try invalidInput.validated() }
        invalidInput = inputConfig; invalidInput.buttons["back"] = "rt"
        rejects("duplicate navigation controller bindings rejected") { _ = try invalidInput.validated() }
        invalidInput = inputConfig; invalidInput.deadzone = 2
        rejects("invalid deadzone rejected") { _ = try invalidInput.validated() }
        inputConfig.turboEnabled = true; inputConfig.turboTrigger = 12; inputConfig.turboTarget = 0
        let migratedInput = inputConfig.simplified()
        check(migratedInput.simpleTurboButtons == [0] && migratedInput.simpleComboL2 == 0, "legacy turbo target migrates to simple switch")
        check(migratedInput.keys == InputSettings().keys && migratedInput.buttons == InputSettings().buttons, "removed navigation mappings return to fixed defaults")
        inputConfig.applyGameBindings = true; inputConfig.gameBinds["a"] = GameBind(key: 38, button: 7)
        check(!inputConfig.simplified().applyGameBindings && inputConfig.simplified().gameBinds.isEmpty, "removed advanced game bindings no longer remain active")
        let turboOverrides = try inputConfig.retroArchOverrides()!
        check(turboOverrides.contains("config_save_on_exit = \"false\"") && turboOverrides.contains("input_turbo_enable = \"false\"") && !turboOverrides.contains("input_player1_a"), "adapter config avoids double turbo and preserves original game bindings")
        check(turboOverrides.contains("run_ahead_enabled = \"false\"") && turboOverrides.contains("run_ahead_secondary_instance = \"false\""), "input assistance disables incompatible speculative secondary core sessions")
        var simple = inputConfig.simplified()
        simple.simpleTurboButtons = [0,8]; simple.simpleComboL2 = 257; simple.simpleComboR2 = 514
        check(simple.turboMask == 257 && simple.hasInputAssist, "several buttons can autofire independently")
        try store.saveInputSettings(simple)
        let inputReload = Library(directory: sandbox, loadNames: false)
        check(inputReload.inputSettings == simple, "simple switches and combos persist and reload")
        var noAssist = simple; noAssist.simpleTurboButtons = []; noAssist.simpleComboL2 = 0; noAssist.simpleComboR2 = 0
        let noOverrides = try noAssist.retroArchOverrides()
        check(!noAssist.hasInputAssist && noOverrides == nil, "all switches off uses original core without overrides")
        let noPlan = try InputAssistLaunch.prepare(config: retroConfig, settings: noAssist, directory: sandbox)
        check(noPlan == nil, "disabled assistance does not copy adapter")
        let plan = try InputAssistLaunch.prepare(config: retroConfig, settings: simple, directory: sandbox)!
        check(FileManager.default.fileExists(atPath: plan.core) && URL(fileURLWithPath: plan.core).lastPathComponent == URL(fileURLWithPath: retroConfig.core).lastPathComponent, "adapter keeps selected core identity without replacing its file")
        check(plan.environment["SNKWZ_DECK_CORE"] == retroConfig.core && plan.environment["SNKWZ_DECK_TURBO"] == "257" && plan.environment["SNKWZ_DECK_L2"] == "257", "actual core and assist masks passed in environment")
        try FileManager.default.removeItem(at: plan.directory)
        invalidInput = simple; invalidInput.simpleTurboButtons = [4]
        rejects("direction autofire not accepted by simple UI") { _ = try invalidInput.validated() }
        invalidInput = simple; invalidInput.simpleComboL2 = 4096
        rejects("unknown combination cannot be saved") { _ = try invalidInput.validated() }
        store.romVisibility = RomVisibility(showMain: true, showClones: false); store.saveRomVisibility()
        check(Library(directory: sandbox, loadNames: false).romVisibility == store.romVisibility, "ROM display switches persist")
        let cloneIndex = RomCloneIndex(text: "captcomm\tFBNeo\t\ncaptcommj\tFBNeo\tcaptcomm\nclone\tMAME\tparent\n")
        let parentROM = Game(path: "/games/captcomm.zip", title: "Parent", platform: "CPS1")
        let cloneROM = Game(path: "/games/CAPTCOMMJ.zip", title: "Clone", platform: "街机")
        check(!cloneIndex.isClone(parentROM) && cloneIndex.isClone(cloneROM), "clone index uses exact filename and arcade platform scope")
        check(!cloneIndex.isClone(Game(path: "/games/captcommj.nes", title: "Console", platform: "FC")), "arcade clone names do not hide console games")
        check(RomVisibility(showMain: true, showClones: false).includes(parentROM, index: cloneIndex) && !RomVisibility(showMain: true, showClones: false).includes(cloneROM, index: cloneIndex), "main-only filter")
        check(!RomVisibility(showMain: false, showClones: true).includes(parentROM, index: cloneIndex) && RomVisibility(showMain: false, showClones: true).includes(cloneROM, index: cloneIndex), "clone-only filter")
        check(RomCloneIndex.load().isClone(cloneROM), "bundled Android clone catalog available on macOS")
        var customRepeat = InputRepeater()
        check(customRepeat.poll([.down], time: 0, delay: 0.2, interval: 0.05) == [.down] && customRepeat.poll([.down], time: 0.19, delay: 0.2, interval: 0.05).isEmpty && customRepeat.poll([.down], time: 0.21, delay: 0.2, interval: 0.05) == [.down], "configured navigation repeat delay honored")
        print("PASS: \(count) feature checks (names, covers, navigation, themes, migration, thumbnails)")
    }
}
