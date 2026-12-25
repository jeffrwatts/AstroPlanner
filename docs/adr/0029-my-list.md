# 0029. My list: saved objects and framings

- **Status:** Accepted
- **Date:** 2026-12-24 (amended 2026-12-25: one entry per object)

## Context

Hiding (ADR 0027) lets the user drop objects not worth keeping. The opposite is needed too:
keeping the ones worth coming back to. Some objects look unpromising in the app but are good
targets with the right framing. NGC 5367, for example, is a 2′ nebula at the head of a 1°
globule. Group shots (Leo Triplet, Markarian's Chain) are framings too: the catalog lists single
objects only.

The field of view screen already pans, zooms, rotates and flips a sky image under the active
equipment's frame and works out the camera angle. What is missing is a way to keep the result.

## Decision

- **My list** is the user's own list. It is a tab (ADR 0028), and it holds **one entry per
  object**: the bookmark. An entry is a catalog or saved-lookup object, optionally with an
  equipment setup and optionally with **a framing**: where the frame points, the camera angle and
  the flips, made in the field of view screen.
  - **Bookmarking** an object makes its entry; **unbookmarking** removes the entry, framing
    included, with Undo.
  - **Save framing** writes onto the object's entry, creating it if the object isn't bookmarked.
    Opening the field of view for a bookmarked object restores its framing.
  - **An entry behaves like the object.** Tapping it opens the object's details at the planned
    time; the setup, Rename and Field of view are on that screen.
- **One table, `my_list_items`:** `id`, `name`, `objectId`, `equipmentSetupId` (nullable),
  `addedAtEpochMillis`, and nullable `framing_*` columns: centre RA/Dec (J2000, degrees), camera
  angle (position angle from north through east, as set in capture software), horizontal and
  vertical flip.
  - **Names are unique without regard to case** (`COLLATE NOCASE`, unique index), trimmed, not
    empty. The repository checks first and reports `NameTaken` or `NameEmpty`; the index is the
    backstop.
  - **An object has one item.** Saving it again returns that item; saving a framing updates it.
    The schema does not enforce this (no unique index on `objectId`); the repository does, and
    reads the lowest id if older data holds more than one.
  - **The framing stores the sky position itself,** not an offset from the object, so a catalog
    update cannot move it.
  - **`equipmentSetupId` is a foreign key with `ON DELETE SET NULL`.** Deleting a setup keeps the
    item and its framing; the screen shows the setup as removed.
  - **`objectId` is not a foreign key.** Catalog rows are a cache that a refresh replaces, and
    saved lookups have their own table. An item whose object is gone is shown by its name.
- **`MyListRepository`** (interface) with `DefaultMyListRepository` over `MyListDao`: observe
  items (most recent first), observe the ids of saved objects, add an object, save a framing
  (`saveFraming`: update the object's item or insert one), rename, set or clear the setup,
  remove.
- **Rules that span lists live in ViewModels, not repositories.** Saving an object unhides it,
  and Hide on a saved object becomes "Remove from list". The ViewModel calls both repositories,
  so each repository talks to one table.
- **Database version 10,** automatic migration (new table).
- **First iteration leaves out:** links to inspiration images (the details screen's AstroBin
  button covers discovery), when each item is best placed, and backup. Backup will cover hidden
  objects, My list and equipment setups together, since items refer to setups.
- **Not chosen:**
  - **Several framings per object** (the first version allowed it, with "Save as new framing"):
    a bookmark then no longer meant one thing, and a framing had no way to be removed apart from
    its object. Mosaics and alternative framings can come back as several framings on one entry.
  - **Separate tables for saved objects and framings:** two lists to merge for one screen, and an
    object saved, then framed, would move between tables.
  - **Framing as an offset from the object:** smaller numbers, but a catalog position change would
    move every saved framing.
  - **Copying the setup's optics into the item:** survives setup deletion with full detail, but
    edits to a setup would not reach its items. The setup reference is kept simple, and the
    framing's centre and angle survive deletion anyway.

## Consequences

- The My list screen, Add / Remove and choosing a setup on the details page, and saving from the
  field of view screen are UI on top of this repository.
- Group framings (Leo Triplet) start from one of their objects, and take that object's entry. A framing not tied to any object
  can be added later with a nullable `objectId`.
- User data now spans four tables (hidden objects, My list, equipment setups, observing sites),
  which is what a backup must carry.
