# Architecture

AstroPlanner follows Google's guide to app architecture: a UI layer, an optional domain layer and
a data layer, with unidirectional data flow. Everything below the UI lives in the `:shared`
Kotlin Multiplatform module and is reused on Android and iOS.

```
androidApp (Compose UI)         iosApp (SwiftUI, Stage 3)
            \                      /
             ViewModels  (shared)
                   |
             Repositories (interfaces)
              /                 \
   Local data sources       Network data sources
   (Room DAOs)              (Ktor)
```

## UI layer

Each screen has one shared ViewModel exposing a single immutable UI state as a `StateFlow`;
user events are plain functions on the ViewModel (ADR 0008).

| Class | Role |
|-------|------|
| `SkyTonightViewModel` (`:shared`) | Combines the active site, the catalog and the time (live each minute, or a planning time set by the night slider, day steps, a date or Tonight) into `SkyTonightUiState`, running `ComputeSkyTonightUseCase` off the main thread and keeping only the latest result; refreshes the catalog and the device position when created |
| `SkyTonightUiState` (`:shared`) | Site name and time zone, the time shown, whether it is live and where it falls in the night, the computed sky, the search text and the objects shown (above the horizon, or every match while searching), refresh status and error |
| `SkyTonightRoute` / `SkyTonightScreen` (`:androidApp`) | Site in the top bar with search, polar alignment and settings; fixed compact header (◀ date ▶ with a date picker; Tonight/Live/Now chip; Moon phase icon and the Moon for the night; at night or while planning, the dusk-to-dawn slider with the time shown at its end); object list with thumbnails (or a drawn picture by type, the Moon's phase), catalog ids, transit times and green/orange rising/setting markers, pull-to-refresh; tapping a row opens its details; messages when there is no position or no data |
| `ObjectDetailsViewModel` (`:shared`) | Created per object with its id and the time Sky Tonight showed; combines the active site, the catalog, the photo URL and the minimum altitude into `ObjectDetailsUiState` (with the object's kind and type for its drawn picture), running `ComputeObjectNightUseCase` off the main thread |
| `ObjectDetailsRoute` / `ObjectDetailsScreen` (`:androidApp`) | Photo (or the drawn picture for its type), catalog id and type, RA/Dec (J2000 for deep-sky objects, of date for the Moon and planets), the night's dark period, the Moon with a phase icon, the transit with its altitude, and `NightAltitudeChart`: object (orange) and Moon (blue) altitude from dusk to dawn, with a button that opens `FullscreenChart`; a Field of view button for deep-sky objects |
| `FullscreenChart` (`:androidApp`) | The night chart full screen, held in landscape with the system bars hidden while shown; marks the minimum altitude and, with dotted lines to the time axis and their times, the meridian crossing and the minimum-altitude crossings |
| `FieldOfViewViewModel` (`:shared`) | Created per deep-sky object; holds the survey image, the setups with the active one, the `Framing` and the frame centre's RA/Dec as `FieldOfViewUiState`. Gestures, flips, reset and contrast update the state synchronously and never fetch (ADR 0018) |
| `Framing` (`:shared`) | Geometry of the image under the fixed camera frame: where the frame sits on the image, rotation, flips and zoom; pans in screen pixels, the N/E directions on screen and the camera's position angle |
| `FieldOfViewRoute` / `FieldOfViewScreen` (`:androidApp`) | The survey image under the active setup's frame, with drag, pinch and twist gestures, the N/E marker, a setup chooser, frame size, centre and camera angle, flips, reset and contrast; a retry button when the image fails |
| `PolarAlignmentViewModel` (`:shared`) | Combines the active site and `PointingRepository` into `PolarAlignmentUiState`: where the phone points, the celestial pole and Polaris, the turn/raise correction and whether it is within 1°; and for the Polaris clock tab, Polaris's hour angle, distance from the pole and clock position with flips, refreshed every 10 seconds. The sensor runs only on the point tab (ADR 0019) |
| `PolarAlignmentRoute` / `PolarAlignmentScreen` (`:androidApp`) | Two tabs. Point north: optional CameraX picture under rulers of altitude and azimuth scaled to the camera's field of view, pole and Polaris markers (an edge arrow when off screen), turn/raise guidance, readouts, compass accuracy and declination; asks for the camera permission. Polaris clock: a 12-hour dial with Polaris on it, hour angle, distance from the pole, time and flips. Keeps the screen on |
| `SettingsViewModel` (`:shared`) | Active site, saved sites, last device fix, location status and the add-site form, equipment setups with the active one and the add-equipment form (with a live field-of-view preview), and the minimum altitude as `SettingsUiState`; locates the device when the screen opens with the device location selected |
| `SettingsRoute` / `SettingsScreen` (`:androidApp`) | Site list with selection, delete confirmation, add-site dialog; equipment list with each setup's field of view, selection, delete confirmation and add-equipment dialog; a minimum-altitude stepper (5° steps); Android's location permission prompt, after which it asks the ViewModel to locate again |
| `AstroPlannerTheme` (`:androidApp`) | Dark, high-contrast colors and Material's standard type scale. Readability comes from following the phone's font-size setting (all text in sp); layouts are checked at 100%, 130% and 200%, with the Sky Tonight row stacking Alt/Az under the text and the chart sizing its margins and hour spacing to its labels at large settings |

### Domain layer

Used where logic combines several repositories and is worth testing on its own (ADR 0015).

| Class | Role |
|-------|------|
| `ComputeSkyTonightUseCase` | Deep-sky objects + location + instant → `SkyTonight`: the night, the Moon, and each object's position, nearest transit and next rise or set. Pure; calls the `:astro` Sky API |
| `ComputeObjectNightUseCase` | One target + location + instant → `ObjectNight`: the night, the Moon, position, transit with altitude, rise and set, object and Moon altitudes every 10 minutes for the chart (ADR 0016), and the times the object crosses the user's minimum altitude (bisected between samples) |
| `Nights`, `SolarSystemObjects` | Shared rules: which night a time belongs to, the Moon for a night, and the Moon and planets listed with their ids |

### Navigation

Navigation 3 (ADR 0014). `AstroPlannerNavigation` owns the back stack, a list of
`@Serializable` keys (`SkyTonightKey`, `SettingsKey`, `ObjectDetailsKey(objectId, time)`) saved across process death, and maps each
key to its screen. Each entry gets its own `ViewModelStore`, so a screen's ViewModel is
cleared when the screen is popped. Screens receive navigation as callbacks (`onOpenSettings`,
`onOpenObject`, `onBack`).

## Dependency injection

Koin builds the graph from modules in `:shared/di` (ADR 0007). Production classes use plain
constructor injection and never reference Koin. `platformModule` supplies the HTTP engine and the
database builder per platform. `AstroPlannerApplication` starts Koin on Android.

## Crash reporting

`core/crashreporting/initCrashReporting` starts Sentry from shared code. It's called first in
`AstroPlannerApplication.onCreate`, with the build's release name. Debug builds pass a blank DSN,
which turns reporting off. Release builds upload their R8 mapping file to Sentry from CI
(ADR 0010).

## Data layer

The data layer is organized by kind of data, not by screen (ADR 0006). Each kind of observing
target gets its own package with a repository, data sources and models. Deep-sky objects are the
first:

| Class | Role |
|-------|------|
| `DeepSkyObjectRepository` | Public interface: `observeDeepSkyObjects(): Flow`, `refresh(): RefreshResult` |
| `OfflineFirstDeepSkyObjectRepository` | Reads from the database; refresh writes network data into it; maps failures to `RefreshError` |
| `DeepSkyObjectNetworkDataSource` / `KtorDeepSkyObjectNetworkDataSource` | Fetches `dso.json`; returns `NetworkDeepSkyObject` DTOs |
| `DeepSkyObjectDao` / `DeepSkyObjectEntity` | Room access to the cached deep-sky objects |
| `DeepSkyObject`, `ObjectType` | Domain model exposed to the layers above |
| `core/data/RefreshResult`, `RefreshError` | Sync outcome shared by every kind of data |

Models are mapped at each boundary (`NetworkDeepSkyObject → DeepSkyObjectEntity → DeepSkyObject`),
so a wire-format or schema change stays inside the data layer. Data-layer classes are
`internal` to `:shared`; only repository interfaces, result types and domain models are public.

Screens are free to combine repositories: a catalog screen can show deep-sky objects, variable
stars and spectroscopy targets side by side without the data layer knowing about the screen.

The deep-sky object feed is published from the `AstroPlannerData` repository via GitHub Pages; its
format is specified there in `specs/dso_json_spec.md`.

Object photos are the second kind of data (ADR 0016), shaped the same way:

| Class | Role |
|-------|------|
| `ObjectImageRepository` | Public interface: `observeImageUrl(objectId): Flow<String?>`, `observeThumbnailUrls(): Flow<Map>`, `refresh(): RefreshResult` |
| `OfflineFirstObjectImageRepository` | Reads from the database; refresh fetches the manifest, picks one photo per object and stores its URL |
| `ImageManifestNetworkDataSource` / `KtorImageManifestNetworkDataSource` | Fetches the photo manifest `images.json` from the image host; returns `NetworkImage` DTOs |
| `ObjectImageDao` / `ObjectImageEntity` | Room access to object → photo URL and square thumbnail URL (`object_images`) |

The photos themselves are loaded and cached by Coil in the Android UI.

## Observing sites

Every calculation uses the **active site**: a saved site or the device location (ADR 0013).

| Class | Role |
|-------|------|
| `SiteRepository` | Public interface: saved sites, the active site, selection, add/delete, `refreshDeviceLocation()` |
| `DefaultSiteRepository` | Sites and selection from the database; device position from `DeviceLocationDataSource`, stored as the last fix with the device's time zone |
| `SiteDao`, `ObservingSiteEntity`, `SiteSettingsEntity` | Room: saved sites, and one settings row (selection plus last fix) |
| `DeviceLocationDataSource` | Platform location: `FusedDeviceLocationDataSource` (Android: one fix, precise when granted, else approximate), a placeholder on iOS |
| `ObservingSite`, `ActiveSite`, `LocationFix`, `NewSite` | Domain models. A site always carries an IANA time zone; `NewSite` validates input |
| `PreloadedSites`, `PreloadDefaults`, `Migration1To2` | Sites every install starts with (Mauna Kea Visitor Center), inserted when the database is created (`PreloadDefaults`, which also inserts the preset equipment) or upgraded to version 2 |
| `EquipmentRepository` | Public interface: setups, the active setup (selected, else the first), select/add/delete |
| `DefaultEquipmentRepository`, `EquipmentDao`, `EquipmentSetupEntity`, `EquipmentSettingsEntity` | Room: setups and one selection row (ADR 0017) |
| `PresetEquipment`, `Migration3To4` | The three preset setups, inserted when the database is created or upgraded to version 4 |
| `ObservingPreferencesRepository` | Public interface: the minimum imaging altitude (30° until changed, kept within 0–80°) |
| `DefaultObservingPreferencesRepository`, `ObservingPreferencesDao`, `ObservingPreferencesEntity` | Room: one preferences row, absent until the user changes a preference (schema version 5) |

Times for a site are shown in the site's time zone, not the phone's.

## Phone orientation

| Class | Role |
|-------|------|
| `PointingRepository` | Public interface: where the phone's camera points, smoothed, as true altitude and azimuth (`Pointing`) |
| `DefaultPointingRepository` | Rotation matrix → pointing direction (`PointingMath`) → smoothing → magnetic azimuth corrected by the site's declination |
| `DeviceOrientationDataSource` | Platform orientation: `AndroidDeviceOrientationDataSource` (rotation vector sensor, registered only while collected), a placeholder on iOS |
| `MagneticDeclinationDataSource` | `AndroidMagneticDeclinationDataSource` (Android's World Magnetic Model), zero on iOS for now |
| `PointingMath`, `PolarisClockMath` | Camera direction from the rotation matrix, altitude/azimuth, vector smoothing, the visible celestial pole and the turn/raise correction; Polaris's clock position from its hour angle, with flips |

## Sky images

| Class | Role |
|-------|------|
| `SkyImageSource` | Public interface: the survey image around a position, as a `SkyImage` (URL, centre, size, pixels) |
| `SkyViewImageSource` | NASA SkyView DSS cut-outs, 5° at 3000 pixels, TAN projection, JPEG (ADR 0018). Coil fetches and caches the image in the UI; the app's image loader allows a minute to read and names the app in a User-Agent |

## Astronomy calculations

The `:astro` module holds the astronomy math, with no dependencies on the rest of the app
(ADR 0012). It is built on a vendored copy of Astronomy Engine by Don Cross (MIT): see
`astro/src/commonMain/kotlin/io/github/cosinekitty/astronomy/UPSTREAM.md` for its source, version
and the changes made for Kotlin Multiplatform. AstroPlanner's own API on top of it lives in
`com.jeffrwatts.astroplanner.astro`. Its tests compare results with JPL Horizons. The concepts and
formulas behind it are explained in [astronomy.md](astronomy.md).

| API | Answers |
|-----|---------|
| `Sky.position(target, at, location)` | Altitude (with refraction), azimuth, and whether the target is still rising |
| `Sky.nextTransit` / `nextRise` / `nextSet` | When a target crosses the meridian, rises or sets; rise/set are null for targets that never rise or never set |
| `Sky.nextNight(location, after)` | Astronomical darkness (Sun below -18°); null when there is none |
| `Sky.moonPhase(at)` | Illuminated fraction and waxing/waning |
| `Sky.apparentEquatorial(target, at, location)` | Apparent right ascension and declination of date, topocentric |
| `Sky.hourAngle(target, at, location)` | Local hour angle, 0–24 h, from the position of date (Polaris's clock position) |
| `FieldOfViewMath.fieldOfView(optics)` | A telescope and camera's field width and height in degrees, and arcseconds per pixel |
| `FieldOfViewMath.offsetOf` / `positionAt` / `rotate` | Offsets from a centre on the tangent plane (gnomonic, as survey images are projected) and back; a frame turned by a position angle |
| `SkyTarget.Fixed` / `SkyTarget.SolarSystem` | Catalog targets (J2000, precessed to the date internally) and computed Solar System bodies |

The API works in absolute time (`kotlin.time.Instant`) and has no notion of time zones. Choosing
which night is "tonight" for a site, and showing times in the site's zone, belongs to the
caller.

## Decisions

See [`adr/`](adr/README.md): networking in ADR 0004, local data and offline-first in ADR 0005, data-layer organization in ADR 0006, DI in ADR 0007, ViewModels and UI state in ADR 0008, the release pipeline in ADR 0009, crash reporting in ADR 0010, astronomy calculations in ADR 0012, observing sites in ADR 0013, navigation in ADR 0014, Sky Tonight in ADR 0015, object details and photos in ADR 0016.
