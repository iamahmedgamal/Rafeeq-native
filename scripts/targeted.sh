#!/usr/bin/env bash
# ٢٨ ديسمبر ١٣:٥٠ — المواصلات على ٥٤٩: فريم غامق/فاتح + إثبات من الشجرة إن خانة البحث وسطر الشرايح
# موجودين أو لأ + حالة خانة «محطة القيام» (نشرة ١٣:٤٧ شالت حقل المحطات) + تجربة الفلترة بالإيد.
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
OUT=${OUT:-shots}; mkdir -p "$OUT"
J="$OUT/transit.txt"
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
enter_transit() {
  local i
  for i in 1 2 3; do
    restart_home; sleep 2; sheet_off || true
    navtab transit >/dev/null 2>&1 || true
    sleep 8; clear_overlays || true; dump
    if grep -qE 'المواصلات|Transit' /tmp/ui.xml 2>/dev/null; then return 0; fi
    log "enter_transit: محاولة $i — مش على المواصلات"
  done
  return 1
}
chips() { python3 - /tmp/ui.xml <<'PYCHIP'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
rows = {}
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if not t or len(t) > 22: continue
    if n.get('clickable') != 'true': continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    cy = (y1 + y2) // 2
    if cy < 400 or cy > 2400: continue
    rows.setdefault(round(cy / 24), []).append((x1, cy, t))
best = max(rows.items(), key=lambda kv: len(kv[1])) if rows else None
if not best or len(best[1]) < 3:
    print("NO_CHIP_ROW"); raise SystemExit(0)
print(f"ROW y~{best[1][0][1]}")
for x, cy, t in sorted(best[1]):
    print(f"{x}\t{cy}\t{t}")
PYCHIP
}
fields() { python3 - /tmp/ui.xml <<'PYF'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
ed = [n for n in root.iter('node') if 'EditText' in (n.get('class') or '')]
print(f"EditText={len(ed)}")
for n in ed[:4]:
    print(' ', n.get('bounds'), '|', (n.get('text') or '')[:40])
PYF
}
count_texts() { texts | wc -l; }

adb shell settings put system font_scale 1.0 >/dev/null 2>&1
{ echo "== transit $(date -u +%H:%M:%SZ)"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
  echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"; } > "$J" 2>&1

theme_set dark
if enter_transit; then
  dump
  { echo "--- [١] المواصلات غامق — الشجرة"; texts; echo "--- خانات:"; fields; echo "--- شرايح:"; chips; } >> "$J" 2>&1
  cap "91-transit-dark"
  if chips | head -1 | grep -q NO_CHIP_ROW; then
    echo "--- صف الشرايح مش ظاهر في الجزء العلوي — بنمرّر" >> "$J"
    adb shell input swipe 585 1500 585 900 300 >/dev/null 2>&1; sleep 3; clear_overlays || true; dump
    { echo "--- بعد التمرير"; texts; echo "--- شرايح:"; chips; } >> "$J" 2>&1
    cap "91-transit-dark-b"
  fi
  # خانة «محطة القيام»: فيها محطات ولا فاضية؟
  enter_transit >/dev/null 2>&1 || true
  dump
  if tap "محطة القيام" "محطة الركوب" "من" >/dev/null 2>&1; then
    sleep 7; clear_overlays || true; dump
    { echo "--- [٢] بعد دوس «محطة القيام»"; texts; } >> "$J" 2>&1
    cap "91d-transit-stations"
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 4
  else
    echo "--- [٢] «محطة القيام» مش في الشجرة — الخانة نفسها مش موجودة" >> "$J"
  fi
  # تجربة الفلترة: دوس حبة وقارن الشجرة
  enter_transit >/dev/null 2>&1 || true
  dump; N0=$(count_texts); CH=$(chips)
  if [ "$CH" = "NO_CHIP_ROW" ]; then
    echo "--- [٣] مفيش صف شرايح (٣+ قابلين للضغط على سطر واحد) — الفلترة مش في الشجرة" >> "$J"
  else
    echo "--- [٣] صف الشرايح: $CH" >> "$J"
    echo "$CH" | tail -n +2 | head -3 | while IFS=$'\t' read -r X Y LBL; do
      echo "=== دوس «$LBL» @ $X,$Y (النصوص قبل: $N0)" >> "$J"
      adb shell input tap "$X" "$Y" >/dev/null 2>&1; sleep 7; clear_overlays || true; dump
      { echo "--- بعد الضغط: $(count_texts) نص"; texts; } >> "$J" 2>&1
      adb shell screencap -p /sdcard/s.png >/dev/null 2>&1
      adb pull /sdcard/s.png "$OUT/91b-transit-chip-$(echo "$LBL" | tr ' /' '__').png" >/dev/null 2>&1
      enter_transit >/dev/null 2>&1 || true
    done
  fi
  # خانة البحث: موجودة؟ وبتدوّر؟
  enter_transit >/dev/null 2>&1 || true
  dump
  if fields | head -1 | grep -q 'EditText=0'; then
    echo "--- [٤] مفيش EditText في شجرة المواصلات — خانة البحث مش في الشجرة" >> "$J"
  else
    { echo "--- [٤] خانة البحث موجودة: $(fields | tr '\n' ' ')"; echo "--- قبل الكتابة: $(count_texts) نص"; } >> "$J" 2>&1
    type_text "aswan" 2 >/dev/null 2>&1 || true
    sleep 6; clear_overlays || true; dump
    { echo "--- الخانة فيها: $(field_text_any 2>/dev/null | tr '\n' '|')"; echo "--- بعد الكتابة: $(count_texts) نص"; texts; } >> "$J" 2>&1
    cap "91c-transit-search"
  fi
  theme_set light; sleep 4
  if enter_transit; then
    dump; { echo "--- [٥] المواصلات فاتح"; texts; echo "--- خانات:"; fields; } >> "$J" 2>&1
    cap "91-transit-light"
  else log "transit: الفاتح مش وصل"; fi
  theme_set dark
else
  log "transit: مش قادر أوصل تاب المواصلات — مفيش فريمات"
fi
log "transit done: $(date -u +%H:%M:%SZ)"
