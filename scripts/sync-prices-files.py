#!/usr/bin/env python3
"""Copy the train sets' `files[]` from the published index into the bundled one.

Why only `files[]`: the bundled index and the deployment are not the same age. On 20 Dec the live file
carried files[] for all three train days but its bus sets were the 19 Dec ones, while the bundled index
carried six bus sets up to 20 Dec. Replacing one with the other loses whichever half is newer, so this
script takes the one field the app needs and leaves the rest alone.

The reader must survive a missing field either way (TransportPrices.setDates / trainSets), but shipping two
shapes of the same file means offline and online disagree - which is how a bug hides from everyone.

Usage: python3 scripts/sync-prices-files.py [--url URL] [--from FILE] [--check] [--in-flight-hours N] [--report-only]
  --check  exit 1 if the bundled file would change, without writing it
  --report-only  print which published day the bundled snapshot carries, and exit 0
  --in-flight-hours N  how long an unmarked published day may count as "being published" (default 12; the release
                       path passes 3, because a build that ships prices must not ride on a half-written day)
Exit codes: 0 matched, 1 really differs, 3 could not verify (the index or a chunk could not be read - nothing was
compared, and that is not a disagreement).
"""
import datetime, hashlib, json, os, re, shutil, sys, tempfile, urllib.request, pathlib

URL = "https://rafeeq-eg.pages.dev/data/transport-prices.index.json"
LOCAL = pathlib.Path("app/src/main/assets/data/transportPrices.index.json")
BUS_URL = "https://rafeeq-eg.pages.dev/data/transportPrices/bus/"
BUS_DIR = pathlib.Path("app/src/main/assets/data/transportPrices/bus")
TRAIN_URL = "https://rafeeq-eg.pages.dev/data/transportPrices/train/"
TRAIN_DIR = pathlib.Path("app/src/main/assets/data/transportPrices/train")

# 25 Dec 2026: a download that failed is not a bundle that disagrees. The two used to reach the same list and the
# same exit code, so a network wobble printed "MISMATCH <file>: download failed" and failed the gate as if the bytes
# on disk were wrong. A problem line carrying this marker means "could not verify": nothing was compared for it.
UNVERIFIED = "could not be verified"

# How long the newest published day may sit unmarked before it counts as a stuck publisher rather than a publish in
# progress. The nightly read writes a day before it marks it complete, so a run that lands inside that window must
# not go red; a day that is still unmarked a half-day later means nobody is coming.
IN_FLIGHT_HOURS = 12

# The release path narrows that window (main, 27 Dec 2026): 12 hours is the nightly sync's allowance for a publisher
# that is still writing, but a build that puts prices in people's hands must not ride on a snapshot that has been
# half-written for most of a day. `--in-flight-hours 3` is what android-release.yml passes; the daily sync keeps 12.
def in_flight_hours() -> float:
    args = sys.argv[1:]
    for i, arg in enumerate(args):
        if arg == "--in-flight-hours" and i + 1 < len(args):
            try:
                return float(args[i + 1])
            except ValueError:
                return IN_FLIGHT_HOURS
        if arg.startswith("--in-flight-hours="):
            try:
                return float(arg.split("=", 1)[1])
            except ValueError:
                return IN_FLIGHT_HOURS
    return IN_FLIGHT_HOURS


def report_snapshot(index: dict, label: str) -> None:
    """Say out loud which published day this snapshot carries, and when that day was written.

    The release path is allowed to continue on a snapshot it could not verify (a warning, not a red build), so the
    log has to show the snapshot's age - otherwise "the build used a stale price file" is unanswerable after the
    fact (main, 27 Dec 2026)."""
    by_kind = (index.get("meta") or {}).get("sets") or {}
    bits = []
    for kind, key in (("bus", "busesByDate"), ("train", "trainsByDate")):
        days = by_kind.get(key) or {}
        if not days:
            continue
        newest = max(days)
        entry = days[newest] if isinstance(days[newest], dict) else {}
        when = entry.get("readFinishedAt") or entry.get("fetchedAtIso") or "no publish time"
        bits.append(f"{kind} up to {newest} (complete={entry.get('complete')}, published {when})")
    print("sync: snapshot", label, "-", "; ".join(bits) if bits else "carries no published day")


def _now() -> float:
    return datetime.datetime.now(datetime.timezone.utc).timestamp()


def _published_at(entry: dict) -> float | None:
    """When this day was written, as a unix timestamp, from whichever field the publisher filled in."""
    for key in ("readFinishedAt", "fetchedAtIso", "publishedAt", "generatedAt", "updatedAt"):
        value = entry.get(key)
        if not isinstance(value, str) or not value:
            continue
        try:
            return datetime.datetime.fromisoformat(value.replace("Z", "+00:00")).timestamp()
        except ValueError:
            continue
    return None


def refresh_notes(local: dict) -> list[str]:
    """Write the index's own description from the sets it carries (main, 20 Dec).

    Three notes were hand-written and kept describing days the bundle no longer held: dateScope said seven bus
    dates, dateNote said seven sets, and busSetsNote said 07/08/09/12 were still in the bundle while their files
    were gone from disk. A sentence that describes a state is worse than a wrong number, so the sentences are
    generated here: a day that leaves the bundle leaves the sentence with it.
    """
    buses = (local.get("buses") or {}).get("sets") or {}
    trains = (((local.get("meta") or {}).get("sets") or {}).get("trainsByDate")) or {}
    bus_days = sorted(d for d, v in buses.items() if isinstance(v, dict))
    train_days = sorted(d for d, v in trains.items() if isinstance(v, dict))
    meta = local.setdefault("meta", {})
    before = {k: meta.get(k) for k in ("dateScope", "dateNote", "busSetsNote", "trainsSetsNote")}

    def listed(days: list[str]) -> str:
        return ", ".join(days) if days else "none"

    meta["dateScope"] = (
        f"This file holds one bus set per travel date ({listed(bus_days)}) and one train set per travel date "
        f"({listed(train_days)}). A day that has passed is removed with its chunk files: a past day cannot be read "
        "whole, so it is not published. The picker selects the day and the default is today when the index holds "
        "today, otherwise the newest complete day."
    )
    meta["dateNote"] = (
        f"مجموعة أتوبيسات لكل يوم سفر ({listed(bus_days)}) ومجموعة قطارات لكل يوم سفر ({listed(train_days)}). "
        "أي يوم بيعدّي بيتشال مع ملفاته: اليوم اللي فات مش بيتقري كامل، فمش بيتنشر. القائمة بتختار اليوم، "
        "والافتراضي النهاردة لما يكون في الملف، وإلا أقرب يوم كامل."
    )

    def day_lines(sets: dict, days: list[str], kind: str) -> str:
        out = []
        for d in days:
            s = sets[d]
            origins = [o for o in (s.get("origins") or s.get("files") or []) if isinstance(o, dict)]
            rows = int(s.get("total") or s.get("rows") or 0)
            verdict = s.get("complete")
            verdict_ar = "كاملة" if verdict is True else ("غير كاملة" if verdict is False else "من غير حكم")
            out.append(f"{d}: {rows:,} صفًّا على {len(origins)} ملف، {verdict_ar}")
        return " · ".join(out) if out else "مفيش أيام"

    meta["busSetsNote"] = (
        f"الأتوبيسات {len(bus_days)} مجموعة، واحدة لكل يوم سفر. {day_lines(buses, bus_days, 'bus')}. "
        "كل يوم محمول ملفاته موجودة على الديسك ومجموع صفوفه مطابق للموعود، وأي يوم مش في الملف مش في الباندل."
    )
    meta["trainsSetsNote"] = (
        f"القطارات {len(train_days)} مجموعة، واحدة لكل يوم سفر. {day_lines(trains, train_days, 'train')}. "
        "كل ملف قطار بيتحقق من بصمة sha256 المنشورة قبل ما يتقبل."
    )
    after = {k: meta.get(k) for k in ("dateScope", "dateNote", "busSetsNote", "trainsSetsNote")}
    return [f"meta.{k}" for k in after if after[k] != before[k]]

def fetch_train_chunk(name: str, rows: int, sha: str, check: bool) -> str:
    """Make sure one train chunk is in the bundle and is the bytes the index describes.

    Trains publish a sha256 per file, so the check is the digest, not only the row count: a chunk from another read
    can hold the right number of rows and still not be the file the index names. When the digest is missing the row
    count decides.
    """
    if not re.fullmatch(r"train-[A-Za-z0-9._-]+\.json", name):
        return "invalid train chunk filename (expected a local train JSON basename)"
    target = TRAIN_DIR / name
    if target.exists():
        data = target.read_bytes()
        if sha and hashlib.sha256(data).hexdigest().lower() != sha.lower():
            if check:
                return f"{name}: bundled bytes do not match the published digest"
            # fall through to the download below: the published digest is the authority
        else:
            try:
                got = len(json.loads(data.decode("utf-8")))
            except Exception as e:  # noqa: BLE001
                return f"{name}: bundled chunk is unreadable ({e})"
            if got != rows:
                return f"{name}: bundled chunk holds {got} rows, the index promises {rows}"
            return ""
    if check:
        return f"{name}: not in the bundle (this run would download it)"
    req = urllib.request.Request(TRAIN_URL + name, headers={"User-Agent": "rafeeq-price-sync/1"})
    try:
        with urllib.request.urlopen(req, timeout=120) as r:
            data = r.read()
    except Exception as e:  # noqa: BLE001 - a timeout, a DNS failure or a TLS error compared nothing at all
        return f"{UNVERIFIED} - {name}: download failed ({e})"
    if sha and hashlib.sha256(data).hexdigest().lower() != sha.lower():
        return f"{name}: the host file does not match the published digest"
    try:
        got = len(json.loads(data.decode("utf-8")))
    except Exception as e:  # noqa: BLE001
        return f"{name}: the host file is unreadable ({e})"
    if got != rows:
        return f"{name}: the host file holds {got} rows, the index promises {rows}"
    target.write_bytes(data)
    return ""


def fetch_chunk(name: str, rows: int, sha: str, check: bool) -> str:
    """Make sure one origin chunk is in the bundle and is the bytes the index describes.

    A day the index carries but whose chunks are missing is worse than a day it does not carry: the picker
    offers it and the screen opens on nothing. So a new day is only kept when every one of its origin files is
    here and adds up — the gate the batch applies to the index, applied to the bytes it points at.

    The published digest is the authority, and the bytes are stored exactly as the host served them. A chunk
    written back from parsed JSON has different bytes (spacing, ordering), so the file no longer matches the
    sha256 the index promises even though every row is there — 96 of 200 bus chunks were in exactly that state
    on 21 December, and a row count could not see it.
    """
    target = BUS_DIR / name
    if target.exists():
        data = target.read_bytes()
        if sha and hashlib.sha256(data).hexdigest().lower() != sha.lower():
            if check:
                return f"{name}: bundled bytes do not match the published digest"
            # fall through to the download below: the published digest is the authority
        else:
            try:
                got = len(json.loads(data.decode("utf-8")))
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
            data = r.read()
    except Exception as e:  # noqa: BLE001 - a timeout, a DNS failure or a TLS error compared nothing at all
        return f"{UNVERIFIED} - {name}: download failed ({e})"
    if sha and hashlib.sha256(data).hexdigest().lower() != sha.lower():
        return f"{name}: the host file does not match the published digest"
    try:
        got = len(json.loads(data.decode("utf-8")))
    except Exception as e:  # noqa: BLE001
        return f"{name}: the host file is unreadable ({e})"
    if got != rows:
        return f"{name}: the host file holds {got} rows, the index promises {rows}"
    target.write_bytes(data)
    return ""


def _sync() -> int:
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
        try:
            with urllib.request.urlopen(req, timeout=60) as r:
                live = json.load(r)
        except Exception as e:  # noqa: BLE001 - a timeout, a DNS failure, a TLS error or a body that is not JSON
            # A network wobble is not a disagreement between the bundle and the published index. Saying so with its
            # own exit code keeps a red gate meaning "the tree really differs", instead of "one request failed".
            print(f"sync: could not read the published index ({e}) - nothing was compared")
            return 3
    local = json.loads(LOCAL.read_text(encoding="utf-8"))
    report_snapshot(local, "in the tree")

    live_sets = (((live.get("meta") or {}).get("sets") or {}).get("trainsByDate") or {})
    local_sets = (((local.get("meta") or {}).get("sets") or {}).get("trainsByDate") or {})
    if not live_sets:
        print("sync: the live index carries no meta.sets.trainsByDate - nothing to copy")
        return 1

    problems = []
    notes = []
    changed = []
    # Train days: the same rule as buses (main, 20 Dec). A day the published index carries comes across with its own
    # file list and digests, its chunks are checked against those digests, and a day it does not carry leaves the
    # bundle - a past day offline is stale data shown as current.
    for date, live_set in live_sets.items():
        files = [f for f in (live_set.get("files") or []) if isinstance(f, dict)]
        if not files:
            problems.append(f"train {date}: live set has no files[]")
            continue
        listed = sum(int(f.get("rows") or 0) for f in files)
        promised = int(live_set.get("rows") or 0)
        if listed != promised:
            problems.append(f"train {date}: files list {listed} rows, the set promises {promised}")
            continue
        bad = [
            c for c in (
                fetch_train_chunk(
                    str(f.get("name") or ""), int(f.get("rows") or 0), str(f.get("sha256") or ""), check
                )
                for f in files
            ) if c
        ]
        if bad:
            problems.extend(f"train {date}: not carried - {c}" for c in bad)
            continue
        target = local_sets.get(date)
        merged = dict(target) if isinstance(target, dict) else {}
        merged["files"] = files
        for key in ("rows", "complete", "readStartedAt", "readFinishedAt", "travelDate", "fetchedAt"):
            if key in live_set:
                merged[key] = live_set[key]
        if merged != target:
            local_sets[date] = merged
            changed.append(f"train {date} (as published: {promised} rows)")
    for date in sorted(local_sets):
        if date not in live_sets:
            local_sets.pop(date)
            changed.append(f"train {date} (dropped: the published index does not carry it)")

    # The flat `trains` list the screens read is the published one, and its chunks have to be here too.
    live_trains = live.get("trains") or {}
    live_origins = [o for o in (live_trains.get("origins") or []) if isinstance(o, dict)]
    if live_origins:
        bad = [
            c for c in (
                fetch_train_chunk(str(o.get("file") or ""), int(o.get("rows") or 0), str(o.get("sha256") or ""), check)
                for o in live_origins
            ) if c
        ]
        if bad:
            problems.extend(f"trains list: not carried - {c}" for c in bad)
        elif local.get("trains") != live_trains:
            # `total` included: it is the publisher's field, and a field this file computed for itself would say
            # something the published file does not (main, 20 Dec - the sync transfers, it does not think).
            local["trains"] = json.loads(json.dumps(live_trains))
            changed.append(f"trains list ({live_trains.get('total')} rows, {len(live_origins)} files)")

    # Every other note in `meta` is the publisher's own text about the reads it published, so it comes across with
    # them: a hand-written copy is a sentence that can describe a state the file no longer has (main, 20 Dec - the
    # third time a note, a digest or a flag described something other than what it described). The four summary
    # notes are then rewritten from the sets below.
    # busCompleteNote and the per-day bus notes are generated from the sets (see below), so the publisher's copies
    # are not carried at all - a copy that was, then dropped, made every run look like a change.
    generated_notes = {"dateScope", "dateNote", "busSetsNote", "trainsSetsNote", "busCompleteNote"}
    generated_notes |= {k for k in list(live.get("meta") or {}) + list(local.get("meta") or {})
                        if re.fullmatch(r"bus\d{4}Note", k)}
    published_meta = {k: v for k, v in (live.get("meta") or {}).items() if k not in generated_notes}
    local_meta_now = {k: v for k, v in (local.get("meta") or {}).items() if k not in generated_notes}
    if local_meta_now != published_meta:
        merged = json.loads(json.dumps(live.get("meta") or {}))
        for key in generated_notes:  # regenerated below from the sets this file carries
            merged.pop(key, None)
        local["meta"] = {**(local.get("meta") or {}), **merged}
        changed.append("meta (as published)")

    # The legacy scalar pair (meta.travelDateBuses / fetchedAtBuses / travelDateTrains / fetchedAtTrains) is the
    # fallback the reader uses only when a file carries no sets — but it ships, so it says what the sets say. On
    # 20 Dec the bundled copy still named 9 December for trains after every train day had moved.
    live_meta = live.get("meta") or {}
    local_meta = local.setdefault("meta", {})
    for key in ("travelDateBuses", "fetchedAtBuses", "travelDateTrains", "fetchedAtTrains"):
        if key in live_meta and local_meta.get(key) != live_meta[key]:
            local_meta[key] = live_meta[key]
            changed.append(f"meta.{key}")

    # meta.sets.trains and meta.sets.buses name the scalar pair each screen opens on; they follow the published file.
    live_meta_sets = ((live.get("meta") or {}).get("sets") or {})
    local_meta_sets = (local.get("meta") or {}).setdefault("sets", {})
    for kind in ("trains", "buses"):
        if kind in live_meta_sets and local_meta_sets.get(kind) != live_meta_sets[kind]:
            local_meta_sets[kind] = live_meta_sets[kind]
            changed.append(f"meta.sets.{kind}")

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
        bad = [c for c in (fetch_chunk(str(o["file"]), int(o["rows"]), str(o.get("sha256") or ""), check) for o in origins) if c]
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

    for date in sorted(set(local_sets) | set(live_sets)):
        mine, theirs = local_sets.get(date), live_sets.get(date)
        if not isinstance(mine, dict) or not isinstance(theirs, dict):
            problems.append(f"train {date}: carried on one side only")
            continue
        if int(mine.get("rows") or 0) != int(theirs.get("rows") or 0):
            problems.append(f"train {date}: {mine.get('rows')} rows here, {theirs.get('rows')} published")
        if mine.get("complete") != theirs.get("complete"):
            problems.append(f"train {date}: complete={mine.get('complete')} here, {theirs.get('complete')} published")
        if [f.get("name") for f in (mine.get("files") or [])] != [f.get("name") for f in (theirs.get("files") or [])]:
            problems.append(f"train {date}: the file list differs from the published one")

    # A train chunk no carried day and no flat list names is dead weight, and after a day leaves it would keep
    # shipping bytes for a date the file no longer offers.
    referenced_train = {
        str(f.get("name"))
        for s in local_sets.values() if isinstance(s, dict)
        for f in (s.get("files") or []) if isinstance(f, dict)
    } | {str(o.get("file")) for o in (local.get("trains", {}).get("origins") or []) if isinstance(o, dict)}
    train_orphans = sorted(p.name for p in TRAIN_DIR.glob("train-*.json") if p.name not in referenced_train)
    if train_orphans:
        if check:
            notes.append(f"{len(train_orphans)} train chunk(s) no carried day names would be removed")
        else:
            for name in train_orphans:
                (TRAIN_DIR / name).unlink()
            changed.append(f"{len(train_orphans)} orphan train chunk(s) removed")

    # A note per carried bus day, generated from that day's own set: the hand-written ones kept a second and third
    # number for the same day (bus1220Note said 1,255 while the set said 1,180), and busCompleteNote argued that 20
    # December was complete while the file marked it false - a sentence stating the opposite of the data. The
    # publisher's own per-day notes are dropped for the days this file no longer carries.
    for key in [k for k in (local.get("meta") or {}) if k.endswith("Note") and re.fullmatch(r"bus\d{4}Note", k)]:
        (local.get("meta") or {}).pop(key, None)
    for date in sorted(local_bus):
        set_ = local_bus.get(date)
        if not isinstance(set_, dict):
            continue
        mmdd = date[5:7] + date[8:10]
        origins = [o for o in (set_.get("origins") or []) if isinstance(o, dict)]
        verdict = set_.get("complete")
        verdict_ar = "كاملة" if verdict is True else ("غير كاملة" if verdict is False else "من غير حكم")
        local.setdefault("meta", {})[f"bus{mmdd}Note"] = (
            f"باصات {date}: {int(set_.get('total') or 0):,} صفًّا على {len(origins)} نقطة قيام، "
            f"قراءة {set_.get('fetchedAt') or 'غير مذكورة'}، وحكم الناشر: {verdict_ar}."
        )
    (local.get("meta") or {}).pop("busCompleteNote", None)

    # Every content-describing note is ours; only the publisher's own source/reason text stays hand-written.
    generated = set(generated_notes)
    # The per-day bus notes are written above, from the sets this file carries - so they are ours even on the first
    # sync that writes one. The key does not exist in the published index yet, and comparing it as if the publisher
    # owned it failed the whole sync with «meta.bus1222Note: differs from the published index» (21 Dec 2026), which
    # also meant the orphan sweep had already deleted chunks the index still named.
    generated |= {f"bus{date[5:7]}{date[8:10]}Note" for date in local_bus if isinstance(local_bus.get(date), dict)}
    for key in set(local.get("meta") or {}) | set(live.get("meta") or {}):
        if key in generated:
            continue
        if (local.get("meta") or {}).get(key) != (live.get("meta") or {}).get(key):
            problems.append(f"meta.{key}: differs from the published index")

    # The same day is described twice in the published index: `trains.sets[day]` / `buses.sets[day]` and
    # `meta.sets.<kind>ByDate[day]`. One of the two carries `complete` (trains: only the meta copy), the row count
    # is `total` in one and `rows` in the other, and the files are `origins` in one and `files` in the other. Two
    # places for one fact means one of them will be wrong one day (main, 20 Dec), so the sync refuses a bundle
    # whose two copies disagree. Until the publisher removes the twin, a disagreement is reported as a NOTE on every
    # sync (so it is visible in the build log and cannot be forgotten) instead of failing the build - failing would
    # block every build on a shape only the publisher can change.
    def twin(kind: str, top_key: str, meta_key: str, rows_key_top: str, rows_key_meta: str, files_key_top: str,
             files_key_meta: str) -> None:
        top = ((local.get(top_key) or {}).get("sets")) or {}
        meta = ((local.get("meta") or {}).get("sets") or {}).get(meta_key) or {}
        for day in sorted(set(top) | set(meta)):
            a, b = top.get(day), meta.get(day)
            if not isinstance(a, dict) or not isinstance(b, dict):
                notes.append(f"DUPLICATE {kind} {day}: described in one place only")
                continue
            if int(a.get(rows_key_top) or 0) != int(b.get(rows_key_meta) or 0):
                notes.append(f"DUPLICATE {kind} {day}: {a.get(rows_key_top)} rows in {top_key}.sets, {b.get(rows_key_meta)} in {meta_key}")
            if str(a.get("travelDate") or "") != str(b.get("travelDate") or ""):
                notes.append(f"DUPLICATE {kind} {day}: travelDate differs between the two copies")
            if len(a.get(files_key_top) or []) != len(b.get(files_key_meta) or []):
                notes.append(f"DUPLICATE {kind} {day}: {len(a.get(files_key_top) or [])} files in {top_key}.sets, {len(b.get(files_key_meta) or [])} in {meta_key}")
            if "complete" in b and "complete" not in a:
                notes.append(f"DUPLICATE {kind} {day}: `complete` is published in {meta_key} but not in {top_key}.sets")

    twin("trains", "trains", "trainsByDate", "total", "rows", "origins", "files")
    twin("buses", "buses", "busesByDate", "total", "rows", "origins", "files")

    for name in refresh_notes(local):
        changed.append(name)

    unverified = [p for p in problems if UNVERIFIED in p]
    differing = [p for p in problems if UNVERIFIED not in p]

    # A day the publisher is still writing is not a disagreement (main, 25 Dec). The newest published day per kind,
    # when it is not marked `complete: true`, is a publish in flight: files it names that the bundle does not carry
    # yet, and rows that moved while it was being written, say "the publisher is mid-publish", not "the tree is
    # wrong". Every push made during the nightly publish window used to go red on exactly this. A day marked
    # complete keeps its 1, so a real difference is never softened.
    in_flight = set()
    for kind, key in (("train", "trains"), ("bus", "buses")):
        by_date = ((live.get("meta") or {}).get("sets") or {}).get(key + "ByDate") or {}
        if not by_date:
            continue
        # Every unmarked day is judged, not only the newest (main, 27 Dec 2026, from the web agent's finding). The
        # nightly publisher writes a day before it marks it complete, and the next day's publish can land while the
        # older one is still unmarked - so an allowance that only forgave `max(by_date)` turned the unmarked day
        # below it into a MISMATCH for as long as the newer day sat above it, and the gate went red over a tree with
        # nothing wrong in it. The same deadline bounds every day: past IN_FLIGHT_HOURS the publisher is stuck and
        # that day keeps its 1, so this widens what counts as "in progress" without softening a real difference.
        for day, entry in by_date.items():
            if not isinstance(entry, dict) or entry.get("complete") is True:
                continue
            # A deadline on the allowance (main, 25 Dec): "still being published" forever is permanent blindness -
            # a publisher that stopped, or a flag that never gets set, would keep the gate green while the tree fell
            # further behind. Under IN_FLIGHT_HOURS it is a publish in progress (3); past it, the publisher is stuck
            # and that is a real failure (1). No readable publish time is treated as stuck, so the doubt never hides.
            published = _published_at(entry) or _published_at(live.get("meta") or {})
            if published is not None and (_now() - published) < in_flight_hours() * 3600:
                in_flight.add(f"{kind} {day}")

    def _in_flight(problem: str) -> bool:
        m = re.match(r"^(train|bus) (\d{4}-\d{2}-\d{2}):", problem)
        return bool(m and f"{m.group(1)} {m.group(2)}" in in_flight)

    flying = [p for p in differing if _in_flight(p)]
    differing = [p for p in differing if not _in_flight(p)]
    for p in differing:
        print("sync: MISMATCH", p)
    for p in flying:
        print("sync: IN FLIGHT", p, "- a published day is not marked complete yet")
    for p in unverified:
        print("sync: COULD NOT VERIFY", p)
    for n in notes:
        print("sync: NOTE", n)
    if differing:
        return 1
    if unverified or flying:
        # Nothing that could be compared disagreed, and something could not be read or is still being published.
        # 3 says so out loud, so the gate above it can stay red only for a real difference. The catch-up still runs
        # above this (see build-check.yml), so a day that finished publishing while the run was queued is pulled.
        # A complete snapshot is the unit of publication. Do not treat a partly
        # successful catch-up as a verified update: discard the staged candidate.
        return 3
    if not changed:
        print("sync: bundled index already carries the live files[] for", len(live_sets), "train days")
        return 0
    print("sync: updated", ", ".join(changed))
    if check:
        return 1
    LOCAL.write_text(json.dumps(local, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print("sync: wrote", LOCAL)
    return 0

def main() -> int:
    # Check mode is already read-only. For a real sync, all chunk writes and
    # orphan removals happen in a temporary candidate, outside the assets tree.
    # Only a verified complete transaction (return 0) is promoted. The Gradle
    # runner is single-writer: no concurrent asset readers are supported here.
    global LOCAL, BUS_DIR, TRAIN_DIR
    if "--report-only" in sys.argv[1:]:
        # One line, always, in the release log: which published day this build's price file carries and when that
        # day was written. It runs even when the sync step above fell back to the committed snapshot.
        report_snapshot(json.loads(LOCAL.read_text(encoding="utf-8")), "the build carries")
        return 0
    if "--check" in sys.argv[1:]:
        return _sync()
    old_local, old_bus, old_train = LOCAL, BUS_DIR, TRAIN_DIR
    old_chunks = old_bus.parent
    with tempfile.TemporaryDirectory(prefix=".prices-stage-", dir=old_local.parent.parent) as temp:
        stage = pathlib.Path(temp)
        candidate_index = stage / old_local.name
        candidate_chunks = stage / old_chunks.name
        shutil.copy2(old_local, candidate_index)
        shutil.copytree(old_chunks, candidate_chunks)
        LOCAL, BUS_DIR, TRAIN_DIR = candidate_index, candidate_chunks / old_bus.name, candidate_chunks / old_train.name
        try:
            status = _sync()
        finally:
            LOCAL, BUS_DIR, TRAIN_DIR = old_local, old_bus, old_train
        if status != 0:
            print("sync: candidate discarded; committed price files unchanged")
            return status
        # Same filesystem, two rename operations; restore old versions if a
        # promotion fails. The temporary directory is removed on normal exit.
        backup = stage / "previous"
        backup.mkdir()
        moved = []
        installed = []
        try:
            for original, candidate in ((old_local, candidate_index), (old_chunks, candidate_chunks)):
                prior = backup / original.name
                os.replace(original, prior)
                moved.append((original, prior))
                os.replace(candidate, original)
                installed.append(original)
        except BaseException:
            for original in reversed(installed):
                # Put the candidate aside before restoring the old directory.
                os.replace(original, stage / ("failed-" + original.name))
            for original, prior in reversed(moved):
                os.replace(prior, original)
            raise
    report_snapshot(json.loads(old_local.read_text(encoding="utf-8")), "promoted")
    print("sync: verified price snapshot promoted")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
