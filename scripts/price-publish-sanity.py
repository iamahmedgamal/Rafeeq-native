#!/usr/bin/env python3
"""A sanity guard on the published transport-price index, before the bundle follows it.

Why this exists (main, 25 Dec): the price gate now catches the bundle up to whatever the site published, so the
bundle can no longer be red for being a day behind. That removed the only thing that used to notice a publish
that was itself wrong - before, a bad publish made the gate red and somebody looked at it; now the tree simply
copies it. This script is the missing half: it judges the published index on its own terms, before any catch-up.

Three rules, and nothing that invents numbers about the data:

  * An index that carries no rows at all fails immediately. There is nothing to follow.
  * A day the publisher marks `complete: false` is printed loudly and does NOT fail the gate - a short day is a
    known state (25 Dec published 670 bus rows against 24 Dec's 1424 and said so itself).
  * A day that claims `complete: true` and carries less than half the rows of the day before it fails: that is a
    shape nobody would publish on purpose, and following it would put a short day in front of people as current.
    Between half and three quarters it prints a warning and passes.

Usage:
    python3 scripts/price-publish-sanity.py                  # reads the live index
    python3 scripts/price-publish-sanity.py --from FILE      # reads a saved copy (tests, local runs)
"""
import json
import pathlib
import sys
import urllib.request

URL = "https://rafeeq-eg.pages.dev/data/transport-prices.index.json"

# The floor for a day that claims to be complete, as a fraction of the day before it.
HARD_FLOOR = 0.5
WARN_FLOOR = 0.75


def days_of(index, key):
    sets = ((index.get("meta") or {}).get("sets") or {})
    by_date = sets.get(key) or {}
    out = []
    for day, entry in by_date.items():
        if not isinstance(entry, dict):
            continue
        try:
            rows = int(entry.get("rows") or 0)
        except (TypeError, ValueError):
            rows = 0
        out.append((str(day), rows, entry.get("complete") is not False))
    out.sort()
    return out


def check(index):
    """Returns (failures, warnings). Both are lists of human-readable lines."""
    failures, warnings = [], []
    for key, label in (("trainsByDate", "trains"), ("busesByDate", "buses")):
        days = days_of(index, key)
        if not days:
            failures.append(f"{label}: the published index carries no days at all")
            continue
        if sum(rows for _, rows, _ in days) == 0:
            failures.append(f"{label}: every published day carries 0 rows")
            continue
        newest_day, newest_rows, newest_complete = days[-1]
        if not newest_complete:
            warnings.append(
                f"{label}: {newest_day} is published as INCOMPLETE ({newest_rows} rows) - "
                "the bundle follows it and the app says so on screen"
            )
        if len(days) > 1:
            prev_day, prev_rows, _ = days[-2]
            if prev_rows > 0:
                ratio = newest_rows / prev_rows
                if not newest_complete:
                    # An incomplete day is allowed to be short; say how short, do not fail on it.
                    warnings.append(
                        f"{label}: {newest_day} has {newest_rows} rows against {prev_day}'s {prev_rows} "
                        f"({ratio:.0%}) - incomplete, so this is reported and not refused"
                    )
                elif ratio < HARD_FLOOR:
                    failures.append(
                        f"{label}: {newest_day} claims complete but has {newest_rows} rows against "
                        f"{prev_day}'s {prev_rows} ({ratio:.0%}) - a sudden drop, not a publish to follow"
                    )
                elif ratio < WARN_FLOOR:
                    warnings.append(
                        f"{label}: {newest_day} has {newest_rows} rows against {prev_day}'s {prev_rows} "
                        f"({ratio:.0%}) - complete, so it passes, but the drop is worth seeing"
                    )
    return failures, warnings


def main():
    args = sys.argv[1:]
    if "--from" in args:
        index = json.loads(pathlib.Path(args[args.index("--from") + 1]).read_text(encoding="utf-8"))
    else:
        # The host answers 403 to a request with no user agent.
        req = urllib.request.Request(URL, headers={"User-Agent": "rafeeq-price-sync/1"})
        with urllib.request.urlopen(req, timeout=60) as r:
            index = json.load(r)

    failures, warnings = check(index)
    for line in warnings:
        print(f"publish sanity: WARNING {line}")
    for line in failures:
        print(f"publish sanity: FAIL {line}")
    if failures:
        return 1
    print("publish sanity: the published index has the shape of a real publish")
    return 0


if __name__ == "__main__":
    sys.exit(main())
