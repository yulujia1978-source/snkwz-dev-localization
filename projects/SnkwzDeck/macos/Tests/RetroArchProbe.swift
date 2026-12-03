import Foundation
extension Bundle { static var module: Bundle { Bundle(path: CommandLine.arguments[1])! } }
@main struct RetroArchProbe {
    @MainActor static func main() async throws {
        let data = try JSONDecoder().decode(LibraryData.self, from: Data(contentsOf: URL(fileURLWithPath: CommandLine.arguments[2])))
        guard let game = data.games.first(where: { URL(fileURLWithPath: $0.path).lastPathComponent == "captcomm.zip" }) else { throw FeatureError.invalid("No captcomm fixture") }
        let store = Library(directory: URL(fileURLWithPath: CommandLine.arguments[3]), loadNames: false)
        store.data = data
        store.inputSettings.simpleTurboButtons = [0,8]
        store.inputSettings.simpleComboL2 = 257
        store.inputSettings.simpleComboR2 = 514
        store.launch(game, retroarchConfiguration: URL(fileURLWithPath: CommandLine.arguments[4]))
        guard let process = store.processes.first, let record = store.launchLogs.first else { throw FeatureError.invalid(store.message) }
        defer {
            if process.isRunning { process.terminate() }
            let destination = URL(fileURLWithPath: CommandLine.arguments[5])
            try? FileManager.default.removeItem(at: destination)
            try? FileManager.default.copyItem(at: URL(fileURLWithPath: record.path), to: destination)
        }
        var loaded = false
        for _ in 0..<100 {
            try await Task.sleep(nanoseconds: 100_000_000)
            let text = LaunchPolicy.tail(URL(fileURLWithPath: record.path))
            if text.contains("Driver captcomm was successfully started") { loaded = true; break }
            if !process.isRunning { break }
        }
        guard LaunchPolicy.tail(URL(fileURLWithPath: record.path)).contains("--appendconfig") else { throw FeatureError.invalid("Input overrides missing from launch") }
        guard LaunchPolicy.tail(URL(fileURLWithPath: record.path)).contains("[Config] Appending config:") else { throw FeatureError.invalid("RetroArch did not read overrides") }
        guard LaunchPolicy.tail(URL(fileURLWithPath: record.path)).contains("[SnkwzDeck] Input adapter ready turbo=257 L2=257 R2=514") else { throw FeatureError.invalid("Input adapter did not initialize") }
        guard loaded else { throw FeatureError.invalid("Game failed to load: " + LaunchPolicy.tail(URL(fileURLWithPath: record.path))) }
        try await Task.sleep(nanoseconds: 2_000_000_000)
        guard process.isRunning else { throw FeatureError.invalid("Emulator exited immediately") }
        guard LaunchPolicy.failure(log: LaunchPolicy.tail(URL(fileURLWithPath: record.path)), status: 0) == nil else { throw FeatureError.invalid("Core reported errors while running") }
        print("PASS: frontend launch resolved \(game.platform) -> \(record.platform), FBNeo initialized captcomm with independent turbo switches and L2/R2 macros and stayed running")
        process.terminate()
        for _ in 0..<50 { if !store.emulatorRunning { break }; try await Task.sleep(nanoseconds: 100_000_000) }
        guard !store.emulatorRunning else { throw FeatureError.invalid("Child did not terminate") }
        let leftoverOverrides = try FileManager.default.contentsOfDirectory(atPath: URL(fileURLWithPath: record.path).deletingLastPathComponent().path).filter { $0.hasSuffix("-input.cfg") || $0.hasPrefix("input-") }
        guard leftoverOverrides.isEmpty else { throw FeatureError.invalid("Input override not cleaned up after exit") }
        let out = URL(fileURLWithPath: CommandLine.arguments[5])
        try? FileManager.default.removeItem(at: out)
        try FileManager.default.copyItem(at: URL(fileURLWithPath: record.path), to: out)
        guard store.launchLogs.first?.failure == nil || store.launchLogs.first?.failure?.contains("信号 15") == true else { throw FeatureError.invalid(store.launchLogs.first?.failure ?? "Failed") }
    }
}
