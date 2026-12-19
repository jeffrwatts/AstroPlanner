# 0016. Object details and photos

- **Status:** Proposed
- **Date:** 2026-12-18

## Context

Tapping a Sky Tonight row should open the object: a photo, its coordinates, and how it moves
through the night against the Moon, so a target can be chosen and timed. The earlier app had
this page (photo, RA/Dec, a night arc chart) and its photo list is published as a manifest
(`images.json`) on the image host, with the photos themselves resized on request.

## Decision

- **One screen per object, for one night.** The navigation key carries the object id and the
  time Sky Tonight was showing; the details are for the night containing that time, so a night
  being planned carries over. Only primitives go in the key, which is saved across process
  death.
- **`ComputeObjectNightUseCase`** (domain layer, like `ComputeSkyTonightUseCase`) turns a target,
  location and time into `ObjectNight`: the dark period, the Moon summary, the position at the
  time shown, the transit nearest the middle of the night with its altitude, the rise before and
  set after it, and the object's and the Moon's altitude every 10 minutes from dusk to dawn. The
  night and Moon rules are shared with Sky Tonight (`Nights`). Pure and synchronous.
- **Coordinates:** deep-sky objects show the catalog's J2000 position; the Moon and planets show
  their apparent position of date at the time shown, since they move. `:astro` gains
  `Sky.apparentEquatorial` for that, checked against JPL Horizons.
- **The chart** is drawn with Compose `Canvas`, without a charting library: the object in orange,
  the Moon in blue, time on the x axis in the site's zone, altitude −90° to 90° with the horizon
  marked and the area below it shaded, and a dashed line at the time shown.
- **Photos are a new kind of data** with its own package (ADR 0006): a network data source reads
  the manifest, the repository picks one photo per object (its own whole-object photo, else one of
  a region, else a crop of a photo it appears in) and caches the photo URL and a square
  thumbnail URL per object in Room (`object_images`, schema version 3, automatic migration).
  Thumbnails use the manifest's crop regions where given (the host crops on request), else the
  photo's centre. The list refreshes alongside the catalog; a failure there is
  not reported, since photos are optional.
- **Coil 3** loads and caches the photos in the Android UI (memory and disk). It is the common
  Compose image loader, supports Kotlin Multiplatform for a later iOS UI, and fetches with the
  OkHttp engine the app already ships. Version 3.6.3: 3.7.0 needs compile SDK 37.1.

## Consequences

- Sky Tonight rows show the thumbnail; objects without a photo show a drawn picture for their
  type (galaxy, nebula, cluster, star, planet, from the earlier app), and the Moon shows its
  phase. Objects without a photo show the details page without one.
- The photos are downloaded on first view (1080 pixels wide) and then come from Coil's disk
  cache, so they appear offline once seen.
- The object page is where Jupiter's moons and the Great Red Spot, field of view and plans can
  be added later.
