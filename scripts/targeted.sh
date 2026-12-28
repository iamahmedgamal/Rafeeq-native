#!/usr/bin/env bash
# ٢٩ ديسمبر ٠٠:٢٠ — v22: علامة وضع الترتيب بقت «تم»/«خصّص الرئيسية» بدل «رجّع الترتيب الأصلي» (اللي بيظهر بس لما المستخدم عنده ترتيب مخصص)، وسطر «مش في الشجرة» بقى مايطلعش لما الطريق الأول ينجح.
# ٢٨ ديسمبر ٢٢:٣٥ — v20: «رتّب» الأول، ولو مش موجود ضغط مطوّل على «الأقسام الرئيسية» (وبيسجّل أنهي طريق اشتغل).
# v19: وضع الترتيب بقى ضغط مطوّل على «الأقسام الرئيسية» (زر «رتّب» اتشال من الكود)، وشيت التثبيت مش موجود.
# v14: التصوير على build الـdebug المبني من app_sha (f157d872)، مع
# (أ) set_lang خاص بالسكربت — نسخة الهارنس اللي في أول الملف مش موجودة في الجزء اللي بيتعمله eval،
# (ب) حارس تشغيل: لو العملية مش موجودة بنفتح التطبيق بـam start ونسجّل crash buffer،
# (ج) «حسابي» بشرط أعلى أشدّ (أي نص بيبدأ فوق ٢٩٦ وبيخلص تحت ٢٠٠ = صف مقطوع).
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
OUT=${OUT:-shots}; mkdir -p "$OUT"
J="$OUT/layout.txt"
PKG=${PKG:-eg.rafeeq.app}
sheet_off() { local i; for i in 1 2 3 4; do dump; grep -qE "تخطّي|Skip" /tmp/ui.xml 2>/dev/null || return 0; tap "تخطّي" "Skip" >/dev/null 2>&1 || true; sleep 4; done; return 0; }
cap() { adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; cp /tmp/ui.xml "$OUT/$1.xml" 2>/dev/null || true; texts > "$OUT/$1-text.txt" 2>&1; if [ -s "$OUT/$1.png" ]; then log "cap $1 OK $(stat -c %s "$OUT/$1.png")"; else log "cap $1 FAILED"; fi; }
dp() { local w d; w=$(adb shell wm size 2>/dev/null | tr -d '\r' | grep -o '[0-9]*x[0-9]*' | tail -1 | cut -dx -f1); d=$(adb shell wm density 2>/dev/null | tr -d '\r' | grep -o '[0-9]*' | tail -1); echo $(( w * 160 / d )); }
top_of_home() { local i; for i in 1 2 3 4 5; do adb shell input swipe 585 700 585 2000 300 >/dev/null 2>&1; sleep 1; done; }
ensure_app() { local i; for i in 1 2 3; do if [ -n "$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')" ]; then return 0; fi
    adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 8; done
  { echo "--- [CRASH] العملية مش موجودة. crash buffer:"; adb logcat -d -b crash 2>/dev/null | tail -25; } >> "$J" 2>&1
  adb logcat -d -b crash 2>/dev/null | tail -60 > "$OUT/crash.txt" 2>&1 || true
  return 1; }
my_lang() { # my_lang <theme> <lang>
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><string name=\"rfq_perms_done\">1</string><string name=\"theme\">$1</string><string name=\"rfq_lang\">$2</string></map>" > /tmp/rfq_local.xml
  adb push /tmp/rfq_local.xml /data/local/tmp/rfq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rfq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  local rc=$?
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 11
  clear_overlays || true
  { echo "--- [LANG] $2 theme=$1 runas_rc=$rc stored=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -o 'rfq_lang">[a-zA-Z]*' | head -1) pid=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')"; } >> "$J" 2>&1
}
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
topcut() { python3 - /tmp/ui.xml <<'PYT'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
hdr = {'حسابي','الرئيسية','مواصلات','صلاتك','خلّص ورقك','رفيق','الإشعارات والأخبار','Account','Home','Transport','Prayer','Papers','Rafeeq'}
bad = []
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if not t or t in hdr: continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    y1, y2 = int(m.group(2)), int(m.group(4))
    if y1 < 296 and y2 > 200: bad.append(f'{t[:18]}(y{y1}-{y2})')
print(len(bad), ' | '.join(bad[:4]))
PYT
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
# ٢٨ ديسمبر ٢٢:٣٥ — v21: حارس أقسام قبل أي فريم رئيسية (سطر صريح لو الرئيسية بأقسام صفر) + «رتّب» الأول.
# v20: «رتّب» الأول، ولو مش موجود ضغط مطوّل على «الأقسام الرئيسية» (وبيسجّل أنهي طريق اشتغل).
# v19: وضع الترتيب بقى ضغط مطوّل على «الأقسام الرئيسية» (زر «رتّب» اتشال من الكود)، وشيت التثبيت مش موجود.
# v14: التصوير على build الـdebug المبني من app_sha (f157d872)، مع
# (أ) set_lang خاص بالسكربت — نسخة الهارنس اللي في أول الملف مش موجودة في الجزء اللي بيتعمله eval،
# (ب) حارس تشغيل: لو العملية مش موجودة بنفتح التطبيق بـam start ونسجّل crash buffer،
# (ج) «حسابي» بشرط أعلى أشدّ (أي نص بيبدأ فوق ٢٩٦ وبيخلص تحت ٢٠٠ = صف مقطوع).
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
OUT=${OUT:-shots}; mkdir -p "$OUT"
J="$OUT/layout.txt"
PKG=${PKG:-eg.rafeeq.app}
sheet_off() { local i; for i in 1 2 3 4; do dump; grep -qE "تخطّي|Skip" /tmp/ui.xml 2>/dev/null || return 0; tap "تخطّي" "Skip" >/dev/null 2>&1 || true; sleep 4; done; return 0; }
cap() { adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; cp /tmp/ui.xml "$OUT/$1.xml" 2>/dev/null || true; texts > "$OUT/$1-text.txt" 2>&1; if [ -s "$OUT/$1.png" ]; then log "cap $1 OK $(stat -c %s "$OUT/$1.png")"; else log "cap $1 FAILED"; fi; }
dp() { local w d; w=$(adb shell wm size 2>/dev/null | tr -d '\r' | grep -o '[0-9]*x[0-9]*' | tail -1 | cut -dx -f1); d=$(adb shell wm density 2>/dev/null | tr -d '\r' | grep -o '[0-9]*' | tail -1); echo $(( w * 160 / d )); }
top_of_home() { local i; for i in 1 2 3 4 5; do adb shell input swipe 585 700 585 2000 300 >/dev/null 2>&1; sleep 1; done; }
sections_wait() { # sections_wait <tag> — يستنى نزول الأقسام من الـlive config قبل أي فريم رئيسية
  local tag=$1 i
  for i in 1 2 3 4 5 6 7 8 9 10; do
    dump
    if grep -qF 'الأقسام الرئيسية' /tmp/ui.xml 2>/dev/null; then
      echo "--- [SECTIONS-$tag] «الأقسام الرئيسية» ظاهر بعد $((i-1)) محاولة (~$(( (i-1)*6 ))s)" >> "$J"
      return 0
    fi
    adb shell input swipe 585 1800 585 1200 300 >/dev/null 2>&1
    sleep 6
  done
  dump
  if grep -qF 'الأقسام الرئيسية' /tmp/ui.xml 2>/dev/null; then
    echo "--- [SECTIONS-$tag] «الأقسام الرئيسية» ظاهر في آخر محاولة" >> "$J"
    return 0
  fi
  echo "--- [SECTIONS-$tag] home rendered with zero sections — config not loaded" >> "$J"
  top_of_home
  dump
  return 1
}

ensure_app() { local i; for i in 1 2 3; do if [ -n "$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')" ]; then return 0; fi
    adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 8; done
  { echo "--- [CRASH] العملية مش موجودة. crash buffer:"; adb logcat -d -b crash 2>/dev/null | tail -25; } >> "$J" 2>&1
  adb logcat -d -b crash 2>/dev/null | tail -60 > "$OUT/crash.txt" 2>&1 || true
  return 1; }
my_lang() { # my_lang <theme> <lang>
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><string name=\"rfq_perms_done\">1</string><string name=\"theme\">$1</string><string name=\"rfq_lang\">$2</string></map>" > /tmp/rfq_local.xml
  adb push /tmp/rfq_local.xml /data/local/tmp/rfq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rfq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  local rc=$?
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 11
  clear_overlays || true
  { echo "--- [LANG] $2 theme=$1 runas_rc=$rc stored=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -o 'rfq_lang">[a-zA-Z]*' | head -1) pid=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')"; } >> "$J" 2>&1
}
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
topcut() { python3 - /tmp/ui.xml <<'PYT'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
hdr = {'حسابي','الرئيسية','مواصلات','صلاتك','خلّص ورقك','رفيق','الإشعارات والأخبار','Account','Home','Transport','Prayer','Papers','Rafeeq'}
bad = []
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if not t or t in hdr: continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    y1, y2 = int(m.group(2)), int(m.group(4))
    if y1 < 296 and y2 > 200: bad.append(f'{t[:18]}(y{y1}-{y2})')
print(len(bad), ' | '.join(bad[:4]))
PYT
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
print(len(out), ' | '.join(out[:6]))
PYFAB
}

gate_off() { # أي ديالوج تحديث/إجباري يتقفل قبل أي لقطة
  local i
  for i in 1 2 3; do
    dump
    if grep -qE 'محتاج تحدّث رفيق|حدّث دلوقتي|You need to update Rafeeq|Update now' /tmp/ui.xml 2>/dev/null; then
      echo "--- [GATE] ديالوج تحديث ظاهر (محاولة $i) — بندوس إغلاق" >> "$J"
      # الترتيب: BACK الأول (بيتصرّف زي الإلغاء في Compose)، وبعده «حاول تاني»، وبعده أي إغلاق
      adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2; dump
      if grep -qE 'محتاج تحدّث رفيق|حدّث دلوقتي|You need to update Rafeeq|Update now' /tmp/ui.xml 2>/dev/null; then
        tapx "حاول تاني" "Try again" "بعدين" "Later" "إغلاق" "Close" >/dev/null 2>&1 || true
      fi
      sleep 3
    else
      return 0
    fi
  done
  echo "--- [GATE] الديالوج ماقفلش بعد ٣ محاولات — الفريم اللي جاي هو الدليل" >> "$J"
  cap "GATE-stuck"
  return 1
}

adb shell settings put system font_scale "${FONT_SCALE:-1.0}" >/dev/null 2>&1
{ echo "== layout v22 $(date -u +%H:%M:%SZ)"; } > "$J" 2>&1

# ===== ٠) اللي متنصّب فعلًا + حارس التشغيل =====
{ echo "installed sha (from artifact): $(cat "$OUT/installed-apk-sha256.txt" 2>/dev/null)"
  echo "release-apk.txt: $(cat "$OUT/release-apk.txt" 2>/dev/null | tr '\n' ' ')"
  echo "app-sha stamp: $(cat app-sha.txt 2>/dev/null)"
  echo "versionName: $(adb shell dumpsys package "$PKG" 2>/dev/null | grep -m1 versionName | tr -d '\r')"
  echo "debuggable: $(adb shell dumpsys package "$PKG" 2>/dev/null | grep -c DEBUGGABLE)"
  echo "versionCode: $(adb shell dumpsys package "$PKG" 2>/dev/null | grep -m1 versionCode | tr -d '\r')"
  echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ') density: $(adb shell wm density 2>/dev/null | tr -d '\r' | tr '\n' ' ')"
  echo "width_dp: $(dp)"; } >> "$J" 2>&1
ensure_app || log "layout: التطبيق مش راضي يقوم"

W=$(dp)
# ===== ١) عربي فاتح أعلى الرئيسية =====
my_lang light ar
sheet_off || true
{ tapx "^الرئيسية$" "^Home$" "الرئيسية" "Home" >/dev/null 2>&1 || navtab home >/dev/null 2>&1; } || log "layout: تاب الرئيسية مش اتفتح"
sleep 3; clear_overlays || true; top_of_home; dump
sections_wait "AR-$W" || true
{ echo "--- [AR-$W] صف العنوان:"; head_row; } >> "$J" 2>&1
gate_off || true; cap "HOME-ar-${W}dp"

# ===== ٢) وضع الترتيب — الضغط المطوّل على عنوان «الأقسام الرئيسية» =====
# الاسم القديم: زر «رتّب» كان موجود في f157d872 (HomeScreen.kt:238). عند هيد الهارنس d8e78a6a اتشال خالص،
# والوحيد اللي بيدخّل وضع الترتيب هو ضغط مطوّل على عنوان «الأقسام الرئيسية» (HomeScreen.kt:216-218 combinedClickable).
# وشيت «خصّص الرئيسية»/«تثبيت فوق» مش موجود عند الهيد ده — بنسجّل غيابه بدل ما نلفّ عليه.
found=0; k=0
while [ "$k" -lt 12 ]; do
  dump
  if grep -qF 'الأقسام الرئيسية' /tmp/ui.xml 2>/dev/null; then found=1; echo "--- [REORDER-$W] عنوان «الأقسام الرئيسية» ظاهر بعد $k تمريرة" >> "$J"; break; fi
  adb shell input swipe 585 1800 585 1100 300 >/dev/null 2>&1; sleep 2; k=$((k+1))
done
# الطريق الأول: زر «رتّب» الظاهر (كان موجود في f157d872 واتشال — النيتف بيرجّعه). لو مش موجود، الضغط المطوّل.
if [ "$found" = 1 ] && { tapx "^رتّب$" "رتّب" >/dev/null 2>&1 || tap "رتّب" >/dev/null 2>&1; }; then
  echo "--- [REORDER-$W] دخلنا وضع الترتيب من زر «رتّب»" >> "$J"
  sleep 4; dump
  if grep -qE 'text="تم"|خصّص الرئيسية|رجّع الترتيب الأصلي' /tmp/ui.xml 2>/dev/null; then echo "--- [REORDER-$W] وضع الترتيب اتفتح ✔ (من «رتّب» — «تم» ظاهر)" >> "$J"; else echo "--- [REORDER-$W] دوسنا «رتّب» بس علامات وضع الترتيب («تم»/«خصّص الرئيسية») مش ظاهرة" >> "$J"; fi
  echo "--- [REORDER-$W] النص: $(texts | tr '\n' ' | ' | cut -c1-600)" >> "$J"
  gate_off || true; cap "REORDER-ar-${W}dp"
  tapx "^تم$" "تم" >/dev/null 2>&1 || adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1
  sleep 3; dump
  echo "--- [REORDER-$W] بعد الخروج: $(texts | tr '\n' ' | ' | cut -c1-300)" >> "$J"
  found=2
fi
if [ "$found" = 1 ]; then
  HXY=$(python3 - /tmp/ui.xml <<'PYH'
import re,sys
s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s):
    if 'الأقسام الرئيسية' in m.group(1):
        x1,y1,x2,y2=map(int,m.groups()[1:]); print((x1+x2)//2,(y1+y2)//2); break
PYH
)
  echo "--- [REORDER-$W] زر «رتّب» مش في الشجرة — بنرجع للضغط المطوّل ٩٠٠ms على العنوان ($HXY)" >> "$J"
  set -- ${HXY:-0 0}
  adb shell input swipe "$1" "$2" "$1" "$2" 900 >/dev/null 2>&1
  sleep 4; dump
  if grep -qE 'text="تم"|خصّص الرئيسية|رجّع الترتيب الأصلي' /tmp/ui.xml 2>/dev/null; then
    echo "--- [REORDER-$W] وضع الترتيب اتفتح ✔ (ضغط مطوّل — «تم» ظاهر)" >> "$J"
  else
    echo "--- [REORDER-$W] الضغط المطوّل مافتحش وضع الترتيب — «تم»/«خصّص الرئيسية» مش في الشجرة" >> "$J"
  fi
  echo "--- [REORDER-$W] النص: $(texts | tr '\n' ' | ' | cut -c1-600)" >> "$J"
  gate_off || true; cap "REORDER-ar-${W}dp"
  tapx "^تم$" "تم" >/dev/null 2>&1 || adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1
  sleep 3; dump
  echo "--- [REORDER-$W] بعد الخروج: $(texts | tr '\n' ' | ' | cut -c1-300)" >> "$J"
  if grep -qF 'خصّص الرئيسية' /tmp/ui.xml 2>/dev/null; then echo "--- [PIN-$W] «خصّص الرئيسية» موجود" >> "$J"; else echo "--- [PIN-$W] «خصّص الرئيسية» مش في الشجرة عند الهيد ده (شيت التثبيت اتشال)" >> "$J"; fi
elif [ "$found" = 0 ]; then
  echo "--- [REORDER-$W] «الأقسام الرئيسية» مش في الشجرة بعد $k تمريرة: $(texts | tr '\n' ' | ' | cut -c1-500)" >> "$J"
fi

# ===== ٣) إنجليزي فاتح =====
my_lang light en
sheet_off || true
HW=$(adb shell wm size 2>/dev/null | tr -d '\r' | grep -o '[0-9]*x[0-9]*' | tail -1 | cut -dx -f1)
TX=$(( HW * 9 / 10 )); TY=2140
adb shell input tap "$TX" "$TY" >/dev/null 2>&1; sleep 4
dump
{ echo "--- [EN-$W] دوسة تاب بإحداثيات ($TX,$TY): $(texts | head -4 | tr '\n' ' | ')"; } >> "$J" 2>&1
if ! grep -qE 'رفيق|Rafeeq' /tmp/ui.xml 2>/dev/null; then adb shell input tap "$TX" "$TY" >/dev/null 2>&1; sleep 4; dump; fi
sleep 3; clear_overlays || true; top_of_home; dump
sections_wait "EN-$W" || true
{ echo "--- [EN-$W] صف العنوان:"; head_row; } >> "$J" 2>&1
gate_off || true; cap "HOME-en-${W}dp"

# ===== ٤) على ٣٢٠: عربي بخط ١.٣ =====
if [ "$W" -le 320 ]; then
  adb shell settings put system font_scale 1.3 >/dev/null 2>&1
  my_lang light ar
  sheet_off || true
  { tapx "^الرئيسية$" "^Home$" "الرئيسية" "Home" >/dev/null 2>&1 || navtab home >/dev/null 2>&1; } || true
  sleep 3; clear_overlays || true; top_of_home; dump
  { echo "--- [AR13-$W] صف العنوان بخط ١.٣:"; head_row; } >> "$J" 2>&1
  gate_off || true; cap "HOME-ar-${W}dp-font13"
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
fi

# ===== ٥) «حسابي» آخر الصفحة =====
my_lang light ar
navtab account >/dev/null 2>&1 || log "account: تاب حسابي مش اتفتح"
sleep 5; clear_overlays || true
prev=""; i=0
while [ "$i" -lt 16 ]; do
  dump; sig=$(texts 2>/dev/null | md5sum | cut -d' ' -f1)
  [ "$sig" = "$prev" ] && break
  prev=$sig
  adb shell input swipe 585 1900 585 900 300 >/dev/null 2>&1; sleep 3; i=$((i+1))
done
n=0
while [ "$n" -lt 10 ]; do
  dump; T=$(topcut); P=$(probs2)
  echo "--- [AC] دفعة $n: مقطوع-فوق=$T · مشاكل=$P" >> "$J"
  case "$T" in 0*) case "$P" in 0*) break ;; esac ;; esac
  adb shell input swipe 585 700 585 830 300 >/dev/null 2>&1; sleep 3; n=$((n+1))
done
gate_off || true; cap "AC-clean3"
{ echo "--- [AC] الفريم النهائي: مقطوع-فوق=$(topcut) · مشاكل=$(probs2)"; } >> "$J" 2>&1
log "layout v22 done: $(date -u +%H:%M:%SZ)"
