# 0025. App Check tokens on calls to AstroPlanner's backend

- **Status:** Proposed
- **Date:** 2026-12-22

## Context

The lookup service (AstroPlannerBackend ADR 0004) costs money and outside-service quota on every
cache miss, so it should answer copies of AstroPlanner and not scripts. Today it is private
behind Cloud Run IAM, which the app can't pass. The service already verifies Firebase App Check
tokens in `X-Firebase-AppCheck`, with a mode switch: off, monitor (log only), enforce. The app
has to send them before the service can go public.

## Decision

- **Firebase App Check in the Android app**, on Firebase project `astroplanner-backend` (the same
  Google Cloud project as the backend). `google-services.json` stays out of git, as the repo has
  kept it since Stage 0: the release workflow writes it from the `GOOGLE_SERVICES_JSON` secret in
  the `play-internal` environment and fails without it; developers copy it from the Firebase
  console. The `google-services` plugin is applied only when the file is present, so PR CI and
  agent builds work without it; their lookups simply carry no token.
- **Provider by build type.** Release builds use Play Integrity, which vouches for an unmodified
  copy installed from Google Play (signing key SHA-256 registered in App Check). Debug builds,
  installed from Android Studio, use the debug provider; each install logs a debug token that the
  owner adds in the Firebase console. The two factories live in the `release` and `debug` source
  sets, so the debug provider never ships.
- **`AppCheckTokenSource` in `:shared`.** One data source, one source: Firebase on Android
  (`FirebaseAppCheckTokenSource`), and on iOS `IosAppCheckTokenSource` over the app's Swift
  `FirebaseAppCheckTokens` (see "iOS" below); `NoAppCheckTokenSource` where Firebase isn't
  configured.
  `KtorObjectLookupNetworkDataSource` asks it for a token per request and sends the header when
  there is one. A missing token never blocks the request on the phone; the service decides.
- **Tokens only when needed.** Auto-refresh is off, so a token is fetched when a lookup needs one
  rather than at every launch. Firebase caches the token until shortly before it expires, and
  Play Integrity's daily quota (10,000 calls) goes on lookups only.
- **Firebase Analytics stays out.** Only `firebase-appcheck` and its providers are added.
- **iOS (amended 2026-12-25).** Firebase App Check is a Swift package (`FirebaseCore`,
  `FirebaseAppCheck`) that Kotlin can't call, so the app implements `IosAppCheckTokens` (a
  callback interface in `:shared`) over it and passes it to `startAstroPlanner`. Release builds use
  **App Attest** (the App ID has the capability; the entitlement's environment is `production`
  for Release, `development` for Debug). Debug builds use the debug provider, as on Android.
  `GoogleService-Info.plist` is a secret of the `testflight` environment, written into the app by
  `release-testflight.yml`; builds without it configure no Firebase and send no token. Auto-refresh
  is off, as on Android.

## Rollout

1. Ship this to internal testing with the service still private.
2. Service to `APP_CHECK_MODE=monitor` and public (`allUsers` invoker); watch the logs for valid
   tokens from the Play build and the debug build.
3. Service to `enforce`.

## Consequences

- Lookups from modified copies, emulators without a registered debug token, and scripts are
  refused once the service enforces. Sideloaded release builds fail Play Integrity too.
- iOS lookups from builds without the Firebase config (local and CI builds) are refused under
  enforce, as Android builds without `google-services.json` are.
- Play's Data safety form must mention that Play Integrity, through Firebase App Check, sends
  device and app integrity signals to Google.
- Firebase is a new dependency of the app (BoM-managed), and the `google-services` Gradle plugin
  reads the config at build time.
