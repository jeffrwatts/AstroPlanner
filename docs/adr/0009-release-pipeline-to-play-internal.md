# 0009. Release pipeline to the Play internal track

- **Status:** Proposed
- **Date:** 2026-12-17

## Context

Android ships first through Google Play. Releases must be automatic, so that a merged fix reaches
testers without manual steps, and signing keys and Play credentials must stay out of reach of
contributors and agents (`CLAUDE.md`, ADR 0003). The app ships on the existing Play listing of the
previous implementation (`com.islandskiesastro.astroplanner`).

## Decision

- **Continuous delivery to internal testing.** `release.yml` runs after CI succeeds on a push to
  `main` (`workflow_run`), checks out the exact commit CI tested, and uploads a signed bundle to
  the **internal** track. It can also be started by hand. Promotion to other tracks stays a
  human action in Play Console.
- **Credentials only in a protected GitHub Environment** (`play-internal`, deployments limited to
  `main`). The keystore is decoded to the runner's temp directory and deleted at the end. The
  Play service account may release to testing tracks only.
- **Signing and version code come from environment variables** read by
  `androidApp/build.gradle.kts`. Local release builds are unsigned unless those variables are
  set. The workflow refuses to upload an unsigned bundle.
- **Version code = 100 + the release workflow's run number**: monotonic, needs no commits back
  to the repository, and stays above the previous implementation's builds.
- **Release builds are minified with R8** (code and resources). The mapping file is uploaded to
  Play, and to Sentry once crash reporting is added, so stack traces are readable.
  `proguard-rules.pro` keeps source file and line attributes; library consumer rules cover
  everything else, as verified by running a minified build.
- **Upload tooling:** the `r0adkll/upload-google-play` action, pinned to a commit SHA. It is
  independent of the Android Gradle Plugin version, unlike the Gradle Play Publisher plugin,
  whose support for AGP 9 is unconfirmed.
- Debug builds use the app ID suffix `.debug`, so a debug build and the Play build can be
  installed on the same device.

## Consequences

- Every merged PR produces an internal build within minutes, which the crash-reporting loop
  relies on.
- A rerun of a release that already uploaded reuses its run number, so Play rejects it as a
  duplicate version code. Start a new run instead.
- R8 can break code that uses reflection. Each release-affecting change should be checked on a
  minified build, and new keep rules documented in `proguard-rules.pro`.
- `minSdk` is 26 where the previous implementation's was 24, so devices on Android 7.0–7.1 stop
  receiving updates from this listing.
