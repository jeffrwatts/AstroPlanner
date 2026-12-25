# 0031. Photometry targets in the app

- **Status:** Proposed
- **Date:** 2026-12-25

## Context

Photometry gets its own tab: variable stars to time and standard fields to calibrate with. They
are listed and planned like catalog objects, with two additions: predicted maxima or minima on the
night chart, and labelled comparison stars in the field of view. Everything has to work offline at
the telescope.

The backend publishes the targets as one file, `photometry/v1/targets.json` (AstroPlannerBackend
ADR 0007, `specs/photometry-v1.md`). It holds each target's position, VSX ephemeris and AAVSO chart
with its comparison stars. Phase zero has four targets: ATO J103.0204-08.2002 and MP UMa
(δ Scuti), and the Landolt fields SA 95 and SA 98.

## Decision

- **A `photometry` feature in `:shared`, with its own data**, kept apart from the deep-sky catalog:
  - Different source, different refresh, and fields the catalog doesn't have.
  - Tonight's list and search stay as they are.

  | Element | Role |
  |---|---|
  | `PhotometryTarget`, `ComparisonStar` | Domain models. The ephemeris is `:astro`'s `Ephemeris`. |
  | `KtorPhotometryNetworkDataSource` | Reads the published file and refuses another format version |
  | Room `photometry_targets`, `comparison_stars` | Cache of the file, replaced whole in one transaction. Bands are kept as the published JSON. |
  | `PhotometryRepository` | `observeTargets()`, `observeComparisonStars(id)`, `refresh()`; failures mapped to `RefreshError` |

- **Refreshed with the catalog.** Tonight's refresh (at launch and on pull to refresh) refreshes the
  targets too, so they are cached for offline use before the tab is opened. The tab can refresh
  them itself.
- **Ids are distinct from catalog ids** (the backend build checks), so My list, details and the
  field of view can take either by id. They find photometry targets through one lookup over both
  sources, added with the details step.
- **Predictions are made on the phone** from the cached ephemeris (`VariableStars.eventsBetween`),
  for any night, heliocentric correction included. Each carries its drift, which the screens show.
- **Unknown kinds are skipped**, so targets of a later kind within v1 don't break older apps.

## Alternatives

- **Photometry targets as rows of the deep-sky catalog** (as the previous app did): every catalog
  query would filter them out, a catalog refresh would replace them, and the catalog's model would
  gain variable-star fields. Rejected.
- **Comparison stars fetched per target when first opened:** nothing would be offline until each
  target was opened online. The whole file is 120 KB, so it is cached in full.

## Consequences

- Schema version 11: two new tables, created empty by an automatic migration.
- Later steps build on this repository: the Photometry tab, details with predicted events, field
  of view labels, and images kept offline (ADR 0026).
- The tab, the field of view and Settings credit AAVSO VSX and VSP as the file's `credits` say.
