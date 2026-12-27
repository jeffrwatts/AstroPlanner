# 0035. Add a site from a map

- **Status:** Proposed
- **Date:** 2026-12-27

## Context

Adding a site means typing a latitude, a longitude, an elevation and an IANA time zone. Few users
know these for an observing spot, and a site away from home usually needs a time zone other than
the phone's. Issue #140 proposes picking the spot on a map instead, with everything else filled in.

## Decision

- **Fixed centre pin.** The map moves under a pin that stays in the middle of the screen, the
  pattern ride-share and delivery apps use. It needs no long-press and is easy to aim, which suits
  the readable-UI goal. The map reports where it comes to rest; `AddSiteViewModel` (shared) owns
  everything else.
- **Maps are platform UI**, like the camera preview: Google Maps SDK on Android, MapKit on iOS.
- **Place search and names use each platform's geocoder** (`GeocoderDataSource`):
  `android.location.Geocoder` on Android, MapKit local search and `CLGeocoder` on iOS. Both are
  free and need no key. Google Places Autocomplete is the upgrade if Android's results prove too
  thin; it is paid past a monthly allowance.
- **Time zone and elevation come from Open-Meteo** (`OpenMeteoPointDetailsNetworkDataSource`).
  One request (`/v1/forecast?latitude=…&longitude=…&timezone=auto`, no variables) returns the
  point's IANA time zone and its terrain elevation. It is free for non-commercial use with no key,
  and is credited in the app (CC BY 4.0). Android has no time zone lookup by coordinates; using the
  same source on both platforms keeps them alike and avoids a backend endpoint.
- **`PlaceLookupRepository` stores nothing and never fails.** A failed lookup returns an empty or
  null value. The card keeps that field as it was for the user to type, so saving never depends on
  the network.
- **Lookups follow the map at rest.** The resting point is looked up after a 0.5 s pause and the
  lookup is cancelled when the map moves again. Search waits 0.3 s after typing stops, from the
  third character. This keeps the platform geocoders under their rate limits.
- **A name the user typed is never replaced.** A filled-in name is replaced as the pin moves only
  while it is still the last one filled in.

## Consequences

- No schema change: sites are saved exactly as the typed form saves them, through the same
  validation (`SiteForm.check()`).
- Android needs a Maps SDK API key, restricted to the app's package names and signing
  certificates, and kept out of the repository. The owner creates it; CI supplies it to release
  builds.
- Open-Meteo becomes a third-party dependency. If it is unreachable, sites can still be added,
  with elevation and time zone typed in.
