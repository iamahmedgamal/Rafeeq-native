#!/usr/bin/env python3
"""List tap candidates for a label in a uiautomator dump.

Every node whose text or content description contains one of the needles is printed as
"x y area", biggest area first, and nodes with no area or outside the display are dropped. The
caller taps them in that order and checks that the screen actually changed before it believes the
tap landed: a label can match a node that is scrolled away, zero-sized, or a duplicate of the real
control, and tapping that node leaves the app on the screen it was already showing.
"""
import re
import sys
import xml.etree.ElementTree as ET

path, needles = sys.argv[1], sys.argv[2:]
try:
    root = ET.parse(path).getroot()
except Exception:
    sys.exit(0)

screen = root.find('node')
W = H = 0
m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', (screen.get('bounds') if screen is not None else '') or '')
if m:
    W, H = int(m.group(3)), int(m.group(4))

# A label is usually a TextView inside the clickable control that owns it, and the label's own centre
# can sit off that control. Tapping the nearest clickable ancestor is tapping the control itself.
parent = {child: node for node in root.iter('node') for child in node}


def clickable_centre(node):
    cur = node
    while cur is not None:
        if cur.get('clickable') == 'true':
            m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', cur.get('bounds') or '')
            if m:
                x1, y1, x2, y2 = map(int, m.groups())
                if x2 > x1 and y2 > y1:
                    return ((x2 - x1) * (y2 - y1), (x1 + x2) // 2, (y1 + y2) // 2)
        cur = parent.get(cur)
    return None


out = []
for node in root.iter('node'):
    hay = (node.get('text') or '') + ' ' + (node.get('content-desc') or '')
    if not any(n and n in hay for n in needles):
        continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', node.get('bounds') or '')
    if not m:
        continue
    x1, y1, x2, y2 = map(int, m.groups())
    if x2 - x1 < 8 or y2 - y1 < 8:
        continue
    if W and (x1 >= W or y1 >= H or x2 <= 0 or y2 <= 0):
        continue
    # The system navigation bar is not part of the app: a tap down there is Home or Recents, and the
    # walk then photographs the launcher while reporting the screen it thought it opened. A tab's
    # clickable parent can reach under that bar, so the label's own centre is offered as well and only
    # points clear of the bar are kept.
    area = (x2 - x1) * (y2 - y1)
    points = [clickable_centre(node) or (area, (x1 + x2) // 2, (y1 + y2) // 2), (area, (x1 + x2) // 2, (y1 + y2) // 2)]
    kept = [pt for pt in points if not H or pt[2] <= H - 120]
    if not kept:
        continue
    out.append(kept[0])

seen = set()
for area, x, y in sorted(out, reverse=True):
    if (x, y) in seen:
        continue
    seen.add((x, y))
    print(x, y, area)
