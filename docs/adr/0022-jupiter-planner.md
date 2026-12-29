# 0022. Jupiter planner

- **Status:** Proposed
- **Date:** 2026-12-20
- **Amended:** 2026-12-28 (the Red Spot is built in, not fetched; see the end)

## Context

Jupiter is worth imaging when the Great Red Spot faces Earth, when Galilean moons are near or on
the disk, and best of all when a moon's shadow falls on the planet. An observer planning a
session needs to see Jupiter, its moons and their shadows at any moment of the night, and to
list the night's events (#57).

## Decision

- **Geometry in `:astro` (`Jupiter`).** Moon positions come from the engine's `jupiterMoons`
  (jovicentric J2000 vectors) at the time light left Jupiter, projected onto the sky plane as
  seen from Earth, in Jupiter equatorial radii, with east and north as axes. The pole's position
  angle comes from `rotationAxis(Body.Jupiter, …)`. A moon is *transiting* (in front, inside the
  disk), *occulted* (behind, inside the disk) or *eclipsed* (inside Jupiter's shadow cone); its
  shadow lands where the ray from the moon away from the Sun first meets the planet, if that
  point faces Earth. The disk outline is an ellipse with the polar/equatorial ratio 0.93513.
- **Central meridian from Meeus.** System II longitude uses the low-accuracy formulas of Meeus,
  *Astronomical Algorithms*, ch. 43 (about a degree), because the Great Red Spot's own longitude
  is only known to a degree or so and drifts. A test pins it to the feed's starting values at
  the time of a reference screenshot.
- **Events by root-finding.** The geometry is sampled every 5 minutes and every change of state
  is bisected to within a second. The Red Spot transit is the crossing of the spot's longitude
  by the central meridian. Moon durations (hours) are far longer than the step, so no event is
  missed.
- **The Red Spot's longitude is data (ADR 0012).** A feed,
  `https://jeffrwatts.github.io/AstroPlannerData/mobile/jupiter.json`, gives the longitude on an
  epoch and a drift per month. It follows the offline-first pattern of ADR 0005: a Ktor data
  source, a one-row Room table (schema 6) and `RedSpotRepository` exposing a `Flow`. Until the
  first successful fetch the built-in default (the same values as the feed started with) is
  used, and a failed fetch keeps the stored value.
- **Drawn, not photographed, north up and east left.** The planet is a flattened disk drawn on a
  canvas, rotated by the pole's position angle, with cloud bands and the Red Spot placed from
  its longitude relative to the central meridian and the sub-Earth latitude. North up and east
  left is the orientation of a direct view of the sky and of the planetary imaging the app
  prepares for; Stellarium's horizon-tilted view differs only by a rotation. An alt-az view is
  left for later.
- **Display logic in `:shared`.** `JupiterDisplay` (twilight daylight fraction, moon status,
  surface projection of the spot) and `JupiterViewModel` (one `StateFlow`, ADR 0008) are shared,
  so the iOS screen can follow. The Android screen only draws. The night's events are found once
  per night and cached while the slider moves.
- **Same time controls as Sky Tonight:** dusk-to-dawn slider, ◀ ▶ to dusk of the neighbouring
  night, and a Now chip, in the site's time zone.

## Consequences

- One more table and a network feed to keep in step with the data site's spec.
- Positions are as seen from the Earth's centre; parallax is under a few arcseconds of
  Jupiter's size and ignored.
- The Red Spot's position is only as good as the feed's latest measurement; the app shows what
  the feed says.
- The shadow is placed on a sphere and the disk test uses a fixed flattening, so a few
  arcseconds' error is possible at the limb, well under what a phone screen can show.

## Alternatives considered

- **Meeus ch. 44 moon theory:** lower accuracy than the engine's model already vendored.
- **Photo or texture of Jupiter:** no rotation or Red Spot placement without rendering the
  texture on a sphere; out of scope.
- **Fixed sampling only for events:** a transition between samples would be reported up to the
  step late; bisection costs a few more evaluations.

## Amendment, 2026-12-28: the Red Spot's numbers are built in (#167)

The feed was never published (its file stayed on an unmerged branch of the data repository), so the
app always ran on the built-in values. No source publishes the Spot's position in a machine-readable
form: JUPOS, Sky & Telescope, the BAA and ALPO-Japan publish plots, tables and reports. An update is
therefore always a person copying three numbers a few times a year, and with releases automated a
small app PR is as quick as editing a file, without a download, a table or a privacy-policy line.

- `RedSpot.Current` holds the longitude, epoch and drift; `JupiterViewModel` takes it as a
  constructor default. The feed data source, `RedSpotRepository` and the `red_spot` table are gone
  (database version 2, an auto-migration that drops the table).
- `.github/workflows/red-spot-check.yml` runs monthly and opens one issue (label `red-spot`) when
  the epoch is more than six months old and Jupiter is from four months before an opposition to
  two after. `docs/astronomy.md`, "The Great Red Spot", says how to update.
- The Consequences above about the feed and its table no longer apply; the Red Spot's position is
  as good as the last re-sync.
