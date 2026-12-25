# 0030. Release pipeline to TestFlight

- **Status:** Proposed
- **Date:** 2026-12-25

## Context

Android builds reach testers automatically through the Play internal track (ADR 0009). The iOS
app (ADR 0020) needs the same path to TestFlight, with the same rule: signing
material and store credentials live only in CI, agents never handle them, and anything beyond
testing is a human action (`CLAUDE.md`).

Apple has no key limited to TestFlight. An App Store Connect API key has a role, and the narrowest
role that can upload builds is App Manager. Signing can be done either by Xcode in the cloud
("cloud-managed" certificates, which need an Admin key) or with a distribution certificate and
provisioning profile created once by the owner.

An App Store Connect record already exists from an earlier attempt: "Astro Planner (Island
Skies)", bundle ID `com.islandskiesastro.astroplanner.ios`. A record's bundle ID cannot change.

## Decision

- **Continuous delivery to TestFlight.** `release-testflight.yml` runs after CI succeeds on a push
  to `main`, beside `release.yml`, checks out the commit CI tested, archives the Release
  configuration and uploads it. It can also be started by hand. Adding external testers and
  submitting to the App Store stay human actions in App Store Connect.
- **Manual signing with a distribution certificate and an App Store profile**, created once by
  the owner, plus an **App Store Connect API key with the App Manager role** for the upload. Not
  cloud signing: that needs an Admin key, which can do anything in the account.
- **Credentials only in the protected GitHub Environment `testflight`** (deployments limited to
  `main`): the certificate as a base64 `.p12` and its password, the profile, and the API key with
  its ID and issuer. The certificate goes into a throwaway keychain; everything is removed at the
  end of the run. The team ID is a variable, since it is in every signed build anyway.
- **The profile is set in a generated `Local.xcconfig`**, which only the app target reads. Passed
  on the command line it would also reach the Swift package targets, which take no profile.
- **Bundle ID `com.islandskiesastro.astroplanner.ios`**, the existing record's. Debug builds use
  `.debug` after it.
- **Build number = the TestFlight workflow's run number**, for version 2.0.0 and later. Monotonic
  and needs no commits back to the repository. The version name stays shared with Android.
- **`ITSAppUsesNonExemptEncryption = NO`**: the app uses only standard HTTPS, so builds aren't held
  for the export-compliance question.
- **The app icon** is rendered from the Android launcher artwork until there is dedicated iOS art.

## Consequences

- Every merge produces an Android and an iOS test build. A failure in either release workflow
  shows only in the Actions tab until #33 (release alerts) is done.
- The distribution certificate expires on 2027-12-25 and the profile with it; the Apple Developer
  membership renews on 2027-03-15. Renewing either means updating the environment's secrets.
- Lookups use App Check with App Attest (ADR 0025, amended); the workflow writes the Firebase
  config from the environment's `IOS_GOOGLE_SERVICE_INFO_PLIST_BASE64`.
- Crash reports from iOS release builds need their dSYMs in Sentry; the export uploads symbols to
  Apple only, and a Sentry upload step can follow.
