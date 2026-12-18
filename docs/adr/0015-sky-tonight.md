# 0015. Sky Tonight

- **Status:** Proposed
- **Date:** 2026-12-18

## Context

Sky Tonight is the main screen: what is up, where, and when, for the selected site. It
combines two sources (the deep-sky catalog and the active site) with the `:astro`
calculations, for a time that is either now or a time being planned. It replaces the
catalog screen, whose type filter chips were not used.

## Decision

- **A domain-layer use case** (`ComputeSkyTonightUseCase`) turns objects, a location and an
  instant into `SkyTonight`: the night, the Moon, and every object with position, transit and
  next horizon crossing. It is pure and synchronous, so it is tested without coroutines; the
  ViewModel runs it on `Dispatchers.Default` whenever the site, the catalog or the time
  changes. This is the first use of the optional domain layer: the logic needs two
  repositories and is not specific to one screen's presentation.
- **Contents:** deep-sky objects, the Moon and the planets in one list. The Sun is left out.
- **Defaults:** sorted by altitude, highest first; objects below the horizon are hidden,
  with a switch to show them.
- **Times:** absolute in shared code; the UI shows them in the site's time zone, with the
  zone's abbreviation in the header (for example HST while planning for Mauna Kea from
  Seattle).
- **Which events:**
  - **Night:** the astronomical night in progress, or the next one during the day.
  - **Transit:** the one nearest the time shown (within 12 hours either way), so an object
    that is setting shows the transit it just made.
  - **Horizon crossing:** the next set for an object that is up, the next rise for one that
    is down; none within a day reads as "Always up" or "Doesn't rise today".
  - **Moon:** illumination and phase at the time shown, and its next rise and set.
- **Time:** live (recomputed each minute) or a planning time. Planning moves by whole
  nights, or to a time of night in the site's zone, where a time before noon belongs to the
  night that started the previous evening.
- Opening the screen refreshes the catalog (offline-first, as before) and, when the device
  location is selected, asks for a fresh position.

## Consequences

- The catalog screen, `CatalogViewModel` and the type filter are removed.
- 96 objects plus 8 bodies compute in well under a second; a much larger catalog would need
  caching of rise/set times, which change slowly.
- Jupiter's moons and the Great Red Spot will attach to the Jupiter row later.
