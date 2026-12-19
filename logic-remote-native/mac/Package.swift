// swift-tools-version:5.9
import PackageDescription

let package = Package(
    name: "LogicRemote",
    platforms: [.macOS(.v13)],
    targets: [
        .executableTarget(name: "LogicRemote", path: "Sources/LogicRemote")
    ]
)
