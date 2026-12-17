# 0002. Kotlin Multiplatform build setup

- **Status:** Accepted
- **Date:** 2026-12-16

## Context

AstroPlanner targets Android first and iOS later, sharing ViewModels, domain and data layers
while keeping native UI per platform. The build must work in CI on Linux runners and in
Android Studio locally.

## Decision

- **Gradle Kotlin DSL** with a **version catalog** (`gradle/libs.versions.toml`) as the single
  place for dependency and plugin versions. Typesafe project accessors are enabled.
- **Two modules to start:**
  - `:shared` — a KMP library (`com.android.kotlin.multiplatform.library` plugin) with
    `android`, `iosArm64` and `iosSimulatorArm64` targets. It will hold ViewModels, domain and
    data layers. Further modules are split out by feature and layer once there is more than one
    feature.
  - `:androidApp` — the Android application with the Jetpack Compose UI.
- **Toolchain:** JDK 21 via `jvmToolchain(21)`, and for the Gradle daemon itself via
  `gradle/gradle-daemon-jvm.properties` (regenerate with `./gradlew updateDaemonJvm` when the JDK
  changes); Gradle 9.9.1 via the wrapper; Kotlin 2.4.20;
  AGP 9.4.1. AGP is held at the newest version the current stable Android Studio syncs, and the
  two are upgraded together.
- **SDK levels:** `minSdk` 26, `compileSdk`/`targetSdk` 37.
- **iOS on Linux:** `kotlin.native.ignoreDisabledTargets=true` lets Linux CI skip iOS targets
  rather than fail. iOS compilation will be covered by a macOS CI job when the iOS app is added.
- Configuration cache and build cache are on by default.

## Consequences

- One catalog file to bump for dependency updates, which suits automated update PRs.
- The new AGP KMP library plugin is the supported path forward but has fewer examples than the
  older `com.android.library` + KMP combination.
- Until a macOS job exists, iOS-only compile errors are caught locally rather than in CI.
