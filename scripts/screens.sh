#!/usr/bin/env bash
# One question: is the «بدّل منتجك» tile on the home, and where? The sweep's home frames only ever showed
# the first row of the sections grid, so the tile was never in a picture.
#   60-home-grid-1  home at rest
#   60-home-grid-2  one swipe down the sections grid
#   60-home-grid-3  one more swipe: the last rows
#   61-products     the screen the tile opens
# Every tile's text and bounds is written to report.txt at each step, so the answer is a list, not a look.
set -uo pipefail

OUT=${OUT:-shots}
PKG=${PKG:-eg.rafeeq.app}
mkdir -p "$OUT"
REPORT="$OUT/report.txt"
: > "$REPORT"
log() { echo "[tiles] $*" | tee -a "$REPORT"; }

W=$(adb shell wm size | tr -d '\r' | sed -n 's/.*Override size: \([0-9]*\)x.*/\1/p')
H=$(adb shell wm size | tr -d '\r' | sed -n 's/.*Override size: [0-9]*x\([0-9]*\).*/\1/p')
[ -z "${W:-}" ] && W=1080
[ -z "${H:-}" ] && H=2400
log "display ${W}x${H}"

dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
shot() { adb shell screencap -p /sdcard/s.png && adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null; }
has() { grep -qF -- "$1" /tmp/ui.xml 2>/dev/null; }
tap_label() {
  dump
  local xy
  xy=$(python3 scripts/tap-label.py /tmp/ui.xml "$@" || true)
  [ -z "${xy:-}" ] && return 1
  set -- $xy
  adb shell input tap "$1" "$2"
  sleep 1.5
  return 0
}
tiles() {
  python3 - "$1" <<'PY' | tee -a "$REPORT"
import re, sys, xml.etree.ElementTree as ET
root = ET.parse('/tmp/ui.xml').getroot()
def b(n):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    return tuple(map(int, m.groups())) if m else None
known = ('خلّص ورقك','صلاتك ومصحفك','أروح إزاي','اسأل مجرب','المصروفات','الخزنة','بدّل منتجك','بدل منتجك',
         'فاتورتك','مدارس ولادك','دليل المكاتب','أهدافك','بطاقة اليوم','الأقسام الرئيسية','اضغط مطولًا للترتيب')
seen = []
for n in root.iter('node'):
    hay = ((n.get('text') or '') + ' ' + (n.get('content-desc') or '')).strip()
    if not hay or len(hay) > 40: continue
    if any(k in hay for k in known):
        seen.append(f"{hay!r} {list(b(n)) if b(n) else None}")
print(f"{sys.argv[1]}: " + " | ".join(seen) if seen else f"{sys.argv[1]}: nothing recognised")
PY
}

adb wait-for-device
adb shell cmd uimode night yes >/dev/null 2>&1
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 9

dump
for want in "تخطى دلوقتي" "يلا نبدأ"; do
  if has "$want"; then
    if tap_label "$want"; then log "dismissed the permissions sheet with «$want»"; sleep 1; fi
  fi
done

dump
shot 60-home-grid-1
cp /tmp/ui.xml "$OUT/60-home-grid-1.xml" 2>/dev/null || true
tiles "60-home-grid-1"

adb shell input swipe 585 $((H * 7 / 10)) 585 $((H * 42 / 100)) 350
sleep 2
dump
shot 60-home-grid-2
cp /tmp/ui.xml "$OUT/60-home-grid-2.xml" 2>/dev/null || true
tiles "60-home-grid-2"

adb shell input swipe 585 $((H * 7 / 10)) 585 $((H * 42 / 100)) 350
sleep 2
dump
shot 60-home-grid-3
cp /tmp/ui.xml "$OUT/60-home-grid-3.xml" 2>/dev/null || true
tiles "60-home-grid-3"

# ---- open it ----
if tap_label "بدّل منتجك" "بدل منتجك"; then
  sleep 3
  dump
  shot 61-products
  cp /tmp/ui.xml "$OUT/61-products.xml" 2>/dev/null || true
  tiles "61-products"
  python3 - <<'PY' | tee -a "$REPORT"
import xml.etree.ElementTree as ET
root = ET.parse('/tmp/ui.xml').getroot()
texts = [((n.get('text') or '')).strip() for n in root.iter('node')]
texts = [t for t in texts if t]
print("products screen first texts:", texts[:12])
PY
else
  log "SKIPPED 61-products (the tile could not be tapped)"
fi

log "done"
exit 0
