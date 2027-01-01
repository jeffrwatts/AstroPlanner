# Architecture Decision Records

Significant decisions are recorded here as short, numbered documents. Each ADR states the
context, the decision and its consequences. ADRs are immutable once accepted; a later ADR
supersedes an earlier one rather than editing it.

To add one, copy [`0000-template.md`](0000-template.md) to `NNNN-short-title.md` using the
next free number, and link it from the PR that implements it.

| ADR | Title | Status |
|-----|-------|--------|
| [0001](0001-record-architecture-decisions.md) | Record architecture decisions | Accepted |
| [0002](0002-kotlin-multiplatform-build.md) | Kotlin Multiplatform build setup | Accepted |
| [0003](0003-ci-on-github-actions.md) | CI on GitHub Actions | Accepted |
| [0004](0004-networking-with-ktor.md) | Networking with Ktor and kotlinx.serialization | Accepted |
| [0005](0005-offline-first-data-with-room.md) | Offline-first data with Room KMP | Accepted |
| [0006](0006-data-layer-organized-by-data-type.md) | Organize the data layer by data type, not by screen | Accepted |
| [0007](0007-dependency-injection-with-koin.md) | Dependency injection with Koin | Accepted |
| [0008](0008-shared-viewmodels-and-ui-state.md) | Shared ViewModels and UI state | Accepted |
| [0009](0009-release-pipeline-to-play-internal.md) | Release pipeline to the Play internal track | Proposed |
| [0010](0010-crash-reporting-with-sentry.md) | Crash reporting with Sentry | Proposed |
| [0011](0011-agent-roles-and-workflow.md) | Agent roles and workflow | Proposed |
| [0012](0012-astronomy-calculations-with-vendored-astronomy-engine.md) | Astronomy calculations with a vendored Astronomy Engine | Proposed |
| [0013](0013-observing-sites-and-device-location.md) | Observing sites and device location | Proposed |
| [0014](0014-navigation-with-navigation-3.md) | Navigation with Navigation 3 | Proposed |
| [0015](0015-sky-tonight.md) | Sky Tonight | Proposed |
| [0016](0016-object-details-and-photos.md) | Object details and photos | Proposed |
| [0017](0017-equipment-setups.md) | Equipment setups | Proposed |
| [0018](0018-field-of-view-preview.md) | Field-of-view preview | Proposed |
| [0019](0019-polar-alignment-with-phone-sensors.md) | Polar alignment with the phone's sensors | Proposed |
| [0020](0020-ios-app-with-swiftui.md) | The iOS app: SwiftUI over the shared ViewModels | Proposed |
| [0021](0021-swift-interop-with-skie.md) | Swift interop with SKIE | Proposed |
| [0022](0022-jupiter-planner.md) | Jupiter planner | Proposed |
| [0023](0023-risk-tiered-merges-modeled-on-claude-ship.md) | Risk-tiered merges for agent pull requests, modeled on Claude Ship | Proposed |
| [0024](0024-custom-objects.md) | Objects outside the catalog: lookup and saved objects | Proposed |
| [0025](0025-app-check-for-backend-calls.md) | App Check tokens on calls to AstroPlanner's backend | Proposed |
| [0026](0026-offline-images.md) | Offline images in app storage | Proposed |
| [0027](0027-hiding-objects.md) | Hiding objects instead of a target list | Superseded (removed 2026-12-28) |
| [0028](0028-tabs-with-a-stack-per-tab.md) | Tabs, each with its own back stack (amended: Tools tab, no Settings; Sky, Photometry, Plan, Tools, site in the date header) | Proposed |
| [0029](0029-my-list.md) | My list: saved objects and framings (amended: object plans) | Accepted |
| [0030](0030-testflight-release.md) | Release pipeline to TestFlight | Proposed |
| [0031](0031-photometry-targets.md) | Photometry targets in the app | Proposed |
| [0032](0032-static-read-path.md) | Static read path, preparation on request | Proposed |
| [0033](0033-data-that-arrives-later.md) | Data that arrives later | Proposed |
| [0034](0034-equipment-picker.md) | Equipment picker from a bundled, published list | Proposed |
| [0035](0035-add-site-from-a-map.md) | Add a site from a map | Proposed |
| [0036](0036-device-tests-on-firebase-test-lab.md) | Device tests on Firebase Test Lab | Superseded by 0037 |
| [0037](0037-device-tests-on-github-hosted-runners.md) | Device tests on GitHub-hosted runners | Proposed |
| [0038](0038-aavso-campaigns-in-the-photometry-tab.md) | AAVSO campaigns in the Photometry tab (amended: found from Photometry's search) | Proposed |
| [0039](0039-database-reset-text-ids-last-changed.md) | Database reset: version 1, text ids, last-changed times | Proposed |
| [0040](0040-back-up-and-restore-to-a-file.md) | Back up and restore the user's data to a file | Proposed |
| [0041](0041-main-safe-data-layer.md) | Threading: a main-safe data layer | Proposed |
