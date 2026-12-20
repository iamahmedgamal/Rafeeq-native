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

    # Bus days: the published index is the only source of truth (main, 20 Dec). Every day it publishes comes across
    # VERBATIM - rows, origins, total, the read clock and the publisher's own `complete` - so the app and the web read
    # one file instead of two judgements. Nothing here re-decides a day, and a verdict is never carried from one read
    # onto another: on 20 Dec 2026 the web re-read the day at 03:03 (1,169 rows, incomplete) and the bundle holds
    # exactly that read now, in place of the earlier 1,255-row one.
    #
    # A day the bundle carries and the index no longer publishes is kept and reported, never dropped: 07, 08, 09 and
    # 12 December are still here and the web's picker stopped listing them.
    live_bus = (((live.get("buses") or {}).get("sets")) or {})
    local_bus = (((local.get("buses") or {}).get("sets")) or {})
    for date, live_day in live_bus.items():
        if not isinstance(live_day, dict):
            continue
        origins = [o for o in (live_day.get("origins") or []) if isinstance(o, dict)]
        total = int(live_day.get("total") or 0)
        names_ok = all(re.fullmatch(r"[A-Za-z0-9._-]+\.json", str(o.get("file") or "")) for o in origins)
        rows_ok = all(int(o.get("rows") or 0) > 0 for o in origins)
        sum_ok = sum(int(o.get("rows") or 0) for o in origins) == total
        if not (origins and total > 0 and names_ok and rows_ok and sum_ok):
            problems.append(
                f"bus {date}: not carried - the published set does not add up "
                f"(file names ok: {names_ok}, rows ok: {rows_ok}, origins add up: {sum_ok})"
            )
            continue
        # A day the index carries but whose chunks are missing is worse than a day it does not carry: the picker
        # offers it and the screen opens on nothing. Every origin file has to be here and hold its promised rows.
        bad = [c for c in (fetch_chunk(str(o["file"]), int(o["rows"]), check) for o in origins) if c]
        if bad:
            problems.extend(f"bus {date}: not carried - {c}" for c in bad)
            continue
        if local_bus.get(date) != live_day:
            local_bus[date] = dict(live_day)
            changed.append(f"bus {date} (as published: {total} rows, complete={live_day.get('complete')})")
    # A day the bundle carries and the published index does not is worse than a missing day: offline the app opens
    # it and shows a whole past day as if it were current (main, 20 Dec: «بيانات قديمة بتتقرأ كإنها حقيقية ... أسوأ
    # من إنها مش موجودة»). Same rule in both places - yesterday, today, tomorrow and nothing else - so the day is
    # dropped, and its chunks go with it through the orphan sweep below.
    for date in sorted(local_bus):
        if date not in live_bus:
            local_bus.pop(date)
            changed.append(f"bus {date} (dropped: the published index does not carry it)")

    # The picker's order is the file's own `buses.dates`; a day added above has to be listed there too, newest
    # last as the source orders it.
    # The list is exactly the days the file carries, in date order: a listed day with no set behind it, or a set
    # the list never names, both mean the picker and the data disagree (main, 20 Dec - the bundle must match the
    # published index day for day).
    merged = sorted(d for d in local_bus if isinstance(local_bus.get(d), dict))
    if merged != [d for d in ((local.get("buses") or {}).get("dates") or []) if isinstance(d, str)]:
        local.setdefault("buses", {})["dates"] = merged
        changed.append("buses.dates")

    # The gate compares the top-level total with the sum of the sets' totals, so a day that comes across has to
    # move the total with it — otherwise a publish that is right is refused as if it had lost a set.
    total = sum(int((d or {}).get("total") or 0) for d in local_bus.values() if isinstance(d, dict))
    if total and local.get("buses", {}).get("total") != total:
        local.setdefault("buses", {})["total"] = total
        changed.append("buses.total")

    # A chunk no carried day names is dead weight in the apk. When a day is replaced by a newer read its old files
    # stay on disk with nothing pointing at them (20 Dec's bus-1220-gobus-NN and bus-1220-superjet-NN after the web
    # renamed them), so the bundle is trimmed to exactly the days it carries.
    referenced = {
        str(o.get("file"))
        for d in local_bus.values() if isinstance(d, dict)
        for o in (d.get("origins") or []) if isinstance(o, dict)
    }
    orphans = sorted(p.name for p in BUS_DIR.glob("bus-*.json") if p.name not in referenced)
    if orphans:
        if check:
            notes.append(f"{len(orphans)} chunk(s) no carried day names would be removed")
        else:
            for name in orphans:
                (BUS_DIR / name).unlink()
            changed.append(f"{len(orphans)} orphan chunk(s) removed")

    # The bundle and the published index must agree day for day (main, 20 Dec): the same days, the same row count
    # and the publisher's own `complete` for each. Anything else is a sync fault, not a data difference, and it
    # stops the build instead of shipping a bundle that disagrees with the site.
    for date in sorted(set(local_bus) | set(live_bus)):
        mine, theirs = local_bus.get(date), live_bus.get(date)
        if not isinstance(mine, dict) or not isinstance(theirs, dict):
            problems.append(f"bus {date}: carried on one side only")
            continue
        if int(mine.get("total") or 0) != int(theirs.get("total") or 0):
            problems.append(f"bus {date}: {mine.get('total')} rows here, {theirs.get('total')} published")
        if mine.get("complete") != theirs.get("complete"):
            problems.append(f"bus {date}: complete={mine.get('complete')} here, complete={theirs.get('complete')} published")
        mine_files = [o.get("file") for o in (mine.get("origins") or []) if isinstance(o, dict)]
        their_files = [o.get("file") for o in (theirs.get("origins") or []) if isinstance(o, dict)]
        if mine_files != their_files:
            problems.append(f"bus {date}: the origin file list differs from the published one")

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
