# 0004. Networking with Ktor and kotlinx.serialization

- **Status:** Proposed
- **Date:** 2026-12-16

## Context

The catalog and later features download JSON from HTTP endpoints. The network code lives in the
shared module, so it must run on Android and iOS.

## Decision

- Use **Ktor client** for HTTP and **kotlinx.serialization** for JSON. Both are JetBrains
  libraries with first-class KMP support.
- Platform engines: **OkHttp** on Android, **Darwin** (`NSURLSession`) on iOS, and **MockEngine**
  in tests.
- One client configuration, built by `createHttpClient(engine)` in `core/network`:
  - `expectSuccess = true`, so non-2xx responses throw `ResponseException` instead of being
    parsed as data;
  - `ignoreUnknownKeys = true`, so the server can add fields without breaking installed apps;
  - a 30-second request timeout.
- Each remote endpoint gets its own network data source behind an interface (for example
  `DeepSkyObjectNetworkDataSource`). It returns network DTOs (`Network*` classes) that never leave
  the data layer.
- Repositories map transport and parsing failures (`IOException`, `ResponseException`,
  serialization errors) to domain error types. Other exceptions propagate to crash reporting.

## Consequences

- Network code is written and tested once, in common code, with MockEngine. No device or server
  is needed for tests.
- DTOs mirror the published feed exactly. A wire-format change touches only the DTO and its
  mapper.
