#!/usr/bin/env bash
# ٢٨ ديسمبر ١٥:٠٦ — إعادة ٧٠ و٧٥ بحدّين نضيفين (فوق وتحت) + التحقق من كارت «دليل المنتجات»
# (بيفتح دليل المنتجات ولا دليل المكاتب؟) بفريم للرئيسية مع حدود الكروت.
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
OUT=${OUT:-shots}; mkdir -p "$OUT"
J="$OUT/store549.txt"
sheet_off() { local i; for i in 1 2 3 4; do dump; grep -qF "تخطّي" /tmp/ui.xml 2>/dev/null || return 0; tap "تخطّي" >/dev/null 2>&1 || true; sleep 4; done; return 0; }
cap() { adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; cp /tmp/ui.xml "$OUT/$1.xml" 2>/dev/null || true; texts > "$OUT/$1-text.txt" 2>&1; if [ -s "$OUT/$1.png" ]; then log "cap $1 OK $(stat -c %s "$OUT/$1.png")"; else log "cap $1 FAILED"; fi; }
theme_set() { adb shell cmd uimode night "$( [ "$1" = dark ] && echo yes || echo no )" >/dev/null 2>&1; }
waitfor() { local i n=$(($2 / 3)); for i in $(seq 1 $n); do dump; grep -qE "$1" /tmp/ui.xml 2>/dev/null && return 0; sleep 3; done; return 1; }
on_results() { dump; grep -qF "فلترة" /tmp/ui.xml 2>/dev/null && grep -qF "القطارات" /tmp/ui.xml 2>/dev/null; }
probs() { python3 - /tmp/ui.xml <<'PYFAB'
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
out = []
if fab:
    fx1, fy1, fx2, fy2 = fab
    for n in root.iter('node'):
        t = (n.get('text') or '').strip()
        if not t: continue
        r = rect(n)
        if not r: continue
        x1, y1, x2, y2 = r
        if x1 < fx2 + M and x2 > fx1 - M and y1 < fy2 + M and y2 > fy1 - M:
            out.append('FAB:' + t[:20])
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if not t: continue
    r = rect(n)
    if not r: continue
    x1, y1, x2, y2 = r
    if y2 > 2140 and y1 < 2160: out.append('CUT_B:' + t[:20])
    if y1 < 262 and y2 > 262: out.append('CUT_T:' + t[:20])
print(len(out), ' | '.join(out[:6]))
PYFAB
}
frame_clean() { # frame_clean <label> — حد فوق وحد تحت وزر مش فوق نص
  local i s
  for i in $(seq 1 12); do
    dump; s=$(probs)
    echo "[$1] محاولة $i: $s" >> "$J"
    case "$s" in 0*) return 0 ;; esac
    if [ "$i" -le 3 ]; then adb shell input swipe 585 1800 585 1350 300 >/dev/null 2>&1
    else adb shell input swipe 585 1700 585 1630 300 >/dev/null 2>&1; fi
    sleep 3
  done
  echo "[$1] لسه فيه مشاكل بعد ١٢ محاولة" >> "$J"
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
tapcard() { # tapcard <نص الكارت> — بيدوس على الأب القابل للضغط بتاع الكارت مش على النص
  python3 - /tmp/ui.xml "$1" <<'PYCARD'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
want = sys.argv[2]
parent = {c: p for p in root.iter('node') for c in p}
def rect(n):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    return tuple(map(int, m.groups())) if m else None
for n in root.iter('node'):
    if (n.get('text') or '').strip() != want: continue
    p = n
    for _ in range(4):
        if p.get('clickable') == 'true': break
        p = parent.get(p)
        if p is None: break
    r = rect(p or n)
    if not r: continue
    print((r[0] + r[2]) // 2, (r[1] + r[3]) // 2, p.get('clickable') if p is not None else '?')
    raise SystemExit(0)
raise SystemExit(1)
PYCARD
}

adb shell settings put system font_scale 1.0 >/dev/null 2>&1
{ echo "== store 549 $(date -u +%H:%M:%SZ)"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"; } > "$J" 2>&1

# ===== ١) كارت «دليل المنتجات»: بيفتح إيه؟ =====
restart_home; sleep 3; sheet_off || true
navtab home >/dev/null 2>&1 || log "home: تاب الرئيسية مش اتفتح"
sleep 3; clear_overlays || true; dump
{ echo "--- [H0] كروت الرئيسية (النص + الحدود + قابل للضغط):"; python3 - /tmp/ui.xml <<'PYH'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if not t: continue
    if any(k in t for k in ('دليل المنتجات','دليل المكاتب','الخزنة','ورقك','المصحف')):
        print('   ', t[:30], n.get('bounds'), 'clickable=', n.get('clickable'))
PYH
} >> "$J" 2>&1
cap "H0-home-cards"
XY=$(tapcard "دليل المنتجات")
if [ -n "${XY:-}" ]; then
  echo "--- [H1] بنضغط كارت «دليل المنتجات» على الأب القابل للضغط @ $(echo "$XY" | cut -d' ' -f1,2) (clickable=$(echo "$XY" | cut -d' ' -f3))" >> "$J"
  adb shell input tap "$(echo "$XY" | cut -d' ' -f1)" "$(echo "$XY" | cut -d' ' -f2)" >/dev/null 2>&1
  sleep 9; clear_overlays || true; dump
  { echo "--- [H1] الشاشة اللي فتحت: $(texts | head -6 | tr '\n' ' | ')"; } >> "$J" 2>&1
  cap "H1-after-products-tap"
  if grep -q 'دليل المكاتب' /tmp/ui.xml 2>/dev/null; then
    echo "--- [H1] النتيجة: فتح «دليل المكاتب» — دوسة المنتجات بتفتح شاشة غلط" >> "$J"
  elif grep -qE 'دليل المنتجات|ابحث بالاسم' /tmp/ui.xml 2>/dev/null; then
    echo "--- [H1] النتيجة: فتح دليل المنتجات صح" >> "$J"
  else
    echo "--- [H1] النتيجة: شاشة تالتة — مش دليل المنتجات ولا دليل المكاتب" >> "$J"
  fi
else
  echo "--- [H1] كارت «دليل المنتجات» مش في شجرة الرئيسية" >> "$J"
fi

# ===== ٢) ٧٠ و٧٥ بحدّين نضيفين =====
theme_set dark
enter_board
frame_clean 70-trains-design-results
cap "70-trains-design-results"
theme_set light; sleep 6
enter_board
frame_clean 75-trains-design-light
cap "75-trains-design-light"
theme_set dark
# ===== ٣) بطاقة اليوم: غامق من الرئيسية =====
theme_set dark; sleep 4
restart_home; sleep 3; sheet_off || true
navtab home >/dev/null 2>&1 || log "daily: تاب الرئيسية مش اتفتح"
sleep 3; clear_overlays || true
i=0
while [ "$i" -lt 6 ]; do dump; grep -qF "بطاقة اليوم" /tmp/ui.xml 2>/dev/null && break; adb shell input swipe 585 1800 585 1200 300 >/dev/null 2>&1; sleep 2; i=$((i+1)); done
{ echo "--- [DC1] نص الشاشة حوالين البطاقة:"; python3 - /tmp/ui.xml <<'PYDC'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
rows = []
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if not t: continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    rows.append((int(m.group(2)), int(m.group(4)), t[:50]))
rows.sort()
for y1, y2, t in rows:
    print(f'   y{y1}-{y2} {t}')
PYDC
} >> "$J" 2>&1
cap "DC1-home-dark"
# ===== ٤) بطاقة اليوم: فاتح من لين البطاقات =====
theme_set light; sleep 6
restart_home; sleep 3; sheet_off || true
navtab home >/dev/null 2>&1 || log "daily: تاب الرئيسية مش اتفتح (فاتح)"
sleep 3; clear_overlays || true
i=0
while [ "$i" -lt 6 ]; do dump; grep -qF "بطاقة اليوم" /tmp/ui.xml 2>/dev/null && break; adb shell input swipe 585 1800 585 1200 300 >/dev/null 2>&1; sleep 2; i=$((i+1)); done
if tapx "^بطاقة اليوم$" >/dev/null 2>&1 || tap "بطاقة اليوم" >/dev/null 2>&1; then log "daily: دوسنا البطاقة"; else log "daily: البطاقة مش في الشجرة"; fi
sleep 8; clear_overlays || true; dump
{ echo "--- [DC2] لين البطاقات (فاتح): $(texts | head -8 | tr '\n' ' | ')"; } >> "$J" 2>&1
cap "DC2-lane-light"
theme_set dark
# ===== ٥) «حسابي»: الزر العائم فوق آخر صف =====
theme_set dark; sleep 4
restart_home; sleep 3; sheet_off || true
navtab account >/dev/null 2>&1 || log "account: تاب حسابي مش اتفتح"
sleep 5; clear_overlays || true; dump
{ echo "--- [AC] فحص الزر على حسابي: $(probs)"; } >> "$J" 2>&1
cap "AC-fab-account"
adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/AC-fab-account-full.png" >/dev/null 2>&1
log "store v9 done: $(date -u +%H:%M:%SZ)"
