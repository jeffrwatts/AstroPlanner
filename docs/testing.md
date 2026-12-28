# Testing

| Layer | Where | Runs | What it covers |
|---|---|---|---|
| Unit tests | `shared/src/commonTest`, `androidApp/src/test`, `astro/src/commonTest` | `./gradlew check`, on every PR | ViewModels, repositories, mappers and the astronomy math, with fakes and in-memory databases |
| Device tests (Android) | `androidApp/src/androidTest` | By hand on an emulator or phone; nightly on Firebase Test Lab | Journeys through the real app on a device, network included |
| UI tests (iOS) | `iosApp/AstroPlannerUITests` | By hand on a simulator; nightly on a GitHub-hosted simulator (ADR 0036) | The same journeys, through the SwiftUI app |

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

### On Firebase Test Lab

The **Device tests** workflow (`.github/workflows/device-tests.yml`, ADR 0036) builds the debug
app and its tests and runs them on Firebase Test Lab: one virtual device and one physical phone,
nightly and from the Actions tab (Run workflow, on `main`). A failure on either device fails the
run; each result in the test project's Test Lab history has the log and a video.

It runs in a dedicated test project that CI signs in to without a key. One-time setup, by the
owner:

1. In the Firebase console, create a project for testing only (Spark plan, no Analytics).
2. In Cloud Shell, run `ops/setup-test-lab.sh <project-id>`. It enables the APIs, creates the
   `test-lab-runner` service account, and lets this repository's workflows on `main` act as it.
3. Add the three repository variables it prints: `TEST_LAB_PROJECT`,
   `TEST_LAB_WORKLOAD_IDENTITY_PROVIDER` and `TEST_LAB_SERVICE_ACCOUNT`.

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

The **Device tests** workflow's iOS job runs them on the newest iPhone simulator of a
GitHub-hosted macOS runner, alongside the Android run on Test Lab. Hosted runners are free for a
public repository and need no signing. When a test fails, the result bundle (`.xcresult`, with each
test's log and screenshots) is kept as a run artifact for 14 days; open it in Xcode.

Firebase Test Lab shuts down on 30 September 2027 (ADR 0036, amendment); the plan is to move the
Android run to an emulator on a hosted runner before then.

### Running them

On a simulator (any booted one; pass its id):

```sh
cd iosApp
xcodebuild test -project AstroPlanner.xcodeproj -scheme AstroPlanner -configuration Debug \
  -destination 'id=<simulator id>'
```

One test: add `-only-testing:AstroPlannerUITests/AppJourneysUITests/testAddSiteOpensTheMapAndCancels`.
In Xcode: the AstroPlanner scheme's Test action (⌘U), or the diamond beside a test.
