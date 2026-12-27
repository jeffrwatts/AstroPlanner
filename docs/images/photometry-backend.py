"""Draws docs/images/photometry-backend.svg: python3 docs/images/photometry-backend.py docs/images/photometry-backend.svg.

The backend pieces behind the Photometry tab (AstroPlannerBackend): what is published ahead from
committed sources, and what prepares a variable star the first time someone adds it. Arrows point
the way data flows (source -> consumer); a two-headed arrow is a request and its answer.
"""
import sys

from svgdraw import CACHE_FILL, OUTSIDE_FILL, SHARED_FILL, Canvas

c = Canvas(1600, 1290)
c.text(24, 32, "Photometry on the backend: published ahead, and prepared on demand", size=18, bold=True)
c.text(24, 54, "AstroPlannerBackend. The app never reads a star through a service: every file and picture comes from the public bucket (app ADR 0032).", size=13, color="#555")

# ---- Published ahead --------------------------------------------------------
c.region(20, 70, 640, 900, "Published ahead: from committed sources, on merges to main")
c.box(40, 110, 290, 72, ["!VizieR B/vsx/vsx", "~the VSX catalogue, 2026-10-18", "~(CDS, or the CfA mirror)"], fill=OUTSIDE_FILL, size=13)
c.box(350, 110, 290, 72, ["!AAVSO VSP", "~one chart per standard field", "~(comparison stars, chart id)"], fill=OUTSIDE_FILL, size=13)
c.box(40, 240, 290, 96, ["!photometry/cache/vsx-list/", "~variables.tsv, committed:", "~15,811 timeable variables", "~(δ Sct, RR Lyr, Cepheids, eclipsing)"], fill=CACHE_FILL, size=13)
c.box(350, 240, 290, 96, ["!photometry/data/fields.csv", "~SA 92–115, plus each field's", "~chart in cache/vsp/sa*.json,", "~committed: AAVSO asked once"], fill=CACHE_FILL, size=13)
c.arrow([(185, 182), (185, 238)], "fetch-variables (by hand)", (193, 214))
c.arrow([(495, 182), (495, 238)], "fetch (by hand)", (503, 214))
c.box(40, 390, 600, 100, ["!:photometry job  (build: offline, reproducible)",
                          "~filter: confirmed, period and epoch, brighter than 13, amplitude ≥ 0.1 mag",
                          "~→ out/index.json (variables + fields, searchable names, ephemerides)",
                          "~→ out/fields/<id>.json (chart and standards) · build reports by type"], size=13)
c.arrow([(185, 336), (185, 388)])
c.arrow([(495, 336), (495, 388)])
c.box(40, 550, 290, 96, ["!Publish photometry", "~GitHub Actions on main,", "~WIF credentials (no keys)", "~uploads the index and fields"], fill=SHARED_FILL, size=13)
c.box(350, 550, 290, 96, ["!Sky images", "~GitHub Actions; reads", "~out/fields.json: each field's", "~hero, thumbnail, 5° and 10°"], fill=SHARED_FILL, size=13)
c.arrow([(185, 490), (185, 548)])
c.arrow([(495, 490), (495, 548)])
c.box(350, 860, 230, 80, ["!CDS hips2fits", "~survey cut-outs (DSS)", "~at a position and frame"], fill=OUTSIDE_FILL, size=13)
c.arrow([(465, 858), (465, 648)], "cut-outs", (473, 760))

# ---- On demand --------------------------------------------------------------
c.region(680, 70, 900, 900, "On demand: Google Cloud, the first time anyone adds a variable")
c.box(700, 110, 400, 60, ["!AstroPlanner app", "~PreparationNetworkDataSource, after a 404 on the star file"], fill=SHARED_FILL, size=13)
c.box(700, 220, 400, 196, [
    "!Lookup service  (Cloud Run, public)",
    "~POST /v1/prepare/{id}, checked in order:",
    "~1. App Check token (enforced) → else 401",
    "~2. per install 30 an hour, per address 120 → else 429",
    "~3. a star in the published index → else 404",
    "~   (PhotometryIndexSource reloads it every few hours)",
    "~4. queued already: free · new: at most 100 a day",
    "~   per instance → else 429, Retry-After 6 h",
    "~→ 202, no body: the app keeps reading the bucket",
], align="start", size=13)
c.arrow([(900, 170), (900, 218)], "request · answer", (908, 200), both=True)
c.box(700, 470, 400, 110, ["!Cloud Tasks: aavso-chart-requests",
                            "~one at a time, at most one every 20 s (paces AAVSO)",
                            "~task named after the star: repeats merge",
                            "~6 attempts, backoff 60 s – 1 h"], fill=SHARED_FILL, size=13)
c.arrow([(900, 416), (900, 468)], "create task", (908, 448))
c.box(700, 640, 400, 160, [
    "!Photometry worker  (Cloud Run, private)",
    "~POST /tasks/prepare-star, OIDC from Cloud Tasks",
    "~StarPreparer: a fresh file already → nothing to do",
    "~one VSP chart: 3° wide, deep enough to bracket",
    "~the star's faint end; unchanged stars → only fetchedAt",
    "~writes with a generation match: no lost writes",
    "~failure → Cloud Tasks retries with backoff",
], align="start", size=13)
c.arrow([(900, 580), (900, 638)], "dispatch", (908, 616))
c.box(1180, 650, 380, 70, ["!AAVSO VSP chart API", "~comparison stars, AUIDs, chart id"], fill=OUTSIDE_FILL, size=13)
c.arrow([(1102, 685), (1178, 685)], "", None, both=True)
c.text(1110, 676, "chart", size=13, color="#333")
c.box(1180, 220, 380, 130, ["!Pub/Sub: sky-image-requests", "~push subscription to the image worker (OIDC)",
                             "~retries 10–600 s; after 5 failures to", "~sky-image-requests-dead (kept 7 days)",
                             "~also fed by lookups outside the catalog"], fill=SHARED_FILL, size=13)
c.box(1180, 400, 380, 96, ["!Sky-image worker  (Cloud Run, private)", "~makes whichever of the four pictures", "~the bucket lacks: hero, thumbnail, 5°, 10°"], size=13)
c.arrow([(1370, 350), (1370, 398)], "push", (1378, 380))
c.arrow([(1100, 700 - 40), (1140, 660), (1140, 285), (1178, 285)], "image request,\nframe 30′", (1146, 560))
c.arrow([(582, 900), (1250, 900), (1250, 498)], "cut-outs", (1258, 880))
c.text(916, 830, "ops/seed-stars.sh queues tasks", size=13, color="#555")
c.text(916, 848, "the same way, ahead of users.", size=13, color="#555")

# ---- Bucket -----------------------------------------------------------------
c.box(40, 1000, 1520, 130, [
    "!Public bucket: astroplanner-sky-images  (Cloud Storage, read by anyone)",
    "~photometry/v1/index.json · photometry/v1/fields/<id>.json        ← Publish photometry",
    "~photometry/v1/stars/<id>.json (max-age 300) · photometry/raw/vsp/<id>/<day>.json        ← photometry worker",
    "~<survey>/hero/<frame>arcmin/<ra>_<dec>.jpg · <survey>/thumb/… · the 5° and 10° fields        ← Sky images and the image worker",
], fill=CACHE_FILL, size=14)
c.arrow([(185, 646), (185, 998)], "upload", (193, 820))
c.arrow([(620, 646), (620, 998)])
c.text(560, 980, "pictures", size=13, color="#333")
c.arrow([(900, 800), (900, 998)], "star file + raw VSP answer", (908, 980))
c.arrow([(1500, 496), (1500, 998)], "pictures", (1508, 980))
c.arrow([(1560, 1065), (1590, 1065), (1590, 198), (1060, 198), (1060, 218)], "index.json, reloaded every few hours", (1200, 191))

# ---- App read path ----------------------------------------------------------
c.box(400, 1180, 800, 80, ["!AstroPlanner app: the read path", "~downloads the index weekly, each added target's file (again after 60 days),",
                            "~and pictures through the image loader; a 404 means \"not prepared yet\""], fill=SHARED_FILL, size=13)
c.arrow([(800, 1130), (800, 1178)], "https, no backend call", (808, 1160))

c.save(sys.argv[1])
