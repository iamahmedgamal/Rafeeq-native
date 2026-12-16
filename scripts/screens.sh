#!/usr/bin/env bash
# The wash's three roles in all three looks, after Muse set the value herself (Nile Night #123F46 on dark and
# AMOLED, light mint #E4F2EE unchanged):
#   70-dark-daily-card / 71-dark-station-fields / 72-dark-chosen-chip
#   73-light-daily-card / 74-light-station-fields / 75-light-chosen-chip
#   76-amoled-daily-card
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
    if has "فهمت"; then if tap_label "فهمت"; then log "dismissed the lane intro"; sleep 1; continue; fi; fi
    return 0
  done
}
set_mode() {  # set_mode light|dark|amoled  — the stored key is "theme" (AppSettings.chooseMode)
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' "<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><string name=\"rfq_perms_done\">1</string><string name=\"theme\">$1</string></map>" > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null
  adb shell run-as "$PKG" mkdir -p shared_prefs
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 9
  dump
  for want in "تخطى دلوقتي" "يلا نبدأ"; do if has "$want"; then tap_label "$want" && sleep 1; fi; done
  log "mode set to $1 (theme pref), night=$(adb shell cmd uimode night 2>&1 | tr -d '\r')"
}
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
open_bus_board() {
  tap_frac 0.50 0.905
  local i
  for i in 1 2 3; do
    dismiss_intro
    dump
    if has "سوبر جيت والشركات"; then return 0; fi
    tap_label "سوبر جيت" || adb shell input swipe 585 $((H * 7 / 10)) 585 $((H * 45 / 100)) 300
    sleep 3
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
want = ('نصيحة من رفيق','دعاء من السنة','آية من القرآن','اختار محطة','كل الشركات','تغيير الشركة','من','إلى','أسود')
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
adb shell cmd uimode night yes >/dev/null 2>&1

# ---------- dark ----------
set_mode dark
if to_daily_card; then shot 70-dark-daily-card; cp /tmp/ui.xml "$OUT/70-dark-daily-card.xml" 2>/dev/null || true; report_bounds 70-dark-daily-card; else log "SKIPPED 70-dark-daily-card"; fi
if open_bus_board; then
  shot 71-dark-station-fields; cp /tmp/ui.xml "$OUT/71-dark-station-fields.xml" 2>/dev/null || true; report_bounds 71-dark-station-fields
  # the chosen company chip is «كل الشركات» (selected); the row of companies opens on tap
  if tap_label "تغيير الشركة" "كل الشركات"; then sleep 2; shot 72-dark-chosen-chip; cp /tmp/ui.xml "$OUT/72-dark-chosen-chip.xml" 2>/dev/null || true; report_bounds 72-dark-chosen-chip; fi
else
  log "SKIPPED 71/72 dark board"
fi

# ---------- light ----------
adb shell cmd uimode night no >/dev/null 2>&1
set_mode light
if to_daily_card; then shot 73-light-daily-card; cp /tmp/ui.xml "$OUT/73-light-daily-card.xml" 2>/dev/null || true; report_bounds 73-light-daily-card; else log "SKIPPED 73-light-daily-card"; fi
if open_bus_board; then
  shot 74-light-station-fields; cp /tmp/ui.xml "$OUT/74-light-station-fields.xml" 2>/dev/null || true; report_bounds 74-light-station-fields
  if tap_label "تغيير الشركة" "كل الشركات"; then sleep 2; shot 75-light-chosen-chip; cp /tmp/ui.xml "$OUT/75-light-chosen-chip.xml" 2>/dev/null || true; report_bounds 75-light-chosen-chip; fi
else
  log "SKIPPED 74/75 light board"
fi

# ---------- amoled ----------
adb shell cmd uimode night yes >/dev/null 2>&1
set_mode amoled
if to_daily_card; then shot 76-amoled-daily-card; cp /tmp/ui.xml "$OUT/76-amoled-daily-card.xml" 2>/dev/null || true; report_bounds 76-amoled-daily-card; else log "SKIPPED 76-amoled-daily-card"; fi

log "done"
exit 0
