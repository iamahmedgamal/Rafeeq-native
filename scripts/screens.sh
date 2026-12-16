#!/usr/bin/env bash
# One question: on this build, does a CITY pick reach the company's own stations inside the city and come
# back with real trips? Cairo → Alexandria on the Super Jet board, then the trips list and the live seats.
# Proof is the trip, the seats and the price on screen, plus the RafeeqLive lines that name the station
# pairs the board actually asked for.
#   50-bus-board-top      the board as it opens
#   51-bus-board-filled   both cities picked, button visible
#   52-bus-trips          what came back
#   53-bus-seats          the live seat board
set -uo pipefail

OUT=${OUT:-shots}
PKG=${PKG:-eg.rafeeq.app}
mkdir -p "$OUT"
REPORT="$OUT/report.txt"
: > "$REPORT"
log() { echo "[bus] $*" | tee -a "$REPORT"; }

W=$(adb shell wm size | tr -d '\r' | sed -n 's/.*Override size: \([0-9]*\)x.*/\1/p')
H=$(adb shell wm size | tr -d '\r' | sed -n 's/.*Override size: [0-9]*x\([0-9]*\).*/\1/p')
[ -z "${W:-}" ] && W=1080
[ -z "${H:-}" ] && H=2400
log "display ${W}x${H}"

dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
shot() { adb shell screencap -p /sdcard/s.png && adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null; }
has() { grep -qF -- "$1" /tmp/ui.xml 2>/dev/null; }
tap_frac() {
  local x y
  x=$(awk -v w="$W" -v f="$1" 'BEGIN{printf "%d", w*f}')
  y=$(awk -v h="$H" -v f="$2" 'BEGIN{printf "%d", h*f}')
  adb shell input tap "$x" "$y"
  sleep 1.2
}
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
# A lane opens behind its own one-line intro sheet («فهمت»). It is not the screen: close it and look again.
dismiss_intro() {
  local i
  for i in 1 2 3; do
    dump
    if has "فهمت"; then
      if tap_label "فهمت"; then log "dismissed the lane intro with «فهمت»"; sleep 1; continue; fi
    fi
    return 0
  done
}

adb wait-for-device
adb logcat -c >/dev/null 2>&1 || true
adb shell cmd uimode night yes >/dev/null 2>&1
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 9

dump
for want in "تخطى دلوقتي" "يلا نبدأ"; do
  if has "$want"; then
    if tap_label "$want"; then log "dismissed the permissions sheet with «$want»"; sleep 1; fi
  fi
done

# ---- مواصلات, then the bus board: it is the screen that carries «سوبر جيت والشركات» ----
tap_frac 0.50 0.905
board=0
for i in 1 2 3 4; do
  dismiss_intro
  dump
  if has "سوبر جيت والشركات"; then board=1; break; fi
  log "board attempt $i: «سوبر جيت والشركات» not on screen yet"
  tap_label "سوبر جيت" || adb shell input swipe 585 $((H * 7 / 10)) 585 $((H * 45 / 100)) 300
  sleep 3
done
if [ "$board" != 1 ]; then
  log "SKIPPED everything (the bus board never came up)"
  cp /tmp/ui.xml "$OUT/board-unverified.xml" 2>/dev/null || true
  log "done"; exit 0
fi

dump
shot 50-bus-board-top
cp /tmp/ui.xml "$OUT/50-bus-board-top.xml" 2>/dev/null || true
python3 - <<'PY' | tee -a "$REPORT"
import re, xml.etree.ElementTree as ET
root = ET.parse('/tmp/ui.xml').getroot()
def b(n):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    return tuple(map(int, m.groups())) if m else None
for n in root.iter('node'):
    hay = ((n.get('text') or '') + ' ' + (n.get('content-desc') or '')).strip()
    if len(hay) > 44: continue
    if any(k in hay for k in ('سوبر جيت والشركات', 'كل الشركات', 'تغيير الشركة', 'من', 'إلى', 'اختار محطة', 'اعرض الرحلات', 'يوم السفر')):
        print(f"board: {hay!r} bounds={list(b(n)) if b(n) else None}")
PY

# ---- the two picks: a city, typed in Latin so adb can send it; the list matches nameEn too ----
pick() {
  local ascii=$1 arabic=$2 tag=$3
  if ! has "سوبر جيت والشركات"; then log "pick $tag: the bus board is not on screen"; return 1; fi
  if ! tap_label "اختار محطة" "اختر محطة"; then
    log "SKIPPED pick $tag (no station field in view)"
    return 1
  fi
  sleep 1
  if tap_label "اكتب اسم المحطة أو المدينة"; then
    adb shell input text "$ascii"
    sleep 3
    dump
  fi
  if tap_label "$arabic"; then
    sleep 2
    log "pick $tag = $arabic"
    return 0
  fi
  log "no $arabic in the $tag picker; hierarchy kept"
  cp /tmp/ui.xml "$OUT/pick-$tag-unverified.xml" 2>/dev/null || true
  return 1
}

pick cairo القاهرة from
dump; cp /tmp/ui.xml "$OUT/51-after-from.xml" 2>/dev/null || true
pick alex الإسكندرية to

dump
shot 51-bus-board-filled
cp /tmp/ui.xml "$OUT/51-bus-board-filled.xml" 2>/dev/null || true

# ---- show the trips ----
found=""
for i in 1 2 3 4; do
  dump
  if has "اعرض الرحلات"; then found=yes; break; fi
  adb shell input swipe 585 $((H * 7 / 10)) 585 $((H * 4 / 10)) 300
  sleep 2
done
if [ -n "$found" ]; then
  if tap_label "اعرض الرحلات"; then
    sleep 20
    shot 52-bus-trips
    dump; cp /tmp/ui.xml "$OUT/52-bus-trips.xml" 2>/dev/null || true
    python3 - <<'PY' | tee -a "$REPORT"
import re, xml.etree.ElementTree as ET
root = ET.parse('/tmp/ui.xml').getroot()
texts = [((n.get('text') or '')).strip() for n in root.iter('node')]
texts = [t for t in texts if t]
hits = [t for t in texts if ('ج.م' in t or 'جنيه' in t or 'مقعد' in t or 'رحلة' in t or re.search(r'\d{1,2}:\d{2}', t))]
print("trips on screen:", hits[:25] if hits else "none")
PY
    adb shell input swipe 585 $((H * 7 / 10)) 585 $((H * 4 / 10)) 300
    sleep 3
    shot 53-bus-seats
    dump; cp /tmp/ui.xml "$OUT/53-bus-seats.xml" 2>/dev/null || true
    python3 - <<'PY' | tee -a "$REPORT"
import re, xml.etree.ElementTree as ET
root = ET.parse('/tmp/ui.xml').getroot()
texts = [((n.get('text') or '')).strip() for n in root.iter('node')]
texts = [t for t in texts if t]
hits = [t for t in texts if ('مقعد' in t or 'متاح' in t or 'ج.م' in t or re.search(r'\d{1,2}:\d{2}', t))]
print("seats on screen:", hits[:25] if hits else "none")
PY
  else
    log "SKIPPED 52-bus-trips (no اعرض الرحلات button)"
  fi
else
  log "SKIPPED 52-bus-trips (اعرض الرحلات never came into view)"
fi

adb logcat -d -s RafeeqLive:* > "$OUT/live-seats-log.txt" 2>&1 || true
log "RafeeqLive lines: $(wc -l < "$OUT/live-seats-log.txt" | tr -d ' ')"
log "done"
exit 0
