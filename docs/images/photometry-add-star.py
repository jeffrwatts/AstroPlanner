"""Draws docs/images/photometry-add-star.svg: python3 docs/images/photometry-add-star.py docs/images/photometry-add-star.svg.

A sequence diagram: adding a variable star no one has added before, from the search on the phone
to its comparison stars arriving. Solid arrows are calls and requests; dashed arrows are answers
and Flow emissions.
"""
import sys

from svgdraw import CACHE_FILL, OUTSIDE_FILL, SHARED_FILL, USER_FILL, Canvas

LANES = {
    "user": (85, "User", None, USER_FILL),
    "ui": (225, "Screens +", "ViewModels", "#ffffff"),
    "repo": (385, "Photometry", "Repository", "#ffffff"),
    "room": (540, "Room", "(AstroPlanner DB)", CACHE_FILL),
    "bucket": (700, "Public bucket", "photometry/v1", CACHE_FILL),
    "lookup": (860, "Lookup service", "Cloud Run", SHARED_FILL),
    "tasks": (1015, "Cloud Tasks", "aavso-chart-requests", SHARED_FILL),
    "worker": (1170, "Photometry", "worker", SHARED_FILL),
    "vsp": (1320, "AAVSO VSP", "chart API", OUTSIDE_FILL),
    "images": (1480, "Pub/Sub +", "image worker", SHARED_FILL),
}
TOP, BOTTOM, STEP = 110, 1500, 30
c = Canvas(1600, BOTTOM + 40)
c.text(24, 32, "Adding a variable star no one has added before (MP UMa, vsx136545)", size=18, bold=True)
c.text(24, 54, "Solid arrows are calls and requests; dashed arrows are answers and Flow emissions. The app only ever reads the star from the bucket (ADR 0032, 0033).", size=13, color="#555")
for key, (x, a, b, fill) in LANES.items():
    c.box(x - 66, TOP - 40, 132, 48, ["!" + a] + (["~" + b] if b else []), fill=fill, size=13)
    c.line([(x, TOP + 8), (x, BOTTOM)], dashed=True, color="#999", width=1.1)

y = TOP + 30
n = 0


def x_of(k):
    return LANES[k][0]


def msg(frm, to, text, reply=False):
    global y, n
    n += 1
    x1, x2 = x_of(frm), x_of(to)
    sign = 1 if x2 > x1 else -1
    c.arrow([(x1, y), (x2 - sign * 2, y)], dashed=reply, open_head=reply)
    left = min(x1, x2)
    c.text(left + 8, y - 6, f"{n}. {text}", size=13, color="#222")
    y += STEP


def self_msg(who, text, left=False):
    global y, n
    n += 1
    x = x_of(who)
    d = -26 if left else 26
    c.arrow([(x, y - 6), (x + d, y - 6), (x + d, y + 8), (x + (-3 if left else 3), y + 8)])
    c.text(x + (d - 6 if left else 32), y + 6, f"{n}. {text}", size=13, anchor="end" if left else "start")
    y += STEP + 6


def phase(text, sub=None):
    global y
    y += 8
    c.out.append(f'<rect x="20" y="{y - 16}" width="1560" height="{40 if sub else 24}" fill="#f4f4f4" stroke="none"/>')
    c.text(28, y, text, size=14, bold=True)
    if sub:
        c.text(28, y + 18, sub, size=12, color="#555")
    y += (40 if sub else 24) + 14


def note(x, w, lines, fill="#fffbe6"):
    global y
    h = 16 * len(lines) + 12
    c.box(x, y - 14, w, h, lines, fill=fill, size=13, align="start", stroke="#b59f3b")
    y += h + 10


phase("1  Find it", "The index is already in Room (downloaded weekly), so search works offline as the user types.")
msg("user", "ui", "types \"MP UMa\"")
msg("ui", "repo", "search(\"MP UMa\", VARIABLE)")
msg("repo", "room", "searchKey LIKE '%mpuma%'")
msg("room", "repo", "matching index rows", reply=True)
msg("repo", "ui", "TargetMatch list", reply=True)
msg("user", "ui", "taps it: Object Details, not added yet")

phase("2  Add it", "The tab lists the star at once; its chart and comparison stars follow.")
msg("user", "ui", "Add to Photometry")
msg("ui", "repo", "add(\"vsx136545\")")
msg("repo", "room", "INSERT added_targets")
msg("room", "ui", "observeTargets() emits: the star is listed", reply=True)
msg("repo", "bucket", "GET stars/vsx136545.json")
msg("bucket", "repo", "404: no one has added it yet", reply=True)
note(410, 560, ["Already prepared for someone else? The GET answers 200: replaceDetails", "stores the chart and stars, and that is all. No backend call."])
msg("repo", "lookup", "POST /v1/prepare/vsx136545  (App Check token, install id)")
self_msg("lookup", "App Check · per-install and per-address limits · in the index · daily cap")
msg("lookup", "tasks", "create task \"vsx136545\" (a repeat merges)")
msg("lookup", "repo", "202, no body", reply=True)
msg("repo", "ui", "observePending(): PREPARING, \"Being prepared\"", reply=True)

phase("3  Prepared on the backend", "Cloud Tasks paces AAVSO: one star at a time, at most one every 20 s; a failure is retried with backoff.")
msg("tasks", "worker", "POST /tasks/prepare-star")
msg("worker", "vsp", "chart: 3°, deep limit")
msg("vsp", "worker", "comparison stars, chart id", reply=True)
msg("worker", "bucket", "write stars/vsx136545.json (generation match) + raw VSP answer")
msg("worker", "images", "image request, frame 30′")
msg("worker", "tasks", "200: task done", reply=True)
self_msg("images", "hips2fits cut-outs", left=True)
msg("images", "bucket", "hero, thumbnail, 5° and 10° pictures")

phase("4  The screen keeps checking while it shows", "retryWithBackoff: 5 s, 15 s, 30 s, then every minute. Nothing runs in the background; the tab and Object Details each retry while showing.")
loop_top = y - 20
msg("ui", "repo", "fetchPending({vsx136545})")
msg("repo", "bucket", "GET stars/vsx136545.json")
msg("bucket", "repo", "404 until step 21: still PREPARING (TAKING_LONGER after 5 min)", reply=True)
c.region(150, loop_top, 640, y - loop_top - 6, None, rx=4)
c.text(158, loop_top + 14, "loop", size=12, bold=True, color="#555")
y += 6
msg("repo", "bucket", "GET stars/vsx136545.json")
msg("bucket", "repo", "200: the star file", reply=True)
msg("repo", "room", "replaceDetails: target_details + comparison_stars")
msg("room", "ui", "Flows emit: chart id, comparison stars, tonight's maxima", reply=True)
msg("ui", "bucket", "image loader retries the hero picture: 200")
note(150, 640, ["Object Details shows the predicted maxima and the chart's stars circled on", "the picture; Field of View labels them in the user's frame. A star added later",
                "by anyone else gets a 200 at step 11 and goes straight to step 31."], fill="#eef7ee")

c.save(sys.argv[1])
