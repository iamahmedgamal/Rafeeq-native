#!/usr/bin/env python3
"""Find a node in a uiautomator dump by text or content description.

Prints "x y" for the centre of the first node whose text or content-desc contains any of the
given needles, in the order the needles are given, or nothing when none matches. Matching is by
text and description rather than by coordinates, so a layout change cannot silently point a tap
at the wrong control.
"""
import re
import sys
import xml.etree.ElementTree as ET

path, needles = sys.argv[1], sys.argv[2:]
try:
    root = ET.parse(path).getroot()
except Exception:
    sys.exit(0)

nodes = list(root.iter('node'))
for needle in needles:
    for node in nodes:
        hay = (node.get('text') or '') + ' ' + (node.get('content-desc') or '')
        if needle and needle in hay:
            m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', node.get('bounds') or '')
            if m:
                x1, y1, x2, y2 = map(int, m.groups())
                print((x1 + x2) // 2, (y1 + y2) // 2)
                sys.exit(0)
