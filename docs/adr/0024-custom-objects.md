# 0024. Objects outside the catalog: lookup and saved objects

- **Status:** Proposed
- **Date:** 2026-12-22

## Context

The catalog is deliberately small (#64), so observers need a way to plan an object it doesn't
have: look it up by name, check it is the object they mean, and keep it. AstroPlannerBackend now
runs a lookup service (its ADR 0004) that answers `GET /v1/objects/resolve?name=` from the
catalog, its shared cache, CDS Sesame and NED.

## Decision

- **Saved objects are user data in their own table**, `custom_objects` (database version 7,
  automatic migration). A catalog refresh replaces `deep_sky_objects` and never touches it. Each
  row keeps the source's designation ("UGC 1810"), the name the user chose, the J2000 position,
  type, subtype, constellation, which source answered, and when it was saved.
- **Ids are `custom-` and the designation** in lowercase letters and digits (`custom-ugc1810`).
  The prefix keeps them apart from catalog ids; saving the same object again only renames it.
- **One list for the app.** `DeepSkyObjectRepository.observeDeepSkyObjects()` joins the catalog
  and the saved objects, marked `isCustom`. Sky Tonight, details, the altitude chart and the
  field of view work on saved objects unchanged; details shows a "My object" label, the
  designation, and a Remove action.
- **Lookup is explicit.** Sky Tonight's search offers "Look up … online" below its matches; the
  Add Object screen sends the name only on a button press or the keyboard's search key, never
  per keystroke. An object the catalog already has, or one already saved, is opened instead of
  saved again.
- **The phone caches nothing of lookups.** The service caches for every user; the phone stores
  only what the user saves. The constellation is computed on the phone from the position with
  Astronomy Engine (`Constellations` in `:astro`), so the service needn't send it.
- **What a lookup sends:** the name typed, and `X-Install-Id`, a random UUID made anew each time
  the app starts, which the service uses only for its per-install limit. Nothing about the
  person or their sites.
- **Errors are mapped at the repository** into `LookupResult` (found, not found, invalid name,
  too many lookups, offline, unavailable), each with its own message on screen.

## Consequences

- Saved objects work offline once saved, and survive catalog changes.
- Until the service accepts the app's calls (App Check, a later change), lookups from the app
  get "unavailable": the service is private for now.
- Field-of-view images for saved objects come from SkyView until the backend makes images for
  them (#64, later step).
- Not yet: moving a saved object's position with the field of view, changing its type, and
  sharing saved objects with the backend so the catalog can grow from them (#64).
