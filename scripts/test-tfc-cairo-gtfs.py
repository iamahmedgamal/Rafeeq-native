#!/usr/bin/env python3
"""Offline source graph integrity tests; optional upstream zip tests exact reproducibility."""
import hashlib
import json
import pathlib
import subprocess
import sys
import tempfile

root = pathlib.Path(__file__).resolve().parents[1]
asset = root / 'app/src/main/assets/data/cairo-tfc-journey-v2.json'
data = json.loads(asset.read_text(encoding='utf-8'))
assert data['sha256'] == '1eef1896b5ace62d7cb81a02f4aa3cedcc31404ae025c9e87151de2d53437589'
assert data['version'] == '2.1' and data['license'] == 'CC-BY-4.0'
assert (data['validFrom'], data['validUntil']) == ('2026-12-13', '2028-12-31')
stops = {s['id']: s for s in data['stops']}
patterns = data['patterns']
assert len(stops) == len(data['stops']) == 2936
assert len({p['routeId'] for p in patterns}) == 984
assert len({p['id'] for p in patterns}) == len(patterns) == 1733
assert len({(p['routeId'], p['direction'], p['serviceId'], tuple(p['stopIds'])) for p in patterns}) == len(patterns)
assert all(s['ar'] and s['en'] and 29 < s['lat'] < 32 and 29 < s['lon'] < 33 for s in stops.values())
for p in patterns:
    assert len(p['stopIds']) >= 2 and all(s in stops for s in p['stopIds'])
    assert p['ar'] and p['en'] and p['weekdayMask'] in (79, 127)
    assert p['fareEgp'] is None or (p['agency'] in ('CTA','CTA_GRN') and p['fareEgp'] > 0)
    assert 'firstDepartureMinutes' not in p and 'lastDepartureMinutes' not in p
    if 'durationMinutes' in p:
        d = p['durationMinutes']
        assert p['timingKind'] == 'sample_template' and d[0] == 0 and len(d) == len(p['stopIds'])
        assert all(a <= b for a,b in zip(d,d[1:]))
assert sum(p['fareEgp'] is not None for p in patterns) == 466
assert sum(p['weekdayMask'] == 79 for p in patterns) == 6
assert sum('durationMinutes' in p for p in patterns) == 1733
if len(sys.argv) > 1:
    with tempfile.TemporaryDirectory() as tmp:
        out = pathlib.Path(tmp) / 'generated.json'
        subprocess.run([sys.executable, str(root/'scripts/import-tfc-cairo-gtfs.py'),sys.argv[1],str(out)],check=True)
        assert out.read_bytes() == asset.read_bytes()
print('PASS: offline route integrity, licence, no forbidden fares, sample timing and exact source regeneration' if len(sys.argv)>1 else 'PASS: offline route integrity and policy')
print('asset SHA256',hashlib.sha256(asset.read_bytes()).hexdigest())
