# Architecture

AstroPlanner follows Google's guide to app architecture: a UI layer, an optional domain layer and
a data layer, with unidirectional data flow. Everything below the UI lives in the `:shared`
Kotlin Multiplatform module and is reused on Android and iOS.

```
androidApp (Compose UI)         iosApp (SwiftUI, Stage 3)
            \                      /
             ViewModels  (shared, Stage 1)
                   |
             Repositories (interfaces)
              /                 \
   Local data sources       Network data sources
   (Room DAOs)              (Ktor)
```

## Data layer

The data layer is organized by kind of data, not by screen (ADR 0006). Each kind of observing
target gets its own package with a repository, data sources and models. Deep-sky objects are the
first:

| Class | Role |
|-------|------|
| `DeepSkyObjectRepository` | Public interface: `observeDeepSkyObjects(): Flow`, `refresh(): RefreshResult` |
| `OfflineFirstDeepSkyObjectRepository` | Reads from the database; refresh writes network data into it; maps failures to `RefreshError` |
| `DeepSkyObjectNetworkDataSource` / `KtorDeepSkyObjectNetworkDataSource` | Fetches `dso.json`; returns `NetworkDeepSkyObject` DTOs |
| `DeepSkyObjectDao` / `DeepSkyObjectEntity` | Room access to the cached deep-sky objects |
| `DeepSkyObject`, `ObjectType` | Domain model exposed to the layers above |
| `core/data/RefreshResult`, `RefreshError` | Sync outcome shared by every kind of data |

Models are mapped at each boundary (`NetworkDeepSkyObject → DeepSkyObjectEntity → DeepSkyObject`),
so a wire-format or schema change stays inside the data layer. Data-layer classes are
`internal` to `:shared`; only repository interfaces, result types and domain models are public.

Screens are free to combine repositories: a catalog screen can show deep-sky objects, variable
stars and spectroscopy targets side by side without the data layer knowing about the screen.

The deep-sky object feed is published from the `AstroPlannerData` repository via GitHub Pages; its
format is specified there in `specs/dso_json_spec.md`.

## Decisions

See [`adr/`](adr/README.md): networking in ADR 0004, local data and offline-first in ADR 0005, data-layer organization in ADR 0006.
