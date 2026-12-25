# AAVSO data sources for photometry targets (investigation)

Status: investigation notes, checked live on 2026-12-23. Input to planning the photometry phase
(campaign list, variable-star targets with comparison stars). Not a design.

Calls were first made from a cloud runner without an AAVSO account or API key; the 2026-12-25
additions were made from a laptop, the keyed ones with the owner's AAVSO keys.

## Summary

| Need | Source | Key needed? | Verified live? |
|---|---|---|---|
| Active campaigns | `GET https://api.aavso.org/v2/api/campaigns?active=true` | No (docs say yes) | Yes, all 4 pages; same with a key |
| Campaign notices | `GET https://api.aavso.org/v2/api/notices` | No (docs say yes) | Yes, 0 results with and without a key |
| Star identity, position, range, type | `GET https://api.aavso.org/v2/api/stars/search/?name=…` | No (docs say yes) | Yes |
| Period and epoch | VizieR VSX mirror (`B/vsx/vsx`), CfA first | No | Yes |
| Comparison stars | VSP `https://apps.aavso.org/vsp/api/chart/?…&format=json` | No | Yes (2026-12-25) |
| Target Tool (sections, priority, cadence) | `https://targettool.aavso.org/TargetTool/api/v1/targets` | Yes, its own key (Basic auth) | Yes (2026-12-25) |

## Campaigns: `/v2/api/campaigns`

Documented at docs.aavso.org (Campaigns page). Auth is documented as an
`Authorization: Token <key>` header, but unauthenticated requests returned 200.

Query parameters: `active` (bool), `start_date_after`, `start_date_before`,
`end_date_after`, `end_date_before` (dates), `id`, `title`, `page`.
Paginated, 10 per page: `{count, next, previous, results[]}`.

Campaign fields:

```json
{
  "id": 938,
  "title": "Finding Phase-Step delta Scuti Variables with Ground-based Observations",
  "state": "Active",
  "abstract": "…",
  "target": ["MW Cam", "MP UMa", "AA LMi", "V0336 Aps", "CH Ant",
             "ATO J103.0204-08.2002", "V0952 Ara", "GSC 03308-00462", "CzeV616"],
  "start_date": "2026-07-14",
  "end_date": "2027-04-30",
  "requested_data_types": "Photometry",
  "forum_url": "https://forums.aavso.org/t/observing-campaign-938-…/4789",
  "notes_public": "",
  "created_at": "2026-07-01T15:49:18.058605Z",
  "updated_at": "2026-07-14T20:52:43.209270Z"
}
```

Observations:

- 32 active campaigns on 2026-12-23. Page 1 (10 campaigns) is in the table below.
- `target` is a list of **names only**: no coordinates, type, period or magnitudes.
  Each name has to be resolved (stars search, VSX) before it is a usable target.
- Names are not uniform: GCVS (`MP UMa`, zero-padded `V0336 Aps`), survey IDs
  (`ASAS J072838-4705.2`, `ATO J103.0204-08.2002`), catalogs (`GSC 03308-00462`,
  `Gaia DR2 58295423607026048`), transients (`MASTER OT J…`), local names (`CzeV616`).
- `requested_data_types` is free text: `Photometry`, `Spectroscopy`,
  `Photometry, Spectroscopy`, `Spectroscopy, Photometry`. Filter by substring.
- No structured cadence, filter or exposure request. Those live in `abstract`,
  `notes_public` and the forum thread.
- No variability type per campaign. "Short-period only" has to be decided per target
  after resolving it (VSX type and period), not per campaign.
- **`active=true` is not a reliable "current" filter.** Pages 2–4 (checked 2026-12-25, 20 s
  apart, all 200) include campaigns from 2012–2021 with no `end_date` (e.g. 462, 631, 722), last
  updated in one bulk edit on 2024-07-16. Treat a campaign as current only with an `end_date` in
  the future, or one started in the last year or two; the rest are long-running or stale.
- **`target` does not always match the title:** 633 is titled V392 Per but targets `R Per`;
  722 (N Sgr 2020 No. 4) lists three unrelated names. Show the title and abstract alongside, and
  don't treat the list as authoritative.
- Most recent campaigns are novae and transients, often with designations (`PNV J…`, `TCP J…`)
  rather than GCVS names.
- A request for page 2 returned HTTP 403 from AAVSO's server (nginx) after three quick
  requests, as did `page_size=100`. Treat it as rate limited: poll from the backend at
  most hourly, slowly, and cache.

Active campaigns, page 1:

| id | Data | Targets | Title |
|---|---|---|---|
| 943 | Spectroscopy | zet Tau | Long-term Hα monitoring of zet Tau |
| 941 | Photometry | V1452 Tau, V0488 Sge | Shocks and dust formation in classical novae |
| 938 | Photometry | 9 δ Scuti stars incl. MP UMa | Finding phase-step δ Scuti variables |
| 929 | Photometry | RU Peg | Frequent monitoring of RU Peg |
| 926 | Photometry | 18 CVs incl. VY Scl, TT Ari, CZ Aql | CVs: hunting for low states |
| 917 | Spectroscopy | 21 candidates | Confirming candidate C stars |
| 907 | Phot + Spec | V7994 Sgr | Nova in Sgr 2025 No. 4 |
| 906 | Phot + Spec | V1935 Cen | Nova in Cen 2025 |
| 905 | Phot + Spec | V4371 Oph | Nova in Oph 2025 |
| 899 | Phot + Spec | 16 stars incl. YZ CMi | Multicolor photometry for stellar characterization |

Several targets (MP UMa, RU Peg, CZ Aql) are already in the old app's `vs.json`.

## Notices: `/v2/api/notices`

"Active and upcoming notices for campaigns, events, and other important information."
Parameters: `channels`, `level`, `page`. Fields: `id`, `title`, `message`, `level`
(e.g. `info`), `campaign` (campaign id), `created_at`, `expiry`.
Returned `count: 0` both unauthenticated and with an account API key (2026-12-25): no active
notices, not notices hidden behind a key.

## API keys (checked 2026-12-25)

- **The account API key** (`Authorization: Token <key>`) is checked by api.aavso.org: a made-up
  token gets 403, a real one 200. It adds nothing to campaigns (same 32, same fields) or notices.
- **The Target Tool has its own key**, from targettool.aavso.org. The account key gets "Invalid API
  key" there.

## Star lookup: `/v2/api/stars/search/`

```json
{"auid": "000-BCQ-585", "name": "CY Aqr", "ra": 339.449375, "dec": 1.53438889,
 "magmin": 11.14, "magmax": 10.42, "vartype": "SXPHE"}
```

RA and Dec in degrees. Gives the range and type, but **no period or epoch**.
The docs page documents no response body.

## Period and epoch: VizieR VSX (`B/vsx/vsx`)

`https://vizier.cfa.harvard.edu/viz-bin/asu-tsv?-source=B/vsx/vsx&Name=CY%20Aqr&-out=Name,Type,Period,Epoch,max,min,n_max,n_min,RAJ2000,DEJ2000`

```
CY Aqr  SXPHE  0.061038450000  2460588.38130  10.420  11.140  V  V  339.44937  1.53439
```

Epoch is a JD as published in VSX (HJD/BJD is not distinguished). This is the
period/epoch source `vs_catalog.ipynb` already uses.

## Comparison stars: VSP

`https://app.aavso.org/vsp/api/chart/?star=…&fov=…&maglimit=…&format=json` now
returns **301 to `https://apps.aavso.org/vsp/api/chart/…`**. The notebook's URL
works only because `requests` follows redirects; a backend client should call
`apps.aavso.org` directly. Existing cached examples are in AstroPlannerData
`mobile/comp_stars/` (spec `specs/comp_stars_json_spec.md`).

Checked 2026-12-25 (no key): `?star=RU%20Peg&fov=60&maglimit=14.5&format=json` returned 200 with
16 comparison stars:

```json
{
  "chartid": "X43505RXB",
  "image_uri": "https://apps.aavso.org/vsp/chart/X43505RXB.png?format=json",
  "star": "RU Peg", "auid": "000-BCQ-197", "ra": "22:14:02.55", "dec": "12:42:11.3",
  "fov": 60.0, "maglimit": 14.5, "resolution": 150, "dss": false, "special": null,
  "title": "", "comment": "",
  "photometry": [
    {"auid": "000-BCQ-222", "ra": "22:15:11.46", "dec": "12:13:42.3", "label": "79",
     "bands": [{"band": "V", "mag": 7.856, "error": 0.112},
               {"band": "B", "mag": 8.813, "error": 0.118},
               {"band": "Ic", "mag": 6.998, "error": 0.171},
               {"band": "J", "mag": 6.155, "error": 0.033}, …],
     "comments": ""}
  ]
}
```

- Positions are sexagesimal strings (RA hours, Dec degrees), not decimal.
- `label` is the chart label: V magnitude × 10, rounded, as printed on the chart.
- `bands` varies per star; V is the one to show, B/Ic/J/H/K where present.
- `chartid` identifies the chart, and observers report it with their measurements, so it should be
  stored with the target's comparison stars.
- `special=std_field` (checked 2026-12-25) returns the Landolt standards around a position, with
  U, B, V, Rc and Ic for each: 42 stars in 30′ around SA 98, 38 in 90′ around SA 95, 8 around
  Rubin 149. It works for fields that aren't on AAVSO's standard-field list, such as the winter
  Selected Areas.

## Target Tool

Without a key, `/TargetTool/api/v1/targets?obs_section=ac` returns HTTP 500 (an
internal-error page), not 401. Needs HTTP Basic with the Target Tool's own key as username and
`api_token` as password.

Checked 2026-12-25 with a key: `?obs_section=spp` returned 200 with 59 short-period pulsators.

```json
{"targets": [{
  "star_name": "SW And", "ra": 5.92954, "dec": 29.401, "constellation": "And",
  "var_type": "RRAB/BL:", "min_mag": 10.14, "min_mag_band": "V", "max_mag": 9.14, "max_mag_band": "V",
  "period": 0.442262, "obs_cadence": 1.8, "obs_mode": "All", "filter": "All",
  "obs_section": ["Short Period Pulsators"], "other_info": "", "priority": false,
  "last_data_point": 1797803721,
  "observability_times": [["TARGET_SETS", 1798278005]],
  "solar_conjunction": false}]}
```

- **Already resolved:** position, type, range and period come with each target, unlike campaign
  target names. RA is in **degrees** (SW And at 5.93° = 0h 24m).
- **No epoch:** VSX is still needed for predicted maxima or minima.
- `obs_section` is a list; a star can be in several (3 of the 59 are also in Alerts / Campaigns).
- `priority` is true, false or null (4, 44 and 11 of the 59).
- `obs_cadence` is in days; `last_data_point` and `observability_times` are Unix seconds.
  `observability_times` was computed for a location this request didn't give; the API's location
  parameters weren't tried.
- It covers what campaigns lack: sections (short-period, eclipsing, CVs, LPVs), priority, cadence
  and filters. For short-period targets it is the better source than campaigns.
- The key is per account. Serving these targets to app users means the backend calls with one
  account's key, which needs checking against AAVSO's terms.

## Implications for planning

1. **Campaign discovery works without a key**, which removes the "whose key serves
   all users" question for step 1 of the photometry phase.
2. **Backend pipeline per campaign target:** campaign → target names → stars search
   (AUID, position, range, type) → VSX (period, epoch) → VSP (comparison stars).
   Same pipeline serves a user adding a variable by name.
3. **Name resolution is the hard part:** survey and catalog IDs may not resolve in
   AAVSO stars search; SIMBAD (already behind `/v1/objects/resolve`) is the fallback.
4. **Rate limits:** a few quick calls tripped a 403. One backend poller, cached
   results, and a contact with AAVSO before release.
5. **"Short period" is a per-target filter** (VSX type and period), not a campaign
   attribute. Novae and CVs have no useful period; show the campaign abstract and
   forum link instead of predicted extrema.
6. **Fits what the app already has:**
   - "I'm interested" in a campaign target, or adding a variable by name, saves it to
     **My list** (ADR 0029), the same way as a saved lookup object (ADR 0024).
   - Comparison stars belong with the target and must work offline at the telescope,
     like the field-of-view images kept in app storage (ADR 0026).
   - Variable-star targets and their comparison stars are new tables, so that step is a
     schema change for owner review.

## Still to verify

- Target Tool location parameters and other sections (`eb`, `cv`, `ac`).
- AAVSO terms for serving this data to app users through a backend.
