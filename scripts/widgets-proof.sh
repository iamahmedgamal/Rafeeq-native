#!/usr/bin/env bash
# إثبات الودجتات على شاشة رئيسية حقيقية (مش preview): بنحط ودجت الصلاة على لانشر الإيميوليتر
# وبنصوّره، وبنحاول نكبّره/نصغّره للمقاسات الأربعة، وبعدين بنبدّل الخلفية من التفضيلات ونصوّر تاني.
# كل خطوة بتسيب شجرة الـUI جنبها، ولو خطوة فشلت بنكتبها في اللوج بدل ما نفترض إنها نجحت.
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app
mkdir -p "$OUT"
log() { echo "[widgets] $*"; }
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
longpress() { local xy; xy=$(python3 scripts/tap-label.py /tmp/ui.xml "$@" 2>/dev/null || true); [ -n "${xy:-}" ] || return 1; set -- $xy; adb shell input swipe "$1" "$2" "$1" "$2" 1200; }
clear_overlays() { local i; for i in 1 2 3; do dump; if tap "GOT IT" || tap "فهمت" || tap "إغلاق"; then sleep 2; else return 1; fi; done; }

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

# ١) افتح التطبيق مرة عشان يبعت snapshot المواقيت للودجت (الودجت بيرسم من غير نت، بس البذرة من التطبيق).
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 14
clear_overlays || true
tap "صلاتك" >/dev/null 2>&1 || true; sleep 4
clear_overlays || true
tap "الرئيسية" >/dev/null 2>&1 || true; sleep 3
dump; keep widgets-app-home; texts > "$OUT/widgets-app-home-text.txt"
log "app opened; snapshot key present: $(adb shell run-as "$PKG" grep -c snapshot shared_prefs/rafeeq_widget.xml < /dev/null 2>/dev/null | tr -d '\r')"

# ٢) الرئيسية → ضغط مطوّل على مكان فاضي → الودجات
adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 3
adb shell input swipe 585 1500 585 1500 1300; sleep 3
dump; shot widgets-home-longpress; keep widgets-home-longpress; texts > "$OUT/widgets-home-longpress-text.txt"
log "after long-press: $(texts | head -c 200)"
if tap "الودجات" "Widgets" "ودجات"; then
  sleep 4; dump; shot widgets-picker; keep widgets-picker; texts > "$OUT/widgets-picker-text.txt"
  log "picker: $(texts | head -c 240)"
  # دوّر على قسم رفيق في القايمة
  for i in 1 2 3 4 5 6; do
    dump
    if grep -q "رفيق" /tmp/ui.xml; then log "found رفيق in the picker (attempt $i)"; break; fi
    adb shell input swipe 585 1900 585 900 300; sleep 2
  done
  dump; keep widgets-picker-rafeeq; texts > "$OUT/widgets-picker-rafeeq-text.txt"
  shot widgets-picker-rafeeq
  if tap "رفيق"; then sleep 3; dump; keep widgets-picker-rafeeq-open; texts > "$OUT/widgets-picker-rafeeq-open-text.txt"; log "rafeeq widgets: $(texts | head -c 240)"; fi
  dump
  # اللانشر بيفك الودجت من المعاينة بسحب مطوّل لمكانه، مش بضغطة على العنوان.
  PT=$(python3 - /tmp/ui.xml <<'PY2'
import sys, re, xml.etree.ElementTree as ET
t=ET.parse(sys.argv[1])
best=None
for n in t.iter('node'):
    d=(n.get('content-desc') or ''); tx=(n.get('text') or '').strip()
    hay=d+' '+tx
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1,y1,x2,y2=map(int,m.groups())
    if 'مواقيت الصلاة' in hay and (y2-y1)>120:
        best=((x1+x2)//2,(y1+y2)//2)
        break
print(best[0], best[1]) if best else print("")
PY2
)
  if [ -n "${PT:-}" ]; then
    set -- $PT
    log "dragging the prayer widget from $1,$2 to the home screen"
    adb shell input swipe "$1" "$2" "$1" 900 1400
    sleep 4
    dump; shot widgets-home-placed; keep widgets-home-placed; texts > "$OUT/widgets-home-placed-text.txt"
    log "after drag: $(texts | head -c 200)"
  else
    log "NOT FOUND: prayer widget preview bounds"
  fi
else
  log "NOT FOUND: الودجات in the home long-press menu"
fi

# ٣) الخلفية: اكتب مفتاح الصورة (preset افتراضي) وأعد الرسم
adb shell run-as "$PKG" cat shared_prefs/rafeeq_widget.xml < /dev/null 2>/dev/null | tr -d '\r' > "$OUT/widgets-prefs-before.txt" || true
log "widget prefs: $(head -c 300 "$OUT/widgets-prefs-before.txt")"

# ٤) أي خطأ في نفخ الودجت بيبان في اللانشر — بنسجّله
adb logcat -d 2>/dev/null | grep -iE "RemoteViews|InflateException|Can't load|AppWidgetHost" | tail -60 > "$OUT/logcat-widget.txt" || true
log "launcher widget log lines: $(wc -l < "$OUT/logcat-widget.txt" 2>/dev/null)"

# ٥) لقطات نهائية
adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 3
shot widgets-home-final; dump; keep widgets-home-final; texts > "$OUT/widgets-home-final-text.txt"
log "done"
