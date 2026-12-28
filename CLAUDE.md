# AstroPlanner

An astronomy observing planner for Android and iOS, built with Kotlin Multiplatform.
This repository is a from-scratch rebuild; the previous implementation lives in
`jeffrwatts/AstroPlanner-back` and is reference material only — do not copy its structure.

## Project goals

1. **Clean mobile architecture.** MVVM / unidirectional data flow following Google's
   guide to app architecture (UI layer, optional domain layer, data layer with
   repositories and single-purpose data sources). Shared Kotlin ViewModels; only the UI
   differs per platform, with exceptions for low-level platform functionality.
2. **CI/CD.** Automated build and test on every PR; signed builds uploaded automatically
   to Google Play (first) and TestFlight (later); device testing on GitHub-hosted emulators and simulators (ADR 0037).
3. **Agentic engineering.** Agents build, review, monitor production (Sentry), fix
   issues, and prepare redeployments. The workflow itself is documented as a feature of
   the project.
4. **Backend.** A distributed backend for AstroPlanner, built out in later stages.
5. **Readable UI.** Large type, high contrast and generous touch targets for older eyes;
   reasonably accessible, not necessarily fully compliant.
6. **Astro calculations as a library.** Core astronomy math in a standalone KMP module
   (`:astro`), built on a vendored copy of Astronomy Engine (ADR 0012).
7. **Documentation.** Architecture, data model and agentic workflows documented in the
   repo so the project explains itself.

## Documentation rule (strict)

All documentation, comments, commit messages and PR text must stand on their own as
engineering documentation for this project. Never mention interviews, job searching,
employment, portfolios, or study material as motivation.

## Architecture principles

- Unidirectional data flow: data flows down as immutable state; events flow up.
- Single source of truth: the local database owns business data; the ViewModel owns
  screen state.
- Repositories are interfaces; each data source talks to exactly one source
  (network, database, file, sensor).
- Constructor injection only. The DI library choice is recorded in an ADR.
- Kotlin coroutines and Flow for async and reactive streams; errors are mapped at layer
  boundaries and surfaced to the UI as state.
- Expose only the data each layer needs (map DTOs → domain models at the boundary).
- Modularize by feature and layer once there is more than one feature; consider
  api/impl contract modules for the data layer.

## Review policy

- Review is tiered by the change's risk, following Claude Ship's model (ADR 0023).
- **Tier 1, human review required:** any PR that introduces a *new architectural
  element* — the first in the whole app of a repository, data source, ViewModel, DI
  module, navigation setup, database, network client, build/CI pipeline, or Gradle
  module — or touches an always-human path: `.github/`, `.claude/`, `CLAUDE.md`, build
  files, `gradle/`, database schemas, `docs/adr/`.
- **Tier 0, no human review required:** iterations, refactors, bug fixes and tests inside
  already-approved elements; dependency bumps; docs fixes. Agent PRs in this tier merge
  through GitHub auto-merge once CI and `agent-review` pass.
- Every architecture PR includes a **Best-practice mapping** section that ties each new
  class to the principle it implements (see `.github/pull_request_template.md`).
- Significant decisions get a short ADR in `docs/adr/NNNN-title.md`.
- Agents never push to `main` directly or merge; all changes land via PR, merged by GitHub
  auto-merge or by the owner.

## Delivery

- Android ships first via Google Play (internal testing track → closed testing).
  iOS/TestFlight follows once the Android pipeline is solid.
- CI holds the signing keys and Play credentials in GitHub Environments; agents never
  handle them. The Play service account may release to testing tracks only —
  production promotion is a human action.
- Crash reporting and performance monitoring: Sentry (KMP SDK). Release builds upload
  R8 mapping files so stack traces are readable.

## Stages

- **Stage 0 — Foundation:** repo, this file, README, ADR folder, PR template, KMP
  Gradle scaffold that builds in CI.
- **Stage 1 — Walking skeleton + crash loop:** one real screen through every layer
  (Compose UI → shared ViewModel → repository → local/remote data sources), Android
  only. Signed build to Play internal track, Sentry wired in, a deliberate realistic
  bug triggered in the field, and an agent that picks up the crash, writes a failing
  test, fixes it, and prepares a new internal build.
- **Stage 2:** astro-calculation library (`:astro`).
- **Stage 3+:** features, readable-UI design system, iOS/TestFlight, backend.

## Working style

Build in small, reviewable steps. Explain non-obvious decisions in the PR description
rather than in long code comments. Prefer the boring, well-documented option unless an
ADR justifies otherwise.
