# Astronomy calculations

How the `:astro` module answers "where is it, and when?" The code is in
`astro/src/commonMain/kotlin/com/jeffrwatts/astroplanner/astro/Sky.kt`. It is built on a vendored
Astronomy Engine (ADR 0012), and its tests compare against JPL Horizons.

## Coordinates

| System | Coordinates | Depends on | Used for |
|---|---|---|---|
| **Equatorial** | Right ascension (RA, hours, 0–24) and declination (Dec, degrees, ±90) | Nothing local: fixed to the stars | Catalogs, planet positions |
| **Horizontal** | Altitude (degrees above the horizon) and azimuth (degrees from north through east) | Observer's location and the time | What the telescope points at |

RA is in **hours** because the sky turns 15° an hour. Names in the code carry their units
(`rightAscensionHours`, `altitudeDegrees`) so the two cannot be mixed up.

### J2000 and "of date"

Earth's axis wobbles slowly (precession, about 50″ a year, plus a small nutation), so the
equatorial grid itself moves. Catalog coordinates are given for one reference moment, **J2000**
(1 January 2000). Converting to altitude/azimuth needs coordinates for the **current date**.

`Sky` keeps catalog targets in J2000 (`SkyTarget.Fixed`) and rotates them to the date on every
call (`apparentEquatorial`). Skipping that step puts every altitude and azimuth about 0.35° off
in the mid-2020s, and the error grows each year. The data feed stays at J2000: precessing in
the feed would be right for one date only, and correcting twice would be wrong.

Solar System bodies (`SkyTarget.SolarSystem`) have no fixed coordinates. The engine computes
where each one appears at the requested time, from the observer's position, including light
travel time.

## The turning sky

- **Sidereal time** is the RA currently on the meridian at Greenwich; adding longitude/15
  gives **local sidereal time (LST)**, the RA on your meridian. The sky turns once per
  **sidereal day** (23 h 56 m 4 s), slightly faster than the clock: sidereal hours are
  converted to clock hours by dividing by 1.0027379.
- **Hour angle** = LST − RA: how many hours since the object crossed your meridian.
  - 0: on the meridian, at its highest (**transit**).
  - 0–12 h: west of the meridian, **setting**.
  - 12–24 h: east of the meridian, **rising** (`SkyPosition.isRising`).
- **Transit** of a fixed target is when its hour angle next reaches 0. Planets move against the
  stars, so the engine searches for their transit instead.

## Rise and set

An object "rises" when its *apparent* altitude reaches 0. The atmosphere bends light upward by
about 34′ at the horizon (**refraction**), so the geometric altitude at rising is about −0.57°.
Thinner air at high sites bends less: `Sky` scales the 34′ by the air density at the site's
elevation (about −0.34° on Mauna Kea), the same model the engine uses for planets. The Sun and
the Moon also count from their upper edge.

**Fixed targets** use a closed form. A fixed object's path is symmetric around its transit, so
it rises and sets the same time either side of it. That time, the **semi-arc** `H0`, comes from
the altitude equation solved for hour angle:

```
sin(alt) = sin(lat)·sin(dec) + cos(lat)·cos(dec)·cos(H)
cos(H0)  = (sin(h0) − sin(lat)·sin(dec)) / (cos(lat)·cos(dec))     h0 = horizon altitude
```

- `cos(H0) > 1`: the object never reaches the horizon: it **never rises** (`null`).
- `cos(H0) < −1`: it never gets down to the horizon: **circumpolar, never sets** (`null`).
- Otherwise rise = transit − H0 and set = transit + H0, converted to clock time. Both the
  next transit and the one before it are considered, since the next set may belong to the
  transit that has already happened.

**Solar System bodies** move, so the engine searches for the crossing (`searchRiseSet`).

## Night and twilight

Twilight is defined by how far the Sun's center is below the horizon (geometric, without
refraction):

| Twilight | Sun's altitude | Meaning |
|---|---|---|
| Civil | −6° | Bright objects only |
| Nautical | −12° | Horizon no longer visible at sea |
| **Astronomical** | **−18°** | **The sky is fully dark** |

`Sky.nextNight` returns the first astronomical night after a given moment: from evening
twilight's end (Sun sinking through −18°) to morning twilight's start. At high latitudes in
summer the Sun never gets that low, and there is no astronomical night (`null`).

## The Moon

`Sky.moonPhase` returns the **illuminated fraction** (0 new, 1 full) and whether the Moon is
**waxing** (its ecliptic longitude is less than 180° ahead of the Sun's, between new and full).
Moonrise and moonset come from the same rise/set search as the planets.

## Field of view

A camera's field of view follows from the focal length and the sensor size:

- **Effective focal length:** the telescope's focal length × the reducer or Barlow factor (0.63×
  shortens it, 2× doubles it).
- **Sensor size:** pixel size × pixel count, for width and height separately.
- **Field:** `2·atan(sensor / (2 · focal length))` for each side. A C8 (2032 mm) with an ASI 294MC
  Pro (4.63 µm, 4144 × 2822) sees 0.54° × 0.37°, about the full Moon's width.
- **Plate scale:** `pixel size (µm) / focal length (mm) × 206.265` arcseconds per pixel.

To draw the frame on a sky image, positions are converted to offsets on the **tangent plane**: the
flat plane touching the sky at the image centre, reached by the gnomonic (TAN) projection. Survey
images such as the bucket's DSS cut-outs use the same projection, so an offset there is a fixed
number of pixels per degree across the whole image, and the frame can be moved and rotated on
the device without asking for a new image. The simpler `ΔRA = Δx / cos(dec)` agrees for small
offsets near the equator, but drifts for larger fields and near the poles, where the tangent
plane stays exact. A camera rotation is a position angle, measured from north through east.

## Variable stars

A periodic variable's maxima (pulsating stars) or minima (eclipsing binaries) fall at
`epoch + n × period`, the ephemeris VSX publishes (`VariableStars.eventsBetween` in `:astro`).

- **Heliocentric time.** VSX's epochs are Heliocentric Julian Dates: when the light would reach
  the Sun. Earth is up to 1 AU nearer the star or farther from it, so an event is seen up to 8.3
  minutes earlier or later than the HJD says. The correction is Earth's position from the Sun
  (Astronomy Engine's `helioVector`) along the star's direction, divided by the speed of light.
  In December a star opposite the Sun is seen 491 s early; in June, 507 s late.
- **Drift.** A period given to seven decimals may be off by half a unit in the last one, and that
  error adds up every cycle. MP UMa (P = 0.0712805 d, epoch 2014) is about 44,000 cycles from its
  epoch in 2027, so a prediction is good to about ±4.6 minutes. Each event carries this
  uncertainty so the screens can show it.
- JD here is on the UTC timescale, as VSX's epochs are. The 69 s between UTC and Terrestrial Time
  is well inside the drift.

## The Great Red Spot

The Spot is a storm in Jupiter's clouds, so no model predicts where it will be. Observers measure
its longitude in System II (the grid that turns with the belts, once every 9 h 55 m 40.6 s), and
JUPOS fits a straight line to the measurements: a longitude on a date and a drift per month. The app
keeps the latest fit in `RedSpot.Current`, three numbers that move together:

| Value | Meaning |
|---|---|
| `systemIILongitudeDegrees` | Where the Spot was, in System II longitude |
| `epoch` | The date that longitude applies to |
| `driftDegreesPerMonth` | How fast it moves along System II (positive: toward higher longitude) |

`longitudeAt(t)` extends the line to any time, and the Spot transits when the central meridian's
System II longitude (`Jupiter.view`) equals it. One degree is about 1.65 minutes of Jupiter's
rotation, so a drift that is wrong by half a degree a month puts transits about five minutes off
after six months.

**Re-syncing.** Before each Jupiter season, take the current longitude and drift, update all
three values and the source in the comment, and open a PR. Where to look:

- **JUPOS** (jupos.org) or **Sky & Telescope's** Great Red Spot transit times: System II directly.
- **X. Meex's prediction page** (planetary-events.github.io, linked from the BAA Jupiter Section's
  season page): ALPO-Japan's latest System III fit, with the BAA's L3 − L2 relation on the same
  page. Convert with L2 = L3 − (L3 − L2) on the epoch, and subtract 0.2667°/day (8.0° per 30 days,
  the difference between the two rotation rates) from the System III drift. The monthly Red Spot check (`.github/workflows/red-spot-check.yml`)
opens an issue when the epoch is more than six months old near an opposition.

## Time and time zones

`Sky` works only in absolute time (`kotlin.time.Instant`). It has no notion of time zones or
of "tonight". The caller decides which night is meant and formats times in the **observing
site's** time zone, so a site on Mauna Kea shows Hawaii time wherever the phone is.

## Accuracy

Checked against JPL Horizons at Kitt Peak and Mauna Kea, on Android and iOS
(`EngineReferenceTest`, `SkyTest`):

| Quantity | Agreement |
|---|---|
| Sun, Moon and planet positions | 1–4″ |
| Altitude/azimuth, including a J2000 catalog position | under 0.4′ |
| Transit, astronomical twilight | under 1 s |
| Rise and set | 30–60 s (refraction at altitude, see above) |
| Moon illuminated fraction | under 0.2% |

For comparison, an eyepiece field is typically 30′ or more across.
