# 0013. Observing sites and device location

- **Status:** Proposed
- **Date:** 2026-12-18

## Context

Every sky calculation needs a place and a time zone. The planner is used both at the
telescope (where the phone is) and for planning ahead from elsewhere: in Seattle, planning a
night on Mauna Kea, with times in Hawaii time. Dark sites often have no signal. The previous
implementation did not keep the chosen site across restarts.

## Decision

- **A site is a location plus an IANA time zone** (`ObservingSite`, `LocationFix`). Times for
  a site are shown in its zone, not the phone's. Saved sites carry their own zone; a device
  fix records the device's zone when it was taken.
- **The active site is either a saved site or the device location** (`ActiveSite`, a sealed
  type). The device location is the default.
- **Sites, the selection and the last device fix are stored in Room** (schema v2: tables
  `observing_sites` and a single-row `site_settings`). One database stays the single source
  of truth and everything is observable as a `Flow`; a separate preferences store (DataStore)
  would add a second persistence mechanism for three values. Deleting the active site falls
  back to the device location in the same transaction.
- **Device location from Google Play's fused provider, one fresh fix per request.** The app
  asks for precise location; Android lets the user grant Approximate instead.
  - **Precise granted:** a single high-accuracy request. The provider answers from Wi-Fi or
    cell towers in town and from satellites at remote sites without signal (up to 90 s for a
    cold start). Satellite positioning needs no connection, which matters at dark sites.
  - **Approximate only:** a balanced, network-based request (about 1–3 km, which changes sky
    positions by well under an arcminute). With no network it may find nothing, and the last
    fix or a saved site is used.
  - Continuous updates are not used: an observer at a telescope does not move, and the screen
    shows the stored fix while a fresh one arrives.
  The last fix is kept, so the app has a location offline, with the
  provider's estimated accuracy. A much rougher position (worse than 10 km) does not replace a
  precise one (within 1 km) from the last day; after that, any new fix wins.
  `DeviceLocationDataSource` is an interface; iOS has a placeholder that reports no location
  until the iOS app is built (Stage 3).
- **Preloaded sites:** a new install, or an upgrade to schema 2, starts with the Mauna Kea
  Visitor Center (Onizuka Center, 2,804 m, `Pacific/Honolulu`). It is an ordinary row that
  can be deleted; the device location stays selected by default.
- **Input is validated in the domain model** (`NewSite`): name, coordinate ranges and a known
  time zone id, before anything reaches the database.
- **Schema upgrades are tested against real old databases** built from the exported schemas
  (`DatabaseMigrationTest`).

## Consequences

- Any screen can observe the active site and get a location and a zone, and the Settings
  screen can manage sites without new storage.
- Adds `play-services-location` (Android), `kotlinx-coroutines-play-services` and
  `kotlinx-datetime`. `:shared` now exposes `:astro` (`GeoLocation`) and `kotlinx-datetime`
  to the apps.
- The location permission is requested by the UI; the repository reports
  `PermissionDenied` until it is granted.
- A saved site's time zone is entered by the user (or defaulted); it is not looked up from
  coordinates, which would need a time zone boundary database.
