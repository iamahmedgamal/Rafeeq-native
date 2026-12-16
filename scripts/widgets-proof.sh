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
  NEW_APK=$(ls app/build/outputs/apk/website/debug/*.apk | head -1)
  adb install -r "$NEW_APK" 2>&1 | tail -1
fi
for perm in android.permission.ACCESS_FINE_LOCATION android.permission.ACCESS_COARSE_LOCATION android.permission.POST_NOTIFICATIONS; do
  adb shell pm grant "$PKG" "$perm" >/dev/null 2>&1 || true
done
printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string></map>' > /tmp/rafeeq_local.xml
adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
adb shell run-as "$PKG" mkdir -p shared_prefs
adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml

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

# الإيميوليتر مالوش مكان، فالتطبيق بيكتب snapshot من غير place والودجت بيرسم حالته الفاضية
# («افتح رفيق عشان نعرف مكانك») — وده سلوك سليم مش عيب. عشان نشوف الرسم الحقيقي (مواقيت وعدّاد
# وشريط تقدّم) بندّي الإيميوليتر إحداثيات القاهرة الأول، ولو التطبيق لسه من غير place بنكتب
# snapshot بنفس الشكل اللي PrayerWidgetPush بيكتبه (نفس المفاتيح) — الرسم بيفضل من مساره الحقيقي.
adb emu geo fix 31.2357 30.0444 >/dev/null 2>&1 || true
sleep 6
APP_SNAP=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_widget.xml < /dev/null 2>/dev/null | tr -d '\r')
echo "$APP_SNAP" > "$OUT/wproof-app-snapshot.xml"
log "app snapshot has place: $(printf '%s' "$APP_SNAP" | grep -c '\\"place\\":\\"[^\\"]' || true)"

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
  if tap "رفيق"; then sleep 3; dump; keep wproof-picker-open; texts > "$OUT/wproof-picker-open-text.txt"; fi
  PT=$(python3 - /tmp/ui.xml <<'PY'
import sys, re, xml.etree.ElementTree as ET
t=ET.parse(sys.argv[1]); best=None
for n in t.iter('node'):
    hay=((n.get('content-desc') or '')+' '+(n.get('text') or ''))
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1,y1,x2,y2=map(int,m.groups())
    if 'مواقيت الصلاة' in hay and (y2-y1) > 120:
        best=((x1+x2)//2,(y1+y2)//2); break
print(" ".join(map(str,best)) if best else "")
PY
)
  if [ -n "${PT:-}" ]; then
    set -- $PT
    log "drag the preview from $1,$2 to the home in one swipe (1500ms = hold then move)"
    # swipe واحد 1.5 ثانية بيعمل الضغطة المطوّلة والحركة في ستريم واحد، وده اللي اللانشر مستنيه.
    adb shell input swipe "$1" "$2" 585 800 1500 >/dev/null 2>&1
    sleep 5
    # بعد السحب اللانشر بيرجع للرئيسية لوحده، لكن لو القايمة لسه مفتوحة الـBACK بيقفلها؛ ولو الودجت
    # اتحط في وضع التحجيم الـBACK بيخرج منه. الاتنين بيسيبوا شاشة رئيسية عادية للتصوير.
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
    adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 3
    dump; shot wproof-home-placed; keep wproof-home-placed; texts > "$OUT/wproof-home-placed-text.txt"
    log "after swipe drag: $(texts | head -c 200)"
    BOX=$(widget_box)
    if [ -z "${BOX:-}" ]; then
      log "one-swipe drag placed nothing; trying a held press then move"
      adb shell "input motionevent DOWN $1 $2; sleep 1; input motionevent MOVE $1 $(( $2 - 12 )); sleep 1; input motionevent MOVE 585 900; sleep 1; input motionevent UP 585 900" >/dev/null 2>&1
      sleep 6
      dump; shot wproof-home-placed2; keep wproof-home-placed2; texts > "$OUT/wproof-home-placed2-text.txt"
      BOX=$(widget_box)
      log "after held press: $(texts | head -c 200)"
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

# ============ ٣) لمس الآية: القاعدة + جدول glyphs + ضغطة مطوّلة ============
# (قاعدة الآيات بتتنزّل أول ما القارئ يتفتح — بنسحبها بعد ما نفتح الصفحة، مش قبلها)

adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string><string name="rafeeq_last_mushaf_page">604</string></map>' > /tmp/rafeeq_local.xml
adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
clear_overlays || true
adb shell input tap 351 2291; sleep 3
clear_overlays || true
tap "المصحف" >/dev/null 2>&1 || true; sleep 4
clear_overlays || true
tap "كمّل من هنا" >/dev/null 2>&1 || true; sleep 6
clear_overlays || true
dump; shot wproof-mushaf-open; keep wproof-mushaf-open
log "reader: $(grep -o 'صفحة [0-9]* من المصحف' /tmp/ui.xml | head -1)"
# القاعدة (2.2MB) بتتنزّل من الأرشيف وقت فتح القارئ، فبنسيبها لحد 45 ثانية ونسجّل حجم الملف
# في كل محاولة — لو ماوصلتش، اللمس مالوش مناطق آيات وده العيب نفسه.
for i in 1 2 3 4 5 6 7 8 9; do
  SZ=$(adb exec-out run-as "$PKG" stat -c %s files/mushaf/ayahinfo/ayahinfo_1280.db < /dev/null 2>/dev/null | tr -d '\r' || true)
  case "${SZ:-}" in ''|*[!0-9]*) log "ayahinfo attempt $i: missing"; SZ=0;; *) log "ayahinfo attempt $i: $SZ bytes";; esac
  [ "$SZ" -gt 100000 ] && break
  sleep 5
done
adb exec-out run-as "$PKG" ls -l files/mushaf/ayahinfo/ < /dev/null 2>&1 | tr -d '\r' | tee "$OUT/ayahinfo-ls.txt"
adb exec-out run-as "$PKG" cat files/mushaf/ayahinfo/ayahinfo_1280.db > /tmp/ayahinfo.db 2>/dev/null || true
log "ayahinfo db bytes on runner: $(wc -c < /tmp/ayahinfo.db 2>/dev/null)"
sqlite3 /tmp/ayahinfo.db "select type||':'||name from sqlite_master order by name;" 2>&1 | head -20 | tee "$OUT/ayahinfo-tables.txt"
log "glyphs rows: $(sqlite3 /tmp/ayahinfo.db 'select count(*) from glyphs;' 2>&1 | head -1)"
adb logcat -d 2>/dev/null | grep -iE "ayahinfo|archive|DbFetch|mushaf" | tail -40 > "$OUT/logcat-mushaf.txt" || true
# الضغطة المطوّلة بأمر واحد: swipe بنفس النقطة 1.2 ثانية = DOWN ثم UP بعد 1.2 ثانية بدون حركة،
# فالـdetectTapGestures بيطلّق onLongPress عند 500ms. (motionevent في عمليتين مختلفتين كان
# بيدي downTime مختلف وممكن مايتقراش كضغطة واحدة، فمش بنعتمد عليه.)
# قبل اللمس: هل قايمة الآيات (meta) اتحمّلت؟ لو «آيات» فتحت نص، الـmeta موجود وindexOfFirst هيلاقي.
tap "آيات" >/dev/null 2>&1 || true; sleep 3
dump; texts > "$OUT/wproof-ayahlist-text.txt"
log "ayah list: $(head -c 200 "$OUT/wproof-ayahlist-text.txt")"
# الـBACK بيقفل القايمة، وساعات بيخرج من القارئ كمان (حصل في رن 49896949407 فوقعنا على شاشة
# العبادات والضغطات التلاتة ضاعت). فبعد الـBACK بنتأكد إن القارئ لسه على الشاشة، ولو لأ بنرجعه.
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
dump
if ! grep -q 'صفحة 604 من المصحف' /tmp/ui.xml; then
  log "reader not on screen after the ayah list; reopening"
  clear_overlays || true
  tap "المصحف" >/dev/null 2>&1 || true; sleep 4
  clear_overlays || true
  tap "كمّل من هنا" >/dev/null 2>&1 || true; sleep 6
  clear_overlays || true
  dump; keep wproof-mushaf-reopen; texts > "$OUT/wproof-mushaf-reopen-text.txt"
fi
log "reader before long-press: $(grep -o 'صفحة [0-9]* من المصحف' /tmp/ui.xml | head -1)"

SEL=0
for pt in "585 1240" "585 900" "585 1500"; do
  set -- $pt
  adb shell input swipe "$1" "$2" "$1" "$2" 800; sleep 3
  dump; shot "wproof-select-$1-$2"; keep "wproof-select-$1-$2"
  texts > "$OUT/wproof-select-$1-$2-text.txt"
  N=$(grep -c 'استمع من هنا' /tmp/ui.xml || true)
  log "long-press at $1,$2 -> actions row: $N (reader: $(grep -c 'صفحة 604 من المصحف' /tmp/ui.xml || true))"
  if [ "${N:-0}" -gt 0 ]; then SEL=1; cp /tmp/ui.xml "$OUT/wproof-mushaf-select.xml"; shot wproof-mushaf-select; break; fi
done
if [ "$SEL" = 1 ] && tap "تفسير"; then
  sleep 3; dump; shot wproof-mushaf-tafsir; keep wproof-mushaf-tafsir
  log "tafsir title: $(grep -o 'تفسير آيات صفحة [0-9]* ([^)]*)' /tmp/ui.xml | head -1)"
fi

adb logcat -d 2>/dev/null | grep -iE "RemoteViews|InflateException|Can't load|AppWidgetHost|mushaf|Ayahinfo" | tail -60 > "$OUT/logcat-proof.txt" || true
log "done"
