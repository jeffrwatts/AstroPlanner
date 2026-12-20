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
| `docs/architecture.md` | Architecture diagram, the layers and the classes in each, key flows and choices |
| `docs/astronomy.md` | Coordinates, transit, rise/set, twilight and accuracy of the astronomy calculations |
| `docs/release.md` | How builds reach Google Play, and the one-time credential setup |
| `docs/agentic-workflow.md` | How agents and people turn ideas, bugs and crashes into releases |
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

If the SDK is not found, set `ANDROID_HOME` or add `sdk.dir=/path/to/sdk` to `local.properties`
(gitignored).

## Contributing

All changes land through pull requests; CI must pass. PRs that introduce a new architectural
element require human review and a best-practice mapping (see the
[PR template](.github/pull_request_template.md)). Significant decisions get an ADR in
[`docs/adr/`](docs/adr/README.md).
