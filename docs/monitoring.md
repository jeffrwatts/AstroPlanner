# Monitoring failures that aren't crashes

Most things that go wrong for someone using the app don't crash it. A published file that no longer
parses, a service that refuses the app's App Check token, or a site saved without a time zone leaves
the app running on old or missing data, and nobody hears about it. These failures are reported to
Sentry alongside crashes, so they can be found and handed to an agent in the same way: Sentry's alert
rules open a GitHub issue labelled `field-error` (or `feedback`), and Crash triage explains it (see
[Agentic workflow](agentic-workflow.md)). Feedback is never handed to the Builder without the owner
adding `agent:build`, since anyone with the app can write it.

## How a failure is reported

- A repository that recovers from a failure reports a `HandledFailure` to the `ErrorReporter` it was
  given (`core/crashreporting`). The failure has a **feature** and a **reason**, both short, stable codes;
  a **subject** when several things can fail separately (a star's id); and **details** for whoever looks
  into it.
- Sentry groups reports by feature and reason, not by stack trace, and tags each with
  `failure.feature`, `failure.reason` and `failure.subject`. Sentry adds the phone model, OS version and
  app release itself.
- Each failure is sent **once per launch**; a repeat only leaves a breadcrumb, which later reports show.
- **A lost connection is never reported.** Being offline at a dark site is expected; an error status, a
  file that can't be read or a refused request is not.
- **No personal data:** no coordinates, site names, search text or file contents. Screen names keep
  catalog ids (`ObjectDetails m31`), which name no one. An error's cause is sent as `ReportedCause`:
  its type and the first line of its message, without URL query strings (where a position or a
  search travels), response text or coordinate-like numbers. On iOS, Sentry's own failed-request
  events and network breadcrumbs are off for the same reason.
- Each report also carries the **screens shown before it**: both platforms' navigation calls
  `recordScreen` with the same names (`Sky`, `Photometry/AddVariable`, `Tools/Backup`).
- Debug builds have no Sentry DSN, so nothing is sent from them.
- **Test devices:** Google Play's pre-launch devices (Firebase Test Lab) and emulators, which Play's app
  review uses, tag everything they send `test_device: true`. The Sentry alert rules that open GitHub
  issues leave those events out. They stay in Sentry, searchable as `test_device:true`.
- **Test devices**, meaning Google Play's pre-launch devices (Firebase Test Lab, which runs every
  uploaded build) and any emulator (Play's app review uses them), don't report `appcheck.token` /
  `appcheck.refused` (emulators can never pass Play Integrity). Everything else, crashes
  included, is reported from them as from any phone.
- **Open-Meteo's daily limit** (`site.point_details` / `http_429`) is reported from no phone. The
  limit counts requests per network address, and shared addresses (Google's review devices,
  carriers' shared addresses) reach it through other apps' use (#177). The app can't change that,
  and adding a site recovers by leaving elevation and time zone to fill in.

## What is reported

| Feature | Reasons | Means |
|---|---|---|
| `feed.catalog`, `feed.images`, `feed.equipment`, `feed.campaigns`, `feed.photometry_index`, `feed.photometry_star` | `http_<status>`, `unreadable`, `unknown_version` | A published file is missing or no longer matches what the app reads. Phones keep their cached or built-in copy. |
| `photometry.download` | `http_<status>`, `unreadable` | A star's file failed to download (subject: the star). |
| `photometry.preparation` | `slow` | A star still isn't prepared after five minutes, which suggests a backend step failed (subject: the star). |
| `photometry.field` | `file_missing` | A standard field has no file; fields are all built ahead of time. |
| `appcheck.token` | Android: `http_<status>` for a Firebase error carrying a status (403 on a device or emulator that fails Play Integrity), `firebase`, or `unknown`; iOS: the error's domain and code | Play Integrity or App Attest gave no token. Android adds the Google Play services version and state. |
| `appcheck.refused` | `http_401`, `http_403` | The lookup service refused a lookup or a preparation request. |
| `lookup.service` | `http_<status>`, `unreadable` | The lookup service failed in some other way. |
| `site.location` | `play_services_<code>`, `core_location_<code>` | No device position because location services failed. No fix in time (indoors, location off) and a refused permission aren't reported. |
| `site.place_search`, `site.place_name`, `site.point_details` | `http_<status>`, `unreadable`, `unexpected`, `unknown_time_zone` | A lookup for adding a site failed, or the time zone service named a zone this phone doesn't know, which would put every time at that site off. |
| `backup.read` | `unreadable`, `malformed`, `too_new` | A file that says it is an AstroPlanner backup couldn't be used. Any other file is the person's choice, not a fault. |
| `backup.export`, `backup.restore` | `write_failed`, `database` | Saving or restoring a backup failed. |

Freezes are reported by Sentry itself: Android's "app not responding" and iOS app hangs are on by default.

## Feedback

People can also tell us what looks wrong: **Tools › Send feedback**, or **Report a problem with this
star** (or field) on a photometry target's details. `FeedbackViewModel` sends the text through
`FeedbackRepository` (`SentryFeedbackRepository`) as a Sentry event of its own:

- tagged `feedback.about` (`general` or `photometry_star`) and `feedback.subject` (the target's id);
- with the text as the `message` extra (not also as Sentry user feedback, which Sentry files as a
  second issue), and the title
  `Feedback (mpuma): <first line>`;
- grouped one issue per message, so each can open its own GitHub issue;
- with context extras: `shownTime`, `site.kind` and `site.timeZone`, never the site's position or name;
  for a photometry target also `star.*` (AUID, type, range, period, ephemeris, chart, comparison stars,
  state), `night` and `star.events` (the predicted maxima or minima shown, recomputed for the same site
  and time), and `setup.fieldOfView` when a setup is chosen for it;
- with the screens shown before, like every report.

The screen lists what is sent before the person sends it. Development builds send nothing and say so.

## Finding them in Sentry

- **Issues**, searched by tag: `failure.feature:appcheck.token`, `failure.feature:feed.*` for every feed,
  or `feedback.about:*` for feedback.
- An issue's **Tags** panel breaks it down by device, OS and release, which shows whether a failure
  belongs to one kind of phone.
- An event's **Breadcrumbs** list the screens shown before it.
