#!/usr/bin/env bash
# Can a city pick on the Super Jet board reach the operator's own stations and come back with real trips?
# This run does not type: it opens each picker, writes down what the picker actually offers, and taps the
# Cairo / Alexandria entry if one is there. If the picker only offers stations, that is the finding.
#   50-bus-board-top / 51-from-picker / 52-to-picker / 53-bus-trips / 54-bus-seats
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
  adb shell input tap "$x" "$y"; sleep 1.2
}
tap_label() {
  dump
  local xy
  xy=$(python3 scripts/tap-label.py /tmp/ui.xml "$@" || true)
  [ -z "${xy:-}" ] && return 1
  set -- $xy
  adb shell input tap "$1" "$2"; sleep 1.5
  return 0
}
dismiss_intro() {
  local i
  for i in 1 2 3; do
    dump
    if has "فهمت"; then if tap_label "فهمت"; then log "dismissed the lane intro"; sleep 1; continue; fi; fi
    return 0
  done
}
# every text node inside the opened picker, so the offer is a list and not a guess
offer() {
  python3 - "$1" <<'PY' | tee -a "$REPORT"
import re, sys, xml.etree.ElementTree as ET
root = ET.parse('/tmp/ui.xml').getroot()
def b(n):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    return tuple(map(int, m.groups())) if m else None
rows = []
for n in root.iter('node'):
    hay = ((n.get('text') or '') + ' ' + (n.get('content-desc') or '')).strip()
    if not hay or len(hay) > 60: continue
    bb = b(n)
    if not bb: continue
    if bb[1] < 900: continue          # below the section chips
    rows.append((bb[1], hay))
rows.sort()
print(f"{sys.argv[1]} offers: " + " | ".join(f"{h!r}" for _, h in rows[:30]) if rows else f"{sys.argv[1]}: nothing")
PY
}

adb wait-for-device
adb logcat -c >/dev/null 2>&1 || true
adb shell cmd uimode night yes >/dev/null 2>&1
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 9
dump
for want in "تخطى دلوقتي" "يلا نبدأ"; do if has "$want"; then tap_label "$want" && sleep 1; fi; done

tap_frac 0.50 0.905
board=0
for i in 1 2 3; do
  dismiss_intro; dump
  if has "سوبر جيت والشركات"; then board=1; break; fi
  tap_label "سوبر جيت" || adb shell input swipe 585 $((H * 7 / 10)) 585 $((H * 45 / 100)) 300
  sleep 3
done
if [ "$board" != 1 ]; then log "SKIPPED everything (the bus board never came up)"; log done; exit 0; fi
dump; shot 50-bus-board-top; cp /tmp/ui.xml "$OUT/50-bus-board-top.xml" 2>/dev/null || true

# ---- from: open the picker, write down the offer, tap Cairo if it is there ----
if tap_label "اختار محطة" "اختر محطة"; then
  sleep 1; dump; shot 51-from-picker; cp /tmp/ui.xml "$OUT/51-from-picker.xml" 2>/dev/null || true
  offer 51-from-picker
  if tap_label "القاهرة" "القاهره"; then sleep 2; log "picked القاهرة for من"; else log "no Cairo entry in the من picker"; fi
else
  log "SKIPPED from picker (no station field)"
fi
dump; cp /tmp/ui.xml "$OUT/51-after-from.xml" 2>/dev/null || true

# ---- to: same ----
if tap_label "اختار محطة" "اختر محطة"; then
  sleep 1; dump; shot 52-to-picker; cp /tmp/ui.xml "$OUT/52-to-picker.xml" 2>/dev/null || true
  offer 52-to-picker
  if tap_label "الإسكندرية" "الاسكندرية"; then sleep 2; log "picked الإسكندرية for إلى"; else log "no Alexandria entry in the إلى picker"; fi
else
  log "SKIPPED to picker (no station field)"
fi
dump; shot 53-bus-board-filled; cp /tmp/ui.xml "$OUT/53-bus-board-filled.xml" 2>/dev/null || true

# ---- the trips ----
found=""
for i in 1 2 3 4; do
  dump
  if has "اعرض الرحلات"; then found=yes; break; fi
  adb shell input swipe 585 $((H * 7 / 10)) 585 $((H * 4 / 10)) 300; sleep 2
done
if [ -n "$found" ]; then
  if tap_label "اعرض الرحلات"; then
    sleep 20
    shot 53-bus-trips; dump; cp /tmp/ui.xml "$OUT/53-bus-trips.xml" 2>/dev/null || true
    offer 53-bus-trips
    adb shell input swipe 585 $((H * 7 / 10)) 585 $((H * 4 / 10)) 300; sleep 3
    shot 54-bus-seats; dump; cp /tmp/ui.xml "$OUT/54-bus-seats.xml" 2>/dev/null || true
    offer 54-bus-seats
  else
    log "SKIPPED trips (no اعرض الرحلات button)"
  fi
else
  log "SKIPPED trips (اعرض الرحلات never came into view)"
fi

adb logcat -d -s RafeeqLive:* > "$OUT/live-seats-log.txt" 2>&1 || true
log "RafeeqLive lines: $(wc -l < "$OUT/live-seats-log.txt" | tr -d ' ')"
log done
exit 0
