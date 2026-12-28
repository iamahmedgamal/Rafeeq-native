#!/usr/bin/env bash
# ٢٨ ديسمبر ١٤:٢٠ — ٧٠–٧٥ على ٥٤٩ مع تحقق قبل كل ضغطة (الرن اللي فات ضاع بعد أول ضغطة فاشلة)،
# وبعده شيت المصادر: دليل المنتجات ← coca ← كارت المنتج ← «المصادر» ← صف في الشيت ← المتصفح.
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
OUT=${OUT:-shots}; mkdir -p "$OUT"
J="$OUT/store549.txt"; SJ="$OUT/sources549.txt"
sheet_off() { local i; for i in 1 2 3 4; do dump; grep -qF "تخطّي" /tmp/ui.xml 2>/dev/null || return 0; tap "تخطّي" >/dev/null 2>&1 || true; sleep 4; done; return 0; }
cap() { adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; cp /tmp/ui.xml "$OUT/$1.xml" 2>/dev/null || true; texts > "$OUT/$1-text.txt" 2>&1; if [ -s "$OUT/$1.png" ]; then log "cap $1 OK $(stat -c %s "$OUT/$1.png")"; else log "cap $1 FAILED"; fi; }
theme_set() { adb shell cmd uimode night "$( [ "$1" = dark ] && echo yes || echo no )" >/dev/null 2>&1; }
waitfor() { local i n=$(($2 / 3)); for i in $(seq 1 $n); do dump; grep -qE "$1" /tmp/ui.xml 2>/dev/null && return 0; sleep 3; done; return 1; }
on_results() { dump; grep -qF "فلترة" /tmp/ui.xml 2>/dev/null && grep -qF "القطارات" /tmp/ui.xml 2>/dev/null; }
frame_probs() { # يطبع عدد المشاكل: نص جوّه صندوق الزر (+٢٤px) أو صف مقطوع عند شريط التابات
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
M = 24
probs = []
if fab:
    fx1, fy1, fx2, fy2 = fab
    for n in root.iter('node'):
        t = (n.get('text') or '').strip()
        if not t: continue
        r = rect(n)
        if not r: continue
        x1, y1, x2, y2 = r
        if x1 < fx2 + M and x2 > fx1 - M and y1 < fy2 + M and y2 > fy1 - M:
            probs.append('FAB:' + t[:24])
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if not t: continue
    r = rect(n)
    if not r: continue
    x1, y1, x2, y2 = r
    if y2 > 2140 and y1 < 2160 and x2 > x1:
        probs.append('CUT:' + t[:24])
print(len(probs), ' | '.join(probs[:6]))
PYFAB
}
frame_clean() { # frame_clean <label> — يمرّر لحد ما الزر مش فوق نص ومفيش صف مقطوع عند الشريط
  local i s
  for i in 1 2 3 4 5 6; do
    dump; s=$(frame_probs)
    echo "[$1] محاولة $i: $s" >> "$J"
    case "$s" in 0*) return 0 ;; esac
    if [ "$i" -le 3 ]; then adb shell input swipe 585 1800 585 1350 300 >/dev/null 2>&1; else adb shell input swipe 585 1700 585 1620 300 >/dev/null 2>&1; fi
    sleep 3
  done
  echo "[$1] لسه فيه مشاكل بعد ٦ محاولات" >> "$J"
  return 0
}
enter_board() {
  restart_home; sleep 2; sheet_off || true
  navtab transit >/dev/null 2>&1 || log "store: تاب مواصلات مش اتفتح"
  clear_overlays || true; sleep 45; dump
  tap "القطارات" || log "store: مفيش شيب القطارات"
  sleep 20; clear_overlays || true; dump
  tap "اعرض القطارات" "اعرض" || log "store: مفيش اعرض القطارات"
  sleep 20
  waitfor 'قطار [0-9]|مفيش قطار|في الجدول بس' 60 || log "store: النتائج ماجاتش"
}
ensure_results() { local i; for i in $(seq 1 ${1:-2}); do on_results && return 0; log "ensure_results: محاولة $i"; enter_board; done; return 1; }

adb shell settings put system font_scale 1.0 >/dev/null 2>&1
{ echo "== store 549 $(date -u +%H:%M:%SZ)"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"; } > "$J" 2>&1

theme_set dark
enter_board
frame_clean 70-trains-design-results
cap "70-trains-design-results"
# ٧١: كارت القطار الحقيقي تحت قايمة «فات موعد قيامها» — بنمرّر لحد ما صف المحطات يبان
tap "المحطات والمتابعة" "عرض المحطات" >/dev/null 2>&1 || { adb shell input swipe 585 1800 585 1100 300 >/dev/null 2>&1; sleep 3; dump; tap "المحطات والمتابعة" "عرض المحطات" >/dev/null 2>&1 || log "store: مفيش صف المحطات على الكارت"; }
sleep 15
if waitfor 'توقف|المواعيد من جدول|قيام' 45; then frame_clean 71-trains-design-stops; cap "71-trains-design-stops"; else log "store: تايم لاين المحطات مافتحش — مش هصوّره"; fi
tap "رجوع" >/dev/null 2>&1 || true; sleep 6
ensure_results 2 || log "store: رجعت من المحطات ومش على النتائج"
# ٧٢: شيت المحطة من اسم المحطة في كارت المسار
dump
tapx "^القاهرة$" >/dev/null 2>&1 || tap "القاهرة" >/dev/null 2>&1 || log "store: مفيش القاهرة في كارت المسار"
sleep 8
if waitfor 'محطة القيام|اكتب اسم المحطة|محطة الركوب' 45; then cap "72-trains-design-station"; else log "store: شيت المحطة مافتحش"; fi
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 5
ensure_results 2 || log "store: مش على النتائج بعد شيت المحطة"
# ٧٣: شيت الفلترة
dump; tap "فلترة" >/dev/null 2>&1 || log "store: مفيش شيب فلترة"
sleep 8
if waitfor 'اعرض الرحلات|المتاح بس' 45; then cap "73-trains-design-filter"; else log "store: شيت الفلترة مافتحش"; fi
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 5
ensure_results 2 || log "store: مش على النتائج بعد الفلترة"
# ٧٤: بكرة
dump; tap "بكرة" >/dev/null 2>&1 || log "store: مفيش شيب بكرة"
sleep 25
if waitfor 'ج\.م|مقعد متاح|في الجدول بس|مفيش قطار' 60; then frame_clean 74-trains-design-sale; cap "74-trains-design-sale"; else log "store: كارت بسعر ماجاش لبكرة — مش هصوّره"; fi
# ٧٥: فاتح
theme_set light; sleep 8
enter_board
frame_clean 75-trains-design-light
cap "75-trains-design-light"
theme_set dark
log "store 549 done: $(date -u +%H:%M:%SZ)"

# ============ شيت المصادر ============
{ echo "== sources 549 $(date -u +%H:%M:%SZ)"; } > "$SJ" 2>&1
st() {
  dump; texts > "$OUT/src-$1-text.txt" 2>&1
  adb shell dumpsys activity activities 2>/dev/null | grep -E "topResumedActivity|mResumedActivity" > "$OUT/src-$1-resumed.txt" || true
  adb logcat -b crash -d > "$OUT/src-$1-crash.log" 2>&1 || true
  { echo "--- [$1] الشاشة: $(head -c 200 "$OUT/src-$1-text.txt" | tr '\n' ' | ')";
    echo "    resumed: $(grep -oE 'topResumedActivity.*' "$OUT/src-$1-resumed.txt" | head -1)";
    echo "    crash=$(grep -cE 'FATAL|Exception' "$OUT/src-$1-crash.log" 2>/dev/null || echo 0)"; } >> "$SJ"
}
adb logcat -c >/dev/null 2>&1 || true; adb logcat -b crash -c >/dev/null 2>&1 || true
restart_home; sleep 3; sheet_off || true; dump
grep -qE 'أهلًا بيك في رفيق' /tmp/ui.xml 2>/dev/null && { tap "تخطّي" >/dev/null 2>&1 || true; sleep 4; }
navtab home >/dev/null 2>&1 || log "sources: تاب الرئيسية مش اتفتح"
dump
tapx "^دليل المنتجات$" >/dev/null 2>&1 || tapscroll "دليل المنتجات" "Products directory" >/dev/null 2>&1 || log "sources: كارت دليل المنتجات مش موجود"
w=0; while [ "$w" -lt 6 ]; do sleep 5; dump; grep -q 'EditText' /tmp/ui.xml 2>/dev/null && break; w=$((w + 1)); done
st 1-directory
cap "79a-products-directory"
if grep -q 'EditText' /tmp/ui.xml 2>/dev/null; then
  type_text "coca" 2 >/dev/null 2>&1 || log "sources: الكتابة ما ثبتتش"
  sleep 6
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 3; dump
  st 2-searched
  if tapx "^Coca-Cola$" >/dev/null 2>&1 || tapx "^Coca" >/dev/null 2>&1 || tap "Coca-Cola" >/dev/null 2>&1; then log "sources: دوسنا كارت المنتج"; else log "sources: كارت المنتج مش في الشجرة"; fi
  sleep 8; dump
  st 3-product-sheet
  cap "79b-product-sheet"
  if tapx "المصادر" >/dev/null 2>&1 || tap "المصادر" >/dev/null 2>&1; then log "sources: دوسنا المصادر"; else log "sources: زرار المصادر مش في الشجرة"; fi
  sleep 7; dump
  st 4-after-sources
  cap "79c-sources-open"
  ROW=$(python3 - /tmp/ui.xml <<'PYROW'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
best = []
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if not t or t in ('إغلاق', 'Close', 'المصادر'): continue
    if n.get('clickable') != 'true': continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    cy = (y1 + y2) // 2
    if cy < 700: continue
    best.append((cy, (x1 + x2) // 2, t))
if not best: print(""); raise SystemExit(0)
best.sort()
print(f"{best[0][1]}\t{best[0][0]}\t{best[0][2]}")
PYROW
)
  if [ -n "${ROW:-}" ]; then
    echo "--- [5] بنضغط صف: $ROW" >> "$SJ"
    adb shell input tap "$(echo "$ROW" | cut -f1)" "$(echo "$ROW" | cut -f2)" >/dev/null 2>&1
    sleep 10; st 5-after-row-tap; cap "79d-source-row-tap"
  else
    echo "--- [5] مفيش صف قابل للضغط في الشيت" >> "$SJ"
  fi
else
  log "sources: دليل المنتجات مفتحش (مفيش خانة بحث) — مفيش دليل على الشيت"
fi
adb logcat -d -v threadtime 2>/dev/null | grep -iE "eg\.rafeeq\.app|FATAL|AndroidRuntime: " > "$OUT/src-logcat.txt" 2>&1 || true
log "sources done: $(date -u +%H:%M:%SZ)"
