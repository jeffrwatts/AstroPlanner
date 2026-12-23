"""Draws docs/images/architecture.svg: python3 docs/images/architecture.py docs/images/architecture.svg. Arrows point the way data flows (source -> consumer)."""
import sys

W, H = 1440, 1262
out = []
FONT = "Helvetica, Arial, sans-serif"


def esc(s):
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


def box(x, y, w, h, lines, fill="#ffffff", bold=False, size=14, rx=6, stroke="#222", dash=None):
    d = f' stroke-dasharray="{dash}"' if dash else ""
    out.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{rx}" fill="{fill}" stroke="{stroke}" stroke-width="1.4"{d}/>')
    lh = size * 1.25
    top = y + h / 2 - lh * (len(lines) - 1) / 2 + size * 0.35
    for i, line in enumerate(lines):
        weight = "bold" if bold or (i == 0 and line.startswith("!")) else "normal"
        text = line.lstrip("!")
        sz = size if not text.startswith("~") else size - 2
        text = text.lstrip("~")
        color = "#222" if sz == size else "#555"
        out.append(f'<text x="{x + w / 2}" y="{top + i * lh}" text-anchor="middle" font-family="{FONT}" font-size="{sz}" font-weight="{weight}" fill="{color}">{esc(text)}</text>')


def label(x, y, text, size=15, bold=True, anchor="start", color="#222"):
    out.append(f'<text x="{x}" y="{y}" text-anchor="{anchor}" font-family="{FONT}" font-size="{size}" font-weight="{"bold" if bold else "normal"}" fill="{color}">{esc(text)}</text>')


def region(x, y, w, h, title, solid=False, rx=14):
    if solid:
        out.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{rx}" fill="none" stroke="#222" stroke-width="1.6"/>')
    else:
        out.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{rx}" fill="none" stroke="#aaa" stroke-width="1.2" stroke-dasharray="4 3"/>')
    label(x + 16, y + 24, title)


def arrow(points, text=None, tx=None, ty=None):
    d = "M" + " L".join(f"{px},{py}" for px, py in points)
    out.append(f'<path d="{d}" fill="none" stroke="#222" stroke-width="1.3" marker-end="url(#a)"/>')
    if text:
        label(tx, ty, text, size=13, bold=False)


out.append(f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}">')
out.append('<defs><marker id="a" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse"><path d="M0,0 L10,5 L0,10 z" fill="#222"/></marker></defs>')
out.append(f'<rect width="{W}" height="{H}" fill="#ffffff"/>')

# ---- Client ---------------------------------------------------------------
label(30, 30, "Client: Android app (:androidApp) on Kotlin Multiplatform modules (:shared, :astro)")
region(20, 42, 1090, 1172, "", solid=True, rx=20)

# UI layer
region(40, 58, 1050, 372, "UI layer  (Compose screens in :androidApp, ViewModels in :shared)")
box(60, 96, 1020, 44, ["Navigator: AstroPlannerNavigation (Navigation 3 back stack of saved keys)"], fill="#ececec")
screens = [
    ["!Sky Tonight", "Screen"],
    ["!Object Details", "Screen", "~+ full-screen chart"],
    ["!Field of View", "Screen"],
    ["!Polar Alignment", "Screen", "~+ Polaris clock tab"],
    ["!Settings", "Screen"],
]
vms = ["SkyTonight", "ObjectDetails", "FieldOfView", "PolarAlignment", "Settings"]
for i, (s, vm) in enumerate(zip(screens, vms)):
    x = 60 + i * 168
    box(x, 178, 150, 70, s)
    box(x, 296, 150, 64, [vm, "ViewModel"])
    arrow([(x + 75, 140), (x + 75, 176)])
    arrow([(x + 75, 296), (x + 75, 250)])
box(920, 178, 160, 70, ["!Camera Preview", "CameraX", "~(polar alignment)"])
box(920, 296, 160, 64, ["!Image Loader", "Coil", "~memory + disk cache"])
label(60, 395, "State flows up the page from ViewModel to Screen as one immutable StateFlow; user events go back as ViewModel calls.", size=13, bold=False, color="#555")

# DI bar
box(60, 440, 1020, 40, ["Dependency Injection: Koin modules in :shared/di (constructor injection; platformModule per OS)"], fill="#ececec")

# Domain layer
region(40, 492, 680, 124, "Domain layer  (:shared)")
box(60, 530, 200, 66, ["ComputeSkyTonight", "UseCase"])
box(280, 530, 200, 66, ["ComputeObjectNight", "UseCase"])
box(500, 530, 200, 66, ["Nights", "SolarSystemObjects", "~shared night rules"])
box(760, 510, 300, 96, ["!:astro module", "Sky, FieldOfViewMath", "~on vendored Astronomy Engine", "~(pure Kotlin, no app dependencies)"], fill="#f4f4f4", rx=10)
arrow([(760, 563), (702, 563)])
arrow([(370, 530), (370, 482)])
arrow([(1085, 630), (1085, 482)])

# Data layer
region(40, 630, 1050, 570, "Data layer  (:shared; repositories are public interfaces, everything else internal)")
LANE0, PITCH, BH = 694, 72, 50
lanes = [
    ("DeepSkyObjectDao", ["!DeepSkyObject", "Repository"], ["DeepSkyObject", "NetworkDataSource"]),
    ("ObjectImageDao", ["!ObjectImage", "Repository"], ["ImageManifest", "NetworkDataSource"]),
    ("SiteDao", ["!Site", "Repository"], ["DeviceLocation", "DataSource (fused)"]),
    ("EquipmentDao", ["!Equipment", "Repository"], None),
    ("ObservingPreferencesDao", ["!ObservingPreferences", "Repository"], None),
    (None, ["!Pointing", "Repository"], ["DeviceOrientation", "DataSource"]),
    (None, ["!SkyImageSource", "~builds SkyView image URLs"], None),
]
label(60, 684, "Local data sources", size=12, bold=False, color="#555")
label(400, 684, "Repositories", size=12, bold=False, color="#555")
label(630, 684, "Remote and device data sources", size=12, bold=False, color="#555")
for i, (dao, repo, ds) in enumerate(lanes):
    y = LANE0 + 8 + i * PITCH
    mid = y + BH / 2
    box(400, y, 200, BH, repo)
    if dao:
        box(190, y, 180, BH, [dao], size=13)
        arrow([(370, mid), (398, mid)])
        arrow([(160, mid), (188, mid)])
    if ds:
        box(630, y, 220, BH, ds, size=13)
        arrow([(630, mid), (602, mid)])
# Pointing also takes the magnetic declination (a local model, no hardware).
y6 = LANE0 + 8 + 5 * PITCH
box(190, y6, 180, BH, ["MagneticDeclination", "DataSource (WMM)"], size=13)
arrow([(370, y6 + BH / 2), (398, y6 + BH / 2)])
# Room database, shared by the five DAOs.
top, bottom = LANE0 + 8, LANE0 + 8 + 4 * PITCH + BH
out.append(f'<path d="M60,{top + 12} a50,12 0 0,1 100,0 V{bottom - 12} a50,12 0 0,1 -100,0 Z" fill="#ffffff" stroke="#222" stroke-width="1.4"/>')
out.append(f'<path d="M60,{top + 12} a50,12 0 0,0 100,0" fill="none" stroke="#222" stroke-width="1.4"/>')
for i, t in enumerate(["AstroPlanner", "DB", "", "Room", "(SQLite)", "schema 5"]):
    label(110, (top + bottom) / 2 - 40 + i * 18, t, size=13, bold=(i < 2), anchor="middle")
# Shared HTTP client (the network dispatcher).
box(880, LANE0 + 8, 190, PITCH + BH, ["!HttpClient", "Ktor + OkHttp engine", "~JSON, 30 s timeout,", "~no retries or auth"])
arrow([(880, LANE0 + 8 + BH / 2), (852, LANE0 + 8 + BH / 2)])
arrow([(880, LANE0 + 8 + PITCH + BH / 2), (852, LANE0 + 8 + PITCH + BH / 2)])

# ---- Outside the app ------------------------------------------------------
box(1160, 90, 220, 60, ["!Sentry", "~crash reports, R8 mappings"])
arrow([(1110, 120), (1158, 120)], "https", 1118, 112)
box(1160, 280, 220, 64, ["!NASA SkyView", "~DSS survey cut-outs (JPEG)"])
arrow([(1160, 312), (1082, 312)], "https", 1114, 304)
box(1160, 510, 220, 66, ["!Cloudinary", "~images.json manifest", "~+ object photos (CDN)"])
arrow([(1160, 532), (1130, 532), (1130, 340), (1082, 340)], "https", 1136, 450)
arrow([(1160, 556), (1145, 556), (1145, 722), (1072, 722)])
box(1160, 784, 220, 66, ["!Sky-image bucket", "~Cloud Storage", "~catalog/v2/catalog.json"])
arrow([(1160, 812), (1072, 812)], "https", 1114, 804)

region(1150, 900, 240, 270, "")
label(1166, 924, "Phone hardware", size=14)
box(1170, 938, 200, 56, ["!Location", "~fused location provider"])
box(1170, 1010, 200, 56, ["!Motion sensors", "~rotation vector"])
box(1170, 1082, 200, 56, ["!Camera", "~back camera"])
arrow([(1170, 966), (1132, 966), (1132, LANE0 + 8 + 2 * PITCH + BH / 2), (852, LANE0 + 8 + 2 * PITCH + BH / 2)])
arrow([(1170, 1038), (1124, 1038), (1124, y6 + BH / 2), (852, y6 + BH / 2)])
arrow([(1370, 1110), (1410, 1110), (1410, 213), (1082, 213)])

out.append("</svg>")
open(sys.argv[1], "w").write("\n".join(out))
