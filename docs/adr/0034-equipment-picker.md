# 0034. Equipment picker from a bundled, published list

- **Status:** Proposed
- **Date:** 2026-12-26

## Context

Adding a setup means typing a telescope's focal length and a camera's pixel size and array, which
users often have to look up. AstroPlannerBackend now publishes a list of common telescopes, cameras
and smart telescopes with those numbers (backend ADR 0009, `specs/equipment-v1.md`). The setup form
should offer it without changing what a setup is: a setup stays free text and numbers the user can
edit.

## Decision

- **`EquipmentCatalogRepository`** serves the list as read-only reference data.
- **Bundled copy.** The list is built into the app (`BundledEquipmentList.kt`, a verbatim copy of
  the backend file), so the picker works offline and on first launch.
- **Published copy, kept in memory.** When the picker opens, `KtorEquipmentListNetworkDataSource`
  fetches the published list once per launch. A newer release replaces the bundled copy until the
  app closes. The list is about 36 KB and changes rarely, so it is not stored in the database: no
  schema change, and every launch starts from the bundled copy.
- **The picker fills the form; it saves nothing.** Choosing a telescope sets its name and focal
  length. Choosing a camera sets its name, pixel size and array. Choosing a smart telescope sets
  both. The setup name is suggested from the picks unless the user typed one. Search and fill
  rules live in the shared `SettingsViewModel` and `EquipmentCatalog`, so both platforms behave
  alike.

## Consequences

- Setups keep no link to a list entry. A later correction to the list doesn't change saved setups.
- A list update reaches installs through the bucket within a launch of being published. Updating
  the bundled copy only matters for offline first launches.
- If the list grows large or must be searched outside the picker, storing it in the database is a
  later step, behind the same repository.
