# 0037. Device tests on GitHub-hosted runners

- **Status:** Proposed
- **Date:** 2026-12-28
- **Supersedes:** [0036](0036-device-tests-on-firebase-test-lab.md)

## Context

ADR 0036 ran the Android device tests on Firebase Test Lab. The setup worked (the first run passed
all four journeys on a virtual device and a Pixel 6), but the Firebase console then announced that
**Test Lab shuts down on 30 September 2027**
([deprecation FAQ](https://firebase.google.com/docs/test-lab/migrate-faq)). Its replacement, Google
Cloud's Developer Device Platform, requires billing and moves to new pricing after 30 April 2027.

Meanwhile the iOS UI tests ran on a simulator on a GitHub-hosted macOS runner with no setup at all.
GitHub-hosted runners are free for a public repository, need no cloud project, service account or
signing, and keep results next to the run that produced them.

The journeys check that screens load, search works and navigation goes where it should. An
emulator or simulator catches nearly all of that; real hardware mostly adds camera, sensors and
performance, which these tests don't exercise.

## Decision

- **Run both platforms' device tests on GitHub-hosted runners**, in the **Device tests** workflow:
  Android on an emulator (Ubuntu runner with KVM, API 34, Pixel 6 profile, through
  `reactivecircus/android-emulator-runner`), iOS on the newest iPhone simulator of a macOS runner.
- **Nightly and by hand, not on pull requests.** PR checks stay quick; a failure shows up the next
  morning, with the report or result bundle kept as an artifact for 14 days.
- **No real devices for now.** If a problem that only real hardware shows slips through, a paid
  device farm (Developer Device Platform, AWS Device Farm or another) is decided then. The tests
  are standard instrumentation tests and XCUITest, so they move unchanged.

## Consequences

- The Test Lab job, `ops/setup-test-lab.sh` and the `TEST_LAB_*` repository variables go away.
  The owner deletes the dedicated test project (`astroplanner-test-runner`), which holds nothing
  else.
- CLAUDE.md's goals name GitHub-hosted emulators and simulators for device testing.
- Moving the tests onto pull requests later is a trigger change in the workflow, at the cost of
  about 15 minutes more per PR for the iOS job.
- Tests reaching the lookup service (Add Object, adding a Photometry target) still need an App
  Check debug token registered for the test builds; until then the journeys avoid them.
