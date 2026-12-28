#!/usr/bin/env bash
# ٢٨ ديسمبر ١٩:١٢ — v11 على ٥٤٩ (app 46f2c68b):
#  (١) «بدّل منتجك» (كارت id=products) — بيفتح «دليل المنتجات» جوه الشاشة؟ دوسة واحدة + فريم.
#  (٢) «حسابي» بحدّين نضيفين: بعد آخر الصفحة بندفع المحتوى لتحت ٩٠px كل مرة لحد ما أول نص يبقى تحت الهيدر بـ٣٠٠px،
#      عشان الشيبس المقطوعة تحت الهيدر تبان كاملة (الفحص القديم كان بيعدّيها لأن نصّها مستخبي ورا الهيدر).
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
OUT=${OUT:-shots}; mkdir -p "$OUT"
J="$OUT/store549v11.txt"
sheet_off() { local i; for i in 1 2 3 4; do dump; grep -qF "تخطّي" /tmp/ui.xml 2>/dev/null || return 0; tap "تخطّي" >/dev/null 2>&1 || true; sleep 4; done; return 0; }
cap() { adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; cp /tmp/ui.xml "$OUT/$1.xml" 2>/dev/null || true; texts > "$OUT/$1-text.txt" 2>&1; if [ -s "$OUT/$1.png" ]; then log "cap $1 OK $(stat -c %s "$OUT/$1.png")"; else log "cap $1 FAILED"; fi; }
theme_set() { adb shell cmd uimode night "$( [ "$1" = dark ] && echo yes || echo no )" >/dev/null 2>&1; }
tapcard() { python3 - /tmp/ui.xml "$1" <<'PYCARD'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); want = sys.argv[2]
parent = {c: p for p in root.iter('node') for c in p}
def rect(n):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    return tuple(map(int, m.groups())) if m else None
for n in root.iter('node'):
    if (n.get('text') or '').strip() != want: continue
    p = n
    for _ in range(5):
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
probs2() { python3 - /tmp/ui.xml <<'PYFAB'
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
M = 24; out = []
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
    if y1 < 262 < y2 and y2 > 300: out.append('CUT_T:' + t[:20])
print(len(out), ' | '.join(out[:6]))
PYFAB
}
toptxt() { python3 - /tmp/ui.xml <<'PYTOP'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
hdr = {'حسابي','الرئيسية','مواصلات','صلاتك','خلّص ورقك','رفيق','الإشعارات والأخبار'}
best = None
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if not t or t in hdr: continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    y1, y2 = int(m.group(2)), int(m.group(4))
    if y2 <= 275: continue
    if best is None or y1 < best[0]: best = (y1, t[:24])
print(best[0] if best else -1, best[1] if best else '')
PYTOP
}

adb shell settings put system font_scale 1.0 >/dev/null 2>&1
{ echo "== store v11 $(date -u +%H:%M:%SZ)"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)"; echo "apk: $(basename "${RELAPK_PATH:-?}")"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"; } > "$J" 2>&1

# ===== ١) «بدّل منتجك» → دليل المنتجات؟ =====
theme_set dark; sleep 4
restart_home; sleep 3; sheet_off || true
navtab home >/dev/null 2>&1 || log "prod: تاب الرئيسية مش اتفتح"
sleep 3; clear_overlays || true; dump
i=0; while [ "$i" -lt 6 ]; do dump; grep -qF 'بدّل منتجك' /tmp/ui.xml 2>/dev/null && break
  adb shell input swipe 585 1900 585 1300 300 >/dev/null 2>&1; sleep 2; i=$((i+1)); done
cap "PROD-home"
XY=$(tapcard 'بدّل منتجك')
if [ -n "${XY:-}" ]; then
  echo "--- [PROD] دوسة «بدّل منتجك» @ $(echo "$XY" | cut -d' ' -f1,2) clickable=$(echo "$XY" | cut -d' ' -f3)" >> "$J"
  adb shell input tap "$(echo "$XY" | cut -d' ' -f1)" "$(echo "$XY" | cut -d' ' -f2)" >/dev/null 2>&1
  sleep 10; clear_overlays || true; dump
  { echo "--- [PROD] الشاشة اللي فتحت: $(texts | head -8 | tr '\n' ' | ' | cut -c1-400)"
    if grep -qF 'دليل المنتجات' /tmp/ui.xml 2>/dev/null; then echo "--- [PROD] النتيجة: العنوان جوه الشاشة = «دليل المنتجات» ✔"; else echo "--- [PROD] النتيجة: مفيش «دليل المنتجات» في الشجرة"; fi; } >> "$J" 2>&1
  cap "PROD-open"
else
  echo "--- [PROD] كارت «بدّل منتجك» مش في الشجرة بعد $i تمريرة" >> "$J"
fi

# ===== ٢) «حسابي»: آخر الصفحة + أول نص تحت الهيدر =====
theme_set dark; sleep 4
restart_home; sleep 3; sheet_off || true
navtab account >/dev/null 2>&1 || log "account: تاب حسابي مش اتفتح"
sleep 5; clear_overlays || true
prev=""; i=0
while [ "$i" -lt 14 ]; do
  dump; sig=$(texts 2>/dev/null | md5sum | cut -d' ' -f1)
  echo "--- [AC] تمرير $i sig=$sig" >> "$J"
  [ "$sig" = "$prev" ] && break
  prev=$sig
  adb shell input swipe 585 1900 585 900 300 >/dev/null 2>&1; sleep 3; i=$((i+1))
done
n=0
while [ "$n" -lt 8 ]; do
  dump; T=$(toptxt); P=$(probs2); TY=${T%% *}
  echo "--- [AC] دفعة $n: أول نص=$T · مشاكل=$P" >> "$J"
  if [ "$TY" = "-1" ]; then break; fi
  if [ "$TY" -ge 296 ] 2>/dev/null; then case "$P" in 0*) break ;; esac; fi
  adb shell input swipe 585 700 585 800 300 >/dev/null 2>&1; sleep 3; n=$((n+1))
done
cap "AC-clean2"
{ echo "--- [AC] الفريم النهائي: أول نص=$(toptxt) · مشاكل=$(probs2)"; } >> "$J" 2>&1
theme_set dark
log "store v11 done: $(date -u +%H:%M:%SZ)"
