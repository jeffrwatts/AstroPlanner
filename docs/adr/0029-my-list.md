# 0029. My list: saved objects and framings

- **Status:** Accepted
- **Date:** 2026-12-24 (amended 2026-12-25: one entry per object; amended 2026-12-27: object plans; notes 2026-12-28: group targets, hiding removed, the tab is Plan)

## Note 2026-12-28: the tab is called Plan

My list is shown as **Plan** (ADR 0028, second amendment): the objects and stars bookmarked from Sky
and Photometry. The bookmark adds to and removes from it; the rules below are unchanged. Code names
(`MyListViewModel`, `MyListKey`) are kept.

## Note 2026-12-28: hiding removed

Hiding (ADR 0027) is removed; bookmarking is how the user marks what they want. The rules below
that join the two (saving unhides; Hide on a saved object becomes Remove from list) no longer
apply, and user data no longer includes hidden objects.

## Note 2026-12-28: a few group targets are catalog objects

Where this record says group shots are framings (the Leo Triplet, Markarian's Chain), four are now
catalog objects of their own: the Ghosts of Cassiopeia, the Leo Triplet, Markarian's Chain and the
Rho Ophiuchi Complex (backend ADR 0005, amended; `catalog/data/groups.csv`). They are bookmarked
and framed like any other object. Every other group shot is still a framing saved on one of its
members.

## Amendment 2026-12-27: object plans

The bookmark, the setup and the framing become **independent parts of one plan per object**, and
My list entries lose their names. This replaces the Decision below where they differ.

- **Why.** Saving a framing bookmarked the object, unbookmarking deleted its framing, and the
  setup could only be chosen for a bookmarked object. Unique names on entries needed a free-name
  picker ("Rosette Nebula (NGC 2237)"), Rename, and Undo that could fail on a reused name. None of
  that helped plan an object.
- **One table, `object_plans`,** keyed by `objectId`, so the database holds one row per object:
  - `bookmarkedAtEpochMillis` (nullable): set while the object is on My list.
  - `equipmentSetupId` (nullable): a foreign key with `ON DELETE SET NULL`, as before.
  - `framing_centerRaDegrees`, `framing_centerDecDegrees`, `framing_cameraAngleDegrees` (nullable):
    where the camera points. **Flips are not stored:** they mirror the picture on screen and do not
    move the frame on the sky. The field of view's flip buttons were then removed (2026-12-27):
    capture software shows the image unmirrored, so they had no use left. Its controls are **Save**
    and **Reset**.
  - A row exists while any part is set; clearing the last one deletes it.
- **Behaviour:**
  - **Bookmark** toggles My list only. Removing it keeps the setup and framing; Undo restores the
    original date.
  - **The setup** is chosen on the details screen for any deep-sky object, bookmarked or not. The
    field of view opens with it.
  - **Save framing** stores the frame's centre and camera angle, and the setup in use. It does not
    bookmark. **Reset** in the field of view returns to the default framing and clears the saved one.
  - **Names** are the object's own. My list shows an object that left the catalog by its id.
  - **Deleting a saved lookup** forgets its plan.
- **`ObjectPlanRepository`** (interface) with `DefaultObjectPlanRepository` over `ObjectPlanDao`.
  Each write is one SQL upsert; no transaction is needed.
- **Database version 16:** an automatic migration drops `my_list_items` and creates `object_plans`.
  Existing entries are not carried over, by the owner's choice: the app is in internal testing.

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
