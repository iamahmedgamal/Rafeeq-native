#!/usr/bin/env bash
# ٢٨ ديسمبر ١٨:٤٠ — v10:
#  (١) الرئيسية لآخرها: هل كارت «دليل المنتجات» موجود أصلًا؟ (كل النصوص اللي بتظهر في التمرير كله)
#  (٢) «حسابي» بحدّين نضيفين — CUT_T مابيتحسبش لو النص كله جوه الهيدر (y2<=300) عشان عنوان الهيدر نفسه مش صف مقصوص
#  (٣) لين «بطاقة اليوم» (Lane H, tabId=cards): بنوصلها بدوسة كارت الدعاء في الرئيسية — DailyCardTile(onClick = onOpen("cards"))
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
OUT=${OUT:-shots}; mkdir -p "$OUT"
J="$OUT/store549v10.txt"
sheet_off() { local i; for i in 1 2 3 4; do dump; grep -qF "تخطّي" /tmp/ui.xml 2>/dev/null || return 0; tap "تخطّي" >/dev/null 2>&1 || true; sleep 4; done; return 0; }
cap() { adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; cp /tmp/ui.xml "$OUT/$1.xml" 2>/dev/null || true; texts > "$OUT/$1-text.txt" 2>&1; if [ -s "$OUT/$1.png" ]; then log "cap $1 OK $(stat -c %s "$OUT/$1.png")"; else log "cap $1 FAILED"; fi; }
theme_set() { adb shell cmd uimode night "$( [ "$1" = dark ] && echo yes || echo no )" >/dev/null 2>&1; }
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
    if y1 < 262 < y2 and y2 > 300: out.append('CUT_T:' + t[:20])
print(len(out), ' | '.join(out[:6]))
PYFAB
}
frame_clean2() { local i s
  for i in $(seq 1 12); do
    dump; s=$(probs2); echo "[$1] محاولة $i: $s" >> "$J"
    case "$s" in 0*) return 0 ;; esac
    if [ "$i" -le 4 ]; then adb shell input swipe 585 1900 585 1100 300 >/dev/null 2>&1
    elif [ "$i" -le 8 ]; then adb shell input swipe 585 1800 585 1500 300 >/dev/null 2>&1
    else adb shell input swipe 585 1400 585 1380 300 >/dev/null 2>&1; fi
    sleep 3
  done
  echo "[$1] لسه فيه مشاكل بعد ١٢ محاولة" >> "$J"; return 0
}
tapcard() { python3 - /tmp/ui.xml "$1" <<'PYCARD'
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
open_lane() { # open_lane <label> — رئيسية → تمرير لكارت الدعاء → دوسة الأب القابل للضغط → لين «بطاقة اليوم»
  restart_home; sleep 3; sheet_off || true
  navtab home >/dev/null 2>&1 || log "lane: تاب الرئيسية مش اتفتح"
  sleep 3; clear_overlays || true
  local i xy
  for i in $(seq 1 8); do
    dump
    grep -qF 'دعاء من السنة' /tmp/ui.xml 2>/dev/null && break
    adb shell input swipe 585 1800 585 1150 300 >/dev/null 2>&1; sleep 2
  done
  xy=$(tapcard 'دعاء من السنة')
  if [ -z "${xy:-}" ]; then echo "[$1] كارت «دعاء من السنة» مش في الشجرة" >> "$J"; return 1; fi
  echo "[$1] دوسة الكارت @ $(echo "$xy" | cut -d' ' -f1,2) clickable=$(echo "$xy" | cut -d' ' -f3)" >> "$J"
  adb shell input tap "$(echo "$xy" | cut -d' ' -f1)" "$(echo "$xy" | cut -d' ' -f2)" >/dev/null 2>&1
  sleep 9; clear_overlays || true; dump
  if grep -qF 'بطاقة اليوم' /tmp/ui.xml 2>/dev/null; then echo "[$1] النتيجة: لين «بطاقة اليوم» اتفتح" >> "$J"; return 0; fi
  echo "[$1] النتيجة: الشاشة اللي فتحت: $(texts | head -6 | tr '\n' ' | ')" >> "$J"; return 1
}

adb shell settings put system font_scale 1.0 >/dev/null 2>&1
{ echo "== store v10 $(date -u +%H:%M:%SZ)"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)"; echo "apk: $(cat release-apk.txt 2>/dev/null)"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"; } > "$J" 2>&1

# ===== ١) الرئيسية لآخرها: هل «دليل المنتجات» موجود؟ =====
theme_set dark; sleep 4
restart_home; sleep 3; sheet_off || true
navtab home >/dev/null 2>&1 || log "home: تاب الرئيسية مش اتفتح"
sleep 3; clear_overlays || true
: > /tmp/seen.txt
prev=""; i=0
while [ "$i" -lt 12 ]; do
  dump; texts >> /tmp/seen.txt 2>/dev/null
  sig=$(texts 2>/dev/null | md5sum | cut -d' ' -f1)
  echo "--- [END$i] sig=$sig" >> "$J"
  if [ "$sig" = "$prev" ]; then echo "--- [END] وقفت: نفس النص في تمريرتين (i=$i)" >> "$J"; break; fi
  prev=$sig
  adb shell input swipe 585 1900 585 900 300 >/dev/null 2>&1; sleep 3; i=$((i+1))
done
cap "END-home-end"
{ echo "--- [END] نصوص الرئيسية كلها (فريدة):"; sort -u /tmp/seen.txt | tr '\n' '|'; echo
  echo "--- [END] «دليل المنتجات»: $(grep -c 'دليل المنتجات' /tmp/seen.txt 2>/dev/null) سطر"
  echo "--- [END] «دليل المكاتب»: $(grep -c 'دليل المكاتب' /tmp/seen.txt 2>/dev/null) سطر"; } >> "$J" 2>&1

# ===== ٢) «حسابي» بحدّين نضيفين =====
theme_set dark; sleep 4
restart_home; sleep 3; sheet_off || true
navtab account >/dev/null 2>&1 || log "account: تاب حسابي مش اتفتح"
sleep 5; clear_overlays || true
frame_clean2 AC-clean-account
cap "AC-clean-account"

# ===== ٣) لين «بطاقة اليوم» — غامق ثم فاتح =====
theme_set dark; sleep 4
if open_lane "LANE-dark"; then cap "LANE-dark"; fi
theme_set light; sleep 6
if open_lane "LANE-light"; then cap "LANE-light"; fi
theme_set dark
log "store v10 done: $(date -u +%H:%M:%SZ)"
