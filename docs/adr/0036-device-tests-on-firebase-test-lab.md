# 0036. Device tests on Firebase Test Lab

- **Status:** Proposed
- **Date:** 2026-12-27

## Context

The project goals named AWS Device Farm for device testing. The first device tests now exist:
four journeys through the real app on each platform (Compose UI tests on Android, XCUITest on iOS;
`docs/testing.md`). They need real devices to run on regularly, without anyone at a laptop.

Both farms run standard instrumentation tests and XCUITest on physical devices, so the tests
themselves don't depend on the choice. What differs is cost and what each brings with it:

- **AWS Device Farm:** $0.17 a device-minute after a one-time trial of 250–1,000 minutes, or $250
  a month for an unmetered device. It needs an AWS account, a new way for CI to sign in, and a
  second bill.
- **Firebase Test Lab:** free for up to 15 test runs a day on the Spark plan (5 on physical
  devices), where a run is the test suite on one device; then $5 a physical device-hour and $1 a
  virtual one on Blaze. The app already uses Firebase for App Check, and CI already signs in to
  Google Cloud without keys.

## Decision

- **Run the device tests on Firebase Test Lab**, from a **Device tests** workflow: nightly, and by
  hand from the Actions tab. Not on every pull request, which would use up the daily quota.
- **Android first**, on one virtual device and one physical phone: two runs a day. iOS follows on
  physical iPhones once its tests are built for devices in CI.
- **A dedicated test project**, separate from `astroplanner-backend`. Firebase's documentation
  warns that the roles needed to run tests reach every Cloud Storage bucket in their project;
  the backend project holds the public bucket the app reads. The test project holds nothing else,
  stays on the Spark plan with no billing account, and so can't run up charges.
- **Keyless sign-in.** The test project has its own workload identity pool, whose provider accepts
  only this repository's workflows on `main`. The workflow acts as `test-lab-runner`, which has
  the Editor role on the test project only (Test Lab's own results bucket requires it). The owner
  runs `ops/setup-test-lab.sh` once in Cloud Shell; it creates no key.

## Consequences

- CLAUDE.md's goals name Firebase Test Lab in place of AWS Device Farm.
- The free quota bounds how much runs: more devices or a run on every pull request would mean
  moving the test project to Blaze, with a budget alert.
- Tests reaching the lookup service (Add Object, adding a Photometry target) need an App Check
  debug token registered for the test builds; until then the journeys avoid them.
- Results stay in the test project's Test Lab history (`AstroPlanner`), with logs and videos for
  each device, for 90 days.

## Amendment (2026-12-28): Test Lab is deprecated

After this decision, the Firebase console announced that **Test Lab shuts down on 30 September
2027** ([deprecation FAQ](https://firebase.google.com/docs/test-lab/migrate-faq)). Its
replacement, Google Cloud's Developer Device Platform, matches Test Lab's rates until 30 April
2027 and then moves to new pricing, and it **requires billing**: there is no equivalent of Test
Lab's no-cost use.

The first run passed on both Android devices (four tests each), and the setup costs nothing, so
Android stays on Test Lab until then. What changes:

- **iOS runs on a simulator on a GitHub-hosted macOS runner**, not on Test Lab's iPhones, in the
  same Device tests workflow. Hosted runners are free for public repositories and need no
  signing; Test Lab would need a signed device build, bringing Apple signing into a test
  workflow for a service with nine months left.
- **The long-term default is emulators and simulators on GitHub-hosted runners**, for Android as
  for iOS. It costs nothing and could run on every pull request. Moving Android there is planned
  before Test Lab shuts down.
- **Physical devices become a paid option**, decided closer to the date: Developer Device
  Platform with billing and a budget alert, or another farm. The tests are standard
  instrumentation tests and XCUITest, so they move unchanged.
