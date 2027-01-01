# Releasing

Every push to `main` that passes CI is built, signed and uploaded to the **Google Play internal
testing track** by `.github/workflows/release.yml`. Promotion beyond internal testing (closed
testing, production) is a human action in Play Console. The decisions behind this are in
[ADR 0009](adr/0009-release-pipeline-to-play-internal.md).

The same push is archived, signed and uploaded to **TestFlight** by
`.github/workflows/release-testflight.yml` ([ADR 0030](adr/0030-testflight-release.md)); see
[iOS: TestFlight](#ios-testflight) below.

## How a build is made

1. CI passes on a push to `main`, which triggers the release workflow. It can also be started by
   hand from the Actions tab ("Release (Play internal)" → Run workflow).
2. The workflow runs in the `play-internal` GitHub Environment, the only place the signing and
   Play credentials exist.
3. `./gradlew :androidApp:bundleRelease` produces an R8-minified, signed bundle. Pull request CI
   runs the same task unsigned, so R8 failures show up before merge.
   - **No shared caches:** the release job doesn't restore Gradle's Actions caches, which other
     workflows on `main` also write. Every dependency is resolved from the repositories.
   - **On failure:** a follow-up step re-resolves the build's plugins with `--info`, so the log
     shows what each repository answered.
   - **Version code:** `100 + run number` of the release workflow, so it always increases and
     stays above the previous implementation's builds.
   - **Version name:** `astroplanner.versionName` in `gradle.properties` (see
     [Versions](#versions)).
4. During the build, the Sentry Gradle plugin uploads the R8 mapping file to Sentry
   ([ADR 0010](adr/0010-crash-reporting-with-sentry.md)).
5. The bundle and its R8 mapping file are uploaded to the internal track. The mapping file
   deobfuscates Play's crash reports. The bundle and mapping are also kept as a workflow
   artifact for 30 days.

## Versions

Every build has two numbers. Tools › About shows both, for example **Version 2.0.0 (143)**.

| | Example | Who sets it | When it changes |
|---|---|---|---|
| **Version name** | `2.0.0` | A person, in `gradle.properties` | When a release means something |
| **Build number** (Android `versionCode`) | `143` | CI | Every upload to Play |

The build number tells uploads apart. It is the number Play Console lists, the `+143` in
Sentry's release name, and the number in the pipeline's **Released** step. Builds made outside
CI have build number 1, shown as **(dev)**.

The version name follows `major.minor.patch` and is changed by hand, in its own small pull
request:

- **patch** (2.0.1): a set of fixes worth promoting beyond the internal track;
- **minor** (2.1.0): a new feature or a group of features;
- **major** (3.0.0): a large change, such as a redesign or a new data format.

It does not change on every upload; the build number does that. The iOS app uses the same pair:
version name as "Version" (`CFBundleShortVersionString`, `MARKETING_VERSION` in
`iosApp/Configuration/Shared.xcconfig`), build number as "Build" (`CFBundleVersion`). Its build
number is the TestFlight workflow's run number, so it differs from Android's for the same commit.

## One-time setup

Done once by the project owner. Agents never see or handle these values.

### 1. Play Console service account

1. In Google Cloud Console (any project), create a service account, then create a JSON key for
   it.
2. In Play Console → **Users and permissions** → **Invite new users**, add the service account's
   email. Under **App permissions**, add AstroPlanner and grant only:
   - **Release apps to testing tracks**
   - **View app information (read-only)**

   Do not grant production release or account-level permissions.

### 2. GitHub Environment `play-internal`

Repository **Settings → Environments → New environment** → `play-internal`:

- **Deployment branches and tags:** Selected branches → `main`.
- **Environment secrets:**

| Secret | Value |
|--------|-------|
| `UPLOAD_KEYSTORE_BASE64` | The upload keystore, base64-encoded: `base64 -i upload.jks \| pbcopy` |
| `UPLOAD_KEYSTORE_PASSWORD` | Keystore password |
| `UPLOAD_KEY_ALIAS` | Key alias. Preferably an environment **variable** instead (below). |
| `UPLOAD_KEY_PASSWORD` | Key password |
| `PLAY_SERVICE_ACCOUNT_JSON` | Full contents of the service account's JSON key |
| `SENTRY_AUTH_TOKEN` | A Sentry organization auth token (Sentry → Settings → Developer Settings → Organization Tokens). Organization tokens are limited to CI tasks such as uploading mapping files and creating releases. |
| `GOOGLE_SERVICES_JSON` | Full contents of `google-services.json` from the Firebase console (project `astroplanner-backend` → Project settings → Your apps). Enables App Check in release builds (ADR 0025). |

- **Environment variables:** `UPLOAD_KEY_ALIAS` = the key alias. The alias is not sensitive, and
  as a variable it is not masked in logs (as a secret, every occurrence of its value is masked).
  The workflow reads the variable first and falls back to the secret.

The upload keystore is the one already registered for this Play listing. With Play App Signing,
it is the upload key; Google holds the app signing key.

## Play Console: app content

Play Console's **App content** pages, needed before a closed testing release. The answers below
follow what the code does. Keep them in step with [the privacy policy](privacy-policy.html) when a
feature starts sending something new.

- **Privacy policy:** <https://jeffrwatts.github.io/AstroPlanner/privacy-policy> (`docs/privacy-policy.html`, served by GitHub Pages from `docs/` on `main`; `docs/.nojekyll` serves the files as they are). The same link is under Tools › About in the app.
- **App access:** all functionality is available without special access (no login).
- **Ads:** no ads.
- **Content rating:** a reference app (astronomy); no violence, sexuality, gambling or user-generated content.
- **Target audience:** 18 and over. Not designed for children.

### Data safety

- **Does the app collect or share user data?** Yes, collected. None of it is shared: every recipient below is a service provider acting for the app.
- **Encrypted in transit?** Yes: every request uses HTTPS.
- **Can users request deletion?** No account exists, so nothing is linked to a person. Uninstalling removes the data on the phone.

| Data type | Collected | Why | Optional | Notes |
|---|---|---|---|---|
| Location → Precise location | Yes (not ephemeral: Open-Meteo keeps request logs up to 90 days) | App functionality | Yes | Only a point picked on the map when adding a site, sent once to Open-Meteo for elevation and time zone. The device location used for altitudes never leaves the phone. |
| App activity → In-app search history | Yes | App functionality | Yes | Object names typed into an online lookup, and star numbers asked to be prepared, sent to the lookup service. |
| App info and performance → Crash logs, Diagnostics | Yes | App functionality (crash fixing) | No | Sentry, with `sendDefaultPii = false`. |
| Device or other IDs | Yes | App functionality, fraud prevention | No | Sentry's random installation ID; Firebase App Check attestation (Play Integrity). |

Not collected: the backup file (Tools › Back up and restore) is written only where the user saves it through the system dialog, and the app never sends it anywhere, so it is not user data leaving the app under Play's definition.

## Building a release locally

Release builds read signing settings from environment variables and are unsigned when those are
absent:

```sh
ASTROPLANNER_KEYSTORE_PATH=/path/to/upload.jks \
ASTROPLANNER_KEYSTORE_PASSWORD=... ASTROPLANNER_KEY_ALIAS=... ASTROPLANNER_KEY_PASSWORD=... \
ASTROPLANNER_VERSION_CODE=1 \
./gradlew :androidApp:bundleRelease
```

Debug builds use the app ID suffix `.debug`, so they can be installed beside the Play build.

## iOS: TestFlight

`release-testflight.yml` runs after CI passes on `main`, or by hand from the Actions tab. It
archives the Release configuration on a macOS runner, signs it with the distribution certificate
and uploads it with the App Store Connect API key. Apple then processes the build (usually 10–30
minutes) before it shows in TestFlight for internal testers.

After the upload, the archive's debug symbols (dSYMs) are uploaded to Sentry, so iOS crash and
hang reports name the function and line. The Kotlin framework is linked statically, so the app's
dSYM covers the shared Kotlin code too.

App: "Astro Planner (Island Skies)", bundle ID `com.islandskiesastro.astroplanner.ios`, team
`QJ5B4B4J9U`.

### One-time setup (owner)

1. **Developer portal:** the App ID `com.islandskiesastro.astroplanner.ios` with the App Attest
   capability; an **Apple Distribution** certificate made from a signing request on the owner's
   Mac (exported as `.p12`); an **App Store Connect** profile for that App ID and certificate.
2. **App Store Connect:** a Team API key with the **App Manager** role.
3. **GitHub Environment `testflight`**, deployments limited to `main`:

   | Name | Kind | Value |
   |---|---|---|
   | `IOS_DIST_CERT_P12_BASE64` | secret | `base64 -i dist.p12` |
   | `IOS_DIST_CERT_PASSWORD` | secret | the `.p12` password |
   | `IOS_PROVISIONING_PROFILE_BASE64` | secret | `base64 -i <profile>.mobileprovision` |
   | `ASC_API_KEY_P8_BASE64` | secret | `base64 -i AuthKey_<id>.p8` |
   | `ASC_API_KEY_ID` | secret | the key's ID |
   | `ASC_API_ISSUER_ID` | secret | the issuer ID |
   | `IOS_GOOGLE_SERVICE_INFO_PLIST_BASE64` | secret | `base64 -i GoogleService-Info.plist`, from the Firebase iOS app (App Check with App Attest, ADR 0025) |
   | `SENTRY_AUTH_TOKEN` | secret | a Sentry organization token, as for `play-internal`; used only to upload debug symbols |
   | `APPLE_TEAM_ID` | variable | `QJ5B4B4J9U` |

### Renewals

- The certificate and profile expire on **2027-12-25**: make a new certificate and profile, then
  replace the three signing secrets.
- The Apple Developer membership renews on **2027-03-15**; if it lapses, uploads fail and TestFlight
  builds stop working.

