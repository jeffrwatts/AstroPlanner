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

The catalog feature is the first slice:

| Class | Role |
|-------|------|
| `CatalogRepository` | Public interface: `observeCatalog(): Flow`, `refresh(): RefreshResult` |
| `OfflineFirstCatalogRepository` | Reads from the database; refresh writes network data into it; maps failures to `CatalogError` |
| `CatalogNetworkDataSource` / `KtorCatalogNetworkDataSource` | Fetches `dso.json`; returns `NetworkDeepSkyObject` DTOs |
| `DeepSkyObjectDao` / `DeepSkyObjectEntity` | Room access to the cached catalog |
| `DeepSkyObject`, `ObjectType` | Domain model exposed to the layers above |

Models are mapped at each boundary (`NetworkDeepSkyObject → DeepSkyObjectEntity → DeepSkyObject`),
so a wire-format or schema change stays inside the data layer. Data-layer classes are
`internal` to `:shared`; only the repository interface and domain models are public.

The catalog feed is published from the `AstroPlannerData` repository via GitHub Pages; its format is
specified there in `specs/dso_json_spec.md`.

## Decisions

See [`adr/`](adr/README.md): networking in ADR 0004, local data and offline-first in ADR 0005.
