#!/usr/bin/env bash
# ٢٨ ديسمبر ١٣:٥٥ — صور المتجر ٧٠–٧٥ على ٥٤٩ بالتوقيتات اللي في design_phase (٤٥ث للتاب، ٢٠ث لكل ضغطة،
# ٢٥ث لشيب «بكرة»)، مع فحص إن زر رفيق العائم مش مغطّي نص قبل أي لقطة. تصوير screencap مباشرة، من غير ستامب.
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
OUT=${OUT:-shots}; mkdir -p "$OUT"
J="$OUT/store549.txt"
sheet_off() {
  local i
  for i in 1 2 3 4; do
    dump
    grep -qF "تخطّي" /tmp/ui.xml 2>/dev/null || return 0
    tap "تخطّي" >/dev/null 2>&1 || true
    sleep 4
  done
  return 0
}
cap() {
  adb shell screencap -p /sdcard/s.png >/dev/null 2>&1
  adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1
  cp /tmp/ui.xml "$OUT/$1.xml" 2>/dev/null || true
  texts > "$OUT/$1-text.txt" 2>&1
  if [ -s "$OUT/$1.png" ]; then log "cap $1 OK $(stat -c %s "$OUT/$1.png")"; else log "cap $1 FAILED"; fi
}
theme_set() { adb shell cmd uimode night "$( [ "$1" = dark ] && echo yes || echo no )" >/dev/null 2>&1; }
waitfor() { # waitfor <regex> <secs>
  local i n=$(($2 / 3))
  for i in $(seq 1 $n); do dump; grep -qE "$1" /tmp/ui.xml 2>/dev/null && return 0; sleep 3; done
  return 1
}
fab_overlap() { # يطبع أي نص تحت زر رفيق العائم (0 = نضيف)
  python3 - /tmp/ui.xml <<'PYFAB'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
def rect(n):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    return tuple(map(int, m.groups())) if m else None
fab = None
for n in root.iter('node'):
    d = (n.get('content-desc') or '') + ' ' + (n.get('text') or '')
    if 'اسأل رفيق' in d:
        fab = rect(n)
        if fab: break
if not fab:
    print("NO_FAB"); raise SystemExit(0)
fx1, fy1, fx2, fy2 = fab
hits = []
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if not t: continue
    r = rect(n)
    if not r: continue
    x1, y1, x2, y2 = r
    if x1 < fx2 and x2 > fx1 and y1 < fy2 and y2 > fy1:
        hits.append(t[:40])
print(f"FAB={fab} تحت_الزر={len(hits)} " + " | ".join(hits[:5]))
PYFAB
}
fab_clear() { # fab_clear <label> — يمرّر لحد ما مفيش نص تحت الزر، ويسجّل
  local i s
  for i in 1 2 3 4; do
    dump; s=$(fab_overlap)
    echo "[$1] محاولة $i: $s" >> "$J"
    case "$s" in NO_FAB*) return 0 ;; *تحت_الزر=0*) return 0 ;; esac
    adb shell input swipe 585 1700 585 1250 300 >/dev/null 2>&1; sleep 3
  done
  echo "[$1] لسه فيه نص تحت الزر بعد ٤ محاولات" >> "$J"
  return 0
}
enter_board() { # يدخل شاشة نتائج القطار
  restart_home; sleep 2; sheet_off || true
  navtab transit >/dev/null 2>&1 || log "store: تاب مواصلات مش اتفتح"
  clear_overlays || true; sleep 45; dump
  tap "القطارات" || log "store: مفيش شيب القطارات"
  sleep 20; clear_overlays || true; dump
  tap "اعرض القطارات" "اعرض" || log "store: مفيش اعرض القطارات"
  sleep 20
  waitfor 'قطار [0-9]|مفيش قطار|في الجدول بس' 60 || log "store: النتائج ماجاتش"
}

adb shell settings put system font_scale 1.0 >/dev/null 2>&1
{ echo "== store 549 $(date -u +%H:%M:%SZ)"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
  echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"; } > "$J" 2>&1

theme_set dark
enter_board
fab_clear 70-trains-design-results
cap "70-trains-design-results"
dump
tap "عرض المحطات" || log "store: مفيش «عرض المحطات» على الكارت"
sleep 15
waitfor 'توقف|قيام|المواعيد من جدول' 45 || log "store: تايم لاين المحطات مافتحش"
fab_clear 71-trains-design-stops
cap "71-trains-design-stops"
tap "رجوع" >/dev/null 2>&1 || true
sleep 6; dump
tap "القاهرة" || log "store: مفيش «القاهرة» في كارت المسار"
sleep 8
waitfor 'محطة القيام|أبوتشت|اكتب اسم المحطة' 45 || log "store: شيت المحطة مافتحش"
cap "72-trains-design-station"
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 5; dump
tap "فلترة" || log "store: مفيش شيب فلترة"
sleep 8
waitfor 'اعرض الرحلات|المتاح بس' 45 || log "store: شيت الفلترة مافتحش"
cap "73-trains-design-filter"
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 5; dump
tap "بكرة" || log "store: مفيش شيب بكرة"
sleep 25
waitfor 'ج\.م|مقعد متاح|في الجدول بس|مفيش قطار' 60 || log "store: كارت بسعر ماجاش لبكرة"
fab_clear 74-trains-design-sale
cap "74-trains-design-sale"
# ٧٥: نفس الشاشة فاتحة
theme_set light; sleep 8
enter_board
fab_clear 75-trains-design-light
cap "75-trains-design-light"
theme_set dark
log "store 549 done: $(date -u +%H:%M:%SZ)"
