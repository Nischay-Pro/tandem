// swift-tools-version:5.9
import PackageDescription

let package = Package(
    name: "TandemWidgetViews",
    platforms: [.iOS(.v17)],
    products: [.library(name: "TandemWidgetViews", targets: ["TandemWidgetViews"])],
    targets: [
        .target(name: "TandemWidgetViews"),
        .testTarget(name: "WidgetPreviewTests", dependencies: ["TandemWidgetViews"]),
    ],
    swiftLanguageVersions: [.v5]
)
