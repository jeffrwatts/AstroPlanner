# 0003. CI on GitHub Actions

- **Status:** Accepted
- **Date:** 2026-12-16

## Context

Every PR must be built and tested automatically, and later stages add signed release builds,
Play uploads and device testing. Signing keys and store credentials must stay out of reach of
contributors and agents.

## Decision

- Use **GitHub Actions**, since the repository is hosted on GitHub and its Environments feature
  can gate secrets for later release jobs.
- The `CI` workflow (`.github/workflows/ci.yml`) runs on every pull request and on pushes to
  `main`: `./gradlew check :androidApp:assembleDebug` on `ubuntu-latest` with Temurin JDK 21.
- `gradle/actions/setup-gradle` provides Gradle caching and validates the wrapper JAR checksum.
- The workflow token is read-only (`permissions: contents: read`). Release workflows will be
  separate and will read secrets only through protected GitHub Environments.
- Every run lists each test and its result on the run's Summary page, and uploads the HTML
  test and lint reports as an artifact kept for 7 days. The summary step fails the run if no
  test results are found, so tests that silently stop running are caught.
- Third-party actions (outside `actions/*` and `gradle/*`) are pinned to a commit SHA.

## Consequences

- PR feedback covers shared-code unit tests, Android host tests, Android lint and a debug APK.
- iOS targets are not compiled in CI until a macOS job is added (see ADR 0002).
- `main` should be protected to require the `CI` check before merging.
