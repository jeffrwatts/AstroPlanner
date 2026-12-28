# 0027. Hiding objects instead of a target list

- **Status:** Superseded (2026-12-28)
- **Date:** 2026-12-24

## Superseded 2026-12-28

Hiding is removed. Once My list became its own tab with a one-tap bookmark (ADR 0029), the two
answered the same question, what the user wants to see: Tonight is everything up, My list is what
the user picked. Using the app showed hiding was rarely needed, and it cost a second state to
explain, a swipe on every Tonight row, menu items, a search marker, and a Settings list still to
build (#104).

- **Removed:** swipe-to-hide and its Undo on Tonight, Hide and Unhide on the details screen, the
  search marker, `HiddenObjectRepository` and the `hidden_objects` table.
- **Migration:** version 18 drops the table (`Migration17To18`), so objects hidden before show
  again.
- The text below is the record of the decision at the time.

## Context

Catalog v2 brought the catalog from 96 hand-picked objects to every Messier and Caldwell object
plus selected Sharpless, Abell, Barnard, LDN, vdB and Arp objects. Many aren't worth imaging for
a given observer, and a long Sky Tonight list buries the ones that are.

The first plan was a personal target list: an inclusion list, seeded with the whole catalog,
with a bookmark on each object. That needs seeding on new installs and on upgrade, a "New" badge
for objects a later catalog adds, and an Explore view for everything not on the list.

## Decision

- **Everything shows until the user hides it.** Hiding is a single decision per object, made on
  the ones the user doesn't want, which are the minority.
- **Hidden objects are user data in their own table**, `hidden_objects` (object id, time hidden;
  database version 9, automatic migration). It is apart from `deep_sky_objects`, so a catalog
  refresh never brings a hidden object back. Any id can be hidden: catalog objects, saved objects
  and the Moon and planets.
- **`HiddenObjectRepository`** observes the hidden objects (latest first, for the Settings list)
  and their ids (for filtering), and hides, unhides one, or unhides all. Hiding an object already
  hidden keeps its first time.
- **Reversing a decision:** the details page and search show a hidden object with an Unhide
  action, and Settings lists every hidden object with Unhide on each and Unhide all.
- **Hiding means "not worth it" and nothing more.** "Already imaged" or other progress would be
  its own state, not this one.
- **Ids that no longer exist** (an object a catalog release dropped, a saved object since removed)
  stay in the table harmlessly; the Settings list shows only objects the app still has.

## Consequences

- Objects a later catalog adds appear on their own, with no seeding, badge or Explore view.
- A "show only the Picks" option, if wanted, becomes one action that hides every non-Pick.
- The list lives on the phone. It goes with the rest of the user data when app data is cleared
  or the app is deleted; restoring it after a reinstall waits on the phone backup in #68, and
  keeping it through "Clear storage" would need an account-backed copy.
