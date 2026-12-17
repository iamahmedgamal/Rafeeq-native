#!/usr/bin/env bash
# إثبات الودجت على شاشة رئيسية حقيقية + تبديل الخلفية + فحص لمس الآية — كله على نفس الهاش.
# (١) بنحط ودجت الصلاة من قايمة ودجات اللانشر بـdraganddrop (السحب العادي بـswipe ما اشتغلش)،
#     وبنكبّره/نصغّره للمقاسات الأربعة.
# (٢) بنبدّل صورة الخلفية من التفضيلات ونصوّر قبل/بعد.
# (٣) بنسحب قاعدة بيانات الآيات من الجهاز ونفحص جدول glyphs، وبنجرّب ضغطة مطوّلة بـmotionevent.
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app
mkdir -p "$OUT"
log() { echo "[wproof] $*"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
shot() { adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; }
keep() { cp /tmp/ui.xml "$OUT/$1.xml" 2>/dev/null || true; }
texts() { python3 - /tmp/ui.xml <<'PY'
import sys, xml.etree.ElementTree as ET
try: t = ET.parse(sys.argv[1])
except Exception: print(""); raise SystemExit
seen = []
for n in t.iter('node'):
    for k in ('text', 'content-desc'):
        v = (n.get(k) or '').strip()
        if v and v not in seen: seen.append(v)
print(" | ".join(seen))
PY
}
tap() { local xy; xy=$(python3 scripts/tap-label.py /tmp/ui.xml "$@" 2>/dev/null || true); [ -n "${xy:-}" ] || return 1; set -- $xy; adb shell input tap "$1" "$2"; }
clear_overlays() { local i; for i in 1 2 3; do dump; if tap "GOT IT" || tap "فهمت" || tap "إغلاق"; then sleep 2; else return 1; fi; done; }
widget_box() { # اطبع حدود ودجت الصلاة على الشاشة الرئيسية (أوسع عقدة فيها الوقت/الصلاة)
  python3 - /tmp/ui.xml <<'PY'
import sys, re, xml.etree.ElementTree as ET
t=ET.parse(sys.argv[1])
best=None
for n in t.iter('node'):
    p=(n.get('package') or '')
    hay=((n.get('text') or '')+' '+(n.get('content-desc') or ''))
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1,y1,x2,y2=map(int,m.groups())
    if any(k in hay for k in ('الفجر','الظهر','العصر','المغرب','العشاء','الشروق','مواقيت','بكرة')) or (':' in hay and 'eg.rafeeq.app' in p):
        if best is None or (x2-x1)*(y2-y1) > (best[2]-best[0])*(best[3]-best[1]):
            best=(x1,y1,x2,y2)
print(" ".join(map(str,best)) if best else "")
PY
}

adb wait-for-device
adb shell wm size 1170x2532 >/dev/null 2>&1
adb shell wm density 480 >/dev/null 2>&1
if ! adb shell pm list packages | grep -q "package:$PKG"; then
  NEW_APK=$(ls app/build/outputs/apk/*/debug/*.apk | head -1)
  adb install -r "$NEW_APK" 2>&1 | tail -1
fi
for perm in android.permission.ACCESS_FINE_LOCATION android.permission.ACCESS_COARSE_LOCATION android.permission.POST_NOTIFICATIONS; do
  adb shell pm grant "$PKG" "$perm" >/dev/null 2>&1 || true
done
printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string></map>' > /tmp/rafeeq_local.xml
adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
adb shell run-as "$PKG" mkdir -p shared_prefs
adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml

# ============ ٠) منطقة الجهاز: مصر ============
# الإيميوليتر بيقوم على America/Los_Angeles، والمستخدم في القاهرة. الودجت بيعرض المنطقة اللي في
# الـsnapshot، فبنظبط منطقة الجهاز زي جهاز حقيقي في مصر — ده تصحيح بيئة اختبار مش تزوّق.
adb root >/dev/null 2>&1 || true
sleep 2
adb shell settings put global auto_time_zone 0 >/dev/null 2>&1 || true
adb shell "su 0 setprop persist.sys.timezone Africa/Cairo" >/dev/null 2>&1 || adb shell setprop persist.sys.timezone Africa/Cairo >/dev/null 2>&1 || true
sleep 3
log "device zone: $(adb shell getprop persist.sys.timezone < /dev/null 2>/dev/null | tr -d '\r')"
log "device date: $(adb shell date < /dev/null 2>/dev/null | tr -d '\r')"

# ============ ١) الودجت على الشاشة الرئيسية ============
# المحاولة التانية للمكان: geo fix وmock_location **قبل** ما التطبيق يشتغل (المحاولة الأولى كانت بعده
# والتطبيق كتب place فاضي).
adb shell appops set "$PKG" android:mock_location allow >/dev/null 2>&1 || true
adb emu geo fix 31.2357 30.0444 >/dev/null 2>&1 || true
sleep 2
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 14
clear_overlays || true
tap "الرئيسية" >/dev/null 2>&1 || true; sleep 4
log "snapshot seeded: $(adb shell run-as "$PKG" grep -c snapshot shared_prefs/rafeeq_widget.xml < /dev/null 2>/dev/null | tr -d '\r')"

# زر «اسأل رفيق»: دايرة R بلا نص (قرار أحمد 7 ديسمبر، تأكد 13 ديسمبر). بنقيس حدود اللمس من الشجرة
# ونطبع النص/الوصف، عشان الإثبات يكون من الواجهة نفسها مش من الأرقام في الكود.
dump; shot 01-ask-fab; keep 01-ask-fab; texts > "$OUT/01-ask-fab-text.txt"
python3 - /tmp/ui.xml > "$OUT/01-ask-fab-bounds.txt" <<'PYEOF'
import sys, re, xml.etree.ElementTree as ET
try: t = ET.parse(sys.argv[1])
except Exception: print("no tree"); raise SystemExit
for n in t.iter('node'):
    cd = (n.get('content-desc') or '').strip()
    if cd == 'اسأل رفيق':
        b = re.findall(r'\d+', n.get('bounds') or '')
        if len(b) == 4:
            x1, y1, x2, y2 = map(int, b)
            print("content-desc=%s bounds=%s size=%dx%d" % (cd, n.get('bounds'), x2 - x1, y2 - y1))
        else:
            print("content-desc=%s bounds=%s" % (cd, n.get('bounds')))
        print("text=%r" % (n.get('text') or ''))
        break
else:
    print("no node with content-desc")
PYEOF
log "ask fab: $(tr '\n' ' ' < "$OUT/01-ask-fab-bounds.txt")"

# الإيميوليتر مالوش مكان، فالتطبيق بيكتب snapshot من غير place والودجت بيرسم حالته الفاضية
# («افتح رفيق عشان نعرف مكانك») — وده سلوك سليم مش عيب. عشان نشوف الرسم الحقيقي (مواقيت وعدّاد
# وشريط تقدّم) بندّي الإيميوليتر إحداثيات القاهرة الأول، ولو التطبيق لسه من غير place بنكتب
# snapshot بنفس الشكل اللي PrayerWidgetPush بيكتبه (نفس المفاتيح) — الرسم بيفضل من مساره الحقيقي.
adb emu geo fix 31.2357 30.0444 >/dev/null 2>&1 || true
sleep 6
APP_SNAP=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_widget.xml < /dev/null 2>/dev/null | tr -d '\r')
echo "$APP_SNAP" > "$OUT/wproof-app-snapshot.xml"
log "app snapshot has place: $(printf '%s' "$APP_SNAP" | grep -c '\\"place\\":\\"[^\\"]' || true)"
# باك prayerCard لازم يكون متثبت على الجهاز عشان الخلفية توصل للكارت والودجت
adb shell run-as "$PKG" ls -R files/datapacks < /dev/null 2>/dev/null | tr -d '\r' | tee "$OUT/wproof-datapacks.txt" >/dev/null
log "datapacks: $(head -c 300 "$OUT/wproof-datapacks.txt")"
BG_NOW=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_widget.xml < /dev/null 2>/dev/null | tr -d '\r' | grep -o 'name="bg">[^<]*' | head -1)
log "KEY_BG now: ${BG_NOW:-none}"
# ساعة الجهاز وتاريخ آخر كتابة لملف الودجت — الحالتين اللي بيفرقوا في WidgetState.NoTimes
log "device date: $(adb shell date < /dev/null 2>/dev/null | tr -d '\r')"
adb shell run-as "$PKG" ls -l shared_prefs/rafeeq_widget.xml < /dev/null 2>/dev/null | tr -d '\r' | tee "$OUT/wproof-widget-prefs-mtime.txt" >/dev/null
log "widget prefs: $(cat "$OUT/wproof-widget-prefs-mtime.txt")"
adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/wproof-card-before.png" >/dev/null 2>&1

# التطبيق بقى بياخد المكان (شاشة الرئيسية عرضت «القاهرة»)، فمش بنكتب snapshot بإيدنا.
if [ "${HAND_SNAPSHOT:-0}" = 1 ]; then
python3 - > /tmp/snap.json <<'PY4'
import json, datetime, zoneinfo
z = zoneinfo.ZoneInfo("Africa/Cairo")
now = datetime.datetime.now(z)
days = []
for i in range(3):
    d = (now + datetime.timedelta(days=i)).date()
    days.append({"dateKey": d.isoformat(), "hijri": "١٤ رجب ١٤٤٨",
                 "fajr": "05:42", "sunrise": "07:05", "dhuhr": "12:03",
                 "asr": "14:41", "maghrib": "17:02", "isha": "18:20"})
print(json.dumps({"version": 1, "place": "القاهرة", "method": "الهيئة المصرية العامة للمساحة",
                  "timezone": "Africa/Cairo", "dhikr": ["سبحان الله وبحمده", "لا إله إلا الله"],
                  "days": days}, ensure_ascii=False))
PY4
python3 - <<'PY5'
import html
snap = open('/tmp/snap.json', encoding='utf-8').read().strip()
xml = ('<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map>\n'
       '    <string name="snapshot">' + html.escape(snap, quote=False) + '</string>\n</map>\n')
open('/tmp/rafeeq_widget.xml', 'w', encoding='utf-8').write(xml)
print('snapshot written', len(snap), 'chars')
PY5
adb push /tmp/rafeeq_widget.xml /data/local/tmp/rafeeq_widget.xml >/dev/null 2>&1
adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_widget.xml shared_prefs/rafeeq_widget.xml
log "widget prefs now: $(adb shell run-as "$PKG" cat shared_prefs/rafeeq_widget.xml < /dev/null 2>/dev/null | tr -d '\r' | head -c 120)"
fi

adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 3
# الضغط المطوّل على مكان فاضي بيفتح قايمة الرئيسية، ومنها «الودجات». القايمة ممكن متفتحش من
# أول نقطة (اللانشر بيفتح قايمة التطبيق لو النقطة وقعت على أيقونة)، فبنجرّب تلات نقط، وبنكتب
# شجرة كل محاولة في الأرتيفاكت عشان لو فشلت نعرف الشاشة كان فيها إيه بالظبط.
opened=0
for pt in "585 1500" "585 400" "200 2200"; do
  set -- $pt
  adb shell input swipe "$1" "$2" "$1" "$2" 1400; sleep 3
  dump; shot "wproof-home-longpress-$1-$2"; keep "wproof-home-longpress-$1-$2"
  texts > "$OUT/wproof-home-longpress-$1-$2-text.txt"
  log "after long-press $1,$2: $(texts | head -c 220)"
  if tap "الودجات" "ودجات" "Widgets" "Widget"; then opened=1; log "picker opened from $1,$2"; break; fi
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 1
done
if [ "$opened" = 1 ]; then
  sleep 4; dump; log "picker apps: $(texts | head -c 160)"
  for i in 1 2 3 4 5 6; do dump; grep -q "رفيق" /tmp/ui.xml && break; adb shell input swipe 585 1900 585 900 300; sleep 2; done
  if tap "رفيق"; then
    # المعاينات بتاخد وقت لحد ما تترسم — بنستنى لحد ١٢ ثانية بدل ما نفترض ٣
    for i in 1 2 3 4 5 6; do
      sleep 2; dump
      grep -q 'مواقيت الصلاة' /tmp/ui.xml && break
    done
    keep wproof-picker-open; texts > "$OUT/wproof-picker-open-text.txt"
    log "picker open: $(head -c 200 "$OUT/wproof-picker-open-text.txt")"
  fi
  PT=$(python3 - /tmp/ui.xml <<'PYA'
import sys, re, xml.etree.ElementTree as ET
t=ET.parse(sys.argv[1]); best=None
for n in t.iter('node'):
    hay=((n.get('content-desc') or '')+' '+(n.get('text') or ''))
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1,y1,x2,y2=map(int,m.groups())
    if 'مواقيت الصلاة' in hay and (y2 - y1) > 150 and (x2 - x1) > 300:
        if best is None or (x2 - x1) * (y2 - y1) > (best[2] - best[0]) * (best[3] - best[1]):
            best=(x1,y1,x2,y2)
print(" ".join(map(str,best)) if best else "")
PYA
)
  log "preview bounds: ${PT:-NOT-IN-TREE}"
  if [ -n "${PT:-}" ]; then
    set -- $PT
    log "preview box: $1,$2 -> $3,$4"
    PCX=$(( ($1+$3)/2 )); PCY=$(( ($2+$4)/2 ))
    log "long-press the preview centre $PCX,$PCY then drag to the home centre"
    adb shell input draganddrop "$PCX" "$PCY" 585 800 1800 >/dev/null 2>&1
    sleep 6
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
    adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 3
    dump; shot wproof-home-placed; keep wproof-home-placed; texts > "$OUT/wproof-home-placed-text.txt"
    BOX=$(widget_box)
    if [ -z "${BOX:-}" ]; then
      log "draganddrop placed nothing; holding the preview down and moving it"
      adb shell "input motionevent DOWN $PCX $PCY; sleep 1; input motionevent MOVE $PCX $(( PCY - 12 )); sleep 1; input motionevent MOVE $(( (PCX + 585) / 2 )) 1200; sleep 1; input motionevent MOVE 585 800; sleep 1; input motionevent UP 585 800" >/dev/null 2>&1
      sleep 6
      adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
      adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 3
      dump; shot wproof-home-placed2; keep wproof-home-placed2; texts > "$OUT/wproof-home-placed2-text.txt"
      BOX=$(widget_box)
    fi
    log "widget box on home: ${BOX:-none}"
    if [ -n "${BOX:-}" ]; then
      shot wproof-size-4x2; cp /tmp/ui.xml "$OUT/wproof-size-4x2.xml" 2>/dev/null || true
      log "4x2 box: $BOX"
      # كل خطوة: ضغطة مطوّلة على الودجت (بتظهر مقابض التحجيم)، وبعدها سحب المقبض اليمين-تحت.
      # أي خطوة مالهاش ودجت بتتسجّل وتتخطى بدل ما توقّع السكربت (ده اللي حصل في الرن اللي فات).
      size_step() {
        local name=$1 dw=$2 dh=$3 x1 y1 x2 y2 cx cy
        if [ -z "${BOX:-}" ]; then log "no widget box before $name"; return 0; fi
        set -- $BOX
        x1=$1; y1=$2; x2=$3; y2=$4
        cx=$(( (x1+x2)/2 )); cy=$(( (y1+y2)/2 ))
        adb shell input swipe "$cx" "$cy" "$cx" "$cy" 800; sleep 2
        adb shell input swipe "$x2" "$y2" $(( x2 + dw )) $(( y2 + dh )) 1200; sleep 3
        adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
        dump; shot "$name"; keep "$name"; log "$name box: $(widget_box)"
        BOX=$(widget_box)
      }
      size_step wproof-size-4x3 0 240
      size_step wproof-size-4x1 0 -420
      size_step wproof-size-2x2 -400 -80
      size_step wproof-size-4x2-back 400 500
      # ============ ٢) تبديل الخلفية ============
      adb push app/src/main/res/drawable-nodpi/cairo_metro_map_2024.jpg /data/local/tmp/bg2.jpg >/dev/null 2>&1
      adb shell run-as "$PKG" cp /data/local/tmp/bg2.jpg files/bg2.jpg >/dev/null 2>&1
      P=$(adb shell run-as "$PKG" pwd < /dev/null 2>/dev/null | tr -d '\r')
      log "app data dir: ${P:-unknown}"
      # المستقبل مش مُصدَّر (exported=false) فمفيش broadcast من الشِل؛ منبّه الدقيقة اللي المزوّد
      # بيجدوله هو اللي بيعيد الرسم، فبنستنى حدود دقيقة.
      sleep 5; adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 3
      shot wproof-bg-before; keep wproof-bg-before
      # اكتب المفتاح في تفضيلات الودجت
      python3 - "$OUT" <<'PY2'
import sys, os
print("bg key is written from the runner below")
PY2
      adb shell run-as "$PKG" sh -c 'cat shared_prefs/rafeeq_widget.xml' < /dev/null 2>/dev/null | tr -d '\r' > /tmp/wprefs.xml
      APP_DIR="${P:-/data/user/0/eg.rafeeq.app}"
      python3 - "$APP_DIR" <<'PY3'
import re, sys
p='/tmp/wprefs.xml'
s=open(p,encoding='utf-8').read()
key='<string name="bg">file:'+sys.argv[1]+'/files/bg2.jpg</string>'
if 'name="bg"' in s:
    s=re.sub(r'<string name="bg">[^<]*</string>', key, s)
else:
    s=s.replace('</map>', '    '+key+'\n</map>')
open('/tmp/wprefs2.xml','w',encoding='utf-8').write(s)
print('prefs rewritten')
PY3
      adb push /tmp/wprefs2.xml /data/local/tmp/wprefs2.xml >/dev/null 2>&1
      adb shell run-as "$PKG" cp /data/local/tmp/wprefs2.xml shared_prefs/rafeeq_widget.xml >/dev/null 2>&1
      log "waiting for the widget's own minute alarm to redraw"
      sleep 70
      adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 3
      shot wproof-bg-after; dump; keep wproof-bg-after
      log "bg after: $(widget_box)"
    else
      log "widget not on the home screen"
      shot wproof-home-noplace
    fi
  else
    log "NOT FOUND: prayer widget preview in the picker"
    shot wproof-picker-nopreview
  fi
else
  log "NOT FOUND: الودجات in the long-press menu"
fi

# ============ ٣) الآية: قارئ من غير قاعدة (السطر + «نزّلها») ← تنزيل ← ضغطة مطوّلة ============
open_reader() {
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true
  # المصحف جوه «صلاتك» (تاب الشريط التحتاني) — من غير الضغطة دي بنفضل على الرئيسية
  # و«المصحف» مش موجود (ده اللي حصل في رن 49901112200).
  adb shell input tap 351 2291 >/dev/null 2>&1; sleep 3
  clear_overlays || true
  tap "المصحف" >/dev/null 2>&1 || true; sleep 4
  clear_overlays || true
  tap "كمّل من هنا" >/dev/null 2>&1 || true; sleep 6
  clear_overlays || true
  dump
  if ! grep -q 'صفحة [0-9]* من المصحف' /tmp/ui.xml; then
    log "reader did not open on the first try; tapping صلاتك then المصحف again"
    tap "صلاتك" >/dev/null 2>&1 || true; sleep 3
    clear_overlays || true
    tap "المصحف" >/dev/null 2>&1 || true; sleep 4
    tap "كمّل من هنا" >/dev/null 2>&1 || true; sleep 6
    clear_overlays || true
    dump
  fi
  keep "$1"
  texts > "$OUT/$1-text.txt"
  log "$1: $(grep -o 'صفحة [0-9]* من المصحف' /tmp/ui.xml | head -1)"
}
db_size() { adb exec-out run-as "$PKG" stat -c %s files/mushaf/ayahinfo/ayahinfo_1280.db < /dev/null 2>/dev/null | tr -d '\r'; }

printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string><string name="rafeeq_last_mushaf_page">604</string></map>' > /tmp/rafeeq_local.xml
adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml

# (٠) فتحة أولى بالنت: الصفحة تتحفظ في الكاش والقاعدة تنزل
open_reader wproof-mushaf-first
log "reader: $(grep -o 'صفحة [0-9]* من المصحف' /tmp/ui.xml | head -1)"
for i in 1 2 3 4 5 6 7 8 9; do SZ=$(db_size); case "${SZ:-}" in ''|*[!0-9]*) SZ=0;; esac; log "db attempt $i: $SZ"; [ "$SZ" -gt 100000 ] && break; sleep 4; done
adb exec-out run-as "$PKG" cat files/mushaf/ayahinfo/ayahinfo_1280.db > /tmp/ayahinfo.db 2>/dev/null || true
sqlite3 /tmp/ayahinfo.db "select type||':'||name from sqlite_master order by name;" 2>&1 | head -10 | tee "$OUT/ayahinfo-tables.txt"
log "glyphs rows: $(sqlite3 /tmp/ayahinfo.db 'select count(*) from glyphs;' 2>&1 | head -1)"

# (أ) من غير قاعدة: امسح الملف واقطع النت، وارجع افتح القارئ (الصفحة في الكاش)
adb shell run-as "$PKG" rm -f files/mushaf/ayahinfo/ayahinfo_1280.db
# من غير ما نلمس الشبكة: بنقفل مجلد القاعدة للكتابة، فالتنزيل التلقائي بيفشل والملف بيفضل غايب
# — وده بالظبط حالة «جهاز لسه ما نزّلش بيانات الآيات».
adb shell run-as "$PKG" chmod 500 files/mushaf/ayahinfo
sleep 1
open_reader wproof-nodb-banner
shot wproof-nodb-banner; keep wproof-nodb-banner; texts > "$OUT/wproof-nodb-banner-text.txt"
log "no-db banner: $(grep -c 'محتاج بيانات الآيات' /tmp/ui.xml || true) | button: $(grep -c 'نزّلها' /tmp/ui.xml || true) | db: $(db_size)"

# (ب) رجّع النت واضغط «نزّلها»
adb shell run-as "$PKG" chmod 700 files/mushaf/ayahinfo
sleep 2
if tap "نزّلها"; then
  log "tapped نزّلها"
  sleep 4
  for i in 1 2 3 4 5 6 7 8 9; do SZ=$(db_size); case "${SZ:-}" in ''|*[!0-9]*) SZ=0;; esac; log "after retry db $i: $SZ"; [ "$SZ" -gt 100000 ] && break; sleep 5; done
  dump; shot wproof-after-retry; keep wproof-after-retry; texts > "$OUT/wproof-after-retry-text.txt"
  log "reader after retry: $(grep -o 'صفحة [0-9]* من المصحف' /tmp/ui.xml | head -1) | banner: $(grep -c 'محتاج بيانات الآيات' /tmp/ui.xml || true)"
else
  log "NOT FOUND: نزّلها button"
fi

# الضغطة المطوّلة — محاولة واحدة بالطريقة الصح: أمر swipe واحد بنفس النقطة 800ms
SEL=0
for pt in "585 1240" "585 1000"; do
  set -- $pt
  adb shell input swipe "$1" "$2" "$1" "$2" 800; sleep 3
  dump; shot "wproof-select-$1-$2"; keep "wproof-select-$1-$2"
  texts > "$OUT/wproof-select-$1-$2-text.txt"
  N=$(grep -c 'استمع من هنا' /tmp/ui.xml || true)
  log "long-press at $1,$2 -> actions row: $N | reader: $(grep -c 'صفحة 604 من المصحف' /tmp/ui.xml || true)"
  if [ "${N:-0}" -gt 0 ]; then SEL=1; cp /tmp/ui.xml "$OUT/wproof-mushaf-select.xml"; shot wproof-mushaf-select; break; fi
done
if [ "$SEL" = 1 ] && tap "تفسير"; then
  sleep 3; dump; shot wproof-mushaf-tafsir; keep wproof-mushaf-tafsir
  log "tafsir title: $(grep -o 'تفسير آيات صفحة [0-9]* ([^)]*)' /tmp/ui.xml | head -1)"
fi

adb logcat -d 2>/dev/null | grep -iE "RemoteViews|InflateException|Can't load|AppWidgetHost|ayahinfo|Ayahinfo|MushafArchive" | tail -60 > "$OUT/logcat-proof.txt" || true
log "done"

# ============ ٤) المواصلات بعد حزمة ميوز ٢: القطارات وسوبر جيت ============
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
clear_overlays || true
adb shell input tap 585 2291 >/dev/null 2>&1; sleep 3
clear_overlays || true
dump; shot 40-transit; keep 40-transit; texts > "$OUT/40-transit-text.txt"
log "transit: $(head -c 200 "$OUT/40-transit-text.txt")"
if tap "القطارات"; then
  sleep 3; dump; shot 41-trains-top; keep 41-trains-top; texts > "$OUT/41-trains-top-text.txt"
  log "trains top: $(head -c 200 "$OUT/41-trains-top-text.txt")"
  adb shell input swipe 585 1700 585 700 400; sleep 2
  dump; shot 41b-trains-scrolled; keep 41b-trains-scrolled; texts > "$OUT/41b-trains-scrolled-text.txt"
  log "trains scrolled: $(head -c 250 "$OUT/41b-trains-scrolled-text.txt")"
  # الزرار اسمه «اعرض القطارات» بالظبط، وبيبان بعد الطية — بنضغطه بالاسم الكامل ونستنى 12 ثانية
  if tap "اعرض القطارات" "اعرض"; then
    sleep 12; dump; shot 42-trains-result; keep 42-trains-result; texts > "$OUT/42-trains-result-text.txt"
    log "trains result: $(head -c 400 "$OUT/42-trains-result-text.txt")"
    if ! grep -qE "قطار [0-9]|رحلة|مقاعد|جنيه" /tmp/ui.xml; then
      log "no trips yet; scrolling and tapping again"
      adb shell input swipe 585 1800 585 900 400; sleep 3; dump
      tap "اعرض القطارات" "اعرض" >/dev/null 2>&1 || true; sleep 12
      dump; shot 42b-trains-result; keep 42b-trains-result; texts > "$OUT/42b-trains-result-text.txt"
      log "trains result 2: $(head -c 400 "$OUT/42b-trains-result-text.txt")"
    fi
  else
    log "SKIPPED 42-trains-result (no search button)"
  fi
else
  log "SKIPPED 41-trains (no القطارات chip)"
fi
# بحث المحطات بعد فلتر ميوز: بنفتح شيت محطة القيام وبنشوف القايمة كلها — مكاتب الصرف
# والاشتراكات المفروض مش ظاهرة، والاستثناء (محطة مستخدمة في رحلة) بيفضل.
# نرجع لتاب القطارات الأول، وبعدين نضغط خانة «محطة القيام» (القاهرة) — الضغط على «محطة القيام»
# لوحده مش بيفتح الشيت لأنها عنوان مش حقل.
tap "القطارات" >/dev/null 2>&1 || true; sleep 4; dump
tap "القاهرة" >/dev/null 2>&1 || true; sleep 4; dump
shot 44-station-sheet; keep 44-station-sheet; texts > "$OUT/44-station-sheet-text.txt"
log "station sheet: $(head -c 300 "$OUT/44-station-sheet-text.txt")"
log "forbidden words in the sheet: office=$(grep -c 'مكتب' /tmp/ui.xml || true) subs=$(grep -c 'اشتراكات' /tmp/ui.xml || true) tahs=$(grep -c 'متحصلات' /tmp/ui.xml || true)"
# «شبرا» بالعربي مش بتتبعت بـ`input text` (بيبعتها key events ASCII)، فبنجرّب اللاتيني الأول،
# ولو الخانة ما طلعتش نتايج بندوّر على «شبرا» في القايمة نفسها ونضغطها — الخانة بتتملى والنتايج تظهر.
adb shell input text "shubra" >/dev/null 2>&1 || true; sleep 3
dump
if ! tap "شبرا"; then
  log "station search: اللاتيني ما جابش «شبرا»، بننضّف الخانة وبننزل في القايمة"
  adb shell input keyevent KEYCODE_MOVE_END >/dev/null 2>&1 || true
  for _i in 1 2 3 4 5 6 7 8; do adb shell input keyevent KEYCODE_DEL >/dev/null 2>&1 || true; done
  sleep 2; dump
  for _i in 1 2 3 4 5 6; do
    if tap "شبرا"; then break; fi
    adb shell input swipe 585 1700 585 1000 300 >/dev/null 2>&1 || true; sleep 2; dump
  done
fi
sleep 4
dump; shot 44b-station-search; keep 44b-station-search; texts > "$OUT/44b-station-search-text.txt"
log "station search: $(head -c 300 "$OUT/44b-station-search-text.txt")"
log "forbidden words in results: office=$(grep -c 'مكتب' /tmp/ui.xml || true) subs=$(grep -c 'اشتراكات' /tmp/ui.xml || true) tahs=$(grep -c 'متحصلات' /tmp/ui.xml || true)"
log "shubra rows on screen: $(grep -c 'شبرا' /tmp/ui.xml || true)"

# حاسبة LRT: تبويب «قطار العاصمة» ← عدلي منصور ← مدينة الفنون والثقافة، والملحوظة تحت النتيجة.
tap "قطار العاصمة" >/dev/null 2>&1 || true; sleep 4; dump
shot 45-lrt-tab; keep 45-lrt-tab; texts > "$OUT/45-lrt-tab-text.txt"
log "lrt tab: $(head -c 300 "$OUT/45-lrt-tab-text.txt")"
tap "عدلي منصور" >/dev/null 2>&1 || true; sleep 3; dump
tap "مدينة الفنون والثقافة" >/dev/null 2>&1 || true; sleep 4; dump
shot 45-lrt-route; keep 45-lrt-route; texts > "$OUT/45-lrt-route-text.txt"
log "lrt route: $(head -c 400 "$OUT/45-lrt-route-text.txt")"

# آخر الشاشة: المساحة السفلية في ScreenScaffold (164dp = 84+48+32) المفروض تخلي الملحوظة تطلع
# كاملة فوق زر «اسأل رفيق» لما نوصل لآخر السكرول، والزر نفسه بيختفي مع النزول (AskFabRule).
# الإثبات من اللقطة مش من الكود: بنسحب ٣ مرات ونصوّر.
for i in 1 2 3; do adb shell input swipe 585 1900 585 700 300 >/dev/null 2>&1; sleep 2; done
dump; shot 46-lrt-bottom; keep 46-lrt-bottom; texts > "$OUT/46-lrt-bottom-text.txt"
log "lrt bottom: $(head -c 400 "$OUT/46-lrt-bottom-text.txt")"

tap "سوبر جيت" >/dev/null 2>&1 || true; sleep 4
dump; shot 43-superjet; keep 43-superjet; texts > "$OUT/43-superjet-text.txt"
log "superjet: $(head -c 200 "$OUT/43-superjet-text.txt")"
log "done"

# ============ ٥) شاشة الاشتراك: الباقات التلاتة والربع سنوية ============
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
clear_overlays || true
adb shell input tap 115 2291 >/dev/null 2>&1; sleep 4
clear_overlays || true
dump; shot 50-account; keep 50-account; texts > "$OUT/50-account-text.txt"
log "account: $(head -c 250 "$OUT/50-account-text.txt")"
if tap "رفيق Pro" "Pro" "الباقات" "اشترك" "ترقية"; then
  sleep 4; clear_overlays || true
  dump; shot 51-subscription; keep 51-subscription; texts > "$OUT/51-subscription-text.txt"
  log "subscription: $(head -c 400 "$OUT/51-subscription-text.txt")"
  adb shell input swipe 585 1700 585 900 400; sleep 2
  dump; shot 51b-subscription-scrolled; keep 51b-subscription-scrolled; texts > "$OUT/51b-subscription-text.txt"
  log "subscription scrolled: $(head -c 400 "$OUT/51b-subscription-text.txt")"
else
  log "NOT FOUND: the Pro row on the account screen"
fi
log "done"
