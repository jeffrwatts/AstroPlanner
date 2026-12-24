# 0029. My list: saved objects and framings

- **Status:** Proposed
- **Date:** 2026-12-24

## Context

Hiding (ADR 0027) lets the user drop objects not worth keeping. The opposite is needed too:
keeping the ones worth coming back to. Some objects look unpromising in the app but are good
targets with the right framing. NGC 5367, for example, is a 2′ nebula at the head of a 1°
globule. Group shots (Leo Triplet, Markarian's Chain) are framings too: the catalog lists single
objects only.

The field of view screen already pans, zooms, rotates and flips a sky image under the active
equipment's frame and works out the camera angle. What is missing is a way to keep the result.

## Decision

- **My list** is the user's own list. It is a tab (ADR 0028), and an item is one of two kinds:
  - **A saved object:** a catalog or saved-lookup object, optionally with an equipment setup.
  - **A framing:** an object plus where the frame points, the camera angle and the flips, made in
    the field of view screen, optionally with an equipment setup.
- **One table, `my_list_items`:** `id`, `name`, `objectId`, `equipmentSetupId` (nullable),
  `addedAtEpochMillis`, and nullable `framing_*` columns: centre RA/Dec (J2000, degrees), camera
  angle (position angle from north through east, as set in capture software), horizontal and
  vertical flip.
  - **Names are unique without regard to case** (`COLLATE NOCASE`, unique index), trimmed, not
    empty. The repository checks first and reports `NameTaken` or `NameEmpty`; the index is the
    backstop.
  - **An object is saved once without a framing,** but can have any number of framings. Saving an
    object again returns the existing item.
  - **The framing stores the sky position itself,** not an offset from the object, so a catalog
    update cannot move it.
  - **`equipmentSetupId` is a foreign key with `ON DELETE SET NULL`.** Deleting a setup keeps the
    item and its framing; the screen shows the setup as removed.
  - **`objectId` is not a foreign key.** Catalog rows are a cache that a refresh replaces, and
    saved lookups have their own table. An item whose object is gone is shown by its name.
- **`MyListRepository`** (interface) with `DefaultMyListRepository` over `MyListDao`: observe
  items (most recent first), observe the ids of saved objects, add an object, add a framing,
  rename, set or clear the setup, remove.
- **Rules that span lists live in ViewModels, not repositories.** Saving an object unhides it,
  and Hide on a saved object becomes "Remove from list". The ViewModel calls both repositories,
  so each repository talks to one table.
- **Database version 10,** automatic migration (new table).
- **First iteration leaves out:** links to inspiration images (the details screen's AstroBin
  button covers discovery), when each item is best placed, and backup. Backup will cover hidden
  objects, My list and equipment setups together, since items refer to setups.
- **Not chosen:**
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
- Group framings (Leo Triplet) start from one of their objects. A framing not tied to any object
  can be added later with a nullable `objectId`.
- User data now spans four tables (hidden objects, My list, equipment setups, observing sites),
  which is what a backup must carry.
