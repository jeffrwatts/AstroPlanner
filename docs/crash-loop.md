# Crash loop

How a crash in the field becomes a fix on testers' devices. The automated agent workflow will be
documented here as it is built.

## Stage 1 exercise: a deliberate, data-triggered crash (retired)

> **Retired.** The loop was proven by a real field crash instead (#116, fixed by #117), so this
> planted bug was never triggered. It has been removed: `IauConstellations.abbreviation` compares
> names without diacritics and returns null for a name it doesn't know, and list rows no longer
> show the constellation. The section is kept as the record of the plan.

To prove the loop end to end, Stage 1 ships a **deliberate, realistic bug** and triggers it in
the field.

- **Feature:** object rows show the IAU constellation abbreviation, e.g. "Orion (Ori)" (the catalog screen then; Sky Tonight now).
  `IauConstellations.abbreviation(name)` looks the name up in a table of the 88 constellations
  plus Serpens Caput and Cauda.
- **The bug:** the lookup uses `Map.getValue`, which throws for any name not in the table, and
  it runs while mapping database rows to domain objects. The table spells Boötes as `Bootes`,
  but the feed generator (astropy) writes `Boötes`. The feed spec only promises "IAU constellation
  full name", not a spelling. This is a classic data-contract bug: the code was checked against
  the current data, not against what the contract allows.
- **Dormant until triggered:** the current feed has no object in Boötes, so the app works.
- **Trigger:** add any object in Boötes to `dso.json` in AstroPlannerData (for example NGC 5466,
  a globular cluster). On their next refresh, installed apps store the new row and crash while
  mapping it. Because the row is now cached, the app also crashes on every later launch, even
  offline, until a fix ships.
- **Expected fix (by the crash-fixing agent):** a failing test reproducing the crash from the
  Sentry report, then a lookup that cannot crash on unknown names (normalize diacritics, and
  show no abbreviation rather than crash when a name is unknown). The fix must work for rows
  already cached on devices, not only new downloads.
