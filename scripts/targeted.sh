#!/usr/bin/env bash
# الرن المستهدف: اللقطات الناقصة بس + 60/60b للممر (أحمد، ١٧ ديسمبر: «التصوير ده يا دوب بسرعة»).
# بياخد كل الدوال المساعدة من widgets-proof.sh زي ما هي (نفس النسخة، مفيش نسخة تانية تتفرّع)،
# وبعدين بينفّذ المسارات المطلوبة بس — مش ٥٧ لقطة.
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"

# الدوال دي معرّفة جوه أقسام widgets-proof.sh مش في الهيدر، فبنعيدها هنا بنفس الجسم.
restart_home() { adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1; adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 8; clear_overlays || true; }
set_lang() { # set_lang <theme> <lang>
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><string name=\"rfq_perms_done\">1</string><string name=\"theme\">$1</string><string name=\"rfq_lang\">$2</string></map>" > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 8
  clear_overlays || true
  log "lang=$2 theme=$1"
}
products_sheet() { # products_sheet <name> <query> <badge-regex>
  restart_home
  tapscroll "Products directory" "دليل المنتجات" >/dev/null 2>&1 || true
  sleep 12; clear_overlays || true
  # رن 50162683892: الپروب وقف على كوچ-مارك («1 اكتب اسم المنتج أو امسح الباركود… فهمت») وعلى
  # الشاشة زر «إغلاق» كمان. بنشيله بالاسم وبنتأكد إنه مش موجود قبل أي كتابة.
  for _i in 1 2 3 4 5; do
    dump
    grep -qE 'اكتب اسم المنتج أو امسح الباركود|Type a product name or scan the barcode' /tmp/ui.xml || break
    tap "فهمت" "GOT IT" "إغلاق" "Close" >/dev/null 2>&1 || true
    sleep 2
  done
  type_text "$2" 2 || log "products_sheet $1: الكتابة ما ثبتتش"
  sleep 5
  dump
  xy=$(python3 - /tmp/ui.xml <<'PYCARD'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
best = None
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    if re.match(r'^(Results|النتايج|النتائج)$', t):
        best = tuple(map(int, m.groups()))
if not best: raise SystemExit(1)
x1, y1, x2, y2 = best
print(360, min(y2 + 140, 2050))
PYCARD
) || true
  if [ -n "${xy:-}" ]; then set -- $xy; log "products_sheet: أول كارت عند $1,$2"; adb shell input tap "$1" "$2"; else log "products_sheet: هيدر النتايج مش موجود"; fi
  sleep 6
  probe "$1" 'حقوقك كمستهلك|Your consumer rights' 15 || true
  if grep -qE "$3" /tmp/ui.xml; then echo "$3: موجود" > "$OUT/$1-badge.txt"; else echo "$3: مش موجود" > "$OUT/$1-badge.txt"; fi
}
lane_prefs() { # lane_prefs <theme> <lang> <start>
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><string name=\"rfq_perms_done\">1</string><string name=\"theme\">$1</string><string name=\"rfq_lang\">$2</string><int name=\"rfq_corridor\" value=\"64\" /><int name=\"rfq_lane_start\" value=\"$3\" /></map>" > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 8
  clear_overlays || true
}
lane_worship() { # lane_worship <name> <theme> <lang> <start>
  lane_prefs "$2" "$3" "$4"
  navtab prayer
  sleep 2; clear_overlays || true
  probe "$1" 'الشروق|Sunrise' 20 'صلاتك|Prayer' || true
  fabcheck "$1"
}

log "targeted run: $(date -u +%H:%M:%SZ)"

# ٦٠ و٦٠ب — الرئيسية في اللغتين: الفراغ لازم يبقى نفس الناحية، وده الإثبات الوحيد على ممر الفاب.
restart_home
tap "الرئيسية" >/dev/null 2>&1 || true; sleep 3
probe 60-home 'الخزنة' 20 'الرئيسية|Home' || true
fabcheck 60-home
set_lang dark en
restart_home
sleep 2
probe 60b-home-en 'Main sections' 20 'Home' || true
fabcheck 60b-home-en
set_lang dark ar

# ٤٣ — سوبر جيت: لازم صف الشرايح يبان، والشريحة تتضغط.
restart_home
transit_home || true
if chip_tap '^سوبر جيت$'; then
  sleep 5
  probe 43-superjet 'سوبر جيت والشركات' 20 'مواصلات|Transit' || true
else
  log "PROBE FAILED 43-superjet: شريحة سوبر جيت مش ظاهرة"
fi

# ٤٤ و٤٤ب — شيت المحطة وبحثها، على نفس الجلسة من غير restart في النص.
restart_home
transit_home || true
chip_tap '^القطارات$' || tap "القطارات" >/dev/null 2>&1 || true
sleep 4; dump
for _i in 1 2 3; do
  dump
  grep -q 'اكتب اسم المحطة' /tmp/ui.xml && break
  tapx "القاهرة" >/dev/null 2>&1 || tapfirst '^القاهرة$' >/dev/null 2>&1 || true
  sleep 3
done
probe 44-station-sheet 'اكتب اسم المحطة' 15 || true
if ! grep -q 'اكتب اسم المحطة' /tmp/ui.xml; then
  log "44b: الشيت مش مفتوح — بنعيد المسار كامل"
  restart_home; transit_home || true
  chip_tap '^القطارات$' || true; sleep 4; dump
  for _i in 1 2 3; do
    dump
    grep -q 'اكتب اسم المحطة' /tmp/ui.xml && break
    tapx "القاهرة" >/dev/null 2>&1 || tapfirst '^القاهرة$' >/dev/null 2>&1 || true
    sleep 3
  done
fi
tapclass EditText >/dev/null 2>&1 || true; sleep 1
type_text "shubra" 2 || log "44b: الكتابة ما ثبتتش"
sleep 3; dump
if ! tap "شبرا"; then
  for _i in 1 2 3 4 5 6; do adb shell input keyevent KEYCODE_DEL >/dev/null 2>&1 || true; done
  sleep 2; dump
  for _i in 1 2 3 4; do if tap "شبرا"; then break; fi; adb shell input swipe 585 1700 585 1000 300 >/dev/null 2>&1; sleep 2; dump; done
fi
sleep 4
probe 44b-station-search 'شبرا' 15 || true

# شيت المنتج: إنجليزي (الحكم) وعربي (ريجريشن).
set_lang dark en
products_sheet 91-sheet-en-boycotted "coca" 'Boycotted'
set_lang dark ar
products_sheet 96-sheet-ar "coca" 'مقاطعة'

# الصلاة بالإنجليزي — قبل/بعد على نفس الـAPK.
lane_worship 99g-lane-worship-en-before dark en 1
lane_worship 99h-lane-worship-en-after  dark en 0

log "targeted done: $(date -u +%H:%M:%SZ)"
