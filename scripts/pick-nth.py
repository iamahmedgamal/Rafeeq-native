#!/usr/bin/env python3
"""Print the tap point of the n-th list row in the open dropdown, as "x y".

The price panel's origin picker opens a popup whose rows are text nodes; this picks the n-th of them so a run can
walk several origins in a row (main, 20 Dec: measure the panel's memory over several chunks, not one). Rows above
[min-y] are skipped so the field's own label is never the thing that gets tapped.
"""
import re
import sys
import xml.etree.ElementTree as ET

xml, n = sys.argv[1], int(sys.argv[2])
floor = int(sys.argv[3]) if len(sys.argv) > 3 else 0
rows = []
for node in ET.parse(xml).getroot().iter("node"):
    text = (node.get("text") or "").strip()
    if not text:
        continue
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds") or "")
    if not m:
        continue
    x1, y1, x2, y2 = map(int, m.groups())
    if y1 < floor:
        continue
    rows.append((y1, x1, x2, y2, text))
rows.sort()
if len(rows) < n:
    raise SystemExit(0)
y1, x1, x2, y2, _ = rows[n - 1]
print((x1 + x2) // 2, (y1 + y2) // 2)
