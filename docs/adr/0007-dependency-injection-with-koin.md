# 0007. Dependency injection with Koin

- **Status:** Accepted
- **Date:** 2026-12-17

## Context

Classes take their dependencies through constructors (project principle). Something has to
build the object graph: the HTTP client, the database, data sources, repositories and
ViewModels. It has to work in shared KMP code on Android and iOS, and support ViewModels.

## Decision

- Use **Koin** (BOM-managed; `koin-core` and `koin-core-viewmodel` in `:shared`; `koin-android`
  and `koin-androidx-compose` in `:androidApp`). It is the most widely documented DI library for
  KMP, needs no code generation, and resolves ViewModels on both platforms.
- **Classes stay DI-agnostic.** No Koin annotations or `KoinComponent` in production classes.
  Everything uses plain constructor injection, and only the module files mention Koin, so
  switching DI libraries would touch only those files.
- **Modules live in `:shared` (`di/SharedModules.kt`)**, one per area: `coreModule` (HTTP
  client, database), one per data type (`deepSkyModule`), and `viewModelModule`.
  `platformModule` is `expect`/`actual` and supplies the two platform pieces: the HTTP engine
  (OkHttp / Darwin) and the Room database builder.
- **Each app starts Koin once** at launch with `sharedModules()`: `AstroPlannerApplication` on
  Android, and the iOS app entry point in Stage 3.
- **The graph is tested.** `KoinGraphTest` starts Koin with the real modules (Robolectric) and
  resolves the ViewModel, so a missing binding fails in CI rather than at app launch.

## Consequences

- Wiring is resolved at runtime, so mistakes surface as exceptions, not compile errors. The graph
  test is the mitigation and must be extended for each new ViewModel.
- Because data-layer classes are `internal` and the modules live in `:shared`, the apps can only
  see what the modules expose (ViewModels, repository interfaces).
