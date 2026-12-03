// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "SNKWZGameRecorder",
    platforms: [.macOS(.v14)],
    targets: [
        .target(name: "RecorderCore", path: "src/Core"),
        .target(name: "VoiceDSP", path: "src/VoiceDSP", exclude: ["vendor/COPYING", "vendor/AUTHORS"],
                publicHeadersPath: "include", cSettings: [.headerSearchPath("vendor/include"), .headerSearchPath("vendor/src")]),
        .executableTarget(name: "SNKWZGameRecorder", dependencies: ["RecorderCore", "VoiceDSP"], path: "src/App"),
        .testTarget(name: "RecorderCoreTests", dependencies: ["RecorderCore"], path: "tests/RecorderCoreTests")
    ]
)
