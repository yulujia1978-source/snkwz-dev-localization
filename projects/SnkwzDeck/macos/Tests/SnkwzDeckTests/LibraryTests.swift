import XCTest
@testable import SnkwzDeck
final class LibraryTests: XCTestCase {
    func testClassification() {
        XCTAssertEqual(Platform.detect(URL(fileURLWithPath: "/roms/FC/马里奥.nes")), "FC")
        XCTAssertEqual(Platform.detect(URL(fileURLWithPath: "/roms/PSP/game.iso")), "PSP")
        XCTAssertEqual(Platform.detect(URL(fileURLWithPath: "/roms/game.iso")), "待分类")
        XCTAssertNil(Platform.detect(URL(fileURLWithPath: "/roms/readme.txt")))
        XCTAssertGreaterThan(Platform.all.count, 40)
    }
    func testArgumentsPreservePaths() {
        let rom = "/游戏/hello world;$(echo).nes"
        XCTAssertEqual(Scanner.arguments(LaunchConfig(executable: "", core: "/cores/my core.dylib", arguments: ""), rom: rom), ["-L", "/cores/my core.dylib", rom])
        XCTAssertEqual(Scanner.arguments(LaunchConfig(arguments: "--fullscreen\n{rom}"), rom: rom), ["--fullscreen", rom])
    }
    func testScanDiscTracksAndCover() throws {
        let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString).appendingPathComponent("PS1")
        try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: root.deletingLastPathComponent()) }
        for name in ["game.cue", "game.bin", "game.png", "readme.txt"] { try Data().write(to: root.appendingPathComponent(name)) }
        let games = try Scanner.scan(root, platform: nil)
        XCTAssertEqual(games.count, 1)
        XCTAssertEqual(games.first?.platform, "PS1")
        XCTAssertEqual(games.first?.cover, root.appendingPathComponent("game.png").path)
    }
}
