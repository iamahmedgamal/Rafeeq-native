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
    """The centre of the first box in this node's ancestry that is big enough to tap.

    Two passes, and the order matters. The first takes the nearest ancestor whose box is a real
    target. The second accepts any box at all, however small, because a tap that lands on a 6px
    label still lands on the card behind it - and returning nothing is what made «اسأل مجرب» visible
    in the tree and untappable in run 51562681084, where the label and every ancestor up to the
    root measured under the 8px threshold the first pass insists on.
    """
    cur = node
    while cur is not None:
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', cur.get('bounds') or '')
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            if x2 - x1 > 8 and y2 - y1 > 8:
                return (x1 + x2) // 2, (y1 + y2) // 2
        cur = parent.get(cur)
    cur = node
    while cur is not None:
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', cur.get('bounds') or '')
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            if x2 > x1 and y2 > y1:
                return (x1 + x2) // 2, (y1 + y2) // 2
        cur = parent.get(cur)
    return None


def clickable_target(node):
    """The node a finger should land on: the nearest clickable ancestor, or the node itself.

    A label inside a card is not the card. Tapping the label's own centre usually still works, but
    it fails the moment the label sits in a card whose clickable region starts elsewhere, or when
    two screens are stacked and the label's coordinates belong to the one underneath - which is what
    happened to 83-dark4-vault in run 51558202123: the scroll found «الخزنة», the tap landed, and the
    run went on to probe the vault screen while the app was still on home.

    Walking up to the clickable ancestor is what a person does when they tap a card: they hit the
    card, not the word in it.
    """
    cur = node
    while cur is not None:
        if (cur.get('clickable') or '') == 'true':
            return cur
        cur = parent.get(cur)
    return node


matches = []
for node in root.iter('node'):
    hay = (node.get('text') or '') + ' ' + (node.get('content-desc') or '')
    if any(n and n in hay for n in needles):
        matches.append(node)

# A clickable target wins over a bare label: the first match that resolves to a clickable ancestor is
# the one worth tapping, even if a plain label appeared earlier in the tree.
for node in matches:
    target = clickable_target(node)
    if (target.get('clickable') or '') == 'true':
        c = centre(target)
        if c:
            print(c[0], c[1])
            sys.exit(0)

for node in matches:
    c = centre(node)
    if c:
        print(c[0], c[1])
        break
