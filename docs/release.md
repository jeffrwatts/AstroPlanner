# Releasing

Every push to `main` that passes CI is built, signed and uploaded to the **Google Play internal
testing track** by `.github/workflows/release.yml`. Promotion beyond internal testing (closed
testing, production) is a human action in Play Console. The decisions behind this are in
[ADR 0009](adr/0009-release-pipeline-to-play-internal.md).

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

Every build has two numbers. Settings → About shows both, for example **Version 2.0.0 (143)**.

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

It does not change on every upload; the build number does that. The iOS app will use the same
pair: version name as "Version" (`CFBundleShortVersionString`), build number as "Build"
(`CFBundleVersion`).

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
