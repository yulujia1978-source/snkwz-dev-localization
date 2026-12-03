// swift-tools-version: 6.0
import PackageDescription
let package = Package(name: "SnkwzDeck", platforms: [.macOS(.v13)], products: [.executable(name: "SnkwzDeck", targets: ["SnkwzDeck"])], targets: [.systemLibrary(name: "CSQLite"), .executableTarget(name: "SnkwzDeck", dependencies: ["CSQLite"], resources: [.process("Resources")], swiftSettings: [.swiftLanguageMode(.v5)]), .testTarget(name: "SnkwzDeckTests", dependencies: ["SnkwzDeck"])])
