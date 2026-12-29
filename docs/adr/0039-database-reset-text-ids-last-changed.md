# 0039. Database reset: version 1, text ids, last-changed times

- **Status:** Proposed
- **Date:** 2026-12-28

## Context

The Room database (ADR 0005) reached version 18 through 17 migrations, with an exported schema and
an upgrade test for each. The only installs are the owner's, so that history protects nobody, and
each later change would add to it.

The user's own data (sites, equipment setups, plans, saved lookups, photometry targets,
preferences) is about to leave the device: Export / Import first (#163), possibly account backup
later. Two properties of the schema stood in the way:

- **Sites and setups had auto-numbered ids.** Two devices both have a site 1, so merging one
  device's data into another means renumbering it and rewriting every reference: the selected site,
  the selected setup and each plan's setup.
- **No row recorded when it last changed,** so a merge could not keep the newer copy.

Changing a primary key's type later means a migration that rebuilds the tables and rewrites the
references. In a fresh version 1 it costs nothing.

## Decision

- **A fresh version 1.** The migrations, `shared/schemas/1–18.json` and `DatabaseMigrationTest` are
  removed; Room exports a new `1.json`. The file keeps its name. A file from the earlier history is
  at a higher version, which Room treats as a downgrade: `fallbackToDestructiveMigrationOnDowngrade`
  drops every table and creates the new schema, and the preloaded site and preset setups are
  inserted again. No data is carried across; the owner enters it again. From here on every schema
  change needs a migration from 1 and a test that upgrades a real file.
- **Text ids for sites and setups.** A new site or setup gets a random UUID (`newRecordId`). The
  preloaded site and the preset setups have fixed readable ids (`preloaded-mauna-kea-visitor-center`,
  `preset-redcat-61`, …), so the same preset on two devices is one record. The references become
  text too. Plans, saved lookups and photometry targets already had ids that are the same on every
  device (the object's or star's own id). Setups are listed by SQLite's `rowid`, so they stay in
  the order added.
- **A last-changed time on user data.** `updatedAtEpochMillis` on `observing_sites`,
  `equipment_setups`, `object_plans`, `custom_objects`, `added_targets`, and the single rows of
  `site_settings`, `equipment_settings` and `observing_preferences`. Each repository sets it from its
  clock on every write; the DAOs take it as a parameter, so no write can forget it. In
  `site_settings` only a change of selection moves it, not a device fix, which belongs to the device.
  Deleting a setup clears it from plans in the same transaction and moves their time, instead of
  leaving that to the foreign key. Downloaded tables (catalog, images, campaigns, comparison stars,
  Red Spot) have no such column: the app fetches them again.
- **Not now:** deletion markers and other sync machinery. They matter only for sync between
  devices, and adding them later is an ordinary migration.

## Consequences

- Export / Import can match records by id and keep the newer one, and its file format starts with
  the final ids.
- Installing this version wipes the owner's data on their phones, once.
- The downgrade fallback stays: a real downgrade (an older build over a newer one) also starts
  fresh. Play does not install older builds over newer ones, so this happens only in development.
- Site and setup ids are `String` through the shared models, ViewModels and both UIs.
