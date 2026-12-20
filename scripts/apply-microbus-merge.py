#!/usr/bin/env python3
"""Attach the microbus line endpoints to the terminals they belong to.

Stage 2, run after scripts/gen-terminals.py has written app/src/main/assets/data/terminals.json.

What it does: reads docs/data/terminals-microbus-merge-2026-12-20.json, takes the rows the merge
could prove (the `linked` ones), finds each endpoint in docs/data/microbus-2026-12-20.json for its
line ids, and unions those ids into the terminal it was linked to. Nothing is removed and nothing is
rewritten: a terminal keeps every line id it already had, so the published join is never undone.

Provenance: each terminal that gains lines carries `microbusMerge` - the read date, the rule that
matched it, the endpoint's own name and the distance. A terminal the merge did not prove is left
exactly as it was; the gaps stay gaps.

The line names the card prints come from the same GTFS feed, so any line id added here gets its
name in the asset's `lines` map.

Usage: python3 scripts/apply-microbus-merge.py [--asset PATH] [--merge PATH] [--microbus PATH]
"""
import argparse
import json

DEFAULT_ASSET = "app/src/main/assets/data/terminals.json"
DEFAULT_MERGE = "docs/data/terminals-microbus-merge-2026-12-20.json"
DEFAULT_MICROBUS = "docs/data/microbus-2026-12-20.json"
READ_AT = "2026-12-20"

# The merge's own vocabulary, kept out of the asset: a name match is the published `name` join, a
# distance-only match inside 150 m is `geo150`. Anything else would be a join method the app cannot read.
NAME_RULES = {"spelling/digits", "word order", "definite article", "bracketed qualifier on one side only"}


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--asset", default=DEFAULT_ASSET)
    ap.add_argument("--merge", default=DEFAULT_MERGE)
    ap.add_argument("--microbus", default=DEFAULT_MICROBUS)
    args = ap.parse_args()

    asset = json.load(open(args.asset, encoding="utf-8"))
    merge = json.load(open(args.merge, encoding="utf-8"))
    feed = json.load(open(args.microbus, encoding="utf-8"))

    endpoint = {}
    for t in feed.get("terminals") or []:
        endpoint[(t["nameAr"], round(t["lat"], 5), round(t["lon"], 5))] = t
    line_name = {l["id"]: l.get("nameAr") or l.get("nameEn") or "" for l in feed.get("lines") or []}

    by_id = {t["id"]: t for t in asset.get("terminals") or []}
    lines = asset.setdefault("lines", {})
    attached = 0
    added_ids = 0
    skipped = []
    for row in merge.get("linked") or []:
        term = by_id.get(row.get("terminalId"))
        if term is None:
            skipped.append(row.get("microbusName"))
            continue
        ep = endpoint.get((row["microbusName"], round(row["lat"], 5), round(row["lon"], 5)))
        if ep is None:
            skipped.append(row.get("microbusName"))
            continue
        have = list(term.get("lineIds") or [])
        known = set(have)
        # A line id the feed cannot name would leak as a raw id onto the card, so it is not attached.
        new = [i for i in (ep.get("lineIds") or []) if i not in known and (i in lines or i in line_name)]
        if not new:
            continue
        term["lineIds"] = sorted(have + new)
        added_ids += len(new)
        for i in new:
            if i in line_name and i not in lines:
                lines[i] = line_name[i]
        if not (term.get("join") or ""):
            # A joined row is one join: the asset's own test reads stops == 1 and a name language on it.
            term["join"] = "name" if row.get("nameRule") in NAME_RULES else "geo150"
            term["nameLang"] = "ar" if term["join"] == "name" else ""
            term["stops"] = 1
        # Several endpoints can land on one terminal. Keep the first (the linked list is sorted by
        # distance, so it is the closest) and count the rest, rather than let the last one overwrite it.
        prior = term.get("microbusMerge")
        if prior is None:
            term["microbusMerge"] = {
                "readAt": READ_AT,
                "endpoint": row["microbusName"],
                "distanceM": row["distanceM"],
                "match": row.get("match"),
                "nameRule": row.get("nameRule"),
                "endpoints": 1,
            }
        else:
            prior["endpoints"] = prior.get("endpoints", 1) + 1
        attached += 1

    # The asset states its own totals; they have to stay the totals of the file, not of the stage-1 file.
    rows = asset.get("terminals") or []
    counts = meta_counts = meta.get("counts") if isinstance(meta := asset.setdefault("meta", {}), dict) else {}
    if isinstance(counts, dict):
        by_join = {}
        for t in rows:
            j = (t.get("join") or "").strip()
            by_join[j] = by_join.get(j, 0) + 1
        counts["terminals"] = len(rows)
        counts["joined"] = len(rows) - by_join.get("", 0)
        counts["unjoined"] = by_join.get("", 0)
        for j in ("name", "geo150", "name_union", "geo_union"):
            counts[j] = by_join.get(j, 0)
        counts["lines"] = len(lines)
    meta["microbusMerge"] = (
        "خطوط الميكروباص اللي نهايتها عند الموقف، من نفس مصدر الـGTFS (مستند ٨٨). "
        "مفيش خط اتشال: اللي كان مربوط بيفضل مربوط. اللي الدمج مقدرش يثبته فضل فراغ. "
        "كل موقف كسب خطوط شايل microbusMerge بقاعدته والمسافة. آخر قراءة ٢٠٢٦-١٢-٢٠."
    )
    json.dump(asset, open(args.asset, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    print("terminals that gained lines:", attached)
    print("line ids added:", added_ids)
    print("endpoints not found:", len(skipped), skipped[:5])
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
