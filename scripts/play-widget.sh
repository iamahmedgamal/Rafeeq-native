#!/usr/bin/env bash
# إطار ودجت الصلاة على شاشة رئيسية حقيقية لمتجر Play (main، ٢٧ ديسمبر): 1080x2167 @440، شريط الحالة
# والملاحة موجودين، من غير أي كروم تشخيصي. دارك الأول، ولو الجهاز قبل، لايت كمان.
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app
mkdir -p "$OUT"
log() { echo "[playwidget] $*"; printf '%s\n' "[playwidget] $*" >> "$OUT/run.log" 2>/dev/null; true; }
shot() { adb shell screencap -p /sdcard/pw.png >/dev/null 2>&1 && adb pull /sdcard/pw.png "$OUT/$1.png" >/dev/null 2>&1 && log "shot $1"; }
# uiautomator بيسيب ملف مقطوع لو السحب حصل قبل ما يخلص الكتابة، والشجرة بتخلص بنص كلمة
# (الوكيل النيتف، ٢٩ ديسمبر: «المظهر واللغة» كانت موجودة والشجرة مقطوعة عند «صلاتك …»).
# بنتأكد إن الملف بيقفل بـ</hierarchy>، وإلا بنعيد بـ--compressed.
dump() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  if ! tail -c 60 /tmp/ui.xml 2>/dev/null | grep -q '</hierarchy>'; then
    sleep 1
    adb shell uiautomator dump --compressed /sdcard/ui.xml >/dev/null 2>&1
    adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  fi
}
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

tapscroll() { # tapscroll <label> [<alt>...] — ٨ سحبات ويسجّل الشاشة كل مرة
  local i
  : > "$OUT/scroll-trace.txt"
  for i in 1 2 3 4 5 6 7 8; do
    dump
    echo "--- attempt $i ---" >> "$OUT/scroll-trace.txt"
    texts >> "$OUT/scroll-trace.txt" 2>/dev/null || true
    tap_label "$@" && return 0
    adb shell input swipe 585 1900 585 700 250 >/dev/null 2>&1; sleep 2
  done
  return 1
}
# نافذة إذن التنبيهات بتظهر أول ما التطبيق يتفتح في الإيموليتور وبتغطي الشجرة كلها (رن 52548471702:
# «Allow رفيق to send you notifications?» فـ«حسابي» مش موجود). بنقفلها قبل أي تنقّل.
# شاشة «حسابي» ما بتعرضش «المظهر» غير بعد ما التطبيق يبقى متظبّط: مرحلة المصحف بتكتب البذرة دي
# (rfq_perms_done + welcome_seen) فبتوصل لـ«المظهر»، والودجت ما كانش بيكتبها فكان بيقف عند
# «سجّل دخولك عشان تحفظ مصروفاتك…» (رن 52551728603).
seed_prefs() {
  printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><boolean name="rfq_welcome_seen" value="true" /><string name="rfq_perms_done">1</string><string name="theme">system</string><string name="rfq_lang">ar</string></map>' > /tmp/rafeeq_local.xml
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  log "seed: rfq_perms_done=1 rfq_welcome_seen=true"
}
allow_dialogs() {
  local i
  for i in 1 2 3; do
    dump
    if tap_label "ALLOW" "Allow" "السماح"; then log "allow dialog: دوسنا ALLOW"; sleep 2; continue; fi
    return 0
  done
}

adb shell wm size 1080x2167 >/dev/null 2>&1
adb shell wm density 440 >/dev/null 2>&1
adb shell cmd uimode night yes >/dev/null 2>&1
sleep 2

place_and_shoot() { # place_and_shoot <name>
  local name=$1
  adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 3
  allow_dialogs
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
  log "$name: preview texts: $(texts | head -c 200 | tr '\n' ' ')"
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
    if ('مواقيت الصلاة' in hay or 'الصلاة' in hay) and (y2-y1)>150 and (x2-x1)>300:
        if best is None or (x2-x1)*(y2-y1)>(best[2]-best[0])*(best[3]-best[1]): best=(x1,y1,x2,y2)
print(" ".join(map(str,best)) if best else "")
PYA
)
  [ -n "${PT:-}" ] || { log "$name: prayer preview not in the tree"; return 1; }
  set -- $PT
  local pcx=$(( ($1+$3)/2 )) pcy=$(( ($2+$4)/2 ))
  adb shell input draganddrop "$pcx" "$pcy" 540 800 1800 >/dev/null 2>&1; sleep 6
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
  adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 4
  shot "$name"
  dump; log "$name: home says $(texts | head -c 160 | tr '\n' ' ')"
  return 0
}

place_and_shoot playwidget-dark
# الودجت بياخد ثيمه من التطبيق (WidgetPalette) وبيتعاد رسمه لما التطبيق ييجي للمقدمة، فتبديل وضع
# النظام لوحده ما بيلمسش الكارت (شوفنا ده في الرن 52170409677: الشوت اللايت طلع غامق).
adb shell cmd uimode night no >/dev/null 2>&1; sleep 2
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 6
adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 4
shot playwidget-light

# ---------- AMOLED (الوالد، ٢٩ ديسمبر): التلاتة مع بعض — فاتح · غامق · أموليد ----------
# الأموليد مش «uimode night»: بيتظبط من شاشة التطبيق (HomeProfileChrome.kt:352-359: «المظهر» ← «أسود»)
# والدليل من الشجرة: العقدة اللي فيها «أسود» لازم تكون selected="true". والودجت بياخد ثيمه من
# WidgetPalette وبيتعاد رسمه لما التطبيق ييجي للمقدمة. بنرجّع النظام لغامق قبل الشوت كمان عشان
# خلفية اللانشر نفسها متبقاش هي اللي رافعة السطوع — الأموليد المفروض يبقى أغمق من الغامق.
shoot_amoled() {
  # رن 52545683484: بعد `cmd uimode night yes` النشاط بيتبلّك، والـ`am start` وصل على اللانشر
  # فطلع «تاب حسابي مش في الشجرة» وصفر فريم أموليد. بنعيد المحاولة تلات مرات، وبنكتب الشجرة كل مرة.
  adb shell cmd uimode night yes >/dev/null 2>&1; sleep 3
  seed_prefs
  local ok=0 i
  for i in 1 2 3; do
    adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
    allow_dialogs
    dump; cp /tmp/ui.xml "$OUT/amoled-home-$i.xml" 2>/dev/null
    if grep -q 'حسابي' /tmp/ui.xml; then ok=1; log "amoled: التطبيق فتح على محاولة $i"; break; fi
    log "amoled: «حسابي» مش في الشجرة (محاولة $i) — الشجرة: $(texts | head -c 150 | tr '\n' ' ')"
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
  done
  if [ "$ok" != 1 ]; then log "amoled: التطبيق مش راضي يفتح — مفيش فريم أموليد"; return 1; fi
  # رن 52554101000: «حسابي» في أول تشغيل مافيهاش «المظهر» خالص (سجّل دخولك… باقات Pro… تنبيهات).
  # مرحلة المصحف بتوصله لأن التطبيق بيكون اتفتح واستُخدم قبلها — فبنمرّ على «صلاتك» الأول.
  tap_label "صلاتك" "Prayer" >/dev/null 2>&1 || log "amoled: تاب صلاتك مش اتفتح"
  sleep 3
  tap_label "المصحف" "Quran" >/dev/null 2>&1 || true
  sleep 4
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
  if ! tap_label "حسابي" "حسابى" "Account"; then log "amoled: تاب «حسابي» مش اتضغط"; return 1; fi
  sleep 4; dump; cp /tmp/ui.xml "$OUT/amoled-account.xml" 2>/dev/null
  # «المظهر» تحت الطيّة في «حسابي» — سحبة واحدة مش كفاية (رن 52548471702).
  if ! tapscroll "المظهر واللغة" "المظهر" "Appearance"; then
    log "amoled: «المظهر واللغة» مش في الشجرة بعد ٨ سحبات — scroll-trace.txt فيه كل شاشة"; return 1; fi
  sleep 4; dump; cp /tmp/ui.xml "$OUT/amoled-sheet.xml" 2>/dev/null
  if ! tap_label "أسود" "اسود" "Black"; then
    log "amoled: «أسود» مش في الشجرة · الشاشة: $(texts | head -c 200 | tr '\n' ' ')"; return 1; fi
  sleep 3
  dump
  tap_label "موافق" "حسناً" "حسنا" "OK" >/dev/null 2>&1 || true
  sleep 2; dump; cp /tmp/ui.xml "$OUT/amoled-after.xml" 2>/dev/null
  texts > "$OUT/amoled-after.txt" 2>/dev/null || true
  if grep -qE '(text|content-desc)="أسود"[^>]*selected="true"|selected="true"[^>]*(text|content-desc)="أسود"' /tmp/ui.xml; then
    echo "amoled: «أسود» مختار (selected=true من الشجرة)" > "$OUT/amoled-proof.txt"
    log "amoled: «أسود» مختار من الشجرة"
  else
    echo "amoled: «أسود» مش مؤكد كاختيار — الشجرة: $(head -c 300 "$OUT/amoled-after.txt" | tr '\n' ' ')" > "$OUT/amoled-proof.txt"
    log "amoled: selected=true مش موجود — الحكم من البكسل"
  fi
  adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 7
  shot playwidget-amoled
  dump; log "amoled: home says $(texts | head -c 160 | tr '\n' ' ')"
  return 0
}
# ---------- الأربع خلفيات بالساعة (فجر · نهار · مغرب · ليل) ----------
# الخلفية بتتغيّر بالساعة (PrayerCard.kt:36-46)، فمفيش طريقة تصوّر الأربعة غير إننا نظبط ساعة الجهاز.
shoot_presets() {
  local spec name hour ep
  adb root >/dev/null 2>&1; sleep 3
  for spec in "fajr:5" "dark:10" "maghrib:18" "night:22"; do
    name=${spec%%:*}; hour=${spec##*:}
    # الجهاز بتوقيت EET (+2)، فـepoch UTC كان بيرمي الساعة ساعتين ويصوّر الثيم الغلط
    # (رن 52557066720: fajr طلع dark وmaghrib طلع night). بنكتب الوقت المحلي بصيغة toybox: MMDDhhmmYYYY.ss
    adb shell "date 1229$(printf '%02d' "$hour")002026.00" >/dev/null 2>&1
    log "preset $name: device date = $(adb shell date 2>/dev/null | tr -d '\r')"
    adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
    adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 9
    allow_dialogs
    adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 6
    shot "widget-preset-$name" || log "preset $name: shot فشل"
    dump
    if grep -q 'القاهرة\|باقي على' /tmp/ui.xml; then
      log "preset $name: الودجت على الشاشة"
    else
      log "preset $name: الودجت مش على الشاشة — الفريم مش إثبات"
    fi
    if [ -s "$OUT/widget-preset-$name.png" ]; then
      log "preset $name: lum=$(convert "$OUT/widget-preset-$name.png" -alpha off -colorspace Gray -format '%[fx:mean]' info: 2>/dev/null || echo nan)"
    fi
  done
}

# ---------- تحقق الساعة الحقيقية (قرار الوالد، ٢٩ ديسمبر) ----------
# فريمات الخلفيات الأربعة اتصوّرت بعد ما نقلنا ساعة الجهاز، ونقل الساعة بيغيّر حساب شريط التقدّم.
# هنا: نرجّع الساعة، نشيل الودجت ونحطه تانى (RemoteViews من الصفر)، ونصوّر على الوقت الحقيقي.
shoot_realclock() {
  adb shell "date $(date +%m%d%H%M%Y.%S)" >/dev/null 2>&1
  sleep 2
  log "realclock: device date = $(adb shell date 2>/dev/null | tr -d '\r')"
  adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 3
  # شيل الودجت: ضغط مطوّل عليه وبعدين سحب لفوق ناحية «إزالة»
  adb shell input swipe 440 800 440 800 900 >/dev/null 2>&1; sleep 2
  adb shell input swipe 440 800 440 120 1200 >/dev/null 2>&1; sleep 3
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
  dump; log "realclock: بعد الشيل — $(texts | head -c 120 | tr '\n' ' ')"
  # رجّعه من المنتقي من جديد
  place_and_shoot playwidget-realclock || log "realclock: إعادة الوضع فشلت"
}

shoot_amoled || log "amoled: المرحلة رجعت غير صفر"
shoot_presets || log "presets: المرحلة رجعت غير صفر"
shoot_realclock || log "realclock: المرحلة رجعت غير صفر"
log "done"
exit 0
