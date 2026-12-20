#!/usr/bin/env python3
"""Copy the train sets' `files[]` from the published index into the bundled one.

Why only `files[]`: the bundled index and the deployment are not the same age. On 20 Dec the live file
carried files[] for all three train days but its bus sets were the 19 Dec ones, while the bundled index
carried six bus sets up to 20 Dec. Replacing one with the other loses whichever half is newer, so this
script takes the one field the app needs and leaves the rest alone.

The reader must survive a missing field either way (TransportPrices.setDates / trainSets), but shipping two
shapes of the same file means offline and online disagree - which is how a bug hides from everyone.

Usage: python3 scripts/sync-prices-files.py [--url URL] [--from FILE] [--check]
  --check  exit 1 if the bundled file would change, without writing it
"""
import json, re, sys, urllib.request, pathlib

URL = "https://rafeeq-eg.pages.dev/data/transport-prices.index.json"
LOCAL = pathlib.Path("app/src/main/assets/data/transportPrices.index.json")
BUS_URL = "https://rafeeq-eg.pages.dev/data/transportPrices/bus/"
BUS_DIR = pathlib.Path("app/src/main/assets/data/transportPrices/bus")


def fetch_chunk(name: str, rows: int, check: bool) -> str:
    """Make sure one origin chunk is in the bundle and holds the rows the index promises.

    A day the index carries but whose chunks are missing is worse than a day it does not carry: the picker
    offers it and the screen opens on nothing. So a new day is only kept when every one of its origin files is
    here and adds up — the gate the batch applies to the index, applied to the bytes it points at.
    """
    target = BUS_DIR / name
    if target.exists():
        try:
            got = len(json.loads(target.read_text(encoding="utf-8")))
        except Exception as e:  # noqa: BLE001 - any unreadable chunk is a problem to report, not to crash on
            return f"{name}: bundled chunk is unreadable ({e})"
        if got != rows:
            return f"{name}: bundled chunk holds {got} rows, the index promises {rows}"
        return ""
    if check:
        return f"{name}: not in the bundle (this run would download it)"
    req = urllib.request.Request(BUS_URL + name, headers={"User-Agent": "rafeeq-price-sync/1"})
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            data = json.load(r)
    except Exception as e:  # noqa: BLE001
        return f"{name}: download failed ({e})"
    if not isinstance(data, list):
        return f"{name}: the host did not answer with a row list"
    if len(data) != rows:
        return f"{name}: the host file holds {len(data)} rows, the index promises {rows}"
    target.write_text(json.dumps(data, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    return ""

def main() -> int:
    args = sys.argv[1:]
    url = URL
    check = "--check" in args
    if "--url" in args:
        url = args[args.index("--url") + 1]
    if "--from" in args:
        live = json.loads(pathlib.Path(args[args.index("--from") + 1]).read_text(encoding="utf-8"))
    else:
        # The host answers 403 to a request with no user agent.
        req = urllib.request.Request(url, headers={"User-Agent": "rafeeq-price-sync/1"})
        with urllib.request.urlopen(req, timeout=60) as r:
            live = json.load(r)
    local = json.loads(LOCAL.read_text(encoding="utf-8"))

    live_sets = (((live.get("meta") or {}).get("sets") or {}).get("trainsByDate") or {})
    local_sets = (((local.get("meta") or {}).get("sets") or {}).get("trainsByDate") or {})
    if not live_sets:
        print("sync: the live index carries no meta.sets.trainsByDate - nothing to copy")
        return 1

    problems = []
    notes = []
    changed = []
    for date, live_set in live_sets.items():
        files = live_set.get("files") or []
        if not files:
            problems.append(f"{date}: live set has no files[]")
            continue
        listed = sum(int(f.get("rows") or 0) for f in files)
        promised = int(live_set.get("rows") or 0)
        if listed != promised:
            problems.append(f"{date}: files list {listed} rows, the set promises {promised}")
        target = local_sets.setdefault(date, {})
        if target.get("files") != files:
            target["files"] = files
            changed.append(date)
        # The live file does not carry a read clock yet; keep whatever the bundled set recorded.
        for key in ("readStartedAt", "readFinishedAt", "complete"):
            if key in live_set and target.get(key) != live_set[key]:
                target[key] = live_set[key]
                changed.append(f"{date}.{key}")

    # Bus days: the web publishes `complete` (and, when it has them, `rows`) per travel day. Copy the
    # publisher's own fields onto the days the bundle already carries and never add or drop a day — the
    # bundled bus days can be NEWER than the deployed file (20 Dec 2026: the bundle holds five days up to
    # 20 Dec while the live index still holds only 19 Dec). A day with no published verdict keeps none:
    # absent is not «incomplete» (main, 20 Dec).
    live_bus = (((live.get("buses") or {}).get("sets")) or {})
    local_bus = (((local.get("buses") or {}).get("sets")) or {})
    for date, live_day in live_bus.items():
        if not isinstance(live_day, dict):
            continue
        target = local_bus.get(date)
        if not isinstance(target, dict):
            # A travel day the web publishes and the bundle has never carried. It only comes across when the batch
            # gate would accept it: every origin's file name has to be a name the gate takes (no spaces, no
            # brackets), every origin has to promise rows, and the origins have to add up to the day's total. On
            # 20 Dec the published 19 and 21 December sets failed that on file names like
            # «bus-1221-Super Jet (Arab Union for Land Transport)-01.json», so they are reported, not shipped.
            origins = [o for o in (live_day.get("origins") or []) if isinstance(o, dict)]
            total = int(live_day.get("total") or 0)
            names_ok = all(re.fullmatch(r"[A-Za-z0-9._-]+\.json", str(o.get("file") or "")) for o in origins)
            rows_ok = all(int(o.get("rows") or 0) > 0 for o in origins)
            sum_ok = sum(int(o.get("rows") or 0) for o in origins) == total
            chunks = [fetch_chunk(str(o.get("file") or ""), int(o.get("rows") or 0), check) for o in origins] if (
                origins and total > 0 and names_ok and rows_ok and sum_ok) else []
            if origins and total > 0 and names_ok and rows_ok and sum_ok and not [c for c in chunks if c]:
                local_bus[date] = dict(live_day)
                changed.append(f"bus {date} (new day, {len(origins)} chunks)")
            elif chunks:
                problems.extend(f"bus {date}: not carried — {c}" for c in chunks if c)
            else:
                problems.append(
                    f"bus {date}: not carried — the gate would refuse it "
                    f"(file names ok: {names_ok}, rows ok: {rows_ok}, origins add up: {sum_ok})"
                )
            continue
        # A verdict belongs to the read it describes. On 20 Dec 2026 the web re-read the day at 03:03 and got 1,169
        # rows, marking it incomplete, while the bundle carries the earlier 1,255-row read it marked complete. Copying
        # that `complete` onto the bundled rows would state one read's verdict over another read's data, so the
        # verdict only travels when the live day is the same read (same total); otherwise it is reported and the
        # bundled read keeps its own.
        same_read = int(live_day.get("total") or 0) == int(target.get("total") or 0)
        for key in ("complete", "rows"):
            if key not in live_day or target.get(key) == live_day[key]:
                continue
            if not same_read:
                notes.append(
                    f"bus {date}.{key}: the live set is a different read "
                    f"({live_day.get('total')} rows against the bundled {target.get('total')}) — kept the bundled read's own verdict"
                )
                continue
            target[key] = live_day[key]
            changed.append(f"bus {date}.{key}")

    # The picker's order is the file's own `buses.dates`; a day added above has to be listed there too, newest
    # last as the source orders it.
    local_dates = [d for d in ((local.get("buses") or {}).get("dates") or []) if isinstance(d, str)]
    # Only the days this file actually carries: a day the gate refused must not be listed, or the picker offers a
    # date the reader then finds nothing behind.
    merged = sorted(set(local_dates) | {d for d in local_bus if isinstance(local_bus.get(d), dict)})
    if merged != local_dates:
        local.setdefault("buses", {})["dates"] = merged
        changed.append("buses.dates")

    # The gate compares the top-level total with the sum of the sets' totals, so a day that comes across has to
    # move the total with it — otherwise a publish that is right is refused as if it had lost a set.
    total = sum(int((d or {}).get("total") or 0) for d in local_bus.values() if isinstance(d, dict))
    if total and local.get("buses", {}).get("total") != total:
        local.setdefault("buses", {})["total"] = total
        changed.append("buses.total")

    for p in problems:
        print("sync: MISMATCH", p)
    for n in notes:
        print("sync: NOTE", n)
    if problems:
        return 1
    if not changed:
        print("sync: bundled index already carries the live files[] for", len(live_sets), "train days")
        return 0
    print("sync: updated", ", ".join(changed))
    if check:
        return 1
    LOCAL.write_text(json.dumps(local, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print("sync: wrote", LOCAL)
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
