# Architecture

AstroPlanner follows Google's guide to app architecture: a UI layer, a domain layer where logic is
worth isolating, and a data layer, with unidirectional data flow. Everything below the screens
lives in Kotlin Multiplatform modules (`:shared`, `:astro`): the Android app adds Compose screens,
the iOS app (`iosApp/`, ADR 0020) SwiftUI screens, and each adds its platform data sources.

![AstroPlanner client architecture](images/architecture.svg)

**Reading the diagram.** Arrows point the way data flows, from source to consumer: from
outside services and the phone's hardware into data sources, up through repositories, into the
ViewModels, and onto the screens. User actions travel the other way as plain function calls on a
ViewModel. The shaded bars span every component in their layer: the Navigator above the screens,
and dependency injection between the UI layer and the layers it is built from.

The diagram shows what exists today. [What the app does not have yet](#what-the-app-does-not-have-yet)
lists the parts of a typical networked app that are deliberately absent.

**Feature deep dives.** The overview shows every part of the app at one depth. A feature page
follows one feature down through its tables, domain logic and backend, with a flow diagram:

- [Photometry](features/photometry.md): the tab, Object Details and Field of View; the Room tables;
  the backend that prepares a star; and adding a star, end to end.

## UI layer

### Navigator

`AstroPlannerNavigation` (Navigation 3, ADR 0014) owns four tabs, Sky, Photometry, Plan and Tools
(ADR 0028, amended), each with its own back stack: a list of `@Serializable` keys saved across process
death. Tapping the selected tab again pops its stack to the first screen.

| Key | Screen |
|-----|--------|
| `SkyTonightKey` | Objects tab: the catalog's objects up at the time shown |
| `MyListKey` | Plan tab: the bookmarked objects (ADR 0029) |
| `PhotometryKey` | Photometry tab: variable stars and standard fields the user added (ADR 0032); its Add button opens the next three |
| `VariableSearchKey` | Searching the variable stars by name, to add them (from Photometry) |
| `StandardFieldsKey` | Every standard field, up first, to add them (from Photometry) |
| `CampaignsKey` | AAVSO's current campaigns (from Photometry, ADR 0038) |
| `CampaignKey(campaignId)` | One AAVSO campaign and its stars to add (from the campaigns or a star's details, ADR 0038) |
| `ToolsKey` | Tools tab: tiles for polar alignment, sites and equipment, and About (ADR 0028, amended) |
| `PolarAlignmentKey` | Rough polar alignment and the Polaris clock (from Tools) |
| `ObjectDetailsKey(objectId, timeEpochMillis)` | Details of one object, for the time the list showed |
| `FieldOfViewKey(objectId)` | Camera framing over a survey image |
| `JupiterKey(timeEpochMillis)` | Jupiter's moons, shadows and Red Spot through a night (from Jupiter's details screen) |
| `AddObjectKey(query, timeEpochMillis)` | Looking up a name outside the catalog and saving it (ADR 0024) |
| `SitesKey` | The device location, saved sites and the minimum altitude (from Tools, or from a screen that needs a position) |
| `EquipmentKey` | Equipment setups (from Tools) |
| `CreditsKey` | Credits for data, pictures, astronomy code and open-source libraries, from the shared `CREDITS` list (from Tools) |
| `BackupKey` | Back up and restore the user's data (from Tools) |
| `FeedbackKey` | Send feedback (from Tools), or report a problem with a photometry target (from its details, with the time they showed); see [Monitoring](monitoring.md) |

Each entry gets its own `ViewModelStore`, so a screen's ViewModel is cleared when the screen is
popped. Screens receive navigation as callbacks (`onOpenObject`, `onOpenSites`, `onBack`) and
never see the back stack. There are no deep links yet.

### Screens and state holders

Each screen has one shared ViewModel (the state holder) exposing a single immutable UI state as a
`StateFlow` (ADR 0008). A `…Route` composable obtains the ViewModel from Koin (`koinViewModel`),
collects the state and hands it, with callbacks, to a stateless `…Screen` composable that can be
previewed and tested with any state.

| Screen (`:androidApp`) | ViewModel (`:shared`) | Reads from | What the screen shows |
|---|---|---|---|
| Date header (on Sky, Photometry and Plan) | `SiteChoiceViewModel`, plus the tab's own for the time | Site repository | The site line, opening a sheet to switch sites, above the date steps, Tonight/Live chip, the Moon and the dusk-to-dawn slider (ADR 0028, amended) |
| Sky | `SkyTonightViewModel` | DeepSkyObject, ObjectImage, Photometry, Site and PlanningTime repositories; `ComputeSkyTonightUseCase` | Objects above the horizon (or every search match) with thumbnails, Alt/Az, transit and rising/setting markers, under the date header; pull to refresh |
| Photometry | `PhotometryViewModel`, `CampaignsViewModel` | Photometry, Campaign, Site and PlanningTime repositories; `ComputeSkyTonightUseCase` | The variable stars and standard fields the user added, where they are at the time shown, those a campaign asks for marked; a search with three choices: the index's variable stars, the standard fields, and AAVSO's campaigns with when their stars are up; stars still being prepared (ADR 0031, 0032, 0033, 0038) |
| Plan | `MyListViewModel` | ObjectPlan, ObjectImage, Equipment, Site and PlanningTime repositories; `ObserveObjectsUseCase`, `ComputeSkyTonightUseCase` | The objects and stars bookmarked from Objects and Photometry with their pictures and setups, where they are at the time shown, under the date header; swipe to remove with Undo (ADR 0029) |
| Campaign | `CampaignViewModel` | Campaign, Photometry, Site and PlanningTime repositories | One campaign's abstract, dates, forum link and stars, where they are at the time shown (ADR 0038) |
| Object Details | `ObjectDetailsViewModel` | DeepSkyObject, ObjectImage, Site, ObservingPreferences, ObjectPlan, Equipment and Photometry repositories; `ObserveObjectsUseCase`, `ComputeObjectNightUseCase` | Photo (or a survey picture, or a drawn picture by type), coordinates, the night, the Moon, the transit, the altitude chart, bookmark and setup; a photometry target's predicted events, chart and comparison stars (ADR 0031); `FullscreenChart` in landscape marks the meridian and minimum-altitude crossings |
| Field of View | `FieldOfViewViewModel` | ObjectPlan, Equipment and Photometry repositories; `ObserveObjectsUseCase`; `SkyImageSource` | A survey image under the object's setup's camera frame, with pan, pinch and twist at a fixed stretch, an Add equipment prompt when no setup exists, comparison-star labels for photometry targets, and Save and Reset for the object's framing (ADR 0018, ADR 0029) |
| Jupiter | `JupiterViewModel` | Site and ObservingPreferences repositories; `ComputeJupiterNightUseCase`; the built-in `RedSpot.Current` | Jupiter drawn north up, east left, with moons, shadows and the Red Spot at the time shown; dusk-to-dawn slider; the night's events, tap to jump to one (ADR 0022) |
| Polar Alignment | `PolarAlignmentViewModel` | Site and Pointing repositories | Point north: camera preview, pole and Polaris markers, turn/raise guidance. Polaris clock: Polaris's position on a 12-hour dial (ADR 0019) |
| Add Object | `AddObjectViewModel` | ObjectLookup and DeepSkyObject repositories | A lookup by name outside the catalog, run on a button, never per keystroke; Save adds the object to the catalog's saved objects (ADR 0024) |
| Add Site | `AddSiteViewModel` | Site and PlaceLookup repositories | A map with a fixed centre pin (Google Maps / MapKit): search by place, the pin's coordinates, name, elevation and time zone filled in and editable, saved sites shown as markers, Save (ADR 0035) |
| Tools | none (no state) | | Tiles for Polar alignment, Sites and Equipment; Back up and restore; Credits and the version |
| Back up and restore | `BackupViewModel` | UserDataRepository | Save a backup file through the system's save dialog; open one and choose Merge or Replace (ADR 0040) |
| Sites | `SitesViewModel` | Site and ObservingPreferences repositories | The device location with its permission and fix, the saved sites (Add site opens the Add Site screen), the minimum-altitude stepper |
| Equipment | `EquipmentViewModel` | Equipment and EquipmentCatalog repositories | Equipment setups with their field of view, and the add form with the equipment picker (ADR 0034) |

ViewModels combine their repositories' flows (and a clock, where time moves) with `combine`, run
heavy calculation on a background dispatcher (`flowOn`), and expose the result with
`stateIn(WhileSubscribed(5 s))`, so a rotation keeps the work alive and leaving the screen stops it.

### Image loader and camera preview

- **Image loader:** on Android, Coil, configured once in `AstroPlannerApplication` with memory and disk caches,
  an OkHttp client that allows a minute to read, and a User-Agent naming the app. It loads object
  photos from Cloudinary and survey images from the sky image bucket straight into the screens. A
  picture not made yet answers 404; the screen says so and tries again with backoff while it
  shows (ADR 0033). No image
  bytes pass through the data layer: repositories hand the UI URLs. iOS loads the same URLs with
  its own `RemoteImage` view.
- **Camera preview:** on Android, a CameraX `PreviewView`; on iOS, an AVFoundation preview layer; bound to the screen's lifecycle, under the polar
  alignment overlay. It is UI only; the pointing direction comes from the motion sensors through
  the data layer.

### Readable UI

Dark, high-contrast colors and Material's standard type scale in `AstroPlannerTheme`. Readability
comes from following the phone's font-size setting (all text in sp); layouts are checked at 100%,
130% and 200%.

### iOS

The iOS app (`iosApp/`, ADRs 0020 and 0021) is SwiftUI over the same ViewModels. Each screen
keeps a `ScreenScope` in `@State`; it asks `ScreenViewModels` (`:shared`, iosMain) for its
ViewModels and clears them when SwiftUI releases the screen. The screen follows
`viewModel.uiState` with `for await` in a `.task`, through SKIE's Swift flows, and calls the
ViewModel's functions for events, so data and events flow as on Android. Navigation is a
`TabView` with the same four tabs, each a `NavigationStack`, and every screen exists on both
platforms.

## Dependency injection

Koin builds the graph from modules in `:shared/di` (ADR 0007): one module per kind of data
(`deepSkyModule`, `lookupModule`, `imageModule`, `jupiterModule`, `siteModule`, `equipmentModule`,
`preferencesModule`, `plansModule`, `photometryModule`, `alignmentModule`,
`skyImageModule`), `coreModule` for the HTTP client and the database, `skyTonightModule` for the
night use cases, and `viewModelModule`. `platformModule` is the only per-OS module: the HTTP
engine, the App Check token source, the database builder, and the location, orientation and
declination data sources. Production classes use constructor injection
and never reference Koin, so tests build them directly with fakes. `AstroPlannerApplication`
starts Koin on Android, and `KoinGraphTest` resolves every ViewModel to catch missing bindings.

## Domain layer

Used where logic combines several repositories and is worth testing on its own (ADR 0015). Use
cases are pure and synchronous; the ViewModel chooses the thread.

| Class | Role |
|-------|------|
| `ComputeSkyTonightUseCase` | Deep-sky objects + location + instant → `SkyTonight`: the night, the Moon, and each object's position, the night's transit and next rise or set |
| `ComputeJupiterNightUseCase` | Location + time + Red Spot position → the night's moon, shadow and Red Spot events, each marked when Jupiter is too low to observe it (ADR 0022) |
| `ObserveObjectsUseCase` | The catalog's objects plus the user's photometry targets as one list, so a variable star opens in Details and Field of View like any object |
| `ComputeObjectNightUseCase` | One target + location + instant + minimum altitude → `ObjectNight`: the night, the Moon, position, transit with altitude, rise and set, object and Moon altitudes every 10 minutes for the chart (ADR 0016), and the times the object crosses the minimum altitude (bisected between samples) |
| `Nights`, `SolarSystemObjects` | Shared rules: which night a time belongs to, the Moon for a night, the transit that belongs to a night (so both screens show the same one), and the Moon and planets with their ids |

### The `:astro` module

The astronomy math sits in its own module with no dependencies on the rest of the app (ADR 0012).
It is built on a vendored copy of Astronomy Engine by Don Cross (MIT): see
`astro/src/commonMain/kotlin/io/github/cosinekitty/astronomy/UPSTREAM.md` for its source, version
and the changes made for Kotlin Multiplatform. AstroPlanner's own API lives in
`com.jeffrwatts.astroplanner.astro`, and its tests compare results with JPL Horizons. The concepts
and formulas are explained in [astronomy.md](astronomy.md).

| API | Answers |
|-----|---------|
| `Sky.position(target, at, location)` | Altitude (with refraction), azimuth, and whether the target is still rising |
| `Sky.nextTransit` / `nextRise` / `nextSet` | When a target crosses the meridian, rises or sets; rise/set are null for targets that never rise or never set |
| `Sky.nextNight(location, after)` | Astronomical darkness (Sun below −18°); null when there is none |
| `Sky.moonPhase(at)` | Illuminated fraction and waxing/waning |
| `Sky.apparentEquatorial(target, at, location)` | Apparent right ascension and declination of date, topocentric |
| `Sky.hourAngle(target, at, location)` | Local hour angle, 0–24 h, from the position of date (Polaris's clock position) |
| `FieldOfViewMath.fieldOfView(optics)` | A telescope and camera's field width and height in degrees, and arcseconds per pixel |
| `FieldOfViewMath.offsetOf` / `positionAt` / `rotate` | Offsets from a centre on the tangent plane (gnomonic, as survey images are projected) and back; a frame turned by a position angle |
| `Jupiter.view(at)` | The four Galilean moons' sky-plane positions in Jupiter radii (north up, east positive), whether each is transiting, occulted or eclipsed, where its shadow falls, the pole's position angle, the sub-Earth latitude and the System II central meridian (ADR 0022) |
| `Jupiter.events(start, end, redSpotLongitude)` | Red Spot transits and each moon's transit, shadow transit, occultation and eclipse start and end, by sampling and bisection |
| `SkyTarget.Fixed` / `SkyTarget.SolarSystem` | Catalog targets (J2000, precessed to the date internally) and computed Solar System bodies |

The API works in absolute time (`kotlin.time.Instant`) and has no notion of time zones. Choosing
which night is "tonight" for a site, and showing times in the site's zone, belongs to the caller.

## Data layer

The data layer is organized by kind of data, not by screen (ADR 0006): each kind gets a package
with its repository, data sources and models. Repository interfaces, result types and domain
models are public; everything else is `internal` to `:shared`.

### Repositories

Each repository is the one owner of its kind of data. It exposes `Flow`s read from its source of
truth, so a screen updates by itself when the data changes, whoever changed it.

| Repository | Source of truth | Fed by | Notes |
|---|---|---|---|
| `DeepSkyObjectRepository` (`OfflineFirst…`) | `deep_sky_objects` and `custom_objects` tables | `KtorDeepSkyObjectNetworkDataSource` → `catalog/v2/catalog.json` | `refresh()` writes the feed into the catalog table and returns a `RefreshResult`; reads join the catalog with the user's saved objects, which a refresh never touches (ADR 0024) |
| `ObjectLookupRepository` | none (asks each time) | `KtorObjectLookupNetworkDataSource` → lookup service, with a token from `AppCheckTokenSource` | Looks up a name outside the catalog; maps every reply and failure to a `LookupResult`. The service caches for everyone, so the phone doesn't (ADR 0024). Each request carries an App Check token when one can be had (ADR 0025) |
| `PhotometryRepository` (`OfflineFirst…`) | photometry tables (index, added targets, comparison stars) | `KtorPhotometryNetworkDataSource` → `photometry/v1/` in the bucket; `KtorPreparationNetworkDataSource` → lookup service | The searchable index, refreshed weekly; a target's chart and comparison stars fetched when it is added. A star not prepared yet is asked for with `POST /v1/prepare/{id}` and fetched again while it is pending (ADR 0032, ADR 0033) |
| `ObjectImageRepository` (`OfflineFirst…`) | `object_images` table | `KtorImageManifestNetworkDataSource` → `images.json` | Picks one photo per object; stores photo and thumbnail URLs only. Objects without a photo get a survey picture framed to their size instead (`thumbnailsWithSurveyPictures`, `framedPictureUrl`), built from the catalog's `frameArcmin` with no extra table |
| `SiteRepository` | `observing_sites` and `site_settings` tables | `FusedDeviceLocationDataSource` | The active site is a saved site or the device location; the last fix is stored with the device's time zone (ADR 0013) |
| `PlaceLookupRepository` | none (asks each time) | `AndroidGeocoderDataSource` / `AppleGeocoderDataSource` (platform geocoders); `OpenMeteoPointDetailsNetworkDataSource` → Open-Meteo | Places by name for the add-site search, and the name, elevation and time zone of a map point. Nothing stored; a failed lookup leaves the field for the user to type (ADR 0035) |
| `EquipmentRepository` | `equipment_setups` and `equipment_settings` tables | none | No setups on install; the active setup is the selected one, else the first (ADR 0017) |
| `ObjectPlanRepository` | `object_plans` table | none | Per object, independently: a bookmark (Plan), an equipment setup and a saved framing (centre and camera angle); a row goes when all three are empty (ADR 0029) |
| `EquipmentCatalogRepository` | memory, starting from the bundled list | `KtorEquipmentListNetworkDataSource` → `equipment/v1/equipment.json` in the bucket | The telescopes, cameras and smart telescopes the setup picker offers; fetched once per launch when the picker opens, a newer release replacing the bundled copy (ADR 0034) |
| `ObservingPreferencesRepository` | `observing_preferences` table | none | The minimum imaging altitude, 30° until changed, kept within 0–80° |
| `PointingRepository` | none (a live stream) | `AndroidDeviceOrientationDataSource`, `AndroidMagneticDeclinationDataSource` | Rotation matrix → camera direction → smoothing → true azimuth via the site's magnetic declination (ADR 0019) |
| `UserDataRepository` | the user-data tables (`UserDataDao`) | none | All of the user's data as one backup file (`docs/backup-format.md`): export, read and restore by Replace or Merge, each in one transaction (ADR 0040) |
| `PlanningTimeRepository` | memory | none | The date and time the lists show, shared by Sky, Photometry and Plan; not kept across launches |
| `SkyImageSource` | none | none | Builds the URL of the precomputed survey image around a position in the sky image bucket, 5° for long focal lengths or 10° for short ones (`fieldDegreesFor`); Coil fetches it (ADR 0018) |

Models are mapped at each boundary (`NetworkDeepSkyObject → DeepSkyObjectEntity →
DeepSkyObject`), so a wire-format or schema change stays inside the data layer.

### Local storage

One Room database (`AstroPlannerDatabase`, SQLite, ADR 0005) with one DAO per kind of data. The UI
never reads the network directly: network results are written into the database and the screens
observe the database, so the app works offline with whatever it last fetched.

| Version | Change |
|---|---|
| 1 | Reset (ADR 0039): the tables as they stood after 18 earlier versions, with text ids for sites and setups and a last-changed time on user data. A file from the earlier history is wiped and starts fresh |
| 2 | `red_spot` dropped (auto-migration): the Great Red Spot's position is built in, not fetched (ADR 0022 amendment, #167) |

The schema is exported to `shared/schemas`; every change from version 1 needs a migration and a
test that upgrades a real file. User records that can come from another device (sites, setups)
have random UUIDs, and every user-data row carries `updatedAtEpochMillis`, set by its repository on
each write, so data can later be exported, imported and merged (#163). Single-value settings use single-row tables (`id = 0`) rather than a second
storage mechanism. Images are cached by Coil on disk, never in the database.

### Remote data sources

Every network data source (catalog, photo manifest, photometry files, equipment list,
Open-Meteo point details, lookups and preparation requests) shares one Ktor `HttpClient` (`createHttpClient`, ADR 0004), on the OkHttp
engine on Android and Darwin on iOS: JSON via kotlinx.serialization, `expectSuccess`, and a
30-second request timeout. The static files are public, so they need no authentication; calls to
the lookup service carry a Firebase App Check token (ADR 0025). Failed requests are not retried by
the client: the user retries with pull to refresh, and a pending star is fetched again while its
screen shows. The repositories map failures to `RefreshError.NETWORK` or `INVALID_DATA` (and
lookups to a `LookupResult`), and the screens show them as state.

The app refreshes when Sky opens and on pull to refresh. There is no background sync.

### Device data sources

Bound per platform in `platformModule`.

| Data source | Android | iOS |
|---|---|---|
| `DeviceLocationDataSource` | `FusedDeviceLocationDataSource`: one fix, precise when granted, else approximate | `CoreLocationDeviceLocationDataSource` |
| `DeviceOrientationDataSource` | `AndroidDeviceOrientationDataSource`: the rotation vector sensor, registered only while collected | `CoreMotionDeviceOrientationDataSource` |
| `MagneticDeclinationDataSource` | `AndroidMagneticDeclinationDataSource`: Android's World Magnetic Model | `TrueNorthMagneticDeclinationDataSource` |
| `AppCheckTokenSource` | `FirebaseAppCheckTokenSource`: Firebase App Check, with Play Integrity in release builds and debug tokens in debug builds (ADR 0025) | `NoAppCheckTokenSource` until iOS App Check is added |

## Threading

The rules are in ADR 0041. In short:

- **ViewModels run on the main thread** on both platforms (`viewModelScope`; Swift calls them
  from the main actor). A screen's calculations run in its combined Flow under
  `flowOn(dispatchers.default)`; everything else only combines finished values into UI state.
- **Everything below them is main-safe.** Data sources, repositories and use cases move their own
  heavy work to an injected `AppDispatchers.default` or `io`. A caller never needs `withContext`.
- **Ktor decodes on the caller's thread.** Its engines do the network I/O elsewhere, but `.body()`
  turns bytes into objects wherever it is called. Every Ktor data source wraps the request and
  `.body()` in `withContext(dispatchers.default)`. This is the trap behind #213: a 5 MB index
  decoded on the main thread at launch.
- **Repository Flows** do their mapping and sorting, then apply `flowOn(dispatchers.default)`.
  Room's queries already run on its own threads.
- **Work that isn't one screen's** runs in the application scope: `StartupSync` refreshes the
  photo list, the campaigns and the photometry index once per launch, and the campaigns and
  photometry data again after a restore. The Objects screen refreshes the catalog,
  whose download and errors it shows.
- **Shared mutable state** is guarded by a `Mutex` or held in a `MutableStateFlow`.

Where things stand: `AppDispatchers` is bound in DI. Every Ktor data source decodes on
`dispatchers.default`, and every repository Flow that maps ends with
`flowOn(dispatchers.default)`. The catalog and photometry index refreshes map there too. Each has
a test that fails if the work stays on the caller's thread (`RecordingDispatcher`). ViewModels
take the injected `AppDispatchers` and run their calculations under `flowOn(dispatchers.default)`;
Sky Tonight collects the catalog once. `StartupSync` runs in the application scope, started by
each platform's entry point. Backup export and import still encode and decode where they're
called: small, and only when the user asks.

## Outside the app

| Service | Used for |
|---|---|
| AstroPlanner sky-image bucket (Cloud Storage) | The deep-sky catalog `catalog/v2/catalog.json`, built and published by the `:catalog` job in AstroPlannerBackend; its format is specified there in `specs/catalog-v2.md`. The app computes each object's constellation from its position. Also the photometry index and per-star files under `photometry/v1/` (ADR 0032), and the equipment list `equipment/v1/equipment.json` (ADR 0034) |
| Cloudinary | The photo manifest `images.json`, and the photos and thumbnails themselves (served by its CDN) |
| Sky image bucket (Google Cloud Storage) | Precomputed DSS survey images, made by AstroPlannerBackend's image job: 5° and 10° fields for the field-of-view preview, and 16:9 heroes and square thumbnails framed to each object, shown where there is no photo; paths specified there in `specs/sky-images.md` |
| Lookup service (Cloud Run) | Asking for a variable star to be prepared (`POST /v1/prepare/{id}`, ADR 0033), and finding objects outside the catalog by name: AstroPlannerBackend's `GET /v1/objects/resolve`, which asks the catalog, its cache, OpenNGC, SIMBAD (on whichever mirror answers), then NED; API in its `specs/openapi.yaml` (ADR 0024) |
| Firebase App Check | Tokens that prove a lookup comes from a genuine copy of the app: Play Integrity in release builds, debug tokens in debug builds; project `astroplanner-backend` (ADR 0025) |
| Sentry | Crash reports. `initCrashReporting` starts the SDK first in `AstroPlannerApplication`; debug builds pass a blank DSN, which turns reporting off; release builds upload their R8 mapping file from CI (ADR 0010). Failures the app recovers from are reported as `HandledFailure`s (feature, reason, once per launch) through the `ErrorReporter` that repositories receive; each platform's navigation records the screens shown (`recordScreen`), so a report lists what led up to it. See [Monitoring](monitoring.md) |
| AstroPlannerData (GitHub) | Nothing at run time. The earlier data notebooks and `mobile/dso.json`, kept for reference; ids and type fixes in the backend's catalog follow them |
| Google Play | Delivery. CI signs release bundles and uploads them to the internal testing track (ADR 0009, [release.md](release.md)) |

## Key flows

**Opening the app.** `SkyTonightViewModel` starts by observing the database, so the screen fills
at once with the last catalog. It then calls `refresh()` on the deep-sky and photo repositories,
which fetch the catalog and `images.json` and write them into the database. The database flows
emit again and the screen updates. If the active site is the device location, the ViewModel also
asks for a fresh fix. Offline, the cached catalog stays on screen with a refresh error message.

**Opening an object.** The Navigator pushes `ObjectDetailsKey(id, time)`. A new
`ObjectDetailsViewModel` combines the object, its photo URL, the active site and the minimum
altitude, and runs `ComputeObjectNightUseCase` off the main thread. Changing the minimum altitude
in Tools › Sites writes one row; an open details screen recomputes because it observes that row.

**Polar alignment.** `PointingRepository` registers the rotation vector sensor only while the
point tab collects its flow, smooths the readings, and corrects magnetic azimuth by the site's
declination. The ViewModel compares the result with the celestial pole from `PointingMath` and
emits turn/raise guidance. The UI draws the camera preview underneath on its own.

## What the app does not have yet

A typical networked mobile app has the parts below. AstroPlanner leaves them out today because it
reads only public, static data and keeps everything else on the phone.

| Part | Why it is absent | When it arrives |
|---|---|---|
| Sign-in, token provider, secure token storage | No user accounts; every feed is public | With the backend (Stage 3+, issue #4) |
| Network dispatcher with retries and backoff | Idempotent GETs of static files, retried by the user; Ktor's timeout covers hangs | When the backend API grows |
| Writes to a server, idempotency keys | The one write, asking for a star to be prepared, is idempotent by design (ADR 0033) | With user data on the backend |
| Push notifications | Nothing changes server-side that the user must hear about | If the backend sends alerts (for example, clear-sky forecasts) |
| Background sync (WorkManager) | The catalog changes rarely; refreshing on open is enough | With offline sky images (issue #40) |
| Deep links | One entry point per tab | When notifications or sharing need them |

## Key choices

Each choice, its reason and what it costs; the ADRs have the full reasoning.

| Choice | Reason | Cost |
|---|---|---|
| Kotlin Multiplatform with native UI (ADR 0002) | Data, domain and ViewModels written and tested once; Compose and SwiftUI stay native | iOS work needs Kotlin knowledge; KMP tooling moves fast |
| Shared ViewModels with one `StateFlow` each (ADR 0008) | One-way state is easy to test without UI and fits declarative UI | A state class to maintain per screen |
| Database as the single source of truth (ADR 0005) | Offline use under a dark sky, and one path: network → database → UI | More code than showing network responses directly; schema migrations |
| Data layer by kind of data (ADR 0006) | Repositories are reused across screens; screens combine them freely | A screen's data is spread across several packages |
| Koin with constructor injection (ADR 0007) | Works in common Kotlin for both platforms; classes stay framework-free | Missing bindings fail at runtime, so a graph test guards them |
| Astronomy in a separate module on Astronomy Engine (ADR 0012) | Proven, accurate math checked against JPL Horizons, usable without the app | A vendored copy to keep in step with upstream |
| Images loaded by Coil from URLs (ADR 0016, ADR 0018) | Caching, decoding and memory management are solved problems | Images are cached only once viewed (issue #40 covers offline use) |
| SKIE for Swift interop (ADR 0021) | Swift reads flows, sealed classes and suspend functions natively; no annotations in shared code | A compiler plugin that must support each Kotlin release before an upgrade |

## Updating the diagram

The SVG is generated by [`images/architecture.py`](images/architecture.py), which holds every box
and arrow. Edit it and run `python3 docs/images/architecture.py docs/images/architecture.svg`.
Update the diagram in the same PR as any change that adds or removes a screen, repository, data
source or outside service.

## Decisions

See [`adr/`](adr/README.md) for every architecture decision record.
