# 0012. Astronomy calculations with a vendored Astronomy Engine

- **Status:** Proposed
- **Date:** 2026-12-18

## Context

Stage 2 extracts the astronomy calculations into a standalone KMP module (`CLAUDE.md`, goal 6).
The planner needs positions and altitude/azimuth for deep-sky objects, the Sun, the Moon and the
planets; rise, transit and set times; the night's darkness window; Moon phase; and Jupiter's
Galilean moons and Great Red Spot transits, on Android and iOS.

Astronomy Engine (Don Cross, MIT) is a validated ephemeris library covering all of this, but its
published Kotlin library is JVM-only and cannot be used from common code. The previous
implementation worked around that by reimplementing low-accuracy formulas in common code,
including a simplified Galilean moon model, and used the engine only as a test reference on
Android.

The engine's Kotlin source is a single file that depends only on `kotlin.math`, apart from two
JVM-only calls. It is mature: the last upstream change was in January 2025. Its documented
accuracy is about one arcminute; against JPL Horizons it is within a few arcseconds for the
cases tested here.

## Decision

- **New module `:astro`** (Android + iOS targets), with no app, network or database dependencies.
  `:shared` will depend on it; nothing else in the app uses the engine directly.
- **Vendor Astronomy Engine** into `:astro`, at a pinned upstream commit, with its MIT license
  and copyright header unchanged and its package name (`io.github.cosinekitty.astronomy`) kept.
  The unmodified file is committed first, then the minimal multiplatform changes, each listed in
  `UPSTREAM.md`. Credit is given in `THIRD_PARTY_NOTICES.md` and, when the app gets an
  open-source licenses screen, in the app.
- **AstroPlanner's own API** on top (positions, rise/set, night window, Jupiter system), in
  `com.jeffrwatts.astroplanner.astro`, so callers depend on our types, not the engine's.
- **Tests against independent references:** JPL Horizons for positions; published tables for
  Jupiter events. The engine is not tested against itself.
- **Great Red Spot longitude is data, not code.** Jupiter's System II central meridian is
  computed; the Red Spot's longitude drifts irregularly and is measured by observers, so its
  current value and drift rate will come from the AstroPlannerData feed and be updated without a
  release.

## Consequences

- The same, well-validated calculations run on both platforms; no custom ephemeris math to
  maintain.
- Upstream fixes are not picked up automatically; updating is a documented, two-commit process.
  The upstream project is quiet, so this is expected to be rare.
- `atomicfu` is added to `:astro` for the one lock the engine needs.
- The vendored file (about 10,700 lines) is marked `linguist-vendored` and is not reviewed line
  by line; reviews cover `UPSTREAM.md` and the changes it lists.
- Alternatives rejected: the JVM artifact (no iOS); our own formulas checked against the engine
  (more code, lower accuracy, as the previous attempt showed); a published fork (a second
  repository and release process for a five-line change). Offering the multiplatform changes
  upstream remains open.
