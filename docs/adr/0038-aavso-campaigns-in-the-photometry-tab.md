# 0038. AAVSO campaigns in the Photometry tab

- **Status:** Proposed
- **Date:** 2026-12-28 (amended 2026-12-28: the list is in Photometry's search)

## Amendment 2026-12-28: campaigns in Photometry's search

The campaign list is no longer a screen behind a top-bar button. It is the third choice of
Photometry's search, beside variable stars and standard fields, since a campaign is one more way to
find a star to add. Each campaign shows how many of its stars are above the horizon at the site and
time in the date header, or when the first rises before dawn; those with a star up come first. The
search text filters by campaign title or star name. Stars a campaign asks for carry an "In an AAVSO
campaign" line on the tab. `CampaignRepository.observeCampaignTargets` gives every campaign's
targets for this, from the existing tables. A campaign's page shows its stars at the time in the
date header too, not always now.

## Context

AAVSO runs Observing Campaigns: requests from researchers for photometry of particular stars over a
period, each with an abstract and a forum thread. They are the most useful thing an observer with a
photometry setup can point at. AstroPlannerBackend publishes the current photometry campaigns daily
as `photometry/v1/campaigns.json` (backend ADR 0010, `specs/photometry-campaigns-v1.md`). Every
target is resolved to a VSX star where possible, and the backend prepares each resolved star's file
and pictures ahead of time.

Most campaign stars aren't in the photometry index: the index holds only variables with an ephemeris
the app can predict, and campaign stars are often cataclysmic variables, novae or targets with no
period. The tab's queries read `photometry_index` only, so such a star could not be listed or
opened even after the user added it.

## Decision

- **A cache of the campaigns file,** replaced whole when downloaded (at most every 12 hours):
  `campaigns`, `campaign_targets` (in the campaign's order, with the resolved id or none) and
  `campaigns_info`. A new `CampaignRepository` reads it; a `CampaignNetworkDataSource` reads the
  bucket file, as the index is read.
- **Campaign stars outside the index** go in `campaign_stars`, with the index's columns that VSX
  gives (no ephemeris).
- **One view of everything the tab can show:** `photometry_entries` is `photometry_index` plus the
  campaign stars not in it. The tab's queries (added targets, one entry, search, fetch dates) read
  the view. A campaign star is then searched, added, prepared and opened exactly like an index star,
  with no change to `PhotometryRepository` or its screens; a target without an ephemeris already
  shows no predicted extrema.
- **An ended campaign never takes a star off the tab.** Replacing the campaigns deletes only the
  campaign stars no one added. `added_targets` stays user data with no foreign key, as before.
- **Unresolved targets are kept** by name, so a campaign's page lists every target it asks for,
  with Add only on those the app can use.

Adding a star from a campaign goes through `PhotometryRepository.add`, so the static read path and
preparation on request (ADRs 0032, 0033) are unchanged.

Schema version 17 adds the four tables and the view; the upgrade is automatic.

## Consequences

- The campaign list and a campaign's page are a UI change on top of this, on both platforms.
- The tab can show stars with no predicted maxima or minima. Their details screen shows the chart,
  comparison stars and pictures, but no next event.
- The view's second half is a `NOT IN` over the index's primary key, cheap at tens of campaign
  stars. If campaign stars ever number in the thousands, an index or a flag would replace it.
- A star in both the index and a campaign appears once, from the index, with its ephemeris.

## Credits

Campaigns: AAVSO Observing Campaigns (https://www.aavso.org/observing-campaigns). Positions and
types: the AAVSO International Variable Star Index (VSX).
