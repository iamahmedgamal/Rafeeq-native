#!/usr/bin/env bash
# ٢٩ ديسمبر ٠٤:٤٥ — v25: علامة الرئيسية الإنجليزية «Search Rafeeq» بس (كانت بتقبل «Ask Rafeeq» اللي موجود في «حسابي» فالتقطت حسابي وسمّته HOME-en)، وتمرير بعد دخول وضع الترتيب عشان الأقسام تبان في الفريم.
# ٢٩ ديسمبر ٠٤:٣٠ — v24: حارس الأقسام يقبل «Main sections» كمان، والرئيسية الإنجليزية بتتفتح بالـcontent-desc مع تحقق «Search Rafeeq» — والفريم مايتسمّاش HOME لو مش الرئيسية.
# ٢٩ ديسمبر ٠٤:٠٠ — v23: نسخة نظيفة بمقدمة واحدة (النسخة اللي على الفرع كان فيها المقدمة مرتين، والنسخة التانية بلعت probs2 فـsections_wait ماتعرّفش أبدًا — عشان كده مفيش سطر [SECTIONS-]) + علامة وضع الترتيب «تم»/«خصّص الرئيسية» + سطر «مش في الشجرة» لما found=0 بس.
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
reorder_show_tiles() { # نطلّع أول صف من الأقسام في الكادر — التمرير من على العنوان، مش من على قسم
  # (٢٩ ديسمبر) سحبة واحدة ما كانتش بتطلّع الأسماء، والشرط بقى صريح: أول اسم قسم في الشجرة **وحدّه
  # السفلي فوق شريط التابات**، لحد ٣ تمريرات، وكل محاولة في اللوج.
  # وخطأ في v26 اتصلّح هنا: كنت باخد أعلى نقطة من لابلات التابات كحد للشريط، بس «صلاتك» و«ورقك»
  # و«مواصلات» أسماء أقسام كمان — فقسم «صلاتك» اللي فوق كان بيسحب الحد لفوق ويخلّي كل تمريرة تطلع
  # OUT والفريم سليم (رن 52439162754: تلات تمريرات OUT والشجرة فيها «صلاتك/أروح إزاي؟/خلّص ورقك»).
  # بقى بنلمّ اللابلات في عناقيد بالـy، وبناخد العنقود اللي فيه ٣ لابلات على الأقل و**الأوطى**،
  # وبنحط الحد ١٠٠px فوقه (مساحة أيقونات الشريط).
  local xy lastxy i tabtop h verdict
  h=$(adb shell wm size 2>/dev/null | tr -d '\r' | sed -n 's/.*: [0-9]*x\([0-9]*\).*/\1/p' | tail -1)
  case "$h" in ''|*[!0-9]*) h=2532 ;; esac
  tabtop=$(( h - 349 ))
  dump
  xy=$(python3 - /tmp/ui.xml <<'PYR' 2>/dev/null || true
import re,sys
try: s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
except Exception: sys.exit(0)
for m in re.finditer(r'text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s):
    t=m.group(1)
    if 'الأقسام الرئيسية' in t or 'Main sections' in t:
        x1,y1,x2,y2=map(int,m.groups()[1:]); print((x1+x2)//2,(y1+y2)//2); sys.exit(0)
PYR
)
  if [ -z "${xy:-}" ]; then return 0; fi
  set -- $xy
  lastxy="$1 $2"
  i=0
  while [ "$i" -lt 3 ]; do
    set -- $lastxy
    adb shell input swipe "$1" "$2" "$1" "$(( $2 - 420 ))" 300 >/dev/null 2>&1
    sleep 2; dump
    verdict=$(python3 - /tmp/ui.xml "$tabtop" <<'PYR' 2>/dev/null || true
import re,sys
try: s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
except Exception: sys.exit(0)
fallback=int(sys.argv[2]) if len(sys.argv)>2 and sys.argv[2].isdigit() else 2183
nodes=[]
for m in re.finditer(r'text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s):
    t=m.group(1); x1,y1,x2,y2=map(int,m.groups()[1:])
    nodes.append((t,y1,y2))
TABS=('رئيسية','ورقك','مواصلات','صلاتك','حسابي','Home','Papers','Transit','Prayer','Account')
# عناقيد لابلات التابات: أسماء الأقسام بتتشارك مع التابات، فالعنقود اللي فيه ٣ على الأقل والأوطى هو الشريط
ys=sorted(y1 for t,y1,y2 in nodes if t.strip() in TABS)
clusters=[]
for y in ys:
    if clusters and y-clusters[-1][-1]<=60: clusters[-1].append(y)
    else: clusters.append([y])
tab_rows=[c for c in clusters if len(c)>=3]
tabtop=(max(tab_rows[-1])-100) if tab_rows else fallback
head=0; instr=0
for t,y1,y2 in nodes:
    if 'أقسام رفيق' in t or 'Rafeeq sections' in t: head=max(head,y2)
    if t.startswith('اختار قسم') or 'Tap a section' in t or 'Choose a section' in t: instr=max(instr,y2)
skip=('تم','Done','خصّص الرئيسية','Customize home','اسحب للترتيب','Drag to reorder')+TABS
cands=[(t,y1,y2) for t,y1,y2 in nodes
       if y1>max(head,instr) and y2<tabtop and len(t.strip())>1
       and not any(k in t for k in skip)
       and not t.startswith('اختار قسم')]
if cands:
    t,y1,y2=cands[0]
    print('IN', t.replace('|','/'), y1, y2, 'tabtop', tabtop)
else:
    print('OUT tabtop', tabtop)
PYR
)
    case "$verdict" in
      IN*)
        echo "--- [REORDER] تمرير $((i+1))/3: أول اسم قسم في الكادر فوق شريط التابات — $verdict" >> "$J"
        return 0 ;;
      *)
        echo "--- [REORDER] تمرير $((i+1))/3 من ($lastxy) بـ420px — $verdict" >> "$J" ;;
    esac
    i=$((i+1))
    xy=$(python3 - /tmp/ui.xml <<'PYR' 2>/dev/null || true
import re,sys
try: s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
except Exception: sys.exit(0)
for m in re.finditer(r'text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s):
    t=m.group(1)
    if 'الأقسام الرئيسية' in t or 'Main sections' in t:
        x1,y1,x2,y2=map(int,m.groups()[1:]); print((x1+x2)//2,(y1+y2)//2); sys.exit(0)
PYR
)
    [ -n "${xy:-}" ] && lastxy="$xy"
  done
  echo "--- [REORDER] بعد ٣ تمريرات أول اسم قسم لسه مش فوق شريط التابات — الفريم مش دليل على ظهور الأقسام" >> "$J"
  return 0
}

sections_wait() { # sections_wait <tag> — يستنى نزول الأقسام من الـlive config قبل أي فريم رئيسية
  local tag=$1 i
  for i in 1 2 3 4 5 6 7 8 9 10; do
    dump
    if grep -qF 'الأقسام الرئيسية' /tmp/ui.xml 2>/dev/null || grep -qF 'Main sections' /tmp/ui.xml 2>/dev/null; then
      echo "--- [SECTIONS-$tag] العنوان («الأقسام الرئيسية» أو «Main sections») ظاهر بعد $((i-1)) محاولة (~$(( (i-1)*6 ))s)" >> "$J"
      return 0
    fi
    adb shell input swipe 585 1800 585 1200 300 >/dev/null 2>&1
    sleep 6
  done
  dump
  if grep -qF 'الأقسام الرئيسية' /tmp/ui.xml 2>/dev/null || grep -qF 'Main sections' /tmp/ui.xml 2>/dev/null; then
    echo "--- [SECTIONS-$tag] العنوان ظاهر في آخر محاولة" >> "$J"
    return 0
  fi
  echo "--- [SECTIONS-$tag] home rendered with zero sections — config not loaded (بحثت عن «الأقسام الرئيسية» و«Main sections»)" >> "$J"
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
LAYOUT_VER=v30   # علامة النسخة: بتتغيّر مع كل تعديل في الملف، وبتتطبع في أول سطر وآخر سطر من اللوج
{ echo "== layout $LAYOUT_VER $(date -u +%H:%M:%SZ)"; } > "$J" 2>&1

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
  reorder_show_tiles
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
  reorder_show_tiles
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
# التاب بار في الإنجليزي بيسمّي الرئيسية «Home» (HomeProfileChrome.kt:45)، والبحث «Search Rafeeq» (سطر ٥٠).
# بنضغط بالـcontent-desc بتاع التاب — مش بإحداثيات ثابتة (الرن 52376377023 طبع «دوسة تاب بإحداثيات (864,2140)»
# وطلع على تاب تاني، والفريم اتسمّى HOME-en وهو مش الرئيسية).
en_home() { # en_home — يرجّع 0 بس لو إحنا فعلًا على الرئيسية الإنجليزية
  local i xy
  for i in 1 2 3; do
    dump
    xy=$(python3 - /tmp/ui.xml <<'PYD' 2>/dev/null || true
import re,sys
try: s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
except Exception: sys.exit(0)
for m in re.finditer(r'content-desc="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s):
    d=m.group(1).strip()
    if d in ('Home','الرئيسية'):
        x1,y1,x2,y2=map(int,m.groups()[1:])
        if y1>1900:
            print((x1+x2)//2,(y1+y2)//2); sys.exit(0)
PYD
)
    if [ -n "${xy:-}" ]; then adb shell input tap $xy >/dev/null 2>&1; sleep 4; dump; fi
    # (٢٩ ديسمبر) علامة واحدة مش كفاية: «Search Rafeeq» كانت بتعدّى على شاشة المجتمع كمان، والفريم
    # اسمه HOME-en وفيه «Sign in to see community posts» (رن 52439162754 و52441738895). الشرط بقى
    # اتنين مع بعض: «Main sections» موجودة **و**كارت تسجيل الدخول بتاع المجتمع غايب.
    if grep -qF 'Main sections' /tmp/ui.xml 2>/dev/null && ! grep -qF 'Sign in to see community posts' /tmp/ui.xml 2>/dev/null; then return 0; fi
    sleep 2
  done
  # (٢٩ ديسمبر) لما ترجّع false، قول الشاشة اللي شافتها — عشان السبب يبقى مقروء من اللوج مش بالتخمين.
  echo "--- [EN] en_home=false — الشاشة اللي شافها: $(texts 2>/dev/null | tr '\n' '|' | cut -c1-300)" >> "$J" 2>&1
  return 1
}
my_lang light en
sheet_off || true
if en_home; then
  echo "--- [EN-$W] الرئيسية الإنجليزية اتفتحت من تاب Home (الضغط من حدود الليبل في الشجرة)" >> "$J"
  sleep 2; clear_overlays || true; top_of_home
  sections_wait "EN-$W" || true
  gate_off || true; clear_overlays || true
  # اللقطة على نفس الشجرة اللي اتأكدت: صفر ضغطات بين التحقق والتصوير (main، ٢٩ ديسمبر).
  dump
  if grep -qF 'Main sections' /tmp/ui.xml 2>/dev/null && ! grep -qF 'Sign in to see community posts' /tmp/ui.xml 2>/dev/null; then
    { echo "--- [EN-$W] التحقق: «Main sections» موجودة و«Sign in to see community posts» غايبة — نفس الشجرة اللي معاها اللقطة"; echo "--- [EN-$W] صف العنوان:"; head_row; } >> "$J" 2>&1
    cap "HOME-en-${W}dp"
  else
    echo "--- [EN-$W] الشرطين مش متحققين — الفريم مش هيتسمّى HOME · اللي على الشاشة: $(texts | tr '\n' '|' | cut -c1-400)" >> "$J"
    cap "EN-other-${W}dp"
  fi
else
  dump
  echo "--- [EN-$W] مش قادر أوصل الرئيسية الإنجليزية — الفريم مش هيتسمّى HOME · اللي على الشاشة: $(texts | tr '\n' ' | ' | cut -c1-400)" >> "$J"
  gate_off || true; cap "EN-other-${W}dp"
fi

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
log "layout $LAYOUT_VER done: $(date -u +%H:%M:%SZ)"
