# 0017. Equipment setups

- **Status:** Proposed
- **Date:** 2026-12-19

## Context

The field-of-view preview (#34) draws the camera's frame on a sky image. The frame's size
depends on the telescope's focal length, any reducer or Barlow, and the camera sensor's pixel
size and resolution. An observer typically owns a few combinations and switches between them.
A full equipment catalog with search is wanted later (#36), but not for the first version.

## Decision

- **A setup is one telescope + reducer + camera combination** (`EquipmentSetup`), stored as the
  numbers that set the field: focal length, reducer factor (1 for none, below 1 for a reducer,
  above 1 for a Barlow), pixel size and resolution, plus names for display. The field of view is
  computed from them with `:astro`'s `FieldOfViewMath`, not stored.
- **Three preset setups** come with every install: a C8 with a 0.63× reducer and an ASI 294MC
  Pro, a RedCat 61 with an ASI 2600MC Duo, and a Seestar S30 Pro. Specifications are the
  manufacturers' published figures. Presets are ordinary rows; the user can delete them.
- **New setups are typed in** on the Settings screen, with the resulting field shown while
  typing. A catalog to pick parts from replaces most typing later (#36), without changing the
  stored model.
- **Stored in Room** (schema v4: `equipment_setups` and a single-row `equipment_settings`),
  following ADR 0013: one database as the single source of truth, observable as `Flow`s. The
  version 3 → 4 migration inserts the presets for existing installs, as new installs get them on
  creation.
- **One active setup:** the selected one, else the first. There is always an active setup while
  any exists, so the preview never has to ask; deleting the active setup falls back to the first.
  A setup just added becomes active.

## Consequences

- The field-of-view screen reads `EquipmentRepository.observeActiveSetup()` and needs no other
  equipment logic.
- Editing a setup is not supported yet: delete and re-add. Small enough to add when wanted.
- The form keeps its typed text in the dialog and sends each change to the ViewModel. Holding
  the text only in the ViewModel's `StateFlow` lost characters typed quickly, because the field
  received each value a frame late; the site form had the same problem and is fixed the same way.

## Amendment, 2026-12-29: no preset setups

New installs start with no setups. The three presets were someone's particular equipment, chosen
before the equipment catalog (#36) existed; with the catalog's type-ahead, adding your own
telescope, reducer and camera takes a few taps, and presets only had to be found and deleted.
Field of view shows the survey image without a frame until a setup is added, with a line pointing
to Tools › Equipment. Installs that already have the presets keep them, as ordinary setups.
