# 0026. Offline images in app storage

- **Status:** Proposed
- **Date:** 2026-12-23

## Context

Every image the app shows lives only in Coil's disk cache: the owner's photos, the survey
thumbnails and heroes (AstroPlannerBackend `specs/sky-images.md`), and the 5° and 10°
field-of-view images (ADR 0018). That cache is 2% of free storage, between 10 and 250 MB, drops
the least recently used images when full, and sits in the app's cache folder. Android may clear
that folder when storage runs low, and the user can clear it in system settings.

Dark sites often have no signal, so an object looked at at home may be missing at the
telescope (#40). The cache is right for browsing and stays as it is. What's needed offline has
to be stored where only the app removes it.

Sizes, from the bucket: thumbnails 15–40 KB, heroes 20–270 KB, 5° fields about 1.5 MB, 10°
fields about 1.2 MB. Thumbnails and heroes for all 368 catalog objects come to about 40 MB.
Every image path is permanent: a changed frame or position gives a new path rather than new
pixels at the old one.

## Decision

1. **Two kinds of offline image:**
   - **Pictures** (thumbnail and hero for every catalog object, and the owner's photos) download
     automatically in the background, on an unmetered network only, so lists and details pages
     work offline. Settings has a switch for this, on by default, and shows the space used.
   - **Field images** download when the user taps **Save for offline** on an object (later, for
     a whole plan from the Planner page), on any network, since they asked. They come in the
     field size each saved setup needs (`fieldDegreesFor`), about 2.7 MB an object for a short
     and a long focal length.
2. **Kept until deleted.**
   - Field images stay until the object's **Remove offline** or Settings' **Clear offline
     images**.
   - A picture is deleted when the catalog or photo list no longer refers to its URL, or when
     the switch is turned off.
   - Images never go stale, so nothing expires.
3. **Data layer** (shared, ADR 0006):

   | Element | Role |
   |---|---|
   | Room table `offline_images` | One row per saved file: `url` (key), `objectId`, `kind` (thumbnail, hero, photo, photo thumbnail, field 5°, field 10°), `fileName`, `bytes`, `savedAt`, and whether it was requested (field images) or automatic (pictures) |
   | `OfflineImageFileDataSource` | Writes and deletes files under the app's files directory (`offline_images/`). It writes a temporary file and renames it once complete, so a cut-off download never looks saved. |
   | `OfflineImageNetworkDataSource` | Downloads bytes with the shared Ktor client and the app's User-Agent |
   | `OfflineImageRepository` | `syncPictures()` brings the automatic set in line with the catalog and photo list. `save(objectId)` and `remove(objectId)` handle field images. `observeSavedFiles(): Flow<Map<url, fileUrl>>` and `observeUsage()` expose what's saved. |

4. **The ViewModels swap URLs, not the image loader.** Sky Tonight, Details and Field of view
   combine `observeSavedFiles()` with the URLs they already choose, and hand a local `file://`
   URL to the screen when one is saved. The screens and Coil stay unchanged, and iOS's loader
   will get the same local URLs. A URL not saved goes to the network as now, through Coil's
   cache.
5. **Background work:**
   - Android uses **WorkManager**: a periodic job (daily), plus one after each catalog or photo
     refresh, each needing an unmetered network and storage that isn't low.
   - The job only calls `syncPictures()`, which downloads missing pictures one at a time and
     skips a 404 (no image made yet), to retry on the next run.
   - iOS uses its background task scheduler later, calling the same repository.
6. **Not backed up.** The `offline_images/` folder is left out of the phone's backup (#68), since
   everything in it can be downloaded again.

## Alternatives

- **A larger Coil disk cache** (say 1 GB): one line, but still in the cache folder, which Android
  and the user can empty, so still no guarantee. Kept as is.
- **A Coil interceptor** that serves saved files: keeps the ViewModels unchanged, but it is
  Android-only, hides offline state from the UI, and iOS would need its own. Rejected for the URL
  swap in shared code.
- **Downloading every field image** (about 500 MB per field size for the catalog): too much to
  take without asking. Field images stay on request.

## Consequences

- With the switch on, the app uses about 40 MB of storage without being asked, shown in
  Settings. Turning the switch off frees it.
- Lists and details pages work offline for every catalog object. The field of view works offline
  for objects saved for it.
- **New elements:** the `offline_images` table (a schema change), background work through
  WorkManager (a new dependency), and three ViewModels that combine one more flow.
- A first sync takes a few minutes on Wi-Fi: 736 small files, one at a time, gentle on the
  bucket.
- Looked-up objects (AstroPlannerBackend #21) can be saved for offline once their images exist.
