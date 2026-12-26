# 0032. Static read path, preparation on request

- **Status:** Proposed
- **Date:** 2026-12-26

## Context

Photometry reached the phone through three paths:
- a published file of four curated targets (ADR 0031);
- the VSX variable list, for search;
- a call to the lookup service that queues a star, followed by polling until the star's file and
  pictures exist (AstroPlannerBackend ADR 0008, ADR 0006).

Each path has its own tables, refresh and waiting states. The waiting logic is spread through
`PhotometryRepository`, two ViewModels and the UI states, and its retry loop stops when the user
leaves the details screen. Deep-sky lookups have a fourth path: a synchronous answer with a
position, but no frame and no pictures.

Almost every request is for data that already exists. Standard fields can all be prepared ahead of
time, and a variable star needs preparing only for the first person who adds it. Waiting for the
backend is the rare case, but today it shapes the common one.

## Decision

Two phases. The first assumes every target's data already exists in the bucket. The second adds
one preparation flow, shared by deep-sky objects and variable stars, for when it doesn't.

### Phase 1: everything is a static file

The app reads public files from the `astroplanner-sky-images` bucket and nothing else. The read
path makes no lookup-service calls, needs no App Check, and has no waiting states.

| What | File | Deep-sky | Photometry |
|---|---|---|---|
| Search index | One file per kind | `catalog/v2/catalog.json` (exists) | `photometry/v1/index.json`: variables and standard fields, each with a `kind` |
| Per-target detail | One file per target | Not needed: the index has position, size and frame | `photometry/v1/stars/<id>.json` for variables, `photometry/v1/fields/<id>.json` for standard fields: chart ID, AUID, `fetchedAt`, comparison stars |
| Pictures | By naming rule | hero, thumbnail, 5°, 10° (exist) | The same rule and folders |

- **The Photometry tab starts empty.** The user adds what they want:
  - **search** for a variable star;
  - **browse standard fields**, sorted by tonight's altitude at the user's site;
  - **campaigns** come later.

  A user who doesn't calibrate may never add a field. The four published targets are no longer
  shown automatically.
- **Adding a target** inserts its ID and fetches its detail file. A target whose file hasn't
  arrived yet (offline, or one request in flight) shows as loading. Missing files are fetched again
  when the tab opens.
- **Comparison-star charts are 3° wide** (VSP's "B" scale, 180′) for variables: the widest VSP
  chart to the deep limit; wider ones stop at magnitude 12. The app shows the stars inside the
  user's frame. Standard fields use each field's own size from AAVSO's list.
- **The field-of-view picture is chosen by the setup, not the object kind:** 5° or 10°, as today
  (`fieldDegreesFor`). Every target gets both.
- **A star with no comparison stars** is common (no AAVSO sequence) and is shown as such. It is
  not an error.

#### Local data

Five photometry tables replace seven. Deep-sky tables don't change.

| Table | Role | Replaces |
|---|---|---|
| `photometry_index` | Cache of the index: everything that can be added. Replaced whole. | `variable_stars` |
| `photometry_index_info` | One row: the index's version and download time | `variable_list_info` |
| `added_targets` | User data: what the user added, stars and fields, in order | `added_variables` |
| `target_details` | Cache of each added target's file: only what the index lacks | `photometry_targets`, `prepared_stars` |
| `comparison_stars` | Cache: comparison stars per added target | both comparison-star tables |

- **Keys:**
  - `target_details.targetId` → `added_targets.targetId` and `comparison_stars.targetId` →
    `target_details.targetId`, both with cascade delete, so removing a target clears its cache;
  - no foreign key to `photometry_index`, which is replaced whole: a cascade from it would delete
    user data. The tab joins it by query.
- **Migration (13 → 14, manual):** IDs in `added_variables` move to `added_targets`, and the cached
  variable list becomes the index until the next download. Installs that listed the four phase-zero
  targets keep them as added targets, under their index IDs, and My list items follow. Charts and
  comparison stars are fetched again from the bucket. Nothing the user chose is lost.
- **Refresh:**
  - the index is checked at most weekly and skipped when its version hasn't changed;
  - detail files are refreshed after 60 days (`fetchedAt`), as star files are today.

#### Backend

- **The index file:** the VSX variable list plus the standard fields, each entry with `kind`,
  position, frame and the variable's ephemeris. Built and published like `variables.json`, which
  it replaces.
- **Standard fields, prepared ahead of time,** from AAVSO's standard field list
  (`apps.aavso.org/vsd/stdfields`):

  | Series | Fields |
  |---|---|
  | 1000 | Standard cluster fields (Henden) |
  | 2000 | Landolt fields near −50° |
  | 3000 | Landolt equatorial fields (SA 92–115 and others) |
  | 4000 | Landolt fields near +50° |

  Each entry gives RA, Dec, field size and star count. Names with "SFn" are subsets of a larger
  field. Each field is one VSP request (`special=std_field`, at the field's own size), 20 s apart,
  plus four pictures. **First:** the equatorial Landolt fields SA 92–115, placed from Landolt's own
  catalogue (VizieR II/183A) while AAVSO's list was unavailable: each centre is the mean position
  of the field's standards, and each chart covers them all, at magnitude 16.
- **A seed command** prepares about 20 chosen variables through the existing queue and image
  worker, to stand in for the 99% case until phase 2.
- **Paths:** star files stay in `photometry/v1/stars/`, where the photometry worker writes them;
  field files sit beside them in `photometry/v1/fields/`, and the app picks the folder by `kind`.
  Moving stars to a new folder would have needed double writes while installed apps read the old
  one, a change to the worker's bucket permissions, and copies of the stars already prepared.

### Phase 2: preparation on request (designed later)

One flow for a target whose files don't exist yet, whether a deep-sky lookup or a new variable
star:
- the app asks the service, which answers with what is known at once (a resolved position, or the
  star's list entry);
- workers write the static files: the photometry worker writes the detail file, and the image
  worker makes the pictures, the 5° first;
- an app-wide pending mechanism re-fetches the bucket with backoff, outlives any one screen, and
  switches the field of view from SkyView to the bucket picture in place;
- saved deep-sky lookups get a frame and pictures.

The phase 1 read path doesn't change: phase 2 only adds a branch where a detail file or picture is
missing.

## Consequences

- One read pattern for both kinds: search the cached index, add, fetch a detail file if the kind
  has one, and build picture addresses from position and frame.
- `PhotometryRepository` drops the merge of published and added targets, the duplicate check, the
  four preparation outcomes and the pending-star retries. `PreparedStarNetworkDataSource` and
  `PrepareUntilReady.kt` leave the read path; the service call returns, isolated, in phase 2.
- Until phase 2, a variable not yet prepared shows no details or comparison stars. The seed list
  covers testing.
- My list (framings, ADR 0029) and the Photometry tab (membership) stay separate lists.
- Supersedes the published-targets part of ADR 0031. Amends AstroPlannerBackend ADR 0006
  (pictures for every target in the index) and ADR 0008 (the read path no longer calls the lookup
  service).

## Open points

- AAVSO's standard field list timed out (504) on 2026-12-26. When it is back: compare its centres
  and sizes with SA 92–115's, and decide on the other series and on subset ("SFn") fields.
