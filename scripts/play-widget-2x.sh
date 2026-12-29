#!/usr/bin/env bash
# ودجت الصلاة ١١٠×١١٠dp على تكبير خط ٢× (فرع fix/widget-seconds-countdown، ٢٩ ديسمبر).
# المطلوب: إثبات إن حرف «م» مابقاش مقصوص وإن الشريط الزايد اللي كان تحت اتشال — والفريم من الهوم
# سكرين الحقيقي (لانشر)، مش من QA activity جوه التطبيق.
# بنسجّل كل نسخ الودجت اللي المنتقي عارضها بمقاساتها، وبنختار أصغر نسخة فيها «الصلاة» (المفروض ٢×٢ = ١١٠).
# لو ١١٠ مش موجود، الفريم بيتصوّر برضه وبيتكتب بالحرف إنه مقاس كذا — وميتقدّمش على إنه إثبات ١١٠.
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app
mkdir -p "$OUT"
log() { echo "[playwidget] $*"; printf '%s\n' "[playwidget] $*" >> "$OUT/run.log" 2>/dev/null; true; }
shot() { adb shell screencap -p /sdcard/pw.png >/dev/null 2>&1 && adb pull /sdcard/pw.png "$OUT/$1.png" >/dev/null 2>&1 && log "shot $1"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
texts() { python3 - /tmp/ui.xml <<'PYT' 2>/dev/null || true
import sys, xml.etree.ElementTree as ET
try: t=ET.parse(sys.argv[1])
except Exception: sys.exit(0)
for n in t.iter('node'):
    s=(n.get('text') or '')+' '+(n.get('content-desc') or '')
    if s.strip(): print(s.strip())
PYT
}
tap_label() { local xy; xy=$(python3 - /tmp/ui.xml "$@" <<'PYX' 2>/dev/null || true
import sys, re, xml.etree.ElementTree as ET
try: t=ET.parse(sys.argv[1])
except Exception: sys.exit(0)
want=sys.argv[2:]
best=None
for n in t.iter('node'):
    hay=((n.get('text') or '')+' '+(n.get('content-desc') or ''))
    if not any(w in hay for w in want): continue
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1,y1,x2,y2=map(int,m.groups())
    if x2-x1<2 or y2-y1<2: continue
    best=((x1+x2)//2,(y1+y2)//2)
if best: print(*best)
PYX
)
  [ -n "${xy:-}" ] || return 1; adb shell input tap $xy; return 0; }

adb shell wm size 1080x2167 >/dev/null 2>&1
adb shell wm density 440 >/dev/null 2>&1
adb shell cmd uimode night no >/dev/null 2>&1
adb shell settings put system font_scale 2.0 >/dev/null 2>&1
sleep 4
log "font_scale=$(adb shell settings get system font_scale 2>/dev/null | tr -d '\r') uimode=$(adb shell cmd uimode night 2>/dev/null | tr -d '\r')"

place_and_shoot() { # place_and_shoot <name>
  local name=$1
  adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 3
  local opened=0
  for pt in "540 1500" "540 400" "200 2000"; do
    set -- $pt
    adb shell input swipe "$1" "$2" "$1" "$2" 1400 >/dev/null 2>&1; sleep 3
    dump
    if tap_label "الودجات" "ودجات" "Widgets" "Widget"; then opened=1; break; fi
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 1
  done
  [ "$opened" = 1 ] || { log "$name: picker did not open"; return 1; }
  sleep 4; dump
  for i in 1 2 3 4 5 6; do dump; grep -q "رفيق" /tmp/ui.xml && break; adb shell input swipe 540 1800 540 900 300 >/dev/null 2>&1; sleep 2; done
  # الضغط على «رفيق» ممكن ياخد على قايمة التطبيقات نفسها لو النقرة وقعت على صف تاني — بنعيد المحاولة
  # لحد تلات مرات مع تمرير، وبنسجّل الشجرة كل مرة (رن 52172649599 وقف هنا: القايمة فضلت على التطبيقات).
  local opened_app=0
  for attempt in 1 2 3; do
    if tap_label "رفيق"; then sleep 3; dump; opened_app=1; break; fi
    adb shell input swipe 540 1700 540 900 300 >/dev/null 2>&1; sleep 2; dump
  done
  [ "$opened_app" = 1 ] || { cp /tmp/ui.xml "$OUT/$name-picker.xml" 2>/dev/null; log "$name: رفيق not in the picker"; return 1; }
  cp /tmp/ui.xml "$OUT/$name-apps.xml" 2>/dev/null
  # المعاينات تحتاج تمرير: البطاقات مش كلها على الشاشة، والقائمة بتفتح من فوق.
  for i in 1 2 3 4 5 6 7 8; do
    sleep 2; dump
    grep -qE 'مواقيت الصلاة|الصلاة' /tmp/ui.xml && break
    adb shell input swipe 540 1700 540 700 300 >/dev/null 2>&1
  done
  cp /tmp/ui.xml "$OUT/$name-previews.xml" 2>/dev/null
  # كل نسخة في المنتقي بمقاسها — ده اللي بيقول أي مقاسات موجودة فعلًا (طلب الأب، ٢٩ ديسمبر).
  python3 - /tmp/ui.xml > "$OUT/previews.txt" 2>/dev/null <<'PYL' || true
import sys, re, xml.etree.ElementTree as ET
t=ET.parse(sys.argv[1])
for n in t.iter('node'):
    hay=((n.get('content-desc') or '')+' '+(n.get('text') or '')).strip()
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m or not hay: continue
    x1,y1,x2,y2=map(int,m.groups())
    print("%dx%d  %s" % (x2-x1, y2-y1, hay[:120]))
PYL
  log "$name: previews.txt فيه $(wc -l < "$OUT/previews.txt" 2>/dev/null || echo 0) سطر"
  local PT
  PT=$(python3 - /tmp/ui.xml <<'PYA' 2>/dev/null || true
import sys, re, xml.etree.ElementTree as ET
try: t=ET.parse(sys.argv[1])
except Exception: sys.exit(0)
best=None
for n in t.iter('node'):
    hay=((n.get('content-desc') or '')+' '+(n.get('text') or ''))
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1,y1,x2,y2=map(int,m.groups())
    if ('أوقات الصلاة' in hay or 'مواقيت الصلاة' in hay) and (y2-y1)>80 and (x2-x1)>80:
        if best is None or (x2-x1)*(y2-y1)<(best[2]-best[0])*(best[3]-best[1]): best=(x1,y1,x2,y2)
print(" ".join(map(str,best)) if best else "")
PYA
)
  [ -n "${PT:-}" ] || { log "$name: prayer preview not in the tree"; return 1; }
  set -- $PT
  local pcx=$(( ($1+$3)/2 )) pcy=$(( ($2+$4)/2 ))
  log "$name: preview rect $1,$2..$3,$4 -> drag from $pcx,$pcy"
  # على خط ٢× القائمة أكبر والسحب بيحتاج وقت أطول، والإفلات عند ٨٠٠ بيقع على شريط البحث.
  adb shell input draganddrop "$pcx" "$pcy" 540 1000 3000 >/dev/null 2>&1; sleep 6
  dump
  if ! grep -q 'القاهرة\|باقي على' /tmp/ui.xml; then
    log "$name: أول سحب مامسكش — محاولة تانية"
    adb shell input draganddrop "$pcx" "$pcy" 540 900 3500 >/dev/null 2>&1; sleep 6
  fi
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
  adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 4
  shot "$name"
  dump; log "$name: home says $(texts | head -c 160 | tr '\n' ' ')"
  # تسريب ٤×٢ ← ٢×٢ (قرار الوالد، ٢٩ ديسمبر): المستخدم بيسحب المقبض. بنضغط مطوّل على الودجت
  # وبعدين بنسحب من الحد السفلي لفوق، ونسجّل شجرة اللانشر عشان مقاس الودجت يبقى رقم من الجهاز.
  adb shell input swipe 440 800 440 800 900 >/dev/null 2>&1; sleep 3
  dump; cp /tmp/ui.xml "$OUT/$name-resize-before.xml" 2>/dev/null
  adb shell input swipe 440 1127 440 900 1500 >/dev/null 2>&1; sleep 3
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
  adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 3
  dump; cp /tmp/ui.xml "$OUT/$name-resize-after.xml" 2>/dev/null
  python3 - /tmp/ui.xml > "$OUT/resize-bounds.txt" 2>/dev/null <<'PYR' || true
import sys, re, xml.etree.ElementTree as ET
t=ET.parse(sys.argv[1])
for n in t.iter('node'):
    pkg=n.get('package') or ''
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if 'rafeeq' in pkg and m:
        x1,y1,x2,y2=map(int,m.groups())
        print("widget bounds %d,%d..%d,%d  => %dx%d px  = %.0fx%.0f dp" % (x1,y1,x2,y2,x2-x1,y2-y1,(x2-x1)/2.75,(y2-y1)/2.75))
PYR
  log "resize: $(cat "$OUT/resize-bounds.txt" 2>/dev/null | head -3 | tr '\n' ' ')"
  shot "$name-resized" || log "resize: shot الفريم بعد التسريب فشل"
  if grep -q 'القاهرة\|باقي على' /tmp/ui.xml; then
    log "$name: الودجت على الشاشة"
  else
    log "$name: الودجت مش على الشاشة — الفريم مش إثبات"
    echo "FAILED: $name — مفيش ودجت على الشاشة" >> "$OUT/widget2x.txt"
  fi
  return 0
}

# فاتح: القص والشريط الزايد بيبانوا أوضح في الفاتح، واللانشر في وضع النهار.
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 6
adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 3
place_and_shoot widget2x-110 || log "widget2x-110: الوضع فشل — شوف السطور فوق"
if [ -s "$OUT/widget2x-110.png" ]; then
  L=$(convert "$OUT/widget2x-110.png" -alpha off -colorspace Gray -format "%[fx:mean]" info: 2>/dev/null || echo nan)
  log "widget2x-110: lum=$L"
  echo "widget2x-110 lum=$L" >> "$OUT/widget2x.txt"
fi
log "done"
exit 0
