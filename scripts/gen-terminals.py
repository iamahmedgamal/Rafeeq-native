#!/usr/bin/env python3
"""Governorate transport terminals («مواقف») from published sources.

What this produces: app/src/main/assets/data/terminals.json — one row per terminal polygon that a published layer
carries, with its coordinate taken from the polygon's own ring (a centroid of published geometry, never a guessed
point), the lines that end there from the published GTFS of the same city, and the governorate's tariff state.

Sources (all published, all CC BY 4.0, all Transport for Cairo on the Transport Data Commons portal):
  * [Cairo] Public Transport Terminals — 280 terminal polygons, name + name_ar.
  * [Cairo] GTFS for Public Road-Transport — routes/stops/trips for Greater Cairo (Cairo, Giza, Qalyubia).
  * [Alexandria] Public Transport Terminals — 58 terminal polygons.
  * [Alexandria] GTFS for Public Transport — routes/stops/trips for Alexandria.

The join (approved 2026-12-19):
  1. A name that matches one stop after normalisation wins over any distance: join="name".
  2. Several stops sharing that name are merged only when every one of them is within 60 m of every other
     (the same terminal recorded twice): join="name_union", and the row records how many stops it merged.
     A name that matches several stops spread wider than that is NOT joined at all — no fallback to distance,
     because a distance join would then pick a differently named stop.
  3. With no name match: one stop within 150 m is join="geo150"; several within 150 m are merged only when every
     pair is within 60 m (join="geo_union"); anything wider is not joined.
  4. No match: join="" and no line count. A terminal with no published line count has no count, which is not zero.

Fares: this data carries no fare. A governorate tariff is a governor's decision with its own page, and only Cairo
and Sharqia publish numbers (Cairo's are scanned tables with no text layer, so the app links the page and prints no
amount). Every row therefore carries the governorate's tariff state and page, and no amount.

Usage: python3 scripts/gen-terminals.py [--cache DIR] [--out PATH]
"""
import argparse
import csv
import collections
import io
import json
import math
import os
import re
import sys
import unicodedata
import urllib.request
import zipfile

UA = {"User-Agent": "Rafeeq/1.0 (+https://rafeeq-eg.pages.dev)"}

GCR_GTFS = "https://ckan.tdc.prod.datopian.com/dataset/4bafebf5-e044-47ad-be63-c27ba96a3638/resource/d3f0b3db-3a56-49ec-bed6-59155b7bff0d/download/gtfs_gcr_bronze.zip"
CAIRO_TERMINALS = "https://ckan.tdc.prod.datopian.com/dataset/d2926c88-e227-4b1d-b3ab-bce47efb9754/resource/38bc4a36-147a-4130-b6ec-7d9414f4c7a6/download/terminals.zip"
ALEX_TERMINALS = "https://ckan.tdc.prod.datopian.com/dataset/6196bac0-a16a-4dae-8164-d420d10b3f33/resource/91fd15e7-f32a-44b9-8d97-6cc52df1d999/download/alex_bus_terminals.zip"
ALEX_GTFS = "https://ckan.tdc.prod.datopian.com/dataset/ce864181-0298-4da3-9939-86c58944e276/resource/c61540c9-be12-42c2-bfb3-afd7530f548c/download/alex_gtfs.zip"

CAIRO_TERMINALS_PAGE = "https://ckan.tdc.prod.datopian.com/dataset/tfc-cairo-public-transport-terminals"
ALEX_TERMINALS_PAGE = "https://ckan.tdc.prod.datopian.com/dataset/tfc-alexandria-public-transport-terminals"
LICENCE = "CC BY 4.0 — Transport for Cairo"

READ_AT = "2026-12-19"
LAYER_DATE = "2025-08-14"   # file date of the two terminals layers in the portal
GCR_FEED = "2025-03-17"     # file date of the GTFS files in the feed
ALEX_FEED = "2023-01-05"

# The governorate tariff each region's rows point at: page + date, never an amount unless the page prints numbers.
TARIFFS = {
    "القاهرة الكبرى": {
        "state": "no-numbers",
        "pageUrl": "https://www.cairo.gov.eg/media/zg1hqytj/minibuses_fares.pdf",
        "date": "2026-12-09",
        "note": "تعريفة محافظة القاهرة منشورة كجداول مصوّرة بلا طبقة نص، فمفيش رقم منقول في التطبيق.",
    },
    "الإسكندرية": {
        "state": "no-numbers",
        "pageUrl": "http://www.alexandria.gov.eg/MainPage/DispAlex_2017.aspx?ID=17665",
        "date": "2026-03-10",
        "note": "المحافظة أعلنت اعتماد التعريفة والجداول مرفقة بالصفحة، والأرقام نفسها مش منشورة نصًا.",
    },
}


def fetch(url, cache):
    os.makedirs(cache, exist_ok=True)
    name = os.path.join(cache, re.sub(r"[^A-Za-z0-9._-]+", "_", url.split("/")[-1]))
    if not os.path.exists(name) or os.path.getsize(name) == 0:
        print("fetch", url, file=sys.stderr)
        with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=180) as r:
            data = r.read()
        with open(name, "wb") as f:
            f.write(data)
    return name


def unzip_bytes(path):
    """The CKAN zips are nested one level (a zip inside the zip); return {filename: bytes} of the inner files."""
    with open(path, "rb") as f:
        outer = zipfile.ZipFile(io.BytesIO(f.read()))
    files = {}
    for info in outer.infolist():
        if info.filename.lower().endswith(".zip"):
            inner = zipfile.ZipFile(io.BytesIO(outer.read(info.filename)))
            for i in inner.infolist():
                if not i.is_dir():
                    files[os.path.basename(i.filename)] = inner.read(i.filename)
        elif not info.is_dir():
            files[os.path.basename(info.filename)] = outer.read(info.filename)
    return files


def rows_of(files, name):
    raw = files.get(name)
    if raw is None:
        return []
    text = raw.decode("utf-8-sig", errors="replace")
    return list(csv.DictReader(io.StringIO(text)))


def norm(value):
    s = unicodedata.normalize("NFKD", value or "").lower()
    s = re.sub(r"[\u0640\u064b-\u0652]", "", s)
    for a, b in (("أ", "ا"), ("إ", "ا"), ("آ", "ا"), ("ى", "ي"), ("ة", "ه"), ("ؤ", "و"), ("ئ", "ي")):
        s = s.replace(a, b)
    s = re.sub(r"[^a-z0-9\u0600-\u06ff ]+", " ", s)
    return re.sub(r"\s+", " ", s).strip()


def haversine(lat1, lon1, lat2, lon2):
    r = 6371000.0
    p = math.pi / 180
    dlat = (lat2 - lat1) * p
    dlon = (lon2 - lon1) * p
    x = math.sin(dlat / 2) ** 2 + math.cos(lat1 * p) * math.cos(lat2 * p) * math.sin(dlon / 2) ** 2
    return 2 * r * math.asin(math.sqrt(x))


def gtfs_index(files):
    """Endpoint stops of the feed: the stop a trip starts at and the stop it ends at, with the routes that end there."""
    trips = {r["trip_id"]: r["route_id"] for r in rows_of(files, "trips.txt")}
    first, last = {}, {}
    for r in rows_of(files, "stop_times.txt"):
        try:
            seq = int(r["stop_sequence"])
        except (KeyError, ValueError):
            continue
        trip, stop = r["trip_id"], r["stop_id"]
        if trip not in first or seq < first[trip][0]:
            first[trip] = (seq, stop)
        if trip not in last or seq > last[trip][0]:
            last[trip] = (seq, stop)
    routes_at = collections.defaultdict(set)
    for trip, route in trips.items():
        if trip in first:
            routes_at[first[trip][1]].add(route)
        if trip in last:
            routes_at[last[trip][1]].add(route)
    stops = {}
    for r in rows_of(files, "stops.txt"):
        try:
            stops[r["stop_id"]] = (float(r["stop_lat"]), float(r["stop_lon"]), r["stop_name"])
        except (KeyError, ValueError):
            continue
    stop_name_ar = {}
    for r in rows_of(files, "translations.txt"):
        if r.get("table_name") == "stops" and r.get("field_name") == "stop_name" and r.get("language") == "ar":
            stop_name_ar[r.get("field_value", "")] = r.get("translation", "")
    out = []
    for sid, routes in routes_at.items():
        if sid in stops:
            lat, lon, name = stops[sid]
            out.append({"id": sid, "name": name, "nameAr": stop_name_ar.get(name, ""), "lat": lat, "lon": lon, "routes": routes})
    # Route names: the feed's Arabic translation where it publishes one, else its own long name.
    names_ar = {}
    for r in rows_of(files, "translations.txt"):
        if r.get("table_name") == "routes" and r.get("field_name") == "route_long_name" and r.get("language") == "ar":
            names_ar[r.get("field_value", "")] = r.get("translation", "")
    route_name = {}
    for r in rows_of(files, "routes.txt"):
        rid = r.get("route_id")
        long_name = (r.get("route_long_name") or "").strip()
        short_name = (r.get("route_short_name") or "").strip()
        route_name[rid] = names_ar.get(long_name) or long_name or short_name or rid
    return out, route_name


def centroid(geometry):
    rings = []
    if not geometry:
        return None
    if geometry["type"] == "Polygon":
        rings = [geometry["coordinates"][0]]
    elif geometry["type"] == "MultiPolygon":
        rings = [poly[0] for poly in geometry["coordinates"]]
    points = [c for ring in rings for c in ring]
    if not points:
        return None
    return sum(p[1] for p in points) / len(points), sum(p[0] for p in points) / len(points)


def same_place(cluster, limit_m=60.0):
    """Every stop within [limit_m] of every other: the same terminal recorded more than once."""
    for i in range(len(cluster)):
        for j in range(i + 1, len(cluster)):
            if haversine(cluster[i]["lat"], cluster[i]["lon"], cluster[j]["lat"], cluster[j]["lon"]) > limit_m:
                return False
    return True


def join_terminal(feature, ends, by_name, by_name_ar):
    """(join method, stops merged, route ids, which published name matched) — the rules in the module docstring."""
    props = feature.get("properties", {})
    centre = centroid(feature.get("geometry"))
    if centre is None:
        return "", 0, set(), ""
    lat, lon = centre
    # The feed's own name for the stop, then the feed's published Arabic translation of it: both are published
    # names, and a name match still wins over distance.
    named, lang = by_name.get(norm(props.get("name", "")), []), "en"
    if not named:
        named, lang = by_name_ar.get(norm(props.get("name_ar", "")), []), "ar"
    if len(named) == 1:
        return "name", 1, set(named[0]["routes"]), lang
    if len(named) > 1:
        if same_place(named):
            routes = set()
            for stop in named:
                routes |= stop["routes"]
            return "name_union", len(named), routes, lang
        return "", 0, set(), ""
    near = [s for s in ends if haversine(lat, lon, s["lat"], s["lon"]) <= 150.0]
    if len(near) == 1:
        return "geo150", 1, set(near[0]["routes"]), ""
    if len(near) > 1 and same_place(near):
        routes = set()
        for stop in near:
            routes |= stop["routes"]
        return "geo_union", len(near), routes, ""
    return "", 0, set(), ""


def build(cache, out_path):
    gcr_files = unzip_bytes(fetch(GCR_GTFS, cache))
    alex_files = unzip_bytes(fetch(ALEX_GTFS, cache))
    layers = [
        ("القاهرة الكبرى", "", CAIRO_TERMINALS_PAGE, CAIRO_TERMINALS, LAYER_DATE, gcr_files, GCR_FEED, "tfc_gcr"),
        ("الإسكندرية", "الإسكندرية", ALEX_TERMINALS_PAGE, ALEX_TERMINALS, LAYER_DATE, alex_files, ALEX_FEED, "tfc_alex"),
    ]
    lines = {}
    terminals = []
    counters = collections.Counter()
    for region, governorate, page, layer_url, layer_date, gtfs_files, feed_date, prefix in layers:
        ends, route_name = gtfs_index(gtfs_files)
        by_name = collections.defaultdict(list)
        by_name_ar = collections.defaultdict(list)
        for stop in ends:
            by_name[norm(stop["name"])].append(stop)
            if stop.get("nameAr"):
                by_name_ar[norm(stop["nameAr"])].append(stop)
        layer = json.loads(unzip_bytes(fetch(layer_url, cache))[[k for k in unzip_bytes(fetch(layer_url, cache)) if k.endswith(".geojson")][0]])
        for feature in layer.get("features", []):
            props = feature.get("properties", {})
            centre = centroid(feature.get("geometry"))
            if centre is None:
                counters["no_geometry"] += 1
                continue
            how, merged, route_ids, name_lang = join_terminal(feature, ends, by_name, by_name_ar)
            counters[how or "unjoined"] += 1
            for rid in route_ids:
                lines.setdefault(rid, route_name.get(rid, rid))
            terminals.append({
                "id": "%s_%s" % (prefix, props.get("gid")),
                "hub": (props.get("name_ar") or props.get("name") or "").strip(),
                "nameEn": (props.get("name") or "").strip(),
                "city": region,
                "governorate": governorate,
                "kind": "موقف",
                "lat": round(centre[0], 6),
                "lng": round(centre[1], 6),
                "join": how,
                "nameLang": name_lang,
                "stops": merged,
                "lineIds": sorted(route_ids),
                "source": page,
                "sourceLayer": layer_url,
                "sourceDocumentDate": layer_date,
                "gtfsFeedDate": feed_date,
                "licence": LICENCE,
                "readAt": READ_AT,
                "tariff": TARIFFS[region],
            })
    terminals.sort(key=lambda t: (t["city"], t["hub"]))
    doc = {
        "meta": {
            "readAt": READ_AT,
            "note": "مواقف المحافظات من طبقات Transport for Cairo المنشورة (CC BY 4.0). الإحداثي هو سنترويد شكل الموقف المنشور، مش نقطة مخترعة. عدد الخطوط هو الخطوط اللي رحلاتها بتنتهي عند الوقفة المربوطة؛ join بيقول إزاي اتربطت (name / geo150 / name_union / geo_union)، وstops عدد الوقفات المجمّعة. اللي من غير ربط مالوش عدد خطوط — مش صفر.",
            "joinRules": "الاسم يغلب المكاني؛ والمطابقة بالاسم بتحصل على اسم الوقفة في الـfeed أو على ترجمته العربية المنشورة في نفس الـfeed (nameLang بيقول أنهي واحدة طابقت)؛ المكاني 150 متر؛ التجميع بس لما كل الوقفات المرشحة جوّه 60 متر من بعض؛ وإلا مفيش ربط.",
            "coverage": "القاهرة الكبرى (القاهرة والجيزة والقليوبية) والإسكندرية. باقي المحافظات ملهاش طبقة مواقف منشورة، فمفيش صفوف بإحداثيات ليها.",
            "fares": "مفيش أجرة في الداتا: تعريفة المحافظة في حقل tariff بحالتها وصفحتها، والأرقام مش منقولة.",
            "counts": {
                "terminals": len(terminals),
                "joined": sum(1 for t in terminals if t["join"]),
                "name": sum(1 for t in terminals if t["join"] == "name"),
                "geo150": sum(1 for t in terminals if t["join"] == "geo150"),
                "name_union": sum(1 for t in terminals if t["join"] == "name_union"),
                "geo_union": sum(1 for t in terminals if t["join"] == "geo_union"),
                "unjoined": sum(1 for t in terminals if not t["join"]),
                "lines": len(lines),
            },
        },
        "lines": lines,
        "terminals": terminals,
    }
    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(doc, f, ensure_ascii=False, indent=1, sort_keys=False)
        f.write("\n")
    print(json.dumps(doc["meta"]["counts"], ensure_ascii=False))
    print("wrote", out_path, os.path.getsize(out_path), "bytes")
    return doc


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--cache", default=os.path.join(os.path.expanduser("~"), ".cache", "rafeeq-terminals"))
    ap.add_argument("--out", default="app/src/main/assets/data/terminals.json")
    args = ap.parse_args()
    build(args.cache, args.out)
