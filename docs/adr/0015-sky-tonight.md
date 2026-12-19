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
- **Defaults:** sorted by altitude, highest first; objects below the horizon are hidden.
- **Rows:** name, then the catalog id and constellation ("ngc7331 · Pegasus (Peg)"), as the
  earlier app showed the id; the type is left out.
- **Search** (name or catalog id, case-insensitive) narrows the list and includes objects
  below the horizon, since it is used to find a particular target.
- **Times:** absolute in shared code; the UI shows them in the site's time zone, with the
  zone's abbreviation in the header (for example HST while planning for Mauna Kea from
  Seattle).
- **Which events:**
  - **Night:** the astronomical night in progress, or the next one during the day.
  - **Transit:** the one nearest the time shown (within 12 hours either way), so an object
    that is setting shows the transit it just made.
  - **Horizon crossing:** the next set for an object that is up, the next rise for one that
    is down; none within a day reads as "Always up" or "Doesn't rise today".
  - **Moon:** for the night, not the instant, so it stays put while the time moves: the
    phase at dusk, a rise and a set only if they fall in the dark period, otherwise up or
    down all night.
- **Time,** modeled on the earlier app's Sky Planner:
  - **Live** (recomputed each minute) or a **planning** time.
  - A **dusk-to-dawn slider** for any time in the night. Only the latest calculation is
    kept while it is dragged.
  - **Compact, fixed header:** the site name is the top bar title; the header shows the
    date row, the Moon and, at night or while planning, the slider, and stays in place while
    the list scrolls. The slider row carries dusk and dawn at its ends and the time shown at
    its right, the only place the time appears, so the weekday is not repeated under the
    date. Past midnight it shows no weekday either: AM says it, and a label that changed
    width would move the slider. It gains the zone when that differs from the phone's. By day, live, there
    is no slider and Tonight brings it up. At large font settings the time takes its own line
    above the slider. Search opens from the top bar.
  - **◀ date ▶** steps a day; tapping the date picks one. A time that lands in daylight
    moves to that evening's dusk, so the list always shows a night. The date shown is the
    night's evening, so it does not change at midnight.
  - A chip reads **Tonight** by day (jump to dusk), **Live** at night, and **Now** while
    planning (back to live).
- **Rising and setting** are marked ▲ in green and ▼ in orange.
- **Times** are shown in 12-hour form with AM/PM. Rows show the transit time; the next rise
  or set is computed but not shown, to keep rows short.
- **Moon:** a phase icon (as seen from the northern hemisphere) beside the Moon line.
- Opening the screen refreshes the catalog (offline-first, as before) and, when the device
  location is selected, asks for a fresh position.

## Consequences

- The catalog screen, `CatalogViewModel` and the type filter are removed.
- 96 objects plus 8 bodies compute in well under a second; a much larger catalog would need
  caching of rise/set times, which change slowly.
- Tapping a row opens the object's details (ADR 0016), for the night shown.
- Jupiter's moons and the Great Red Spot will attach to the Jupiter row later.
