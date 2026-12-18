// swift-tools-version: 5.9
import PackageDescription
let package = Package(
  name: "_shared",
  platforms: [
    .iOS("15.0")
  ],
  products: [
    .library(
      name: "_shared",
      type: .none,
      targets: ["_shared"]
    )
  ],
  dependencies: [
    .package(
      url: "https://github.com/getsentry/sentry-cocoa.git",
      exact: "9.35.0"
    )
  ],
  targets: [
    .target(
      name: "_shared",
      dependencies: [
        .product(
          name: "Sentry",
          package: "sentry-cocoa",
          condition: .when(platforms: [.iOS])
        )
      ]
    )
  ]
)
