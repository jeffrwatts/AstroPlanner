# 0006. Organize the data layer by data type, not by screen

- **Status:** Accepted
- **Date:** 2026-12-17

## Context

AstroPlanner shows several kinds of observing target: deep-sky objects, variable stars and
spectroscopy targets. The app presents them in one screen with a tab per kind, because finding
each kind works much the same way. That presentation may change. Variable stars in particular
may gain their own workflows. For example, a backend could push new AAVSO campaign targets for
the user to accept or reject, and accepting one would fetch variable stars and their comparison
stars while deep-sky data stays unchanged.

If the data layer were named and shaped after the current screen (a "catalog" repository holding
every kind), separating or regrouping the UI would mean restructuring the data layer too.

## Decision

- **The data layer is organized by kind of data.** Each kind of target has its own package
  (`deepsky/`, later `variablestar/`, `spectroscopy/`) with its own repository, network data
  source, DAO, table and models, named after the data (`DeepSkyObjectRepository`, not
  `CatalogRepository`). Each kind syncs on its own.
- **Types shared across kinds live in `core/`**, e.g. `core/data/RefreshResult` and
  `RefreshError`.
- **Shared behavior gets a shared model when the second kind arrives.** Coordinates and
  visibility are common to every target, so a small `ObservingTarget` interface will let
  astronomy calculations be written once. It is not added while only one kind exists.
- **The UI layer is named after screens and combines repositories.** A catalog screen's
  ViewModel may use all three repositories. If variable stars get their own screen, only the
  UI layer changes. If several screens need the same combination, it becomes a domain-layer use
  case.

## Consequences

- Moving a kind of target between screens, or giving it its own workflow, is a UI-layer change.
- Each kind can evolve independently (new fields, extra related data such as comparison stars,
  its own sync trigger).
- Some structure is repeated per kind (repository, data sources, mappers). This is accepted in
  exchange for independence; common pieces are pulled into `core/` as they emerge.
