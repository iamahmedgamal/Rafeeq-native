#!/usr/bin/env bash
# Three roles on the wash, in both themes, after the wash got its dark twin (#1E4149):
#   70-dark-daily-card / 72-light-daily-card      «نصيحة من رفيق» — the calm card
#   71-dark-station-fields / 73-light-station-fields   «اختار محطة» fields + the chosen company chip
# Each frame logs the text it saw and the bounds of the field/card, so the picture and the numbers agree.
set -uo pipefail

OUT=${OUT:-shots}
PKG=${PKG:-eg.rafeeq.app}
mkdir -p "$OUT"
REPORT="$OUT/report.txt"
: > "$REPORT"
log() { echo "[wash] $*" | tee -a "$REPORT"; }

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
dismiss_intro() {
  local i
  for i in 1 2 3; do
    dump
    if has "فهمت"; then
      if tap_label "فهمت"; then log "dismissed the lane intro"; sleep 1; continue; fi
    fi
    return 0
  done
}
restart() {
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 9
  dump
  for want in "تخطى دلوقتي" "يلا نبدأ"; do
    if has "$want"; then tap_label "$want" && sleep 1; fi
  done
}
# reach the daily card: it sits under the sections grid
to_daily_card() {
  local i
  for i in 1 2 3 4 5; do
    dump
    if has "نصيحة من رفيق"; then return 0; fi
    adb shell input swipe 585 $((H * 7 / 10)) 585 $((H * 40 / 100)) 320
    sleep 2
  done
  return 1
}
report_bounds() {
  python3 - "$1" <<'PY' | tee -a "$REPORT"
import re, sys, xml.etree.ElementTree as ET
root = ET.parse('/tmp/ui.xml').getroot()
def b(n):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    return tuple(map(int, m.groups())) if m else None
want = ('نصيحة من رفيق','دعاء من السنة','آية من القرآن','اختار محطة','كل الشركات','تغيير الشركة','من','إلى')
seen = []
for n in root.iter('node'):
    hay = ((n.get('text') or '') + ' ' + (n.get('content-desc') or '')).strip()
    if not hay or len(hay) > 44: continue
    if any(k in hay for k in want):
        seen.append(f"{hay!r} {list(b(n)) if b(n) else None}")
print(f"{sys.argv[1]}: " + " | ".join(seen) if seen else f"{sys.argv[1]}: nothing recognised")
PY
}

adb wait-for-device
adb logcat -c >/dev/null 2>&1 || true

# ---------- dark ----------
adb shell cmd uimode night yes >/dev/null 2>&1
log "uimode: $(adb shell cmd uimode night 2>&1 | tr -d '\r')"
restart
if to_daily_card; then
  shot 70-dark-daily-card
  cp /tmp/ui.xml "$OUT/70-dark-daily-card.xml" 2>/dev/null || true
  report_bounds "70-dark-daily-card"
else
  log "SKIPPED 70-dark-daily-card (the daily card never came into view)"
fi
tap_frac 0.50 0.905
if tap_label "سوبر جيت"; then
  sleep 3
  dismiss_intro
  dump
  shot 71-dark-station-fields
  cp /tmp/ui.xml "$OUT/71-dark-station-fields.xml" 2>/dev/null || true
  report_bounds "71-dark-station-fields"
else
  log "SKIPPED 71-dark-station-fields (no سوبر جيت chip)"
fi

# ---------- light ----------
adb shell cmd uimode night no >/dev/null 2>&1
log "uimode: $(adb shell cmd uimode night 2>&1 | tr -d '\r')"
restart
if to_daily_card; then
  shot 72-light-daily-card
  cp /tmp/ui.xml "$OUT/72-light-daily-card.xml" 2>/dev/null || true
  report_bounds "72-light-daily-card"
else
  log "SKIPPED 72-light-daily-card (the daily card never came into view)"
fi
tap_frac 0.50 0.905
if tap_label "سوبر جيت"; then
  sleep 3
  dismiss_intro
  dump
  shot 73-light-station-fields
  cp /tmp/ui.xml "$OUT/73-light-station-fields.xml" 2>/dev/null || true
  report_bounds "73-light-station-fields"
else
  log "SKIPPED 73-light-station-fields (no سوبر جيت chip)"
fi

log "done"
exit 0
