#!/usr/bin/env python3
"""Reproducibly transform the verified, CC-BY 4.0 Cairo GTFS v2.1 to an offline route graph."""
import argparse
import collections
import csv
import hashlib
import io
import json
import pathlib
import zipfile
from decimal import Decimal

SOURCE = 'https://data.transportforcairo.com/data/cairo/gtfs-for-public-road-transport/'
DOWNLOAD = 'https://data.transportforcairo.com/catalog/cairo/gtfs-for-public-road-transport/gtfs_gcr_bronze.zip'
SHA256 = '1eef1896b5ace62d7cb81a02f4aa3cedcc31404ae025c9e87151de2d53437589'
DAYS = ('monday', 'tuesday', 'wednesday', 'thursday', 'friday', 'saturday', 'sunday')


def convert(path):
    if hashlib.sha256(path.read_bytes()).hexdigest() != SHA256:
        raise ValueError('Upstream archive changed; independently verify source, date, licence and counts before accepting')
    with zipfile.ZipFile(path) as archive:
        def rows(name):
            return list(csv.DictReader(io.TextIOWrapper(archive.open(name + '.txt'), encoding='utf-8-sig')))
        translations = {}
        for row in rows('translations'):
            if row['language'] == 'ar':
                key = (row['table_name'], row['field_name'], row['record_id'], row['field_value'])
                if key in translations and translations[key] != row['translation']:
                    raise ValueError('conflicting source translations: ' + str(key))
                translations[key] = row['translation']
        def ar(table, field, record, value):
            return translations.get((table, field, record, ''), '') or translations.get((table, field, '', value), '')
        stops = []
        for row in rows('stops'):
            lat, lon = float(row['stop_lat']), float(row['stop_lon'])
            assert 29 < lat < 32 and 29 < lon < 33
            name = ar('stops', 'stop_name', row['stop_id'], row['stop_name'])
            assert name
            stops.append(dict(id=row['stop_id'], ar=name, en=row['stop_name'], lat=lat, lon=lon))
        stops_by_id = {r['id']: r for r in stops}
        assert len(stops_by_id) == len(stops) == 2936
        routes = {r['route_id']: r for r in rows('routes')}
        calendar = {r['service_id']: r for r in rows('calendar')}
        fare_attrs = {r['fare_id']: r for r in rows('fare_attributes')}
        fares = {}
        for row in rows('fare_rules'):
            a = fare_attrs[row['fare_id']]
            assert a['currency_type'] == 'EGP'
            assert row['route_id'] not in fares
            fares[row['route_id']] = Decimal(a['price'])
        times = collections.defaultdict(list)
        for row in rows('stop_times'):
            times[row['trip_id']].append((int(row['stop_sequence']), row['stop_id'], row['arrival_time'], row['departure_time']))
        grouped = collections.defaultdict(list)
        trips = rows('trips')
        assert len({r['trip_id'] for r in trips}) == len(trips) == 6932
        for trip in trips:
            ordered = sorted(times[trip['trip_id']])
            assert len(ordered) >= 2 and len({r[0] for r in ordered}) == len(ordered)
            ids = tuple(r[1] for r in ordered)
            assert all(s in stops_by_id for s in ids)
            grouped[(trip['route_id'], trip['direction_id'], trip['service_id'], ids)].append(trip['trip_id'])
        patterns = []
        for (route_id, direction, service, ids), trip_ids in sorted(grouped.items()):
            route = routes[route_id]
            agency = route['agency_id']
            arabic = ar('routes', 'route_long_name', route_id, route['route_long_name'])
            # If no publisher translation, derive an Arabic label ONLY from the actual sourced endpoint stop names.
            derived = not arabic
            arabic = arabic or f"{stops_by_id[ids[0]]['ar']} - {stops_by_id[ids[-1]]['ar']}"
            # App policy: no imported fare for microbus/other paratransit. No exact departure claims from frequency templates.
            fare = float(fares[route_id]) if route_id in fares and agency in ('CTA', 'CTA_GRN') else None
            mask = sum(1 << i for i, day in enumerate(DAYS) if calendar[service][day] == '1')
            pattern = dict(id=min(trip_ids), routeId=route_id, agency=agency, direction=direction,
                                 ar=arabic, arFromEndpoints=derived, en=route['route_long_name'],
                                 shortName=route['route_short_name'], serviceId=service, stopIds=list(ids),
                                 weekdayMask=mask, fareEgp=fare)
            # A single observed/modelled GTFS template, not a timetable. No waits, exact departures or averaging.
            def seconds(hms):
                h, m, sec = map(int, hms.split(':'))
                return h * 3600 + m * 60 + sec
            for tid in sorted(trip_ids):
                try:
                    selected = sorted(times[tid])
                    t0 = seconds(selected[0][3])
                    offsets = [0] + [seconds(r[2]) - t0 for r in selected[1:]]
                    if all(a <= b for a, b in zip(offsets, offsets[1:])):
                        pattern.update(timingKind='sample_template', timingTripId=tid, durationMinutes=[round(t/60, 3) for t in offsets])
                        break
                except (ValueError, IndexError):
                    continue
            patterns.append(pattern)
        assert len(routes) == 984 and len(patterns) == 1733 and len(fares) == 533
        assert len({p['id'] for p in patterns}) == len(patterns)
        assert set(p['routeId'] for p in patterns) == set(routes)
        info = rows('feed_info')[0]
        assert info['feed_version'] == '2.1'
        def iso(s): return f'{s[:4]}-{s[4:6]}-{s[6:]}'
        return dict(sourceUrl=SOURCE, downloadUrl=DOWNLOAD, sha256=SHA256,
                    publisher='Transport for Cairo (TfC)', license='CC-BY-4.0',
                    licenseUrl='https://creativecommons.org/licenses/by/4.0/', version=info['feed_version'],
                    readAt='2026-12-25', validFrom=iso(info['feed_start_date']), validUntil=iso(info['feed_end_date']),
                    attribution='Transport for Cairo (TfC), Cairo GTFS for Public Road-Transport, adapted by Rafeeq (ordered stop patterns).',
                    weekdayMaskConvention='Monday bit 0 through Sunday bit 6',
                    stops=sorted(stops,key=lambda r:r['id']), patterns=patterns)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('input', type=pathlib.Path)
    parser.add_argument('output', type=pathlib.Path)
    args = parser.parse_args()
    result = convert(args.input)
    args.output.write_text(json.dumps(result, ensure_ascii=False, separators=(',', ':'))+'\n', encoding='utf-8')
    print('stops', len(result['stops']), 'patterns', len(result['patterns']), 'routes', len({p['routeId'] for p in result['patterns']}))

if __name__ == '__main__':
    main()
