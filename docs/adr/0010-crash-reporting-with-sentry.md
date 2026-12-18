# 0010. Crash reporting with Sentry

- **Status:** Proposed
- **Date:** 2026-12-17

## Context

Production crashes must reach the team, and the agents that triage and fix them, with readable
stack traces from R8-minified builds. Shared code runs on Android and iOS, so crash reporting
should start from shared code (`CLAUDE.md`: Sentry, KMP SDK; release builds upload mapping
files).

## Decision

- **Sentry KMP SDK in `:shared`**, added by the Sentry KMP Gradle plugin
  (`io.sentry.kotlin.multiplatform.gradle`). The plugin also links Sentry Cocoa for the iOS
  targets through Kotlin's SwiftPM import; without it, iOS binaries fail to link.
- **One entry point, `initCrashReporting(dsn, environment, release)`** in
  `core/crashreporting`, called first in each platform's app startup (`AstroPlannerApplication`
  on Android). Nothing else in the app references Sentry.
- **The release is set explicitly**: `appId@versionName+versionCode`. The KMP SDK does not set
  it automatically; without it Sentry starts no sessions and cannot tie a crash to a build.
  This was found by running a minified build against the real project.
- **Debug builds do not report.** Their `SENTRY_DSN` build field is blank, which turns reporting
  off. Release builds report with environment `release`. Sentry's manifest auto-initialization
  is disabled, so the explicit call is the only start.
- **No personal data** (`sendDefaultPii = false`). The app has no accounts, and IP addresses are
  not needed for triage. Session replay, tracing and logs are not enabled; they can be
  considered later.
- **Mapping upload with the Sentry Android Gradle plugin** (`io.sentry.android.gradle`) in
  `:androidApp`, used only for that purpose: SDK auto-installation, bytecode instrumentation,
  source context and plugin telemetry are off. The upload runs when `SENTRY_AUTH_TOKEN` is
  present, which is only in the release workflow. Every release build still embeds the mapping
  UUID that links events to their mapping file.
- **The DSN is committed** in `androidApp/build.gradle.kts`. It identifies where reports go and
  ships inside the app, so it is not a secret. The auth token is a secret and lives only in the
  `play-internal` environment.
- Sentry project: `island-skies-astro/astroplanner`.

## Consequences

- Release crashes arrive in Sentry with deobfuscated stack traces, a release and an
  environment. That is the input the crash-fixing agent will work from.
- The release workflow fails early if `SENTRY_AUTH_TOKEN` is missing, so no unreadable release
  ships unnoticed.
- The bundled native Sentry libraries add a few hundred KB per ABI to the install size (Play
  delivers one ABI per device).
- iOS will call the same `initCrashReporting` from its entry point in Stage 3.
