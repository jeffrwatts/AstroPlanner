"""Draws docs/images/architecture.svg: python3 docs/images/architecture.py docs/images/architecture.svg. Arrows point the way data flows (source -> consumer)."""
import sys

W, H = 1640, 1728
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
CLIENT_RIGHT = 1290
label(30, 30, "Client: Android (:androidApp, Compose) and iOS (iosApp, SwiftUI) apps on Kotlin Multiplatform modules (:shared, :astro)")
region(20, 42, CLIENT_RIGHT - 20, 1658, "", solid=True, rx=20)

# UI layer
region(40, 58, CLIENT_RIGHT - 60, 372, "UI layer  (Compose and SwiftUI screens; shared ViewModels in :shared)")
box(60, 96, 1190, 44, ["Navigator: tabs Tonight · My list · Photometry · Tools, each with its own back stack of saved keys (Navigation 3 / NavigationStack)"], fill="#ececec", size=13)
screens = [
    ("Tonight", "SkyTonight"),
    ("My list", "MyList"),
    ("Photometry", "Photometry"),
    ("Alignment", "PolarAlignment"),
    ("Object Details", "ObjectDetails"),
    ("Field of View", "FieldOfView"),
    ("Jupiter", "Jupiter"),
    ("Add Object", "AddObject"),
    ("Add Site", "AddSite"),
    ("Sites", "Sites"),
    ("Equipment", "Equipment"),
]
for i, (screen, vm) in enumerate(screens):
    x = 60 + i * 101
    box(x, 178, 94, 70, ["!" + screen, "Screen"], size=11)
    box(x, 296, 94, 64, [vm, "ViewModel"], size=11)
    arrow([(x + 47, 140), (x + 47, 176)])
    arrow([(x + 47, 296), (x + 47, 250)])
box(1080, 178, 170, 70, ["!Camera Preview", "CameraX / AVFoundation", "~(polar alignment)"], size=13)
box(1080, 296, 170, 64, ["!Image Loader", "Coil / ImageLoader", "~memory + disk cache"], size=13)
label(60, 395, "State flows up the page from ViewModel to Screen as one immutable StateFlow; user events go back as ViewModel calls.", size=13, bold=False, color="#555")

# DI bar
box(60, 440, 1190, 40, ["Dependency Injection: Koin modules in :shared/di (constructor injection; platformModule per OS)"], fill="#ececec")

# Domain layer
region(40, 492, 840, 124, "Domain layer  (:shared)")
uses = [
    ["ComputeSkyTonight", "UseCase"],
    ["ComputeObjectNight", "UseCase"],
    ["ComputeJupiterNight", "UseCase"],
    ["ObserveObjects", "UseCase", "~catalog + photometry"],
    ["Nights", "SolarSystemObjects", "~shared night rules"],
]
for i, u in enumerate(uses):
    box(56 + i * 164, 530, 152, 66, u, size=12)
box(900, 504, 350, 104, ["!:astro module", "Sky, FieldOfViewMath, Jupiter, ImageStretch", "~on vendored Astronomy Engine", "~(pure Kotlin, no app dependencies)"], fill="#f4f4f4", rx=10, size=13)
arrow([(900, 563), (874, 563)])
arrow([(460, 530), (460, 482)])
arrow([(1265, 640), (1265, 482)])

# Data layer
LANE0, PITCH, BH = 694, 64, 48
lanes = [
    (["DeepSkyObjectDao", "CustomObjectDao"], ["!DeepSkyObject", "Repository"], ["DeepSkyObject", "NetworkDataSource"]),
    (["ObjectImageDao"], ["!ObjectImage", "Repository"], ["ImageManifest", "NetworkDataSource"]),
    (["PhotometryDao"], ["!Photometry", "Repository"], ["Photometry + Preparation", "NetworkDataSources"]),
    (None, ["!ObjectLookup", "Repository"], ["ObjectLookup", "NetworkDataSource"]),
    (["RedSpotDao"], ["!RedSpot", "Repository"], ["JupiterFeed", "NetworkDataSource"]),
    (["BundledEquipmentList", "~built into the app"], ["!EquipmentCatalog", "Repository"], ["EquipmentList", "NetworkDataSource"]),
    (None, ["!PlaceLookup", "Repository"], ["PointDetails (Open-Meteo)", "+ Geocoder (platform)"]),
    (["SiteDao"], ["!Site", "Repository"], ["DeviceLocation", "DataSource"]),
    (["EquipmentDao"], ["!Equipment", "Repository"], None),
    (["ObjectPlanDao"], ["!ObjectPlan", "Repository"], None),
    (["HiddenObjectDao"], ["!HiddenObject", "Repository"], None),
    (["ObservingPreferencesDao"], ["!ObservingPreferences", "Repository"], None),
    (["MagneticDeclination", "DataSource (WMM)"], ["!Pointing", "Repository"], ["DeviceOrientation", "DataSource"]),
    (None, ["!SkyImageSource", "~builds bucket image URLs"], None),
    (None, ["!PlanningTime", "Repository", "~in memory, shared time"], None),
]
region(40, 630, CLIENT_RIGHT - 60, LANE0 - 630 + len(lanes) * PITCH + 24, "Data layer  (:shared; repositories are public interfaces, everything else internal)")
label(190, 684, "Local data sources", size=12, bold=False, color="#555")
label(400, 684, "Repositories", size=12, bold=False, color="#555")
label(630, 684, "Remote and device data sources", size=12, bold=False, color="#555")


def mid(i):
    return LANE0 + 8 + i * PITCH + BH / 2


for i, (local, repo, ds) in enumerate(lanes):
    y = LANE0 + 8 + i * PITCH
    box(400, y, 200, BH, repo, size=13)
    if local:
        box(190, y, 180, BH, local, size=12)
        arrow([(370, mid(i)), (398, mid(i))])
        if not local[0].startswith(("Magnetic", "Bundled")):
            arrow([(160, mid(i)), (188, mid(i))])
    if ds:
        box(630, y, 220, BH, ds, size=12)
        arrow([(630, mid(i)), (602, mid(i))])
# Room database, shared by the DAOs.
top, bottom = LANE0 + 8, LANE0 + 8 + 11 * PITCH + BH
out.append(f'<path d="M60,{top + 12} a50,12 0 0,1 100,0 V{bottom - 12} a50,12 0 0,1 -100,0 Z" fill="#ffffff" stroke="#222" stroke-width="1.4"/>')
out.append(f'<path d="M60,{top + 12} a50,12 0 0,0 100,0" fill="none" stroke="#222" stroke-width="1.4"/>')
for i, t in enumerate(["AstroPlanner", "DB", "", "Room", "(SQLite)", "schema 16"]):
    label(110, (top + bottom) / 2 - 40 + i * 18, t, size=13, bold=(i < 2), anchor="middle")
# Shared HTTP client, carrying the seven network data sources' requests.
http_top, http_bottom = LANE0 + 8, LANE0 + 8 + 6 * PITCH + BH
box(880, http_top, 190, http_bottom - http_top, ["!HttpClient", "Ktor", "~OkHttp / Darwin engine", "~JSON, 30 s timeout", "", "~App Check token on", "~lookup service calls"], size=13)
for i in range(7):
    arrow([(880, mid(i)), (852, mid(i))])

# ---- Outside the app ------------------------------------------------------
SX, SW = 1340, 250
box(SX, 90, SW, 56, ["!Sentry", "~crash reports, R8 mappings"], size=13)
arrow([(CLIENT_RIGHT, 118), (SX - 2, 118)], "https", CLIENT_RIGHT + 8, 110)

services = [
    ["!Sky-image bucket", "~Cloud Storage: catalog, photometry,", "~equipment list, DSS survey images"],
    ["!Cloudinary", "~images.json manifest", "~+ object photos (CDN)"],
    ["!Lookup service", "~Cloud Run: resolve names,", "~prepare variable stars"],
    ["!GitHub Pages", "~AstroPlannerData jupiter.json"],
    ["!Firebase App Check", "~Play Integrity / debug tokens"],
    ["!Open-Meteo", "~time zone and elevation", "~for a map point"],
]
SP = (http_bottom - http_top) / len(services)
for i, s in enumerate(services):
    y = http_top + i * SP
    box(SX, y + 2, SW, SP - 8, s, size=13)
    arrow([(SX, y + SP / 2 - 2), (1072, y + SP / 2 - 2)], "https" if i == 0 else None, 1090, y + SP / 2 - 8)
# The image loader reads survey images from the bucket and photos from Cloudinary directly.
arrow([(SX + SW, http_top + SP / 2 - 12), (SX + SW + 20, http_top + SP / 2 - 12), (SX + SW + 20, 336), (1252, 336)])
arrow([(SX + SW, http_top + SP * 1.5 - 12), (SX + SW + 34, http_top + SP * 1.5 - 12), (SX + SW + 34, 322), (1252, 322)])
label(1300, 316, "images (https)", size=13, bold=False)

hw_top = LANE0 + 8 + 7 * PITCH - 10
region(SX - 10, hw_top, SW + 20, 3 * 72 + 50, "")
label(SX + 6, hw_top + 24, "Phone hardware", size=14)
hw = [["!Location", "~fused location / Core Location"], ["!Motion sensors", "~rotation vector / Core Motion"], ["!Camera", "~back camera"]]
for i, h in enumerate(hw):
    box(SX + 10, hw_top + 36 + i * 72, SW - 20, 56, h, size=13)
# Location -> DeviceLocation (lane 7); motion -> DeviceOrientation (lane 12); camera -> the preview.
arrow([(SX + 10, hw_top + 64), (1110, hw_top + 64), (1110, mid(7)), (852, mid(7))])
arrow([(SX + 10, hw_top + 136), (1124, hw_top + 136), (1124, mid(12)), (852, mid(12))])
arrow([(SX + SW - 10, hw_top + 208), (SX + SW + 48, hw_top + 208), (SX + SW + 48, 213), (1252, 213)])

out.append("</svg>")
open(sys.argv[1], "w").write("\n".join(out))
