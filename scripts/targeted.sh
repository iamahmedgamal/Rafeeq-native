#!/usr/bin/env bash
# ٢٨ ديسمبر ١٩:٢٦ — v12: الرئيسية على ٣٢٠ و٣٦٠ (عربي/إنجليزي) + وضع الترتيب، من بناء debug على f157d872.
# العرض بييجي من إدخال width_dp في الوركفلو (wm size/density)، والسكربت بيقرا الـdp الفعلي من الجهاز ويسمّي بيه الفريم.
# اللغة والثيم بيتكتبوا في shared_prefs عن طريق set_lang (بيبني debug فـrun-as شغّال).
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
OUT=${OUT:-shots}; mkdir -p "$OUT"
J="$OUT/layout.txt"
sheet_off() { local i; for i in 1 2 3 4; do dump; grep -qE "تخطّي|Skip" /tmp/ui.xml 2>/dev/null || return 0; tap "تخطّي" "Skip" >/dev/null 2>&1 || true; sleep 4; done; return 0; }
cap() { adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; cp /tmp/ui.xml "$OUT/$1.xml" 2>/dev/null || true; texts > "$OUT/$1-text.txt" 2>&1; if [ -s "$OUT/$1.png" ]; then log "cap $1 OK $(stat -c %s "$OUT/$1.png")"; else log "cap $1 FAILED"; fi; }
dp() { local w d; w=$(adb shell wm size 2>/dev/null | tr -d '\r' | grep -o '[0-9]*x[0-9]*' | tail -1 | cut -dx -f1); d=$(adb shell wm density 2>/dev/null | tr -d '\r' | grep -o '[0-9]*' | tail -1); echo $(( w * 160 / d )); }
top_of_home() { local i; for i in 1 2 3 4 5; do adb shell input swipe 585 700 585 2000 300 >/dev/null 2>&1; sleep 1; done; }
head_row() { python3 - /tmp/ui.xml <<'PYH'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
rows = []
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if not t: continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    y1, y2 = int(m.group(2)), int(m.group(4))
    if y2 > 700: continue
    rows.append((y1, y2, t[:40]))
rows.sort()
for y1, y2, t in rows:
    print(f'   y{y1}-{y2} {t}')
PYH
}

adb shell settings put system font_scale "${FONT_SCALE:-1.0}" >/dev/null 2>&1
W=$(dp)
{ echo "== layout v12 $(date -u +%H:%M:%SZ)"
  echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)"
  echo "apk: $(basename "${RELAPK_PATH:-?}")"
  echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ') density: $(adb shell wm density 2>/dev/null | tr -d '\r' | tr '\n' ' ')"
  echo "width_dp: $W"
  echo "installed: $(adb shell dumpsys package eg.rafeeq.app 2>/dev/null | grep -m1 versionName | tr -d '\r')"; } > "$J" 2>&1

# ===== ١) عربي، فاتح، أعلى الرئيسية =====
set_lang light ar >/dev/null 2>&1 || log "layout: set_lang ar فشل"
sleep 3; sheet_off || true
navtab home >/dev/null 2>&1 || log "layout: تاب الرئيسية مش اتفتح"
sleep 3; clear_overlays || true; top_of_home; dump
{ echo "--- [AR-$W] صف العنوان:"; head_row; } >> "$J" 2>&1
cap "HOME-ar-${W}dp"

# ===== ٢) وضع الترتيب =====
if tapx "^رتّب$" "رتّب" >/dev/null 2>&1 || tap "رتّب" >/dev/null 2>&1; then
  log "layout: دخلنا وضع الترتيب"
  sleep 5; clear_overlays || true; dump
  { echo "--- [REORDER-$W] النص: $(texts | tr '\n' ' | ' | cut -c1-600)" >> "$J"
    if grep -qF 'مثبّتة فوق' /tmp/ui.xml 2>/dev/null && grep -qF 'باقي الأقسام' /tmp/ui.xml 2>/dev/null; then
      echo "--- [REORDER-$W] العنصرين «مثبّتة فوق» و«باقي الأقسام» موجودين ✔" >> "$J"
    else
      echo "--- [REORDER-$W] ناقص واحد من العنصرين" >> "$J"
    fi; } >> "$J" 2>&1
  cap "REORDER-ar-${W}dp"
  tapx "تم" "حفظ" "خلصت" >/dev/null 2>&1 || adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1
  sleep 3
else
  echo "--- [REORDER-$W] مفيش زرار «رتّب» في شجرة الرئيسية: $(texts | tr '\n' ' | ' | cut -c1-400)" >> "$J"
fi

# ===== ٣) إنجليزي، فاتح، أعلى الرئيسية =====
set_lang light en >/dev/null 2>&1 || log "layout: set_lang en فشل"
sleep 3; sheet_off || true
navtab home >/dev/null 2>&1 || log "layout: تاب الرئيسية مش اتفتح (en)"
sleep 3; clear_overlays || true; top_of_home; dump
{ echo "--- [EN-$W] صف العنوان:"; head_row; } >> "$J" 2>&1
cap "HOME-en-${W}dp"

# ===== ٤) على ٣٢٠ بس: نفس العربي بخط ١.٣ =====
if [ "$W" -le 320 ]; then
  adb shell settings put system font_scale 1.3 >/dev/null 2>&1
  set_lang light ar >/dev/null 2>&1 || true
  sleep 3; sheet_off || true
  navtab home >/dev/null 2>&1 || true
  sleep 3; clear_overlays || true; top_of_home; dump
  { echo "--- [AR13-$W] صف العنوان بخط ١.٣:"; head_row; } >> "$J" 2>&1
  cap "HOME-ar-${W}dp-font13"
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
fi
log "layout v12 done: $(date -u +%H:%M:%SZ)"
