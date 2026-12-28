# Testing

| Layer | Where | Runs | What it covers |
|---|---|---|---|
| Unit tests | `shared/src/commonTest`, `androidApp/src/test`, `astro/src/commonTest` | `./gradlew check`, on every PR | ViewModels, repositories, mappers and the astronomy math, with fakes and in-memory databases |
| Device tests (Android) | `androidApp/src/androidTest` | By hand on an emulator or phone; nightly on a GitHub-hosted emulator (ADR 0037) | Journeys through the real app on a device, network included |
| UI tests (iOS) | `iosApp/AstroPlannerUITests` | By hand on a simulator; nightly on a GitHub-hosted simulator (ADR 0037) | The same journeys, through the SwiftUI app |

## Device tests (Android)

`AppJourneysTest` drives the debug app with Compose UI tests, as a user would:

- **Tonight** shows the night at a chosen site.
- **Search** on Tonight opens an object's details.
- **The Photometry search** finds a variable star in the downloaded index.
- **Add site** opens the map and cancels.

The tests are end to end: the catalog and the photometry index come from the public bucket, as
on a user's phone. None of them calls the lookup service, so they need no App Check token. A first
launch downloads the catalog and the index, so the waits are generous.

`TestSiteRule` adds and selects a fixed site (Mauna Kea) before each test, so results don't depend
on the device's location or on the sites already saved. Afterwards it selects the site that was
selected before and deletes its own, so a run leaves a developer's data as it found it.

### Running them

On a connected emulator or phone:

```sh
./gradlew :androidApp:installDebug :androidApp:installDebugAndroidTest
adb shell am instrument -w com.islandskiesastro.astroplanner.debug.test/androidx.test.runner.AndroidJUnitRunner
```

One test: add `-e class com.jeffrwatts.astroplanner.android.journeys.AppJourneysTest#addSiteOpensTheMapAndCancels`.

`./gradlew :androidApp:connectedDebugAndroidTest` also works and writes an HTML report under
`androidApp/build/reports/`. It uninstalls the debug app when it finishes, though, and the app's
data goes with it, so the `adb` route is the one to use on a device you also use by hand.

### Writing one

- Find elements by the text or content description a user sees (`hasText("Add site")`,
  `hasContentDescription("Settings")`). That keeps each test honest about what is on screen.
- Wait with `waitUntilAtLeastOneExists` for anything that depends on the network or a computation.
  Never sleep.
- Leave no trace: undo what a test adds, as `TestSiteRule` does.
- Avoid flows that reach the lookup service (Add Object, adding a Photometry target). Those need
  an App Check debug token, which the test setup doesn't have yet.

### Nightly

The **Device tests** workflow (`.github/workflows/device-tests.yml`, ADR 0037) runs them every night,
and from the Actions tab (Run workflow), on two emulators on GitHub-hosted Ubuntu runners: Android 14
(API 34) on a Pixel 6, and the oldest supported Android, 8 (API 26), on a small Pixel 4a. Animations
are off. When a test fails, the HTML report (`androidTests/connected`) is
kept as a run artifact for 14 days.

## UI tests (iOS)

`AppJourneysUITests` covers the same four journeys with XCUITest, finding elements by the labels
a user sees, as on Android. CI compiles them on every PR (`xcodebuild build-for-testing`) but
doesn't run them.

XCUITest runs in its own process and can't reach the app's code, so the test site is selected
through a launch argument instead of a rule:

- `-uiTestSite`: the app selects the fixed test site (`UiTestSite.select()` in `:shared`,
  iosMain), remembering the site selected before.
- `-uiTestRestore`: each test's `tearDown` relaunches the app with this to select the previous
  site again and delete the test site.

Debug builds only: `prepareForUITests()` in `AstroPlannerApp.swift` is compiled under `#if DEBUG`.

### Nightly

The **Device tests** workflow runs them on two simulators on GitHub-hosted macOS runners,
alongside the Android run: the newest iPhone the runner offers, and iOS 18 on a small iPhone SE.
The second is built with the macOS 15 image's newest Xcode, which is older than `macos-latest`'s and
so also catches Swift that only a newer compiler accepts. macOS images carry no iOS 17 runtime,
the app's minimum; the OS sweep below downloads it. Hosted runners are free for a public
repository and need no signing. When a test fails, the result bundle (`.xcresult`, with each
test's log and screenshots) is kept as a run artifact for 14 days; open it in Xcode.

### OS sweep, before a release

The **OS sweep** workflow, started by hand from the Actions tab, runs the same journeys on every
version the app supports that a hosted runner can start: Android API 26 to 37 (Android 8 to 17)
on a Pixel 6 emulator, and iOS 17, 18 and 26. iOS 17 isn't on any runner image, so the job
downloads the runtime, retrying a flaky download. About 15 jobs, so it isn't nightly: run it before
a release, or after raising a dependency or the SDK level. Failure reports and result bundles are
kept as artifacts, as for the nightly run.

### Running them

On a simulator (any booted one; pass its id):

```sh
cd iosApp
xcodebuild test -project AstroPlanner.xcodeproj -scheme AstroPlanner -configuration Debug \
  -destination 'id=<simulator id>'
```

One test: add `-only-testing:AstroPlannerUITests/AppJourneysUITests/testAddSiteOpensTheMapAndCancels`.
In Xcode: the AstroPlanner scheme's Test action (⌘U), or the diamond beside a test.
