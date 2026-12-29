"""Decide whether the app's Great Red Spot numbers need re-syncing (#167).

Reads the epoch of RedSpot.Current and finds Jupiter's opposition with Astronomy Engine. The numbers
are due when the epoch is more than MAX_AGE_DAYS old and the season is near: from SEASON_BEFORE_DAYS
before an opposition to SEASON_AFTER_DAYS after it. Writes `due` and `body` to $GITHUB_OUTPUT when
run in Actions, and prints the decision either way.

Usage: red_spot_check.py [--today YYYY-MM-DD] [--epoch YYYY-MM-DD]   (overrides for test runs)
"""
import argparse
import datetime as dt
import os
import re
import sys

import astronomy

SOURCE = "shared/src/commonMain/kotlin/com/jeffrwatts/astroplanner/jupiter/model/RedSpot.kt"
MAX_AGE_DAYS = 183
SEASON_BEFORE_DAYS = 120
SEASON_AFTER_DAYS = 60


def built_in_epoch() -> dt.date:
    text = open(SOURCE, encoding="utf-8").read()
    match = re.search(r"val Current = RedSpot\(.*?epoch = LocalDate\((\d+), (\d+), (\d+)\)", text, re.S)
    if not match:
        sys.exit(f"No epoch found in RedSpot.Current ({SOURCE})")
    return dt.date(*(int(g) for g in match.groups()))


def next_opposition(after: dt.date) -> dt.date:
    start = astronomy.Time.Make(after.year, after.month, after.day, 0, 0, 0)
    found = astronomy.SearchRelativeLongitude(astronomy.Body.Jupiter, 0.0, start)
    return dt.date(found.Utc().year, found.Utc().month, found.Utc().day)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--today", type=dt.date.fromisoformat, default=dt.date.today())
    parser.add_argument("--epoch", type=dt.date.fromisoformat, default=None)
    args = parser.parse_args()

    epoch = args.epoch or built_in_epoch()
    age = (args.today - epoch).days
    opposition = next_opposition(args.today - dt.timedelta(days=SEASON_AFTER_DAYS))
    in_season = opposition - dt.timedelta(days=SEASON_BEFORE_DAYS) <= args.today <= opposition + dt.timedelta(days=SEASON_AFTER_DAYS)
    due = age > MAX_AGE_DAYS and in_season

    print(f"today {args.today}, epoch {epoch} ({age} days old), opposition {opposition}, in season {in_season}: due {due}")
    body = (
        f"The Great Red Spot numbers in `RedSpot.Current` are from {epoch}, {age} days ago, and Jupiter "
        f"reaches opposition on {opposition}.\n\n"
        "- Check the latest System II longitude and drift from JUPOS (jupos.org) or Sky & Telescope's "
        "Great Red Spot transit times.\n"
        f"- Update all three values together in `{SOURCE}` (longitude, the date it applies to, drift "
        "per month) and the source in its comment.\n"
        "- See docs/astronomy.md, \"The Great Red Spot\".\n\n"
        "Opened by `.github/workflows/red-spot-check.yml`; closing this without an update brings it "
        "back next month while the numbers stay old in season."
    )
    output = os.environ.get("GITHUB_OUTPUT")
    if output:
        with open(output, "a", encoding="utf-8") as f:
            f.write(f"due={'true' if due else 'false'}\n")
            f.write(f"body<<EOF_BODY\n{body}\nEOF_BODY\n")


if __name__ == "__main__":
    main()
