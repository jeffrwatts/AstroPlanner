# 0005. Offline-first data with Room KMP

- **Status:** Proposed
- **Date:** 2026-12-16

## Context

The app is used outdoors at night, often with poor or no connectivity. The project principle is
that the local database owns business data. A database library is needed for the shared module.

## Decision

- Use **Room** (KMP) for the local database, with the **bundled SQLite driver**. That gives the
  same SQLite version on Android and iOS, and queries run on `Dispatchers.IO`. Room is the
  library Google's architecture guide uses, so the code maps directly onto the guide.
- The database (`AstroPlannerDatabase`) lives in `core/database`. Each feature contributes
  entities and DAOs. Platform code supplies only the file location (`databaseBuilder` actuals).
- **Offline-first repositories.** Reads always come from the database (`Flow`); a refresh
  writes network data into the database, and observers update from there. A failed refresh
  leaves the cached data untouched and reports an error.
- The deep-sky object refresh replaces the whole table in one transaction, since the feed is
  the complete list (about 100 rows).
- Exported schemas in `shared/schemas/` are committed, so every schema change shows up in review
  and future migrations can be tested against real past schemas.
- Testing: repository logic is tested in common code against fake data sources. DAO SQL is
  tested in Android host tests with Robolectric and an in-memory database.

## Consequences

- The app works offline after its first successful sync, and the UI has one source of truth.
- Room needs KSP code generation per target, which adds a little build time.
- Robolectric host tests use the platform SQLite rather than the bundled one, because the
  bundled native library targets devices only. The SQL is the same; on-device engine
  differences would be caught by instrumented tests later.
- Schema version 1 has no migrations. The first schema change must add a migration and a
  migration test.
