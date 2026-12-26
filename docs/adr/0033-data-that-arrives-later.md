# 0033. Data that arrives later

- **Status:** Proposed
- **Date:** 2026-12-26

## Context

ADR 0032 phase 1 reads only static bucket files, and for most targets they already exist: the
index, a target file per prepared star or field, and pictures by the naming rule. Two situations
leave a file missing or late:

- **A slow or absent network.** The file exists but has not reached the phone.
- **The 1%: a target not prepared yet.** Any of the index's variables outside the seed list, and,
  later, deep-sky lookups. The bucket answers 404 until the backend makes the file.

To the app these are the same situation: the data arrives later. Today it is handled thinly:
- Adding a target fetches its file once. On failure or a 404 the next attempt is the next refresh,
  in practice the next launch.
- "Downloading", "offline" and "not prepared" all show as one pending state (`chartId` blank).
- A field of view opened before its colour picture exists falls back to NASA SkyView. The phone
  keeps that greyscale picture and never looks for the colour one again.

ADR 0032 left this to phase 2. This ADR designs it, and refines that sketch in three places:
retries run only while a screen is open, the lookup itself stays instant, and SkyView goes away.

## Decision

### Everything late is a pending item, read from the bucket

A pending item is a target file or a picture the app expects but does not have. It is always read
from the bucket, the same address as in the 99% case, so the read path doesn't change.

- **Target file:** pending when the target is in `added_targets` with no `target_details` row.
  The database already records this, so it survives restarts and offline nights. No new table.
- **Picture (hero, thumbnail, 5°, 10°):** pending when its bucket address doesn't answer. Only
  successful answers are cached (#125), so nothing wrong is kept.

### States the user can tell apart

| State | Meaning | Shown as |
|---|---|---|
| Ready | The item is on the phone | The data |
| Downloading | A request is in flight | A progress indicator |
| Waiting | The last attempt failed for want of network | "Waiting for a connection" |
| Being prepared | The bucket answered 404 and preparation has been asked for | "Comparison stars usually arrive within a minute, pictures within a few minutes" |
| Taking longer | Still being prepared after 5 minutes | "Taking longer than usual; it will appear when ready" |
| Not added | A target not in Photometry, whose file doesn't exist | "Add to Photometry to get its images and comparison stars" |

The times are fixed ranges, not live estimates. With the queue empty a star file takes under a
minute (worker start-up and one VSP request) and its four pictures 1–4 minutes more. A queue that
builds up adds at least 20 s per star ahead, and AAVSO failures are retried with growing gaps, which
is what "Taking longer" covers. A live estimate from the queue's length can come later if the queue
ever builds up.

"Waiting" and "Being prepared" come from the last attempt's answer and are kept in memory. After a
restart the first retry finds them again within seconds.

### Retries run while a screen is open

- **When:** while a screen showing pending items is visible, with backoff (5 s, 15 s, 30 s, then
  every minute); when the app returns to the foreground; when the network comes back.
- **Where:** the details screen and the Photometry tab, so a user who leaves and comes back sees the
  same thing either way.
- **No background work on the phone.** The slow work (queue, AAVSO, images) runs on the backend, and
  results wait in the bucket. Leaving a screen stops its retries; the next screen or launch picks
  them up.
- **Stop on final answers.** A target file with no comparison stars is final; it is shown as such
  and not retried.

### Preparation is asked for, never waited on

On a 404 for an added target that can be prepared, the app sends one request to the lookup service
(`POST /v1/prepare/{id}`, answered 202 with no body) and goes back to polling the bucket.

- **Fire and forget:** the endpoint queues a task and returns. The answer never carries data, so all
  reads stay on the bucket.
- **Idempotent:** tasks are named after the target, so a repeat after a restart joins the queued one.
  A request lost while offline is sent again by the next retry.
- **Bounded:** App Check (enforced), and at most 100 new stars queued a day per instance (the
  service runs at most 2). Requests for a star already prepared or queued don't count. Past the
  limit the answer is 429, and the app says the star will be prepared tomorrow. Only ids in the
  index are accepted.
- **What it makes:** the photometry worker writes the target file, then asks the image worker for its
  pictures. Comparison stars arrive first (seconds to a minute), pictures a few minutes later.

Viewing a target doesn't ask for preparation; adding it does. Browsing never costs an AAVSO request.

### No SkyView

The field of view reads only the bucket's colour picture. When it is missing the screen keeps its
layout and shows the state above, then shows the picture when a retry finds it. The SkyView source,
its Settings entry and its credit are removed.

### Deep-sky lookups stay instant

The lookup service keeps answering a lookup at once with a position, so a saved object exists
straight away and only its pictures are pending (the lookup already asks the image worker for them,
backend #34). A lookup that itself waits would need a pending-lookups table, holding the typed name
until an object exists. That is out of scope.

## Acceptance

1. **View, then add a star not yet prepared.** Details show the drawn picture; the field of view says
   to add it. After adding, without leaving the screen: the comparison stars arrive, then the hero
   picture, and the field of view shows the colour picture with comparison-star labels.
2. **Come back later.** Everything opens at once, as for a seeded star.
3. **Leave before it arrives, come back.** The screen shows the pending state, then updates as items
   arrive.
4. **Slow network** (emulator throttling, Network Link Conditioner): a seeded star shows
   "Downloading", then its data. Offline shows "Waiting for a connection", and the data appears when
   the network returns.

## Consequences

- No schema change. The app gains one retry helper shared by the photometry repository and the
  picture loader, and the ViewModels expose a state where they expose a pending flag today.
- The backend gains one small endpoint. The worker, queue and bucket layout are unchanged.
- Removing SkyView removes code and a source of wrong pictures.
- A result can appear later than it could have, when the user leaves before it arrives. That is the
  cost of no background work.
- Refines ADR 0032 phase 2. Amends AstroPlannerBackend ADR 0008 (preparation on request returns as a
  202-only endpoint).

## Open points

None.
