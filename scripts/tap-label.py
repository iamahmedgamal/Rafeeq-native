#!/usr/bin/env python3
"""Print the centre of the first node whose text matches one of the labels: "x y".

Used to get past the app's own first-run sheet. It taps nothing itself; the caller does, so a label
that is not on the screen prints nothing rather than tapping at 0,0.
"""
import re
import sys
import xml.etree.ElementTree as ET

path, needles = sys.argv[1], sys.argv[2:]
try:
    root = ET.parse(path).getroot()
except Exception:
    sys.exit(0)

parent = {child: node for node in root.iter('node') for child in node}


def centre(node):
    cur = node
    while cur is not None:
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', cur.get('bounds') or '')
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            if x2 - x1 > 8 and y2 - y1 > 8:
                return (x1 + x2) // 2, (y1 + y2) // 2
        cur = parent.get(cur)
    return None


for node in root.iter('node'):
    hay = (node.get('text') or '') + ' ' + (node.get('content-desc') or '')
    if any(n and n in hay for n in needles):
        c = centre(node)
        if c:
            print(c[0], c[1])
            break
