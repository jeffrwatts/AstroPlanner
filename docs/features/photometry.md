# Photometry, in depth

The Photometry tab lets an observer time variable stars and calibrate against standard fields:
find a target, add it, and see tonight's predicted maxima or minima, the AAVSO chart and its
comparison stars. This page follows the feature through the app and the backend in more detail
than the [overview](../architecture.md). Decisions: ADR 0031 (photometry targets), ADR 0032
(static read path) and ADR 0033 (data that arrives later) in the app; ADR 0006, 0007 and 0008 in
AstroPlannerBackend.

Three diagrams:

1. [In the app](#in-the-app): screens, ViewModels, domain, the repository and its Room tables.
2. [On the backend](#on-the-backend): what is published ahead, and what prepares a star on demand.
3. [Adding a star](#adding-a-star): one star, end to end, as a sequence.

## In the app

![Photometry in the app](../images/photometry-app.svg)

**Three screens, one repository.** The Photometry tab lists the targets the user added. Its Add
button (an Add target button on Android, + on iOS; the empty tab shows the same three choices as
buttons) opens one screen per way to add, each shaped to its size: about 16,000 variable stars are
searched by name, while the 24 standard fields and AAVSO's few campaigns are listed whole. The
variable search and the field list share `AddPhotometryTargetsViewModel`, by kind. Every result has
its own Add button, so a target is added without opening it; removing stays on the details screen.
Object Details and Field of View open any target by id, as they open a catalog object, because
`ObserveObjectsUseCase` presents photometry targets as ordinary objects (`asSkyObject()`).
What only photometry has (the ephemeris, the chart, the comparison stars) each ViewModel reads
from `PhotometryRepository` by the same id.

**Domain.** Nothing here touches storage:

- `PlanningTimeControls` gives the tab the same date header and shown time as Objects and Plan; the
  header's site line is `SiteChoiceViewModel`, shared by all three.
- `PhotometryTarget.details()` turns an ephemeris into tonight's predicted maxima or minima with
  `VariableStars.eventsBetween` in `:astro`, and adds each event's altitude at the site.
- `photometryMarkers()` places the variable and its chart stars in the survey picture, faintest
  first so the brighter ones draw on top.

**Tables.** `PhotometryDao` owns five tables. They divide into what the app can rebuild from the
bucket (blue) and what only the user creates (amber):

| Table | Holds | Lifetime |
|---|---|---|
| `photometry_index` | Every variable and standard field that can be added, with its ephemeris and a normalised `searchKey` | Replaced whole in one transaction when the index is 7 days old |
| `photometry_index_info` | Which VSX release is cached, and when it was downloaded | One row, replaced with the index |
| `added_targets` | The user's choices, in the order added | Changed only by the user |
| `target_details` | Each added target's AAVSO chart id, AUID and the day its stars came from VSP | Replaced when the file is 60 days old; deleted with its target |
| `comparison_stars` | The chart's stars, brightest first, with their bands as published | Replaced with the details; deleted with them |

`added_targets` is joined to the index by `targetId` without a foreign key, on purpose: replacing
the index must never take the user's choices with it.

**Campaigns (ADR 0038).** `CampaignDao` caches AAVSO's current photometry campaigns from
`photometry/v1/campaigns.json`: `campaigns`, `campaign_targets` and `campaigns_info`, replaced whole
every 12 hours. Campaign stars that aren't in the index go in `campaign_stars`, without an
ephemeris. The tab's queries read the `photometry_entries` view (the index plus those stars), so a
campaign star is searched, added and opened like any other. Replacing the campaigns keeps the
campaign stars the user added.

On screen, **AAVSO campaign** is the third of the Add button's choices, beside variable stars and
standard fields. The list (`CampaignsViewModel`) shows each campaign with how many of its stars are
up at the site and time in the date header, or when the first rises before dawn; those with a star
up come first. Stars a campaign asks for carry an **In an AAVSO campaign** line on the tab. A campaign's page
(`CampaignViewModel`) shows its dates, abstract and forum link, and each target with where it is at
the time shown and an Add button; a matched target also opens the usual details screen. A name the backend couldn't match to a star is listed without a link. Going the other way, a star's details list the campaigns asking for it under About, each opening its campaign page; opening a photometry target's details refreshes the campaigns (at most every 12 hours) so the link shows without visiting the list first. Details and stars do hang off
`added_targets` by foreign key, so removing a target removes everything fetched for it.

**Arriving later (ADR 0033).** A star no one has added before has no file yet. The repository
keeps each such target's state in memory and exposes it as `observePending()`:

| State | Meaning |
|---|---|
| `DOWNLOADING` | The first attempt is under way |
| `PREPARING` | The backend accepted the request; the file is coming |
| `TAKING_LONGER` | Still preparing 5 minutes after the request |
| `WAITING_FOR_CONNECTION` | The phone is offline; the next attempt sends the request again |
| `PREPARED_TOMORROW` | The service's daily limit on new stars is used up |

Screens retry only while they show, with `retryWithBackoff` (5 s, 15 s, 30 s, then every minute).
Nothing runs in the background, and one `Mutex` makes passes from the tab and from Object Details
take turns.

**Reporting a problem.** A target's details end with Report a problem with this star (or field). The
report goes to Sentry with what the details showed: the chart, its stars, the predicted maxima or
minima recomputed for the same site and time, and the field of view of the setup chosen for it, so a
wrong comparison star or prediction can be checked against AAVSO's data (see [Monitoring](../monitoring.md)).

## On the backend

![Photometry on the backend](../images/photometry-backend.svg)

**Published ahead.** Everything that can be known before anyone asks is built from committed
sources and published on merges to `main`:

- The index is built from a committed VizieR extract of VSX: 15,811 timeable variables.
- The 24 standard fields are built from AAVSO charts committed once per field.

A change to the filter shows in the build report's counts and is reviewed as a pull request before
anything reaches a phone.

**On demand.** A variable's comparison stars come from AAVSO's VSP, which refuses quick repeated
requests. Several layers protect it:

- The lookup service accepts only App Check-attested calls within per-install and per-address
  limits, for stars in the published index.
- It admits at most 100 new stars a day per instance.
- Cloud Tasks then paces the photometry worker to one chart request at a time, at most one every
  20 seconds, whatever the traffic. Naming each task after its star merges duplicates.
- Each prepared star is cached in the bucket for every later user, so AAVSO is asked once per star.

## Adding a star

![Adding a variable star no one has added before](../images/photometry-add-star.svg)

Usually someone has added the star before, and the walk is short: the GET at step 11 answers 200,
and the repository stores the file (step 31). The diagram shows the longer path, the first time
anyone adds a star.

## Updating the diagrams

Each SVG is generated by the script of the same name in [`../images/`](../images/), using the
shared helpers in `svgdraw.py`. For example:

```
python3 docs/images/photometry-app.py docs/images/photometry-app.svg
python3 docs/images/photometry-backend.py docs/images/photometry-backend.svg
python3 docs/images/photometry-add-star.py docs/images/photometry-add-star.svg
```

Update them in the same PR as a change to a Photometry screen, table, data source or backend
step. The backend half describes AstroPlannerBackend, so a change there is reflected here in a
follow-up app PR.
