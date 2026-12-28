# AstroPlanner

An astronomy observing planner for Android and iOS, built with Kotlin Multiplatform.

The project is developed in stages: a clean, layered mobile architecture with shared Kotlin
ViewModels; automated build, test and delivery; and an agent-driven workflow for building,
reviewing and maintaining the app. See [`CLAUDE.md`](CLAUDE.md) for goals, architecture
principles, review policy and the stage plan.

## Repository layout

| Path | Contents |
|------|----------|
| `astro/` | Astronomy calculations (Kotlin Multiplatform), built on a vendored copy of [Astronomy Engine](https://github.com/cosinekitty/astronomy) by Don Cross (MIT); see [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) |
| `shared/` | Kotlin Multiplatform module: ViewModels, domain and data layers (Android + iOS targets) |
| `androidApp/` | Android application: Jetpack Compose UI |
| `iosApp/` | iOS application: SwiftUI UI (Xcode project) |
| `docs/architecture.md` | Architecture diagram, the layers and the classes in each, key flows and choices |
| `docs/astronomy.md` | Coordinates, transit, rise/set, twilight and accuracy of the astronomy calculations |
| `docs/release.md` | How builds reach Google Play, and the one-time credential setup |
| `docs/agentic-workflow.md` | How agents and people turn ideas, bugs and crashes into releases |
| `docs/research/` | Investigation notes that feed planning, such as the AAVSO data sources for photometry targets |
| `docs/adr/` | Architecture Decision Records |
| `.github/` | CI workflows and the pull request template |

## Building

Requirements: JDK 21 and the Android SDK (API 37). Android Studio provides both. Building the
iOS targets also requires macOS with Xcode.

```sh
./gradlew check                    # unit tests (shared + Android host) and lint
./gradlew :androidApp:assembleDebug
./gradlew :androidApp:installDebug # on a connected device or emulator
```

Device tests, which drive the real app on an emulator or phone, are described in
[`docs/testing.md`](docs/testing.md).

If the SDK is not found, set `ANDROID_HOME` or add `sdk.dir=/path/to/sdk` to `local.properties`
(gitignored).

### iOS

Requires macOS with Xcode 26 or later. Open `iosApp/AstroPlanner.xcodeproj` and run the
`AstroPlanner` scheme on an iPhone simulator; the build compiles `:shared` through Gradle first.
From the command line:

```sh
./gradlew :shared:iosSimulatorArm64Test   # shared tests on the iOS simulator
xcodebuild build -project iosApp/AstroPlanner.xcodeproj -scheme AstroPlanner \
  -destination 'generic/platform=iOS Simulator' CODE_SIGNING_ALLOWED=NO
```

To run on your own iPhone, create `iosApp/Configuration/Local.xcconfig` (gitignored) with
`DEVELOPMENT_TEAM = <your team id>`. See [ADR 0020](docs/adr/0020-ios-app-with-swiftui.md).

## Contributing

All changes land through pull requests; CI must pass. PRs that introduce a new architectural
element require human review and a best-practice mapping (see the
[PR template](.github/pull_request_template.md)). Significant decisions get an ADR in
[`docs/adr/`](docs/adr/README.md).
