#!/usr/bin/env bash
# What does the «من» picker really hold on this build? Not what fits on one screen: the whole hierarchy.
#   60-board-full     the board with every text node it holds (an amber «قائمة محطات … ما اتحمّلتش» line would be here)
#   61-from-picker    the picker opened, every node listed with bounds
#   62-picker-query   the same picker after typing "cairo"
set -uo pipefail

OUT=${OUT:-shots}
PKG=${PKG:-eg.rafeeq.app}
mkdir -p "$OUT"
REPORT="$OUT/report.txt"
: > "$REPORT"
log() { echo "[picker] $*" | tee -a "$REPORT"; }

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
    if has "فهمت"; then if tap_label "فهمت"; then sleep 1; continue; fi; fi
    return 0
  done
}
# every text node in the tree, with bounds — nothing filtered by where it sits on the screen
allnodes() {
  python3 - "$1" <<'PY' | tee -a "$REPORT"
import re, sys, xml.etree.ElementTree as ET
root = ET.parse('/tmp/ui.xml').getroot()
def b(n):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    return tuple(map(int, m.groups())) if m else None
out = []
for n in root.iter('node'):
    hay = ((n.get('text') or '') + ' ' + (n.get('content-desc') or '')).strip()
    if not hay: continue
    out.append(f"{hay[:48]}{list(b(n)) if b(n) else ''}")
print(f"{sys.argv[1]}: {len(out)} text nodes")
print(" || ".join(out))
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
if [ "$board" != 1 ]; then log "SKIPPED (the bus board never came up)"; log done; exit 0; fi

sleep 3
dump
shot 60-board-full
allnodes 60-board-full

if tap_label "اختار محطة" "اختر محطة"; then
  sleep 2
  dump
  shot 61-from-picker
  allnodes 61-from-picker
  # type a Latin query and record what the picker answers
  if tap_label "اكتب اسم المحطة أو المدينة"; then
    adb shell input text "cairo"
    sleep 3
    dump
    shot 62-picker-query
    allnodes 62-picker-query
  else
    log "no search field in the picker"
  fi
else
  log "SKIPPED 61-from-picker (no station field)"
fi

log done
exit 0
