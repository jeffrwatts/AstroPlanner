"""Draws docs/images/photometry-app.svg: python3 docs/images/photometry-app.py docs/images/photometry-app.svg.

The Photometry feature inside the app: screens, ViewModels, domain, the repository with its Room
tables, and the network data sources. Arrows point the way data flows (source -> consumer).
"""
import sys

from svgdraw import CACHE_FILL, OUTSIDE_FILL, SHARED_FILL, USER_FILL, Canvas

c = Canvas(1600, 1560)
c.text(24, 32, "Photometry in the app: the Photometry tab, Object Details and Field of View over one repository", size=18, bold=True)
c.text(24, 54, "Shared Kotlin (:shared, :astro) under Compose and SwiftUI screens. Arrows point the way data flows; events go back as ViewModel calls.", size=13, color="#555")

# ---- UI layer ---------------------------------------------------------------
c.region(20, 70, 1560, 330, "UI layer")
cols = [(50, "Photometry tab and its Add screens", "PhotometryScreen, AddTargetScreens · PhotometryView, AddTargetViews"),
        (590, "Object Details", "ObjectDetailsScreen · ObjectDetailsView"),
        (1130, "Field of View", "FieldOfViewScreen · FieldOfViewView")]
W = 420
for x, name, impl in cols:
    c.box(x, 108, W, 56, ["!" + name, "~" + impl])
c.arrow([(470, 136), (588, 136)], "opens a row", (482, 128))
c.arrow([(1010, 136), (1128, 136)], "Field of view", (1022, 128))

vms = [
    ["!PhotometryViewModel · AddPhotometryTargetsViewModel",
     "~state: added targets, up first, then by rise time;",
     "~night header (date, time, Moon)",
     "~Add: variable matches or every field; index status",
     "~events: scrub or shift the night · search · add",
     "~startFetchingPending / stop… while the tab shows"],
    ["!ObjectDetailsViewModel",
     "~state: period, range, tonight's predicted maxima or minima",
     "~chart id, comparison-star count and bands",
     "~pending state; chart stars circled on the hero picture",
     "~events: addToPhotometry · removeFromPhotometry",
     "~retries the file and picture while the screen shows"],
    ["!FieldOfViewViewModel",
     "~state: the user's frame on the survey image,",
     "~with the variable and chart stars labelled (V × 10)",
     "~events: move, rotate, choose a setup",
     "", ""],
]
for (x, _, _), lines in zip(cols, vms):
    c.box(x, 224, W, 150, [l for l in lines if l] if lines[-1] == "" else lines, align="start", size=14)
    c.arrow([(x + W / 2 - 40, 222), (x + W / 2 - 40, 166)], "state", (x + W / 2 - 84, 198))
    c.arrow([(x + W / 2 + 40, 166), (x + W / 2 + 40, 222)], "events", (x + W / 2 + 48, 198))

# ---- Domain layer -----------------------------------------------------------
c.region(20, 420, 1560, 220, "Domain  (plain Kotlin, no storage)")
dom = [
    ["!PlanningTimeControls", "~+ ComputeSkyTonightUseCase", "~shown time, night header,", "~minute ticks"],
    ["!Nights", "~dark start and end, Moon,", "~transit during the night"],
    ["!ObserveObjectsUseCase", "~photometry targets as objects,", "~so Details and Field of View", "~treat them like any object"],
    ["!PhotometryTarget.details()", "~tonight's predicted events,", "~each with its altitude", "~at the site"],
    ["!ComputeObjectNightUseCase", "~altitude through the night", "~for the night chart"],
    ["!photometryMarkers()", "~the variable and chart stars", "~placed in the picture,", "~faintest first"],
]
for i, d in enumerate(dom):
    c.box(50 + i * 255, 456, 240, 92, d, size=13)
c.box(50, 566, 1500, 56, ["!:astro module (pure Kotlin, on vendored Astronomy Engine)",
                          "~Sky.position · Sky.nextRise · VariableStars.eventsBetween (ephemeris → maxima or minima, with uncertainty) · Constellations.at"],
      fill=OUTSIDE_FILL, size=13)
c.arrow([(800, 420), (800, 376)], "ViewModels call these", (812, 404))

# ---- Data layer -------------------------------------------------------------
c.region(20, 660, 1560, 760, "Data layer  (repositories are public interfaces; DAOs and data sources are internal)")

# Repository
c.box(560, 700, 500, 300, [
    "!PhotometryRepository",
    "~OfflineFirstPhotometryRepository: reads always come from Room",
    "",
    "~reads: observeTargets · observeTarget(id) · observeAddedIds",
    "~observeComparisonStars(id) · search(query, kind) · standardFields",
    "~writes: add(id) · remove(id)",
    "~refresh(): the index when 7 days old; each file after 60 days",
    "~fetchPending(ids): fetch the file; on its first 404, ask once",
    "~for the star to be prepared",
    "~observePending(): per target, in memory (ADR 0033): downloading ·",
    "~preparing · taking longer (5 min) · waiting for a connection ·",
    "~prepared tomorrow (daily limit)",
    "~one attempt pass at a time (Mutex); failures → RefreshError",
], align="start", size=14)
c.arrow([(810, 700), (810, 640)], "Flows of domain models, to use cases and ViewModels", (822, 680))

# Room
c.region(40, 700, 490, 700, "Room: AstroPlanner DB (schema 16)", solid=True, rx=10)
c.box(60, 736, 450, 62, ["!PhotometryDao", "~observeAdded = added ⋈ index ⟕ details, in order added",
                          "~replaceIndex, replaceDetails: one transaction each"], size=13)
c.arrow([(510, 767), (558, 767)])
h = c.table(60, 830, 215, "photometry_index", "cache · replaced whole", [
    "*targetId", "kind  (variable | standard_field)", "displayName", "searchKey  (indexed)", "raHours, decDegrees", "frameArcmin",
    "vsxOid, variableType", "magnitudeBright, Faint", "magnitudeBand", "periodDays", "periodUncertaintyDays", "epochHjd, epochKind"])
c.table(60, 830 + h + 24, 215, "photometry_index_info", "cache · one row", ["*id = 0", "vsxVersion", "downloadedAtEpochMillis"])
ha = c.table(295, 830, 215, "added_targets", "user data · never replaced", ["*targetId", "addedAtEpochMillis"], fill=USER_FILL)
y2 = 830 + ha + 48
hd = c.table(295, y2, 215, "target_details", "cache · from the target's file", ["*targetId  → added_targets", "chartId  (AAVSO chart)", "auid", "fetchedAt  (UTC day)"])
y3 = y2 + hd + 48
c.table(295, y3, 215, "comparison_stars", "cache · brightest first", ["*targetId  → target_details", "*auid", "raHours, decDegrees", "label  (V × 10)", "bandsJson", "position"])
c.arrow([(402, y2), (402, 830 + ha + 2)], "FK, cascade", (410, y2 - 18))
c.arrow([(402, y3), (402, y2 + hd + 2)], "FK, cascade", (410, y3 - 18))
c.line([(275, 860), (295, 860)], dashed=True)
c.text(60, 1340, "- - -  joined by targetId, deliberately without a foreign key:", size=12, color="#555")
c.text(60, 1356, "a new index never takes the user's choices with it.", size=12, color="#555")
c.text(60, 1378, "Removing a target deletes its row; details and stars cascade.", size=12, color="#555")

# Network
c.box(1110, 700, 450, 112, ["!PhotometryNetworkDataSource", "~GET photometry/v1/index.json (0.7 MB gzipped, 120 s)",
                             "~GET stars/<id>.json · fields/<id>.json", "~404 → null: not prepared yet"], size=13)
c.box(1110, 836, 450, 112, ["!PreparationNetworkDataSource", "~POST /v1/prepare/{id} → 202, no body",
                             "~App Check token + per-launch install id", "~429 with a long Retry-After → daily limit"], size=13)
c.arrow([(1110, 756), (1062, 756)])
c.arrow([(1110, 892), (1062, 892)])
c.box(1110, 980, 215, 70, ["!HttpClient", "~Ktor, shared", "~OkHttp / Darwin"], fill=SHARED_FILL, size=13)
c.box(1345, 980, 215, 70, ["!AppCheckTokenSource", "~Play Integrity /", "~App Attest"], fill=SHARED_FILL, size=13)
c.arrow([(1217, 980), (1217, 950)])
c.text(1312, 1140, "one client carries", size=12, color="#555")
c.text(1312, 1156, "both sources' requests", size=12, color="#555")
c.arrow([(1452, 980), (1452, 950)])

# Other repositories these ViewModels read
c.text(560, 1040, "Also read by these ViewModels", size=14, bold=True)
others = [["!SiteRepository", "~active site, time zone"], ["!PlanningTimeRepository", "~the time being planned"],
          ["!ObjectPlanRepository", "~My list bookmark, setup"], ["!SkyImageSource", "~framed survey picture URLs"]]
for i, o in enumerate(others):
    x = 560 + (i % 2) * 255
    y = 1056 + (i // 2) * 72
    c.box(x, y, 245, 60, o, size=13)

# Legend
c.text(560, 1230, "Legend", size=14, bold=True)
c.box(560, 1244, 26, 18, [""], fill=CACHE_FILL, rx=3)
c.text(596, 1258, "cache: rebuilt from the bucket", size=13)
c.box(560, 1272, 26, 18, [""], fill=USER_FILL, rx=3)
c.text(596, 1286, "user data: only the user changes it", size=13)
c.box(560, 1300, 26, 18, [""], fill=SHARED_FILL, rx=3)
c.text(596, 1314, "shared with the other features", size=13)
c.arrow([(560, 1340), (610, 1340)])
c.text(620, 1345, "data flow (source → consumer)", size=13)

# ---- Outside the app --------------------------------------------------------
c.region(20, 1436, 1560, 108, "Outside the app  (see photometry-backend.svg)")
c.box(560, 1468, 480, 62, ["!Public bucket: photometry/v1/", "~index.json · stars/<id>.json · fields/<id>.json (pictures go to the image loader)"], fill=OUTSIDE_FILL, size=13)
c.box(1110, 1468, 450, 62, ["!Lookup service (Cloud Run)", "~POST /v1/prepare/{id}: queues the star's preparation"], fill=OUTSIDE_FILL, size=13)
c.arrow([(1040, 1499), (1080, 1499), (1080, 1100), (1160, 1100), (1160, 1052)], "https: index and target files", (1088, 1420))
c.arrow([(1300, 1466), (1300, 1052)], "https: prepare requests", (1308, 1420), both=True)

c.save(sys.argv[1])
