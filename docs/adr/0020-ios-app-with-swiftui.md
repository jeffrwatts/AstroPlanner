# 0020. The iOS app: SwiftUI over the shared ViewModels

- **Status:** Proposed
- **Date:** 2026-12-20

## Context

AstroPlanner shares its data layer, domain logic and ViewModels across platforms (ADRs 0002,
0008) and keeps UI native: Compose on Android, SwiftUI on iOS. Until now only the Android app
existed; `:shared` compiled for iOS but nothing used it, and CI ran on Linux, which skips iOS
targets (ADR 0003). Several choices are needed before iOS screens can be written: how the Xcode
project is laid out and gets the Kotlin framework, who owns a ViewModel on iOS and when it is
cleared, and how CI checks iOS.

## Decision

- **SwiftUI, not Compose Multiplatform**, so iOS looks and behaves like an iOS app. The cost is
  that each screen is written twice; display logic moves into `:shared` first (PR #54) so only
  layout and words are per platform.
- **`iosApp/AstroPlanner.xcodeproj`**, one app target, iOS 17 minimum, Swift 6 with the main
  actor as the default isolation (UI code runs on the main thread without annotations).
  - The project uses Xcode's **synchronized folders**: every file in `iosApp/AstroPlanner/` is
    part of the target, so adding a Swift file never edits `project.pbxproj`. Agents and
    people only touch Swift files.
  - **Kotlin's own Xcode integration** wires in the framework: the "Compile Kotlin Framework"
    build phase runs `:shared:embedAndSignAppleFrameworkForXcode`, and the generated local
    package `iosApp/KotlinMultiplatformLinkedPackage` links Sentry Cocoa, which `:shared` imports
    through SwiftPM (ADR 0010). Both were added by `integrateEmbedAndSign` and
    `integrateLinkagePackage`, not by hand; rerun them if the integration needs repairing.
  - Build settings live in `iosApp/Configuration/*.xcconfig`. Debug builds install as
    `com.jeffrwatts.astroplanner.debug` with Sentry off; release builds report to the same
    Sentry project as Android. A developer team for running on a device goes in an uncommitted
    `Local.xcconfig`.
- **Start-up mirrors Android:** `startAstroPlanner` (`:shared`, iosMain) starts crash reporting,
  then Koin with `sharedModules()`, from the SwiftUI `App` initializer.
- **Each screen owns its ViewModels through `ScreenViewModels`** (`:shared`, iosMain), held by a
  small Swift `ScreenScope` in the screen's `@State`. It keeps the ViewModels in a lifecycle
  `ViewModelStore`, so asking twice returns the same instance, and clears them when SwiftUI
  releases the screen, cancelling their coroutines as Android does when a screen leaves the back
  stack. It has one function per ViewModel because Swift can't pass a Kotlin class reference.
- **Screens follow state with `.task { for await state in viewModel.uiState { … } }`**, using
  SKIE's Swift flows (ADR 0021). SwiftUI cancels the task, and so the Kotlin collection, when
  the screen disappears.
- **Navigation is SwiftUI's `NavigationStack`** (ADR 0014 left iOS navigation to the iOS app).
- **Images load through a small `ImageLoader`** on `URLSession`, not a library such as Nuke or
  Kingfisher. It matches what Coil does on Android: the app's User-Agent on every request, a
  250 MB disk cache (Coil's default ceiling), decoded images kept in memory, and a fallback URL
  (SkyView, for the field of view). Added 2026-12-23 with the first screens that show pictures.
- **A macOS CI job** (`ios` in `ci.yml`) runs the `:astro` and `:shared` tests on an iPhone
  simulator and builds the app unsigned. Linux keeps the Android job.

## Consequences

- iOS-only failures (platform code, Room's iOS driver, Kotlin/Native behaviour) are caught in
  CI rather than locally.
- Each new feature needs a SwiftUI screen as well as a Compose one; the pipeline's definition of
  done will say so once the iOS screens catch up.
- The macOS job is slower than the Linux one (Kotlin/Native compiles, Xcode build); its toolchain
  cache keeps repeat runs shorter.
- Intel simulators are excluded (`EXCLUDED_ARCHS`): `:shared` builds `iosSimulatorArm64` only.
- `MARKETING_VERSION` repeats Android's version name; the TestFlight pipeline will set both
  from one place, as it will the build number.
- The first screen is a plain Sky Tonight list with a site picker (until iOS reads the device
  location); the full screens follow one PR at a time.
