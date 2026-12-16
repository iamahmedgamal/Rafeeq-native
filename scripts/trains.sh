#!/usr/bin/env bash
# The trains result screen, walked to its bottom in steps, with a hierarchy at every step.
#
# The sweep's frame after one scroll showed the «في جدول اليوم بس — 20 قطار» header with nothing under it and
# 411px of background down to the tab bar. Either the 20 rows do not render, or that frame was just not scrolled
# far enough — and guessing is not evidence. This run stops after every scroll and counts the train rows the
# hierarchy actually carries.
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app
mkdir -p "$OUT"
log() { echo "[trains] $*"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
shot() { adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; }
tap() { local xy; xy=$(python3 scripts/tap-label.py /tmp/ui.xml "$@" 2>/dev/null || true); [ -n "${xy:-}" ] || return 1; set -- $xy; adb shell input tap "$1" "$2"; }
rows() { python3 - /tmp/ui.xml <<'PY'
import re, sys, xml.etree.ElementTree as ET
try: t = ET.parse(sys.argv[1])
except Exception: print("0 rows"); raise SystemExit
n = 0; samples = []; tail = []
for node in t.iter('node'):
    lab = (node.get('text') or node.get('content-desc') or '').strip()
    if not lab: continue
    b = [int(x) for x in re.findall(r'\d+', node.get('bounds'))]
    if re.match(r'^قطار \d+$', lab):
        n += 1; samples.append(lab)
    tail.append((b[1], lab))
tail.sort()
print(f"{n} train rows {samples[:6]}")
print("   bottom-most: " + " | ".join(l for _, l in tail[-6:]))
PY
}

adb wait-for-device
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1
sleep 8
dump
for want in "تخطى دلوقتي" "يلا نبدأ"; do
  if grep -qF "$want" /tmp/ui.xml 2>/dev/null; then tap "$want" && sleep 3 && dump; fi
done
adb shell input tap 585 2291; sleep 3; dump
if tap "القطارات"; then sleep 4; else log "no القطارات chip"; fi
dump
adb shell input swipe 585 1700 585 800 300; sleep 2; dump
if tap "اعرض" "ابحث" "دوّر" "شوف"; then sleep 7; else log "no search button"; fi

for i in 1 2 3 4 5 6 7 8; do
  dump
  cp /tmp/ui.xml "$OUT/trains-$i-hierarchy.xml" 2>/dev/null || true
  shot "trains-$i"
  log "step $i: $(rows)"
  adb shell input swipe 585 1800 585 700 300; sleep 2
done
log "done"
