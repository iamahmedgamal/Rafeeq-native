#!/usr/bin/env bash
# إثبات الودجت على شاشة رئيسية حقيقية + تبديل الخلفية + فحص لمس الآية — كله على نفس الهاش.
# (١) بنحط ودجت الصلاة من قايمة ودجات اللانشر بـdraganddrop (السحب العادي بـswipe ما اشتغلش)،
#     وبنكبّره/نصغّره للمقاسات الأربعة.
# (٢) بنبدّل صورة الخلفية من التفضيلات ونصوّر قبل/بعد.
# (٣) بنسحب قاعدة بيانات الآيات من الجهاز ونفحص جدول glyphs، وبنجرّب ضغطة مطوّلة بـmotionevent.
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app
mkdir -p "$OUT"
# سجل الكراش بيتفضّى في أول الرن: كراش من رن قديم مايتحسبش على الرن ده.
adb logcat -b crash -c >/dev/null 2>&1 || true
# اللوج بيتكتب في ملف جوه مجلد اللقطات كمان: مخرجات سكربت الإيميوليتور مش بتوصل للوج بتاع
# GitHub (رن 50168385709 طلع من غير سطر واحد من السكربت)، فمن غير الملف ده السبب بيبقى مجهول.
# فشل بصوت عالي (main، 20 Dec): حارس بيرجع لازم يبقى أحمر بسبب مكتوب بالاسم في الأنوتيشن، مش سطر في
# لوج بيعدّي. `hard_fail` بيكتب `::error::` (بيظهر على الرن) وبيوقف المرحلة — التصوير على شاشة غلط
# بعد كده أسوأ من رن أحمر.
hard_fail() { # hard_fail <what> <reason>
  echo "::error::${1}: ${2}" >&2
  log "HARD FAIL ${1}: ${2}"
  exit 1
}
# كراش = فشل بالاسم (main، 20 Dec): تاب «حسابي» كان بيقتل التطبيق، وكل اللقطات اللي بعده كانت بتتصوّر على
# اللانشر أو على شاشة قديمة والرن يعدّي. الفحص بيتنفّذ بعد كل ضغطة تنقّل وقبل كل لقطة.
crash_check() { # crash_check <where>
  if ! adb shell pidof "$PKG" >/dev/null 2>&1 || [ -z "$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')" ]; then
    echo "::error::$1: التطبيق مش حي — العملية اتقفلت" >&2
    log "CRASH $1: pidof فاضي"
    exit 1
  fi
  local hit
  hit=$(adb logcat -d -b crash 2>/dev/null | grep -A2 "FATAL EXCEPTION" | head -6 | tr -d '\r' | tr '\n' ' ')
  if [ -n "${hit:-}" ]; then
    echo "::error::$1: كراش — $hit" >&2
    log "CRASH $1: $hit"
    exit 1
  fi
}
log() { echo "[wproof] $*"; [ -n "${OUT:-}" ] && printf '%s\n' "[wproof] $*" >> "$OUT/run.log" 2>/dev/null; true; }

# (main، ٢٥ ديسمبر) قاعدة بيانات الآيات: التعريفات دي في أول الملف، مش في نص السكربت.
# كانت متعرّفة جوه بلوك في نص السكربت، ومرحلة زي mushaf-highlight بتوصل للـdispatcher قبل ما البلوك
# ده يتنفّذ — فـdb_size مكانت موجودة أصلًا والحجم كان بيطلع فاضي/صفر والحكم على التنزيل كان بيتبني
# على قياس مش شغال (رن 51772481370: ayahinfo bytes before= فاضية).
db_size() { adb exec-out run-as "$PKG" stat -c %s files/mushaf/ayahinfo/ayahinfo_1280.db < /dev/null 2>/dev/null | tr -d '\r'; }
ayahinfo_bytes() { local s; s=$(db_size 2>/dev/null); case "$s" in ''|*[!0-9]*) s=0 ;; esac; echo "$s"; }
ayahinfo_wait() { # ayahinfo_wait <tries> <sleep> — النتيجة في AYAHINFO_BYTES
  local n=$1 sl=$2 k
  AYAHINFO_BYTES=$(ayahinfo_bytes)
  for ((k=1;k<=n;k++)); do
    log "ayahinfo wait $k/$n: bytes=$AYAHINFO_BYTES"
    [ "$AYAHINFO_BYTES" -gt 100000 ] && return 0
    sleep "$sl"
    AYAHINFO_BYTES=$(ayahinfo_bytes)
  done
  return 1
}

restart_home() {
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  # monkey returned without launching anything on 19 Dec (the logcat never mentioned eg.rafeeq at all and the
  # resumed activity stayed the launcher). The launcher intent is named explicitly now, and the wait is a poll
  # on the resumed activity instead of a fixed sleep.
  # ما بينرميش مخرَج الإطلاق: هو اللي بيقول ليه التطبيق مش بيرجع (19 Dec — ثلاثة رنّات وأحنا بنخمّن).
  {
    echo "== pm list packages | grep rafeeq"; adb shell pm list packages 2>&1 | grep -i rafeeq
    echo "== am start"; adb shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$PKG/.MainActivity" 2>&1
    echo "== monkey fallback"; adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 2>&1 | tail -5
    echo "== logcat after launch"; adb logcat -d 2>/dev/null | tail -40
    echo "== resumed"; adb shell dumpsys activity activities 2>/dev/null | grep -iE 'mResumedActivity|topResumedActivity' | head -3
  } > "${OUT:-/tmp}/launch.txt" 2>&1 || true
  local i
  for i in 1 2 3 4 5 6 7 8; do
    sleep 2
    adb shell dumpsys activity activities 2>/dev/null | grep -q "topResumedActivity.*$PKG" && break
  done
  # Which activity is actually resumed after the relaunch — the log has to say whether the app came back or
  # the launcher did (19 Dec: five phases found the app drawer instead of the app).
  local resumed attempt
  resumed=$(adb shell dumpsys activity activities 2>/dev/null | grep -iE 'mResumedActivity|topResumedActivity' | head -1 | tr -d '\r')
  # محاولتين كمان قبل الفشل (run 51269585455): أول إطلاق بعد إقلاع الإمولاتور الجديد فضل على اللانشر،
  # ومفيش أي FATAL في اللوج — يعني الإطلاق اتأخر مش إن التطبيق وقع. لو التطبيق بيقع فعلًا، الثلاث محاولات
  # هتفشل كلها وبرضه الفشل هيبان بصوت عالي.
  for attempt in 1 2; do
    case "$resumed" in *"$PKG"*) break ;; esac
    log "restart_home: محاولة إطلاق إضافية $attempt — الشاشة: $resumed"
    adb shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$PKG/.MainActivity" >/dev/null 2>&1 || true
    for i in 1 2 3 4 5; do sleep 2; adb shell dumpsys activity activities 2>/dev/null | grep -q "topResumedActivity.*$PKG" && break; done
    resumed=$(adb shell dumpsys activity activities 2>/dev/null | grep -iE 'mResumedActivity|topResumedActivity' | head -1 | tr -d '\r')
  done
  log "resumed after restart: $resumed"
  # التطبيق مش في المقدمة يعني كل لقطة بعد كده بتصوّر اللانشر (main، 20 Dec — رن 50593338120 صوّر
  # اللانشر وسمّاه فشل بروب). الفشل هنا بصوت عالي، والمرحلة ما بتكملش.
  # (main، ٢٥ ديسمبر) intent شارد بيفتح نشاط مش التطبيق (WebView shell على لينك خرائط) ويفضل في
  # المقدمة، فإعادة تشغيل التطبيق مابترجّعهوش والفاز كله يقع (رن 51783345897: ٦ فريمات إنجليزي صفر).
  # بنقفل النشاط الغريب الأول وبعدين نعلن الفشل لو التطبيق لسه مش راجع.
  case "$resumed" in
    *"$PKG"*) : ;;
    *)
      foreign=$(printf '%s' "$resumed" | sed -n 's/.*u0 \([A-Za-z0-9_.]*\)\/.*/\1/p' | head -1)
      if [ -n "${foreign:-}" ] && [ "$foreign" != "$PKG" ]; then
        log "restart_home: نشاط غريب في المقدمة ($foreign) — بنقفله ونعيد التطبيق"
        adb shell am force-stop "$foreign" >/dev/null 2>&1 || true
        adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1 || true
        sleep 2
        adb shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$PKG/.MainActivity" >/dev/null 2>&1 || true
        for i in 1 2 3 4 5; do sleep 2; adb shell dumpsys activity activities 2>/dev/null | grep -q "topResumedActivity.*$PKG" && break; done
        resumed=$(adb shell dumpsys activity activities 2>/dev/null | grep -iE 'mResumedActivity|topResumedActivity' | head -1 | tr -d '\r')
        log "resumed after foreign stop: $resumed"
      fi
      case "$resumed" in
        *"$PKG"*) : ;;
        *) hard_fail "restart_home" "التطبيق مش في المقدمة بعد إعادة التشغيل — الشاشة: $resumed" ;;
      esac
      ;;
  esac
  clear_overlays || true
}

app_up() { adb shell dumpsys activity activities 2>/dev/null | grep -q "topResumedActivity.*$PKG"; }
tap_after_scroll() { # tap_after_scroll <label> — يمرّر لتحت لحد ما اللافتة تبان جوه الشاشة، وبعدين يضغطها
  # الضغط على إحداثيات تحت آخر الشاشة مابيوصلش للعقدة: input tap برّه الشاشة بيتجاهل (تشخيص ٢٠ ديسمبر،
  # رن 50567768470: شاشة المصحف كانت مفتوحة وزرار «كمّل من هنا» تحت كارت التحميل، والبروب فشل مرتين).
  local label="$1" i=0 xy y
  while [ "$i" -lt 7 ]; do
    dump
    xy=$(python3 scripts/tap-label.py /tmp/ui.xml "$label" 2>/dev/null || true)
    if [ -n "${xy:-}" ]; then
      y=${xy##* }
      if [ "$y" -gt 60 ] && [ "$y" -lt 2250 ]; then tap "$label" && return 0; fi
    fi
    adb shell input swipe 540 1800 540 900 250 >/dev/null 2>&1; sleep 2
    i=$((i+1))
  done
  return 1
}
# The tree carries bidi isolates around mixed Arabic/digit runs: the log from run 51475991370 shows «قطار ⁦163⁩»,
# not «قطار 163», so a probe written as «قطار [0-9]» missed a row that was on the screen, and 42-trains-result,
# 44-station-sheet and 45-lrt-route were reported missing in every run of the night. The isolates are invisible
# and carry no meaning for a text match, so they are stripped once here instead of being worked around in each
# probe with «.{0,3}» between a word and its number.
dump() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  sed -i -e 's/\xe2\x81\xa6//g' -e 's/\xe2\x81\xa7//g' -e 's/\xe2\x81\xa8//g' -e 's/\xe2\x81\xa9//g' \
         -e 's/\xe2\x80\x8e//g' -e 's/\xe2\x80\x8f//g' /tmp/ui.xml 2>/dev/null || true
}
# كل لقطة بتطبع الهاش اللي اتبنت منه في ركنها، من السكربت نفسه — عشان الصورة تبقى دليل قايم
# بذاته مش محتاجة تقرير جنبها (ميوز، ١٨ ديسمبر). لو مفيش ImageMagick على الماكينة بنكتب ملف
# الهاش جنب الصورة وبنقول في اللوج إن الطباعة ما حصلتش، بدل ما ندّعي إنها حصلت.
# بصمة البكسلات لصورة: صورتين لنفس الشاشة = دليل واحد بإسمين، مهما اختلفت البايتات (الميتاداتا بتخلي
# الـsha مختلف). لو ImageMagick مش موجود بنرجع لـsha256 ونقول في اللوج إن المقارنة بقت على البايتات —
# مقارنة بتفشل في السكوت أسوأ من مقارنة ضعيفة معلنة.
pixel_sig() { # pixel_sig <png>
  if command -v identify >/dev/null 2>&1; then identify -format '%#' "$1" 2>/dev/null && return 0; fi
  if command -v magick >/dev/null 2>&1; then magick identify -format '%#' "$1" 2>/dev/null && return 0; fi
  log "pixel_sig: مفيش ImageMagick — المقارنة على بايتات الملف"
  sha256sum "$1" 2>/dev/null | awk '{print $1}'
}
stamp() { # stamp <png>
  local f=$1 h=${GIT_SHA:-}
  [ -n "$h" ] || { log "stamp: مفيش GIT_SHA"; return 0; }
  local bin=""
  command -v convert >/dev/null 2>&1 && bin=convert
  [ -z "$bin" ] && command -v magick >/dev/null 2>&1 && bin=magick
  # الهاش اللي يهم هو هاش كود التطبيق؛ كوميتات الهارنس بتحرّك github.sha من غير ما تلمس Kotlin،
  # فبنطبع الاتنين (ميوز، ١٨ ديسمبر): app <الكود> · harness <الهارنس>.
  local label=" ${h:0:12} "
  if [ -n "${APP_SHA:-}" ] && [ "${APP_SHA:0:12}" != "${h:0:12}" ]; then
    label=" app ${APP_SHA:0:12} · harness ${h:0:12} "
  fi
  if [ -n "$bin" ]; then
    "$bin" "$f" -gravity SouthWest -pointsize 26 -fill '#7CF7C4' -undercolor '#000000B0' \
      -annotate +14+14 "$label" "$f" 2>/dev/null && { printf '%s' "$h" > "${f%.png}.hash.txt"; [ -n "${APP_SHA:-}" ] && printf '%s' "$APP_SHA" > "${f%.png}.apphash.txt"; return 0; }
  fi
  printf '%s' "$h" > "${f%.png}.hash.txt"
  log "stamp: ImageMagick مش موجود — الهاش مكتوب في ${f%.png}.hash.txt"
}
# shot — screenshot that cannot hand back the previous frame.
# Five shots in run 50553571182 (4x1/4x2/4x3/77/wproof-home-placed) came out with the same SHA: screencap wrote
# nothing, the pull copied the file the last shot left on the device, and the harness photographed an older frame
# under a new name. The device file is deleted first, a capture that produces no new file is retried, and every
# shot's hash goes in the log so a repeat is visible instead of silent.
shot() {
  local f="$OUT/$1.png" i
  phase_allows "$1" || { log "shot $1: مش في مرحلة ${PHASE:-all}"; return 0; }
  # A lane's intro sheet («صلاتك / فهمت») is not the screen. Run 50555637268 filed the sheet as
  # 160-mushaf-page-ar and 161-mushaf-tafsir-ar: the probe's own tap missed it and the frame was saved
  # under a screen's name. The sheet is closed here, and a frame that still carries it is not taken.
  local _i
  for _i in 1 2 3; do
    dump
    if grep -qF "فهمت" /tmp/ui.xml 2>/dev/null || grep -qF "GOT IT" /tmp/ui.xml 2>/dev/null; then
      tap "فهمت" >/dev/null 2>&1 || tap "GOT IT" >/dev/null 2>&1 || true
      sleep 2
    else
      break
    fi
  done
  if grep -qF "فهمت" /tmp/ui.xml 2>/dev/null; then
    log "shot $1: الشيت التعريفي لسه مفتوح — مش هتصوّر"
    return 1
  fi
  adb shell rm -f /sdcard/s.png >/dev/null 2>&1
  for i in 1 2 3; do
    adb shell screencap -p /sdcard/s.png >/dev/null 2>&1
    adb pull /sdcard/s.png "$f" >/dev/null 2>&1
    [ -s "$f" ] && break
    log "shot $1: capture came back empty (attempt $i)"
    sleep 1
  done
  [ -s "$f" ] || { log "shot $1: FAILED — no frame captured"; return 1; }
  stamp "$f"
  h=$(sha256sum "$f" | cut -c1-12)
  if [ "${h}" = "${LAST_SHOT_HASH:-}" ]; then
    log "shot $1: نفس فريم اللقطة اللي قبلها ($h) — الفريم مش اتغيّر"
  fi
  LAST_SHOT_HASH=$h
  log "shot $1: $h"
}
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
# tap <label> [more labels]: the FIRST label that is on the screen is tapped.
# tap-label.py matches by substring, so `a|b` never matched anything - every alternation written as a
# pipe silently found nothing and the phase walked past it (the 90-seat run failed at «هتركب من» for
# exactly this reason, twice). The pipe is split here, once, for every caller.
tap() {
  local first="$1"; shift
  local label xy
  for label in $(printf '%s' "$first" | tr '|' ' '); do
    xy=$(python3 scripts/tap-label.py /tmp/ui.xml "$label" "$@" 2>/dev/null || true)
    [ -n "${xy:-}" ] && break
  done
  [ -n "${xy:-}" ] || return 1
  set -- $xy; adb shell input tap "$1" "$2"
}
tapx() { local xy; xy=$(python3 scripts/tap-exact.py /tmp/ui.xml "$@" 2>/dev/null || true); [ -n "${xy:-}" ] || return 1; set -- $xy; adb shell input tap "$1" "$2"; }
# الكتابة: `input text` مرة واحدة كانت بتوصل حرف واحد (الخانة استلمت "c" بدل "coca" في رن
# 50106924172، والنتايج طلعت 3034 منتج). بنكتب حرف حرف بمهلة، وبنقرا الخانة بعدها، وبنعيد لو
# النص ناقص — لأن أي لقطة فيها بحث هتضرب بنفس الطريقة.
field_text_any() { # كل الـEditText في الشجرة — الشاشة الإنجليزي ممكن يكون فيها أكتر من خانة
  python3 - /tmp/ui.xml <<'PYANY'
import sys, xml.etree.ElementTree as ET
try: root = ET.parse(sys.argv[1]).getroot()
except Exception: raise SystemExit(0)
for n in root.iter('node'):
    if 'EditText' in (n.get('class') or ''):
        print((n.get('text') or '').strip())
PYANY
}
field_text() { # field_text — the text inside the first EditText on screen
  python3 - /tmp/ui.xml <<'PYFIELD'
import sys, xml.etree.ElementTree as ET
try: root = ET.parse(sys.argv[1]).getroot()
except Exception: raise SystemExit(0)
for n in root.iter('node'):
    if 'EditText' in (n.get('class') or ''):
        print(n.get('text') or ''); raise SystemExit(0)
PYFIELD
}
field_equals() { # field_equals <text> — the field holds exactly this, nothing appended
  [ "$(field_text)" = "$1" ]
}
type_text() { # type_text <text> [tries] — ASCII only (input text cannot carry Arabic)
  local want=$1 tries=${2:-2} t got
  for (( t=0; t<tries; t++ )); do
    dump
    tapclass EditText >/dev/null 2>&1 || true
    sleep 1
    # الخانة بتتفضّى الأول: الكتابة حرف حرف كانت بتسيب حرف زيادة («banhau» في رن 50195562527)
    # والتطبيق بيبقى صح — بيدوّر على اللي اتكتب فعلًا ويقول «مفيش نتائج».
    # ٨٠ مفتاح مسح بعد ما الكيرسور يتنقل لآخر النص: رن 50569458850 ساب «spirosiro» في الخانة، والمسح
    # اللي قبله (٤٠) طلع ناقص على نص أطول من اللي اتكتب قبل كده.
    adb shell input keyevent KEYCODE_MOVE_END >/dev/null 2>&1 || true
    for (( i=0; i<80; i++ )); do adb shell input keyevent KEYCODE_DEL >/dev/null 2>&1 || true; done
    sleep 1
    # رن 50411160198: الخانة كانت بتتراكم («spiroroca» بدل «spiro»، «nutellallallaroroca» بدل «nutella»)
    # لأن مفاتيح المسح راحت لخانة مش متفوّسة. بنتأكد إن الخانة فاضية فعلًا قبل الكتابة، ومسح تاني لو لأ.
    dump
    if [ -n "$(field_text_any)" ]; then
      log "type_text: الخانة مش فاضية «$(field_text_any | tr '\n' '|')» — مسح تاني"
      tapclass EditText >/dev/null 2>&1 || true
      sleep 1
      for (( i=0; i<40; i++ )); do adb shell input keyevent KEYCODE_DEL >/dev/null 2>&1 || true; done
      sleep 1
    fi
    # `input text` بيقرا المسافة كـ%s: الجملة اللي فيها مسافات («Bisco Misr Luxe Cocoa Biscuits»)
    # كانت بتوصل ملزوقة أو ناقصة، والخانة تفضل فيها حاجة غير اللي كتبناه. التحقق تحت على النص الأصلي.
    adb shell input text "${want// /%s}" >/dev/null 2>&1 || true
    sleep 2
    dump
    if field_text_any | grep -qxF "$want"; then log "typed: $want"; return 0; fi
    got=$(field_text_any | tr '\n' '|')
    log "typed: الخانات فيها «$got» مش «$want» — بنعيد ($((t+1))/$tries)"
  done
  return 1
}
tapdesc() { # tapdesc <regex> — الضغط بالـcontent-desc: الكارت بقى نص عرض وملوش نص حر فريد
  local xy; xy=$(python3 - /tmp/ui.xml "$1" <<'PYDESC'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
for n in root.iter('node'):
    d = (n.get('content-desc') or '').strip()
    if not d or not re.search(sys.argv[2], d):
        continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m:
        continue
    x1, y1, x2, y2 = map(int, m.groups())
    print((x1 + x2) // 2, (y1 + y2) // 2)
    break
PYDESC
); [ -n "${xy:-}" ] || return 1; set -- $xy; adb shell input tap "$1" "$2"; }
tapfirst() { # tapfirst <regex> [min-y]
  local xy; xy=$(python3 - /tmp/ui.xml "$1" "${2:-0}" <<'PYTAPFIRST'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
floor = int(sys.argv[3])
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if not t or not re.search(sys.argv[2], t):
        continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m:
        continue
    x1, y1, x2, y2 = map(int, m.groups())
    if y1 < floor:
        continue
    print((x1 + x2) // 2, (y1 + y2) // 2)
    break
PYTAPFIRST
); [ -n "${xy:-}" ] || return 1; set -- $xy; adb shell input tap "$1" "$2"; }
# كل لقطة لازم تثبت إنها هي قبل ما تتكتب: شرط نص فريد في الشجرة. لو الشرط ما اتحققش مفيش ملف
# بيتكتب ورسالة فشل بتطلع بالاسم — اللقطة اللي بتسمّي نفسها غلط أخطر من لقطة ناقصة، و44-station-sheet
# طلعت نسخة بالبايت من 42-trains-result وفضلت تقول إن الدليل كامل.
# وقت/عدّاد بس: تسلسل أرقام فيه نقطتين على الأقل (6:21 م، 1:10:07، ⁦22:30⁩). أرقام البيانات
# (عدد المنتجات، عدد الرحلات) مش متجاهلة — دي محتوى الشاشة، والفرق فيها فرق حقيقي.
clockmask() { sed -E 's/[0-9٠-٩]+(:[0-9٠-٩]+)+/#TIME#/g' "$1"; }
# The phase's own list (main, 20 Dec): a phase run photographs its phase and nothing else. PHASE only chose the
# expected names before, so every phase walked the whole sweep and the 15-minute cap cut it mid-way.
PHASE_LIST=""
svc_phase() {
  # Stage 5 of the 468 proof (Ahmed, 22 Dec): the services tab «خلص ورقك». The loose «مشاويري» pair is gone from
  # this screen and the directory card sits where it was. One shot and one probe, and the absence is asserted
  # too: a frame alone cannot say "the pair is not here", a grep can.
  set_lang light ar
  restart_home
  navtab paper >/dev/null 2>&1 || log "svc: tab paper did not open"
  sleep 6
  clear_overlays || true
  dump
  log "svc screen: $(grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text="//;s/"$//' | tr '\n' '|' | cut -c1-300)"
  probe 65-services-ar 'دليل الخدمات' 20 || log "PROBE FAILED 65-services-ar: the services directory card is not on screen"
  shot 65-services-ar
  if grep -qF 'مشاويري' /tmp/ui.xml; then log "svc: مشاويري is still on screen — the item is not done"; else log "svc: مشاويري is not on screen"; fi
  log "svc done"
}

# deep1 (main, 23 Dec): «خلّص ورقك» بسكرول أعمق مع أرقام من الشجرة، وشيت الشرح من مساره الحقيقي
# (تخطّي شاشة الترحيب من الواجهة، بعدين تاب لسه ما اتزارش).
deep1_phase() {
  set_lang light ar
  restart_home; sleep 5
  navtab paper || hard_fail deep1 "تاب ورقك مش اتفتح"
  sleep 3; clear_overlays || true; sleep 2
  scroll_to_end 40
  sleep 3; raw_shot 99c-services-end
  dump
  {
    echo "wm size: $(adb shell wm size 2>/dev/null | tr -d '\r')"
    echo "font_scale: $(adb shell settings get system font_scale 2>/dev/null | tr -d '\r')"
    echo "--- آخر ١٥ نص على الشاشة (الحدود) ---"
    grep -o 'text="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | tail -15
    echo "--- زر R ---"
    grep -o 'content-desc="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | grep -iE 'رفيق|اسأل' | tail -3
    echo "--- التاب بار ---"
    grep -o 'text="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | grep -E 'رئيسية|ورقك|مواصلات|صلاتك|حسابي' | tail -6
  } > "$OUT/99c-bounds.txt" 2>&1 || true
  # شيت الشرح: أول تشغيل نظيف، تخطّي الترحيب من الواجهة، وبعدها تاب لسه ما اتزارش.
  adb shell pm clear "$PKG" >/dev/null 2>&1; sleep 2
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 12
  clear_overlays || true
  sleep 2
  navtab paper || true; sleep 4
  raw_shot 103-tutorial-sheet
  clear_overlays || true
}

# svcpage (main, 23 Dec): صفحة خدمة على الهيد الحالي — بند ٣ (مفيش جملة تدقيق) وبند ٤ (زرار التذكير
# بتاريخه) محتاجين لقطة، و«قائمة الأوراق» بقت جوّه صفحة الخدمة بعد بنية الكيانات. الفلو ده بيدخل من
# كارت الكيان ← أول إجراء ← صفحة الخدمة، وبياخد اللقطتين + أرقام الشجرة.
svcpage_phase() {
  set_lang light ar
  restart_home; sleep 5
  navtab paper || hard_fail svcpage "تاب ورقك مش اتفتح"
  sleep 3; clear_overlays || true; sleep 2
  tapscroll "مخالفات المرور" >/dev/null 2>&1 || tapfirst 'مخالفات المرور' 300 >/dev/null 2>&1 || true
  sleep 4; clear_overlays || true
  raw_shot 105-entity-page-ar
  dump
  { echo "--- صفحة الكيان ---"; grep -o 'text="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | tail -20; } > "$OUT/105-entity-page.txt" 2>&1 || true
  tapfirst 'استعلام|سداد|تجديد|إصدار|بدل' 200 >/dev/null 2>&1 || true
  sleep 4; clear_overlays || true
  raw_shot 106-service-page-ar
  dump
  { echo "--- صفحة الخدمة ---"; grep -o 'text="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | tail -24; } > "$OUT/106-service-page.txt" 2>&1 || true
}

# final1 (main, 23 Dec): الرن الواحد اللي بياخد كل الإثباتات الجاهزة. كل خطوة best-effort: مفيش
# hard_fail، واللقطة بتتكتب مهما حصل، والآخر بيتقال الناقص بدل ما الرن كله يفشل.
final1_phase() {
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true; sleep 2
  # ١) الخدمات: وش القسم + كيان واحد باختياراته
  navtab paper || log "final1: تاب ورقك مش اتفتح"
  sleep 3; clear_overlays || true; sleep 2
  raw_shot 99a-services-top
  dump
  { echo "--- وش الخدمات ---"; grep -o 'text="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | head -25; } > "$OUT/99a-bounds.txt" 2>&1 || true
  # ٢) سكرول عميق لآخر حد + أرقام الشجرة (R والفجوة والتاب بار)
  scroll_to_end 40
  sleep 3; raw_shot 99c-services-end
  dump
  {
    echo "wm size: $(adb shell wm size 2>/dev/null | tr -d '\r')"
    echo "font_scale: $(adb shell settings get system font_scale 2>/dev/null | tr -d '\r')"
    echo "--- آخر ١٥ نص (الحدود) ---"
    grep -o 'text="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | tail -15
    echo "--- زر R ---"
    grep -o 'content-desc="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | grep -iE 'رفيق|اسأل' | tail -3
    echo "--- التاب بار ---"
    grep -o 'text="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | grep -E 'رئيسية|ورقك|مواصلات|صلاتك|حسابي' | tail -6
  } > "$OUT/99c-bounds.txt" 2>&1 || true
  # ٣) كارت كيان ← أول إجراء ← صفحة الخدمة (بند ٣ و٤)
  restart_home; sleep 5; clear_overlays || true; sleep 2
  navtab paper || true; sleep 3; clear_overlays || true; sleep 2
  tapscroll "مخالفات المرور" >/dev/null 2>&1 || tapfirst 'مخالفات المرور' 300 >/dev/null 2>&1 || log "final1: كارت مخالفات المرور مش اتلاقى"
  sleep 4; clear_overlays || true
  raw_shot 105-entity-page-ar
  tapfirst 'استعلام|سداد|تجديد|إصدار|بدل' 200 >/dev/null 2>&1 || log "final1: مفيش إجراء في صفحة الكيان"
  sleep 4; clear_overlays || true
  raw_shot 106-service-page-ar
  dump
  { echo "--- صفحة الخدمة ---"; grep -o 'text="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | tail -26; } > "$OUT/106-service-page.txt" 2>&1 || true
  # أسفل صفحة الخدمة: «قائمة الأوراق» جوّه الصفحة وزرار التذكير بتاريخه (بند ٣ و٤)
  for _i in 1 2 3; do
    adb shell input swipe 540 1900 540 1000 350 >/dev/null 2>&1 || true
    sleep 1
  done
  sleep 2; raw_shot 108-service-page-lower
  dump
  { echo "--- أسفل صفحة الخدمة ---"; grep -o 'text="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | grep -E 'قائمة الأوراق|ذكّرني|تعديل التذكير|إلغاء التذكير|لم نثبت|تدقيق|الرسوم|الأوراق المطلوبة|المصدر' ; } > "$OUT/108-service-page-lower.txt" 2>&1 || true
  # ٤) صف المظهر عند ٣٢٠ — «بعد» (الـ«قبل» رن صغير على b6d45257)
  adb shell wm size 960x2400 >/dev/null 2>&1; adb shell wm density 480 >/dev/null 2>&1; sleep 2
  adb shell settings put system font_scale 1.3 >/dev/null 2>&1
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 2
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true; sleep 2
  navtab account || log "final1: تاب حسابي مش اتفتح"
  sleep 3; clear_overlays || true; sleep 2
  # «المظهر» بيظهر في الشجرة حتى وهو تحت الطية، فالشرط بقى: العقدة نفسها جوه الشاشة (y بين 300 و1800)
  for _i in 1 2 3 4 5 6 7 8 9 10; do
    dump
    python3 - /tmp/ui.xml <<'PYTHEME' && break
import sys, xml.etree.ElementTree as ET
try: root = ET.parse(sys.argv[1]).getroot()
except Exception: raise SystemExit(1)
for n in root.iter('node'):
    if 'المظهر' in (n.get('text') or ''):
        b = n.get('bounds') or ''
        try: y1 = int(b.split('][')[0].split(',')[1])
        except Exception: raise SystemExit(1)
        raise SystemExit(0 if 300 <= y1 <= 1800 else 1)
raise SystemExit(1)
PYTHEME
    adb shell input swipe 480 1900 480 900 350 >/dev/null 2>&1 || true
    sleep 1
  done
  sleep 2; raw_shot 107-theme-row-320-after
  dump
  { echo "--- صف المظهر ---"; grep -o 'text="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | grep -E 'فاتح|غامق|أسود|تلقائي' ; } > "$OUT/107-theme-row.txt" 2>&1 || true
  adb shell wm size reset >/dev/null 2>&1; adb shell wm density reset >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  # ٥) شيت الشرح فوق المحتوى بالسكرم الجديد
  adb shell pm clear "$PKG" >/dev/null 2>&1; sleep 2
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 12
  clear_overlays || true
  sleep 2
  navtab paper || true; sleep 4
  raw_shot 103-tutorial-sheet
  dump
  { echo "--- شيت الشرح ---"; grep -o 'text="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | tail -14; } > "$OUT/103-tutorial-sheet.txt" 2>&1 || true
  clear_overlays || true
  log "final1: done"
}

# small1 (main, 23 Dec): اللقطتين اللي ناقصين بس — أسفل صفحة الخدمة (قائمة الأوراق + التذكير) وصف المظهر
# عند ٣٢٠، مع إثبات إن wm size وfont_scale نفذوا قبل اللقطة.
small1_phase() {
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true; sleep 2
  navtab paper || log "small1: تاب ورقك مش اتفتح"
  sleep 3; clear_overlays || true; sleep 2
  tapscroll "مخالفات المرور" >/dev/null 2>&1 || tapfirst 'مخالفات المرور' 300 >/dev/null 2>&1 || log "small1: كارت مخالفات المرور مش اتلاقى"
  sleep 4; clear_overlays || true
  tapfirst 'استعلام|سداد' 200 >/dev/null 2>&1 || true
  sleep 4; clear_overlays || true
  for _i in 1 2 3; do
    adb shell input swipe 540 1900 540 1000 350 >/dev/null 2>&1 || true
    sleep 1
  done
  sleep 2; raw_shot 108-service-page-lower
  dump
  { echo "--- أسفل صفحة الخدمة ---"; grep -o 'text="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | grep -E 'قائمة الأوراق|ذكّرني|تعديل التذكير|إلغاء التذكير|لم نثبت|تدقيق|الرسوم|الأوراق المطلوبة|المصدر|الموقع الرسمي'; } > "$OUT/108-service-page-lower.txt" 2>&1 || true
  # صف المظهر عند ٣٢٠: الأوامر بتتنفذ وبتتأكد قبل اللقطة
  adb shell wm size 960x2400 >/dev/null 2>&1; sleep 1
  adb shell wm density 480 >/dev/null 2>&1; sleep 1
  adb shell settings put system font_scale 1.3 >/dev/null 2>&1; sleep 1
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 2
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true; sleep 2
  navtab account || log "small1: تاب حسابي مش اتفتح"
  sleep 3; clear_overlays || true; sleep 2
  for _i in 1 2 3 4 5 6 7 8 9 10; do
    dump
    python3 - /tmp/ui.xml <<'PYTHEME2' && break
import sys, xml.etree.ElementTree as ET
try: root = ET.parse(sys.argv[1]).getroot()
except Exception: raise SystemExit(1)
for n in root.iter('node'):
    if 'المظهر' in (n.get('text') or ''):
        b = n.get('bounds') or ''
        try: y1 = int(b.split('][')[0].split(',')[1])
        except Exception: raise SystemExit(1)
        raise SystemExit(0 if 250 <= y1 <= 1700 else 1)
raise SystemExit(1)
PYTHEME2
    adb shell input swipe 480 1800 480 800 350 >/dev/null 2>&1 || true
    sleep 1
  done
  sleep 2
  {
    echo "wm size: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"
    echo "wm density: $(adb shell wm density 2>/dev/null | tr -d '\r')"
    echo "font_scale: $(adb shell settings get system font_scale 2>/dev/null | tr -d '\r')"
  } > "$OUT/107-scale.txt" 2>&1 || true
  raw_shot 107-theme-row-320-after
  dump
  { echo "--- صف المظهر ---"; grep -o 'text="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | grep -E 'فاتح|غامق|أسود|تلقائي'; } > "$OUT/107-theme-row.txt" 2>&1 || true
  adb shell wm size reset >/dev/null 2>&1; adb shell wm density reset >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  log "small1: done"
}

# theme1 (main, 23 Dec): صف المظهر عند ٣٢٠ لوحده — السكرول بيمشي لحد ما «تلقائي» نفسها تبقى جوه الشاشة.
theme1_phase() {
  set_lang light ar
  adb shell wm size 960x2400 >/dev/null 2>&1; sleep 1
  adb shell wm density 480 >/dev/null 2>&1; sleep 1
  adb shell settings put system font_scale 1.3 >/dev/null 2>&1; sleep 1
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 2
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true; sleep 2
  navtab account || log "theme1: تاب حسابي مش اتفتح"
  sleep 3; clear_overlays || true; sleep 2
  for _i in 1 2 3 4 5 6 7 8 9 10 11 12; do
    dump
    python3 - /tmp/ui.xml <<'PYTH3' && break
import sys, xml.etree.ElementTree as ET
try: root = ET.parse(sys.argv[1]).getroot()
except Exception: raise SystemExit(1)
for n in root.iter('node'):
    if (n.get('text') or '').strip() in ('تلقائي', 'فاتح'):
        b = n.get('bounds') or ''
        try: y1 = int(b.split('][')[0].split(',')[1])
        except Exception: raise SystemExit(1)
        raise SystemExit(0 if 400 <= y1 <= 1750 else 1)
raise SystemExit(1)
PYTH3
    adb shell input swipe 480 1700 480 900 350 >/dev/null 2>&1 || true
    sleep 1
  done
  sleep 2
  {
    echo "wm size: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"
    echo "wm density: $(adb shell wm density 2>/dev/null | tr -d '\r' | tr '\n' ' ')"
    echo "font_scale: $(adb shell settings get system font_scale 2>/dev/null | tr -d '\r')"
  } > "$OUT/107-scale.txt" 2>&1 || true
  raw_shot 107-theme-row-320-after
  dump
  { echo "--- صف المظهر ---"; grep -o 'text="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | grep -E 'فاتح|غامق|أسود|تلقائي'; } > "$OUT/107-theme-row.txt" 2>&1 || true
  adb shell wm size reset >/dev/null 2>&1; adb shell wm density reset >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  log "theme1: done"
}

# trains1 (main, 23 Dec): نتيجة القطارات بعد توحيد الأزرار على RfAction — لقطة واحدة تبيّن الشكل الواحد.
trains1_phase() {
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true; sleep 2
  navtab transit || log "trains1: تاب مواصلات مش اتفتح"
  sleep 3; clear_overlays || true; sleep 2
  tap "القطارات" >/dev/null 2>&1 || tapfirst 'القطارات' 200 >/dev/null 2>&1 || log "trains1: بلاطة القطارات مش اتلاقت"
  sleep 4; clear_overlays || true; sleep 2
  if tap "اعرض القطارات" "اعرض" >/dev/null 2>&1; then
    sleep 14; clear_overlays || true
    raw_shot 109-trains-result-buttons
    dump
    { echo "--- نتيجة القطارات ---"; grep -o 'text="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | tail -24; } > "$OUT/109-trains-result.txt" 2>&1 || true
    # ونزلة لتحت عشان الأزرار اللي تحت الطية
    adb shell input swipe 540 1900 540 1000 350 >/dev/null 2>&1 || true; sleep 2
    raw_shot 109b-trains-result-lower
  else
    log "trains1: زرار اعرض القطارات مش اتلاقى"
  fi
  log "trains1: done"
}

# audit1 (main, 23 Dec): one run that proves exactly what the Gemini audit pass changed, and nothing else.
# Every step confirms the screen it is on before it is photographed (main, 23 Dec): the first attempt shot five
# wrong screens because a text tap landed on the products directory, so a phase now stops at the first mismatch
# and writes the title it actually found to audit1-stop.txt instead of handing over a frame of the wrong screen.
# The shots are the proof, the assert is not the gate (main, 23 Dec): a failed check records what it expected and
# what it found, marks the next frame WRONG-SCREEN, and the phase carries on to the next step. A run that stops at
# the first mismatch costs a full cycle and hands over nothing.
LAST_EXPECT_OK=1
expect_title() { # expect_title <step> <regex...> — records a miss, never stops the phase
  local where=$1; shift
  local i want seen
  for i in 1 2 3 4 5 6; do
    dump
    for want in "$@"; do
      if grep -qE "$want" /tmp/ui.xml; then LAST_EXPECT_OK=1; log "audit1: $where ok ($want)"; return 0; fi
    done
    sleep 2
  done
  LAST_EXPECT_OK=0
  seen=$(grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text="//;s/"$//' | grep -v '^$' | head -8 | tr '\n' '|')
  log "audit1: MISS at $where — expected [$*] found [$seen]"
  { echo "MISS at $where"; echo "expected: $*"; echo "found: $seen"; echo; } >> "$OUT/audit1-misses.txt"
  return 0
}
a1_shot() { # a1_shot <name> — the frame is taken either way, and named for what it is
  if [ "${LAST_EXPECT_OK:-1}" = 0 ]; then log "audit1: $1 marked WRONG-SCREEN"; raw_shot "$1-WRONG-SCREEN"; else raw_shot "$1"; fi
  LAST_EXPECT_OK=1
}

audit1_phase() { # audit1_phase <light|dark> <name-prefix> — the same six screens, in the theme it is given
  local th=${1:-light} pre=${2:-}
  set_lang "$th" ar
  restart_home; sleep 5; clear_overlays || true; sleep 2
  # 110/111 — «دليل المكاتب» is a HOME tile, not a services-tab row: HomeModel.kt:34 declares
  # Base("offices", …دليل المكاتب…, rf_transport_map_pin) and Routes maps `offices` to OfficesLane. Routing in
  # through the paper tab is what broke the second attempt — it landed on «خلّص ورقك» and the phase stopped there
  # (run 51335857547, audit1-stop.txt). Back to home, exact-text tap so a neighbouring tile cannot win, and the
  # governorate chips are the proof the offices screen actually opened.
  expect_title "home" 'الرئيسية|اسأل رفيق|فاضل'
  local off_i
  for off_i in 1 2 3 4; do
    dump; tapx "دليل المكاتب" && break
    adb shell input swipe 585 1900 585 900 300 >/dev/null 2>&1; sleep 2
  done
  sleep 6; clear_overlays || true
  # The lane loads its rows asynchronously and the governorate row is built FROM those rows, so it is empty for the
  # first seconds. Run 51339480863 opened the directory correctly and my regex was the thing that was wrong: it
  # demanded a governorate chip while the row was still empty. Wait for the row's own first chip first.
  for off_i in 1 2 3 4 5 6; do
    dump; grep -q 'كل المحافظات' /tmp/ui.xml && break; sleep 2
  done
  # The artifact describes the screen even when the assertion below fails.
  { echo "--- كل النصوص على شاشة دليل المكاتب ---"
    grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text="//;s/"$//' | head -120
    echo "--- «القاهرة» بالهمزة ---"; grep -o 'text="القاهرة"' /tmp/ui.xml | wc -l
    echo "--- «القاهره» بالهاء ---"; grep -o 'text="القاهره"' /tmp/ui.xml | wc -l
    echo "--- «كل المحافظات» ---"; grep -c 'كل المحافظات' /tmp/ui.xml || true
  } > "$OUT/${pre}110-offices-directory.txt" 2>&1 || true
  # «دليل المكاتب · رفيق» is the lane's own title; the home tile says only «دليل المكاتب», so this string cannot be
  # satisfied by the screen we came from.
  expect_title "offices directory" 'دليل المكاتب · رفيق'
  a1_shot "${pre}110-offices-directory"
  # 116 — the bottom of that same scroll (main, 23 Dec). Removing the shell's 72dp band moved the clearance into
  # the scroller, so the proof is a frame at the end of the scroll: the last chip row must sit above the tab bar,
  # not under it.
  scroll_to_end 10
  sleep 2; clear_overlays || true
  a1_shot "${pre}116-offices-end"
  # 111 — the Cairo filter. The chip sits in a horizontally scrolling row of ~107 governorates, and the data spells
  # it «القاهره» in some rows, so it is tapped by substring. The shot is named for what actually happened.
  if tap "القاهر" >/dev/null 2>&1; then
    sleep 5; clear_overlays || true
    { echo "--- نتيجة تصفية القاهرة ---"
      grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text="//;s/"$//' | head -60
    } > "$OUT/${pre}111-offices-cairo.txt" 2>&1 || true
    a1_shot "${pre}111-offices-cairo"
  else
    log "audit1: شريحة القاهرة مش على الشاشة — 111 هيتصوّر على الدليل كله باسمه الصح"
    { echo "--- شريحة القاهرة مش متاحة في الشاشة الأولى ---"; } > "$OUT/${pre}111-offices-cairo-unavailable.txt" 2>&1 || true
    a1_shot "${pre}111-offices-no-cairo-chip"
  fi
  # 112 — home, the pill and the bar.
  restart_home; sleep 4; clear_overlays || true
  expect_title "home" 'الرئيسية|اسأل رفيق|فاضل'
  a1_shot "${pre}112-home-pill"
  { echo "--- شريط التابات والبيل ---"
    grep -o 'text="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | tail -18
  } > "$OUT/${pre}112-home-pill.txt" 2>&1 || true
  # item 6 (main, 23 Dec): who owns a tap between the pill and the «الرئيسية» tab. The pill's circle sits over the
  # tab cell horizontally, so the question is which node is clickable in that band — the tab, or the AskFab root.
  # Everything clickable in the bottom quarter of the screen, with its bounds, plus the raw tree.
  cp /tmp/ui.xml "$OUT/${pre}112-home-tree.xml" 2>/dev/null || true
  adb shell wm size > "$OUT/${pre}112-screen-size.txt" 2>&1 || true
  python3 - /tmp/ui.xml > "$OUT/${pre}112-home-clickable.txt" 2>&1 <<'PYHIT'
import sys, re, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
W = H = 0
for n in root.iter('node'):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if m:
        W = max(W, int(m.group(3))); H = max(H, int(m.group(4)))
print('screen', W, H, 'bottom-quarter floor y =', int(H * 0.75))
print('--- every clickable / long-clickable node in the bottom quarter ---')
for n in root.iter('node'):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    if y1 < H * 0.75: continue
    clk = n.get('clickable') == 'true' or n.get('long-clickable') == 'true'
    if not clk and not (n.get('text') or '').strip(): continue
    print('clickable=%s long=%s class=%s text=%r desc=%r bounds=[%d,%d][%d,%d]' % (
        n.get('clickable'), n.get('long-clickable'), n.get('class'), (n.get('text') or '').strip(),
        (n.get('content-desc') or '').strip(), x1, y1, x2, y2))
PYHIT
  # 113 — trains: the tab, the tile, then the button that produces the board.
  navtab transit || log "audit1: تاب مواصلات مش اتفتح"
  expect_title "transit tab" 'مواصلات|القطارات|Transit'
  tap "القطارات" >/dev/null 2>&1 || tapfirst 'القطارات' 200 >/dev/null 2>&1 || true
  sleep 4; clear_overlays || true
  expect_title "trains screen" 'اعرض القطارات|القطارات|قطار'
  tap "اعرض القطارات" "اعرض" >/dev/null 2>&1 || log "audit1: زرار اعرض القطارات مش اتلاقى"
  sleep 14; clear_overlays || true
  expect_title "trains board" 'الحجز|قطار|محطة'
  a1_shot "${pre}113-trains-booking-data"
  { echo "--- نصوص الحجز في شاشة القطارات ---"
    grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text="//;s/"$//' | grep -E 'الحجز|رد ' | head -20
  } > "$OUT/${pre}113-trains-booking-data.txt" 2>&1 || true
  # 114 — passport: the services directory, then the service row itself.
  navtab paper || log "audit1: تاب ورقك مش اتفتح"
  expect_title "services tab again" 'خلّص ورقك|دليل الخدمات'
  tapscroll "خلّص ورقك" >/dev/null 2>&1 || true
  sleep 4; clear_overlays || true
  tapscroll "جواز السفر" >/dev/null 2>&1 || log "audit1: جواز السفر مش اتلاقى في القايمة"
  sleep 5; clear_overlays || true
  expect_title "passport page" 'جواز السفر|اختار حالتك|الأوراق المطلوبة'
  a1_shot "${pre}114-passport-service"
  { echo "--- صفحة جواز السفر ---"
    grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text="//;s/"$//' | head -40
  } > "$OUT/${pre}114-passport-service.txt" 2>&1 || true
  # 115 — the same directory again, in whatever theme this phase was told to use, confirmed before anything counts.
  restart_home; sleep 5; clear_overlays || true
  expect_title "home again" 'الرئيسية|اسأل رفيق|فاضل'
  for off_i in 1 2 3 4; do
    dump; tapx "دليل المكاتب" && break
    adb shell input swipe 585 1900 585 900 300 >/dev/null 2>&1; sleep 2
  done
  sleep 6; clear_overlays || true
  for off_i in 1 2 3 4 5 6; do
    dump; grep -q 'كل المحافظات' /tmp/ui.xml && break; sleep 2
  done
  expect_title "offices directory again" 'دليل المكاتب · رفيق'
  { echo "--- الشارات في نفس الوضع ---"
    grep -o 'text="مصدر رسمي"\|text="أكتر من مصدر"\|text="غير رسمي"' /tmp/ui.xml | sort | uniq -c
  } > "$OUT/${pre}115-offices-badges.txt" 2>&1 || true
  a1_shot "${pre}115-offices-badges"
  log "audit1: done"
}

# tile_measure (main, 23 Dec): the eight transit tiles' bounds out of the same hierarchy the frame came from.
# «قياسات البلاطات الثمانية (x, width)» — a picture shows the shape, the numbers prove the symmetry, and the
# numbers are read from the dump taken with the shot, not from a second look at the screen.
tile_measure() { # tile_measure <name-without-.xml>
  python3 - "$OUT/$1.xml" "$OUT/$1.txt" <<'PYMEAS'
import sys, re, xml.etree.ElementTree as ET
src, out = sys.argv[1], sys.argv[2]
labels = ["المترو", "القطارات", "سوبر جيت", "النقل العام", "مواقف وميكروباص",
          "الترددي BRT", "قطار العاصمة", "المونوريل"]
def bounds(n):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds") or "")
    return tuple(map(int, m.groups())) if m else None
rows, seen = [], set()
try:
    tree = ET.parse(src)
except Exception as e:
    open(out, "w", encoding="utf-8").write("no tree: %s\n" % e)
    sys.exit()
parent = {c: p for p in tree.iter() for c in p}
def tile_of(n):
    # The label lives inside the tile; the tile is the nearest clickable ancestor. The first run reported the
    # label's own text bounds (widths 107,151,168,190,202,203) which says nothing about the grid.
    cur = n
    for _ in range(6):
        if cur.get("clickable") == "true":
            return cur
        cur = parent.get(cur)
        if cur is None:
            break
    return n
for n in tree.iter("node"):
    blob = ((n.get("text") or "") + "|" + (n.get("content-desc") or "")).strip()
    for i, lab in enumerate(labels):
        if i in seen or lab not in blob:
            continue
        b = bounds(tile_of(n))
        if b is None:
            continue
        seen.add(i)
        rows.append((i, lab, b[0], b[1], b[2] - b[0], b[3] - b[1]))
        break
lines = ["%-18s x=%4d w=%4d y=%4d h=%3d" % (lab, x, w, y, h)
         for _, lab, x, y, w, h in sorted(rows)]
with open(out, "w", encoding="utf-8") as f:
    f.write("\n".join(lines) + ("\n" if lines else ""))
    if rows:
        f.write("widths: %s\n" % ",".join(str(w) for w in sorted({r[4] for r in rows})))
        f.write("heights: %s\n" % ",".join(str(h) for h in sorted({r[5] for r in rows})))
        f.write("xs: %s\n" % ",".join(str(x) for x in sorted({r[2] for r in rows})))
    missing = [lab for i, lab in enumerate(labels) if i not in seen]
    if missing:
        f.write("missing: " + ", ".join(missing) + "\n")
PYMEAS
  cat "$OUT/$1.txt" 2>/dev/null
}

# v478 (main, 23 Dec): the screens build 478 actually changed, photographed on the hash that was delivered.
# Light, Arabic, one frame each, and the phase never stops on a failed check - a wrong screen is marked.
v478_phase() {
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  expect_title "home" 'الرئيسية|اسأل رفيق|فاضل'
  a1_shot "120-home-prayer-band"
  navtab transit || log "v478: تاب مواصلات مش اتفتح"
  sleep 3; clear_overlays || true
  expect_title "transit grid" 'مواصلات|القطارات|BRT'
  a1_shot "121-transit-icons"
  navtab home || log "v478: تاب الرئيسية مش اتفتح"
  sleep 2; clear_overlays || true
  tap "اسأل مجرب" || log "v478: اسأل مجرب مش اتلاقى"
  sleep 5; clear_overlays || true
  expect_title "community" 'اسأل مجرب|شارك تجربتك|مشاركات'
  a1_shot "122-community-post-bar"
  navtab paper || log "v478: تاب ورقك مش اتفتح"
  sleep 3; clear_overlays || true
  scroll_to_end 12
  sleep 2; clear_overlays || true
  a1_shot "123-services-end"
  navtab account || log "v478: تاب حسابي مش اتفتح"
  sleep 3; clear_overlays || true
  tap "تعديل" || log "v478: زرار تعديل مش اتلاقى"
  sleep 4; clear_overlays || true
  expect_title "edit sheet" 'تعديل البروفايل|الصورة الرمزية'
  a1_shot "124-edit-sheet"
  log "v478: done"
}

# fab_overlap (main, 23 Dec): does the floating R cover anything a finger can press, and how far is the last card
# from it. Read from the same hierarchy the frame came from: the button's own node, every clickable node, and the
# tab bar's top edge. The frame shows the shape; this file is the number the shape has to satisfy.
fab_overlap() { # fab_overlap <name-without-.xml>
  python3 - "$OUT/$1.xml" "$OUT/$1.txt" <<'PYFAB'
import sys, re, xml.etree.ElementTree as ET
src, out = sys.argv[1], sys.argv[2]
def bounds(n):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds") or "")
    return tuple(map(int, m.groups())) if m else None
def label(n):
    return ((n.get("text") or "").strip() or (n.get("content-desc") or "").strip())[:40]
lines = []
try:
    tree = ET.parse(src)
except Exception as e:
    open(out, "w", encoding="utf-8").write("no tree: %s\n" % e)
    sys.exit()
nodes = list(tree.iter("node"))
fab = None
for n in nodes:
    if "اسأل رفيق" in (n.get("content-desc") or ""):
        fab = bounds(n)
        break
lines.append("fab: %s" % ("none on this frame" if fab is None else str(fab)))
if fab is not None:
    x1, y1, x2, y2 = fab
    hits = []
    for n in nodes:
        if n.get("clickable") != "true":
            continue
        b = bounds(n)
        if b is None or b == fab:
            continue
        if b[0] < x2 and b[2] > x1 and b[1] < y2 and b[3] > y1:
            hits.append((label(n), b))
    lines.append("clickable nodes under the fab: %d" % len(hits))
    for lab, b in hits:
        lines.append("  OVERLAP %-40s %s" % (lab, b))
    if not hits:
        lines.append("  none: the button covers no tappable target on this frame")
# where the lowest tappable thing ends, so «the last card is clear» is a number
cards = []
for n in nodes:
    if n.get("clickable") != "true":
        continue
    b = bounds(n)
    if b is None or (fab is not None and b == fab):
        continue
    if b[3] - b[1] > 40:
        cards.append((b[3], label(n), b))
cards.sort(reverse=True)
lines.append("lowest tappable rows (bottom edge, bounds):")
for _, lab, b in cards[:4]:
    lines.append("  %-40s %s" % (lab, b))
open(out, "w", encoding="utf-8").write("\n".join(lines) + "\n")
PYFAB
  cat "$OUT/$1.txt" 2>/dev/null
}

# transit48 (main, 23 Dec): the 4x2 transit grid on the tree that changed it — light and dark, then one tile
# selected in each theme. Two things the frame has to settle: every tile the same width, and a selected tile the
# same size as an idle one (the border is drawn inside the tile, so selection must not move anything).
transit48_phase() {
  local th pre
  for th in light dark; do
    if [ "$th" = dark ]; then pre=132; else pre=130; fi
    set_lang "$th" ar
    restart_home; sleep 5; clear_overlays || true
    expect_title "home" 'الرئيسية|اسأل رفيق|فاضل'
    navtab transit || log "transit48: تاب مواصلات مش اتفتح ($th)"
    sleep 3; clear_overlays || true
    expect_title "transit grid" 'مواصلات|القطارات|BRT'
    a1_shot "${pre}-transit-grid-$th"
    dump; cp /tmp/ui.xml "$OUT/${pre}-transit-grid-$th.xml" 2>/dev/null || true
    tile_measure "${pre}-transit-grid-$th"
    tap "المونوريل" >/dev/null 2>&1 || log "transit48: المونوريل مش اتلاقى ($th)"
    sleep 3; clear_overlays || true
    a1_shot "$((pre + 1))-transit-selected-$th"
    dump; cp /tmp/ui.xml "$OUT/$((pre + 1))-transit-selected-$th.xml" 2>/dev/null || true
    tile_measure "$((pre + 1))-transit-selected-$th"
  done
  log "transit48: done"
}

# station_measure (main, 23 Dec): the two station fields and the swap button, from one dump. The review measured
# 293px against 274px and the swap button 68px below the fields' axis; this prints the two fields' bounds, the
# button's, and the two axis centres so «same width» and «same axis» are numbers in the artifact.
station_measure() { # station_measure <name-without-.xml>
  python3 - "$OUT/$1.xml" "$OUT/$1.txt" <<'PYSTN'
import sys, re, xml.etree.ElementTree as ET
src, out = sys.argv[1], sys.argv[2]
def bounds(n):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds") or "")
    return tuple(map(int, m.groups())) if m else None
try:
    tree = ET.parse(src)
except Exception as e:
    open(out, "w", encoding="utf-8").write("no tree: %s\n" % e)
    sys.exit()
parent = {c: p for p in tree.iter() for c in p}
def clickable_of(n):
    cur = n
    for _ in range(8):
        if cur.get("clickable") == "true":
            return cur
        cur = parent.get(cur)
        if cur is None:
            break
    return n
fields, swap = {}, None
for n in tree.iter("node"):
    blob = ((n.get("text") or "") + "|" + (n.get("content-desc") or "")).strip()
    if "بدّل المحطتين" in blob and swap is None:
        swap = bounds(clickable_of(n)) or bounds(n)
    for key, lab in (("from", "محطة الركوب"), ("to", "محطة النزول")):
        if key in fields or lab not in blob:
            continue
        b = bounds(clickable_of(n)) or bounds(n)
        if b:
            fields[key] = b
lines = []
for key in ("from", "to"):
    b = fields.get(key)
    lines.append("%s: %s" % (key, "missing" if b is None else
                             "x=%d w=%d y=%d h=%d" % (b[0], b[2] - b[0], b[1], b[3] - b[1])))
if "from" in fields and "to" in fields:
    wf, wt = fields["from"][2] - fields["from"][0], fields["to"][2] - fields["to"][0]
    lines.append("width diff: %d" % abs(wf - wt))
    lines.append("row span: x %d..%d  (end margin %d)" % (
        min(fields["from"][0], fields["to"][0]), max(fields["from"][2], fields["to"][2]),
        max(fields["from"][2], fields["to"][2])))
lines.append("swap: %s" % ("missing" if swap is None else
                           "x=%d w=%d y=%d h=%d" % (swap[0], swap[2] - swap[0], swap[1], swap[3] - swap[1])))
if swap is not None and "from" in fields:
    field_axis = (fields["from"][1] + fields["from"][3]) / 2.0
    swap_axis = (swap[1] + swap[3]) / 2.0
    lines.append("axis diff: %d px (fields %.0f, swap %.0f)" % (abs(field_axis - swap_axis), field_axis, swap_axis))
open(out, "w", encoding="utf-8").write("\n".join(lines) + "\n")
PYSTN
  cat "$OUT/$1.txt" 2>/dev/null
}

# home48 (main, 23 Dec): home at the END of its list, not in the middle. Two frames per theme: the end with the
# button gone (that is what the rule does after a scroll down), and then a short scroll back up which brings the
# button in — that second frame is the one that answers «does the button cover a card a finger can press», and
# fab_overlap writes the answer as bounds, not as an opinion.
home48_phase() {
  local th pre i cur prev same
  for th in light dark; do
    if [ "$th" = dark ]; then pre=142; else pre=140; fi
    set_lang "$th" ar
    restart_home; sleep 5; clear_overlays || true
    expect_title "home" 'الرئيسية|اسأل رفيق|فاضل'
    prev=""; same=0
    for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14; do
      dump
      cur=$(grep -o 'text="[^"]*"' /tmp/ui.xml | md5sum | cut -c1-10)
      if [ "$cur" = "$prev" ]; then same=$((same + 1)); else same=0; fi
      prev=$cur
      [ "$same" -ge 2 ] && break
      adb shell input swipe 585 1900 585 700 260 >/dev/null 2>&1
      sleep 2
    done
    clear_overlays || true
    a1_shot "${pre}-home-end-$th"
    dump; cp /tmp/ui.xml "$OUT/${pre}-home-end-$th.xml" 2>/dev/null || true
    fab_overlap "${pre}-home-end-$th"
    # Bring the button back in without leaving the bottom: a short scroll up, then the frame.
    adb shell input swipe 585 900 585 1500 300 >/dev/null 2>&1
    sleep 3; clear_overlays || true
    a1_shot "$((pre + 1))-home-end-fab-$th"
    dump; cp /tmp/ui.xml "$OUT/$((pre + 1))-home-end-fab-$th.xml" 2>/dev/null || true
    fab_overlap "$((pre + 1))-home-end-fab-$th"
  done
  log "home48: done"
}

# p1fix (main, 23 Dec): the two things the visual review measured, and the two fixed elements the pill was covering.
# One theme (light) because these are geometry, not colour: the station fields' widths and the swap button's axis,
# then the service call to action and the account rows with fab_overlap writing whether the pill still lands on them.
p1fix_phase() {
  # (main، ٢٧ ديسمبر ٩:٤١) الفريم لازم يكون من الـAPK الموقّع (بناء ٥٣١) مش من debug مبيّت هنا.
  install_release_apk
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  expect_title "home" 'الرئيسية|اسأل رفيق|فاضل'
  navtab transit || log "p1fix: تاب مواصلات مش اتفتح"
  sleep 4; clear_overlays || true
  expect_title "transit grid" 'مواصلات|القطارات|BRT'
  a1_shot "150-transit-stations"
  dump; cp /tmp/ui.xml "$OUT/150-transit-stations.xml" 2>/dev/null || true
  station_measure "150-transit-stations"
  # 153 (main, 23 Dec): the fixed price line after the end space moved to the physical right. The line sits at the
  # bottom of the transit screen and never scrolls, so this frame is the only proof that the pill is off it.
  a1_shot "153-transit-source-line"
  dump; cp /tmp/ui.xml "$OUT/153-transit-source-line.xml" 2>/dev/null || true
  fab_overlap "153-transit-source-line"
  # The service page: the nearest-office call to action is the primary action the pill was sitting on.
  navtab paper || log "p1fix: تاب ورقك مش اتفتح"
  sleep 4; clear_overlays || true
  expect_title "services" 'خلّص ورقك|دليل الخدمات'
  tapscroll "خلّص ورقك" >/dev/null 2>&1 || log "p1fix: خلّص ورقك مش اتلقى"
  sleep 4; clear_overlays || true
  expect_title "services directory" 'دليل الخدمات|كل الخدمات|جواز السفر'
  tapscroll "جواز السفر" >/dev/null 2>&1 || log "p1fix: جواز السفر مش اتلقى"
  sleep 6; clear_overlays || true
  expect_title "service page" 'جواز السفر|الأوراق المطلوبة|المكاتب'
  scroll_to_end 8
  sleep 2; clear_overlays || true
  adb shell input swipe 585 900 585 1400 300 >/dev/null 2>&1
  sleep 3; clear_overlays || true
  a1_shot "151-service-cta"
  dump; cp /tmp/ui.xml "$OUT/151-service-cta.xml" 2>/dev/null || true
  fab_overlap "151-service-cta"
  navtab account || log "p1fix: تاب حسابي مش اتفتح"
  sleep 4; clear_overlays || true
  expect_title "account" 'حسابي|الإشعارات|الباقة'
  scroll_to_end 8
  sleep 2; clear_overlays || true
  adb shell input swipe 585 900 585 1400 300 >/dev/null 2>&1
  sleep 3; clear_overlays || true
  a1_shot "152-account-rows"
  dump; cp /tmp/ui.xml "$OUT/152-account-rows.xml" 2>/dev/null || true
  fab_overlap "152-account-rows"
  log "p1fix: done"
}

# reach48 (main, 23 Dec): the screens the sweep could not reach at all. Three of them have a path that already works
# in audit1 and the mushaf phase, so this is that path applied where it was never applied - not a new guess:
# «خلّص ورقك» opens the services directory (tapscroll on the row, the tab itself only lands on it), a service row
# inside the directory opens the service page, and the mushaf reader opens from the worship tab.
reach48_phase() {
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  expect_title "home" 'الرئيسية|اسأل رفيق|فاضل'
  navtab paper || log "reach48: تاب ورقك مش اتفتح"
  sleep 4; clear_overlays || true
  expect_title "services tab" 'خلّص ورقك|دليل الخدمات'
  # One shot, not two (run 51386867757): «160-services-tab» and «161-services-directory» came out byte-identical
  # (226395 bytes each, same sha256) because the tab IS the directory - there is no intermediate screen to
  # photograph, and the harness's own duplicate rule would fail the run for claiming two. The directory is the
  # frame worth keeping.
  a1_shot "160-services-directory"
  dump; cp /tmp/ui.xml "$OUT/160-services-directory.xml" 2>/dev/null || true
  adb shell input swipe 585 1800 585 900 300 >/dev/null 2>&1
  sleep 3; clear_overlays || true
  # Promo rule (main, 23 Dec, after the measurement): a floating «R» pill at rest covers 12,672 px² of the fourth
  # card's text in this list, and it is gone the moment the list scrolls - so a promo frame is taken AFTER a small
  # scroll, never at the top. The list already keeps the last card clear (ServicesScreen.kt:176, 80dp bottom inset);
  # the at-rest overlap of a mid-list card is accepted until Muse rules on hiding the pill on list screens.
  a1_shot "161-services-directory-scrolled"
  # The service page: «جواز السفر» is below the fold in this directory and tapscroll gave up on it three times
  # (run 51386867757 logged «جواز السفر مش اتلقى»), so the phase tries the rows the frame actually shows and
  # takes the first one that opens. The proof is that a service row opens its page, not which row it was.
  local opened=""
  for row in "جواز السفر" "وثيقة الزواج" "شهادة الميلاد" "بطاقة الرقم القومي" "القيد الفردي والعائلي"; do
    if tapscroll "$row" >/dev/null 2>&1; then opened="$row"; break; fi
  done
  [ -n "$opened" ] && log "reach48: صفحة الخدمة اتفتحت من «$opened»" || log "reach48: مفيش صف خدمة اتفتح"
  sleep 6; clear_overlays || true
  expect_title "service page" "$opened|الأوراق المطلوبة|المكاتب|الرسوم|المستندات|الشروط"
  scroll_to_end 8 || true
  sleep 2; clear_overlays || true
  adb shell input swipe 585 900 585 1400 300 >/dev/null 2>&1
  sleep 3; clear_overlays || true
  a1_shot "162-service-page"
  dump; cp /tmp/ui.xml "$OUT/162-service-page.xml" 2>/dev/null || true
  # A measurement that cannot read its dump must not take the phase down with it: run 51386867757 stopped here
  # and never reached the mushaf, which is the shot main was actually waiting for.
  fab_overlap "162-service-page" || true
  # The mushaf reader: the path mushaf_phase already proves - worship tab, then «المصحف».
  navtab worship || log "reach48: تاب صلاتك مش اتفتح"
  sleep 3; clear_overlays || true
  dump
  tapx "المصحف" >/dev/null 2>&1 || tap "المصحف" >/dev/null 2>&1 || log "reach48: المصحف مش اتلقى"
  sleep 8; clear_overlays || true
  expect_title "mushaf reader" 'الفاتحة|صفحة|جزء|كمّل من هنا'
  a1_shot "163-mushaf-reader"
  log "reach48: done"
}

case "${PHASE:-all}" in
  all|"") PHASE_LIST="" ;;
  *) PHASE_LIST="scripts/expected-${PHASE}.txt" ;;
esac
PHASE_NAMES=""
if [ -n "$PHASE_LIST" ] && [ -f "$PHASE_LIST" ]; then PHASE_NAMES=" $(tr '\n' ' ' < "$PHASE_LIST") "; fi
phase_allows() { # phase_allows <name>
  [ -z "$PHASE_NAMES" ] && return 0
  case "$PHASE_NAMES" in *" $1 "*) return 0 ;; esac
  # A frame marked WRONG-SCREEN is still the frame the phase asked for, and it is the one most worth keeping:
  # the allow-list must not swallow it (run 51341341721 wrote no 110/111 at all because the names had changed
  # and nothing said so).
  case "$1" in *-WRONG-SCREEN) case "$PHASE_NAMES" in *" ${1%-WRONG-SCREEN} "*) return 0 ;; esac ;; esac
  return 1
}

have_shot() { # have_shot <name> — already captured on this hash (HAVE, space separated)
  [ -n "${HAVE:-}" ] || return 1
  case " ${HAVE} " in *" $1 "*) return 0 ;; esac
  return 1
}
probe() { # probe <name> <regex> [<wait-seconds>] [<selected-tab-regex>]
  local name=$1 want=$2 wait=${3:-0} tabre=${4:-} i=0
  # Resumable: a shot the previous run already wrote on this hash is not redone, so a run that
  # hits the step cap continues from where it stopped instead of starting over.
  if have_shot "$name"; then log "probe $name: موجودة على الهاش — اتخطّت"; return 0; fi
  # لقطة برّه المرحلة الحالية مش مطلوبة، فمفيش ملف بيتكتب — والبروب ما يطلبهاش. من غير السطر ده،
  # `hard_fail` بتاع «البروب نجح والـPNG مش موجود» كان بيوقف كل مرحلة عند أول لقطة برّه قايمتها
  # (رن 50599687942 وقف عند 40-transit).
  if ! phase_allows "$name"; then log "probe $name: مش في مرحلة ${PHASE:-all} — اتخطّت"; return 0; fi
  while :; do
    dump
    # شجرة من غير eg.rafeeq.app معناها التطبيق مش في المقدمة (لانشر/درج تطبيقات)، وأي شرط بيتطابق
    # عليها يبقى نجاح كاذب: رن 50334323232 قبل 94e-account-en-light لأن شرطها فيه Settings والدرج
    # فيه Settings كمان. اللقطة دي كانت هتتبعت كدليل على «حسابي» وهي درج التطبيقات.
    # ضغطة على رقم تليفون جوه شاشة بتفتح الـdialer بره التطبيق (رن 50342831600: 97/98 وقعوا على
    # «key pad | Favorites | Recents»). بنرجع بالـBACK بدل ما الشاشة تفضل بره التطبيق.
    if grep -qE 'ADD A FAVORITE|key pad' /tmp/ui.xml 2>/dev/null; then
      adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
    fi
    if ! grep -q "$PKG" /tmp/ui.xml 2>/dev/null; then
      i=$((i+3)); [ "$i" -le "$wait" ] || break; sleep 3; continue
    fi
    # A lane's intro sheet is not the screen, and its own sentence can satisfy a screen's condition: run
    # 50555637268 passed «المصحف» on the «صلاتك» sheet's text («المواقيت والمصحف والأذكار») and filed the sheet
    # as the mushaf page. While the sheet is up, no condition counts - it is closed first, then the loop looks
    # again. A condition that only the sheet can satisfy therefore fails instead of passing.
    if grep -qF "فهمت" /tmp/ui.xml 2>/dev/null || grep -qF "GOT IT" /tmp/ui.xml 2>/dev/null; then
      log "probe $name: الشيت التعريفي مفتوح — مش دليل، بيتقفل"
      tap "فهمت" >/dev/null 2>&1 || tap "GOT IT" >/dev/null 2>&1 || true
      sleep 2
      i=$((i+2)); [ "$i" -le "$wait" ] || { log "PROBE FAILED $name: الشيت التعريفي مقفولش"; return 1; }
      continue
    fi
    if grep -qE "$want" /tmp/ui.xml && { [ -z "$tabre" ] || tabsel "$tabre" >/dev/null; }; then
      # The PNG and the tree were taken at two different moments, and on a live screen the
      # numbers move between them: 74-night-trains shipped a PNG saying 21 next to a tree
      # saying 20 (17 Dec). Take the shot, read the tree again, and only accept the pair when
      # the screen did not change across it — otherwise the number and the file are not the
      # same evidence.
      texts > /tmp/texts-a.txt
      crash_check "probe $name"
      shot "$name"; keep "$name"
      # الشجرة بتتحفظ لحظة اللقطة (main، ٢٤ ديسمبر): التطبيق بيرجع للرئيسية بعد اللقطة، فاللي بيقرا
      # /tmp/ui.xml بعدين بيقرا شاشة تانية خالص.
      cp /tmp/ui.xml "$OUT/$name-tree.xml" 2>/dev/null || true
      dump
      texts > /tmp/texts-b.txt
      if cmp -s /tmp/texts-a.txt /tmp/texts-b.txt; then
        cp /tmp/texts-b.txt "$OUT/$name-text.txt"
        # اللقطة = ملف. شرط اتطابق من غير PNG على القرص يبقى فشل، مش نجاح.
        if [ ! -s "$OUT/$name.png" ]; then
          # حارس بيقول تمام والصورة مش موجودة أخطر من الأحمر (main، 20 Dec): الأخضر لازم يبقى دليل.
          hard_fail "$name" "البروب نجح والـPNG مش مكتوب على القرص — مفيش دليل"
        fi
        log "probe $name ok (stable): $(head -c 200 "$OUT/$name-text.txt")"
        return 0
      fi
      # الساعة والعدّاد التنازلي بيتغيّروا لوحدهم بين الشجرتين والشاشة هي هي، فالشاشات اللي فيها
      # عدّاد (الرئيسية 60/70/71) كانت بتترفض كل مرة وهي صح (رن 50080984861). المقارنة التانية
      # بتتم على نسخة الأرقام اللي على شكل ساعة/عدّاد متجاهلة **بس**: أي فرق في الكلام نفسه لسه
      # بيرفض اللقطة. والشجرتين بيتحفظوا في الأرتيفاكت، فاللي اتجاهل يبقى مقروء مش مظنون.
      if cmp -s <(clockmask /tmp/texts-a.txt) <(clockmask /tmp/texts-b.txt); then
        cp /tmp/texts-a.txt "$OUT/$name-tree-at-shot.txt"
        cp /tmp/texts-b.txt "$OUT/$name-tree-after.txt"
        cp /tmp/texts-a.txt "$OUT/$name-text.txt"
        log "probe $name ok (the clock/countdown moved, the screen did not): $(head -c 200 "$OUT/$name-text.txt")"
        return 0
      fi
      log "probe $name: الشاشة اتغيّرت بين اللقطة والشجرة — إعادة"
    fi
    i=$((i+3)); [ "$i" -le "$wait" ] || break
    sleep 3
  done
  # الفشل بيطبع الشاشة اللي إحنا فيها فعلًا، عشان السبب يبقى مقروء من غير رن تاني.
  # الفشل بيسيب الشجرة كاملة والنص كامل، عشان السبب يتشخّص من غير رن تاني.
  keep "$name-failed"; texts > "$OUT/$name-failed-text.txt"
  echo "::error::$name: مفيش /$want/ في الشجرة — الشاشة: $(head -c 300 "$OUT/$name-failed-text.txt")" >&2
  log "PROBE FAILED $name: مفيش /$want/ في الشجرة — مفيش ملف اتكتب | الشاشة: $(head -c 400 "$OUT/$name-failed-text.txt")"
  return 1
}
# التاب المفتوح هو الدليل، مش نص جوه الشاشة: «Prayer times» موجودة على الرئيسية كمان، و«سوبر جيت»
# موجودة على شريحة. الشرط بقى حالة selected="true" على التاب نفسه (رن 50132009058: ٩٩ج/٩٩ح طلعت
# الرئيسية، لأن تاب الصلاة في الإنجليزي اسمه Prayer مش Your prayer).
tabsel() { # tabsel <label-regex>
  python3 - /tmp/ui.xml "$1" <<'PYTAB'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); want = re.compile(sys.argv[2])
def b(n):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    return tuple(map(int, m.groups())) if m else None
sel = [x for x in (b(n) for n in root.iter('node') if n.get('selected') == 'true') if x]
if not sel:
    print('no-selected'); raise SystemExit(1)
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if not t or not want.search(t): continue
    bb = b(n)
    if not bb: continue
    cx, cy = (bb[0] + bb[2]) // 2, (bb[1] + bb[3]) // 2
    for s in sel:
        if s[0] - 60 <= cx <= s[2] + 60 and s[1] - 90 <= cy <= s[3] + 90:
            print('selected'); raise SystemExit(0)
print('not-selected'); raise SystemExit(1)
PYTAB
}
# التابات الخمسة أماكنها ثابتة في اللغتين، فالتنقّل بالإحداثيات وبعدها نتحقق من الـselected.
navtab() { # navtab <home|paper|transit|prayer|account>
  # بالاسم مش بالإحداثيات: شريط التابات بيتقلب مع اتجاه اللغة (في الإنجليزي «صلاتك» بقيت في
  # مكان «ورقك»)، فالإحداثيات العربية وقعت على دليل الخدمات في رن 50162683892. الاسم موجود في
  # الشجرة في اللغتين، والتحقق من selected="true" هو اللي بيقفل الموضوع.
  local key=$1 ar en
  case "$key" in
    home)    ar="الرئيسية"; en="Home" ;;
    paper)   ar="خلّص ورقك"; en="Paperwork" ;;
    transit) ar="مواصلات"; en="Transit" ;;
    prayer)  ar="صلاتك";   en="Prayer" ;;
    account) ar="حسابي";   en="Account" ;;
  esac
  local i
  for i in 1 2 3; do
    dump
    tap "$ar" "$en" >/dev/null 2>&1 || true
    sleep 4
    crash_check "navtab $key"
    dump
    tabsel "$ar|$en" >/dev/null && { log "navtab $key ok"; return 0; }
    log "navtab $key: التاب مش محدّد بعد المحاولة $i"
    sleep 2
  done
  # التاب نفسه ممكن يكون فتح والتحقق `selected` هو اللي فشل (main، 20 Dec): الفرق بين «التاب بايظ»
  # و«الحارس غلط» هو نص الشاشة اللي وصلنالها. لو نص الشاشة بتاعة التاب موجود، التاب شغال.
  if grep -qE "$(tab_marker "$key")" /tmp/ui.xml 2>/dev/null; then
    log "navtab $key: الشاشة اتفتحت والتحت-شريط مش معلّم selected — التاب شغال، والتحقق هو اللي فشل"
    return 0
  fi
  log "navtab $key: الشاشة نفسها مش موجودة — التاب مش بيفتح"
  return 1
}
# نص بيثبت إن شاشة التاب وصلناها فعلًا (مش التاب نفسه في الشريط).
tab_marker() {
  case "$1" in
    home)    echo "مواقيت الصلاة|Prayer times" ;;
    paper)   echo "خلص ورقك|Paperwork" ;;
    transit) echo "مخطط رحلة|Trip planner" ;;
    prayer)  echo "المصحف|Quran" ;;
    account) echo "الاشتراك|Subscription|الإعدادات|Settings" ;;
    *)       echo "\x00" ;;
  esac
}
# الشريحة اللي بره الشاشة: بنرجع لفوق، وبنسحب صف الشرايح أفقيًا في الاتجاهين لحد ما تبان.
chip_tap() { # chip_tap <regex>
  local want=$1 i xy
  for i in $(seq 1 10); do
    dump
    xy=$(python3 - /tmp/ui.xml "$want" <<'PYCHIP'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); want = re.compile(sys.argv[2])
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if not t or not want.search(t): continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    if y1 < 300 or y1 > 2150: continue
    print((x1 + x2) // 2, (y1 + y2) // 2); raise SystemExit(0)
raise SystemExit(1)
PYCHIP
) || true
    if [ -n "${xy:-}" ]; then set -- $xy; adb shell input tap "$1" "$2"; log "chip_tap $want @ $1,$2"; return 0; fi
    case $((i % 3)) in
      1) adb shell input swipe 585 900 585 1900 300 >/dev/null 2>&1 ;;   # لفوق
      2) adb shell input swipe 900 1250 200 1250 300 >/dev/null 2>&1 ;;  # صف الشرايح يمين→شمال
      *) adb shell input swipe 200 1250 900 1250 300 >/dev/null 2>&1 ;;  # وبالعكس
    esac
    sleep 2
  done
  log "chip_tap: $want مش ظاهرة بعد ١٠ محاولات"
  return 1
}
# شاشة المواصلات الرئيسية (صف الشرايح ظاهر). التطبيق بيرجّع آخر تاب (LRT) بعد restart، فصف
# الشرايح بيبقى مستخبي ورا نتيجة قديمة — بنفكّها بـBACK قبل أي ضغط على شريحة.
transit_home() { # transit_home
  local i
  for i in 1 2 3 4; do
    navtab transit
    scroll_top; dump
    # اللغة مش شرط: التاب المفتوح هو الدليل، والشرايح بتتغير أسماؤها مع اللغة.
    tabsel 'مواصلات|Transit' >/dev/null && { log "transit_home ok (try $i)"; return 0; }
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 3
  done
  log "transit_home: صف الشرايح مش ظاهر"
  return 1
}
# زر «اسأل رفيق» عائم فوق المحتوى، فالمطلوب إن مفيش نص تحته عند آخر السكرول — بنقيسه من الشجرة.
fabcheck() { # fabcheck <label>
  python3 - /tmp/ui.xml "$1" <<'PYFAB' | tee -a "$OUT/fab-clearance.txt"
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
def rect(n):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    return tuple(map(int, m.groups())) if m else None
fab = None
for n in root.iter('node'):
    if 'اسأل رفيق' in (n.get('content-desc') or ''):
        r = rect(n)
        if r: fab = r; break
if not fab:
    print(sys.argv[2] + ': FAB مش على الشاشة'); raise SystemExit
hits = []
for n in root.iter('node'):
    txt = (n.get('text') or '').strip()
    r = rect(n)
    if not txt or not r: continue
    x1, y1, x2, y2 = r
    if x2 > fab[0] and x1 < fab[2] and y2 > fab[1] and y1 < fab[3]: hits.append(txt)
print(sys.argv[2] + ': FAB ' + str(fab) + ' | نصوص تحته: ' + (', '.join(hits) if hits else 'مفيش'))
# The bar's own top edge, from the tab labels themselves: the pill must never reach into it (22 Dec - it covered
# «الرئيسية» on «حسابي» and nothing failed). The labels are the bar's content, so their top is its top.
TAB_LABELS = {'الرئيسية', 'ورقك', 'مواصلات', 'صلاتك', 'حسابي'}
# Only the bottom of the screen: «حسابي» is also the page's own header, and taking the topmost match read the header
# at y=142 as the bar (run 51047329577). The tab labels are in the last quarter of the screen.
h = int((root.get('bounds') or '[0,0][0,0]').replace('][', ',').strip('[]').split(',')[3] or 0) or 2532
tops = [rect(n)[1] for n in root.iter('node')
        if (n.get('text') or '').strip() in TAB_LABELS and rect(n) and rect(n)[1] > h * 0.75]
# «Above the bar» is not a number to guess: the bar's own items are in the tree, so the check is whether the pill's
# rectangle touches ANY of them - label or icon - wherever they sit. An earlier version subtracted a guessed 28dp from
# the label's top and called a correct layout a 29dp gap (run 51049452238's predecessor), which is why the rule is
# overlap with the items themselves, not distance from a constant.
# The target is 24dp above the bar, not merely "not overlapping" (main, 22 Dec). The bar is the full-width container
# that holds the tab labels; its top edge is the number the pill's bottom edge is measured against, and the tolerance is
# one dp because a 24dp gap that drifts back to 4 is a different design - 4 is what it was, and it read as part of the bar.
items, bar_top = [], None
for n in root.iter('node'):
    r = rect(n)
    if not r:
        continue
    txt = (n.get('text') or '').strip()
    desc = (n.get('content-desc') or '').strip()
    if txt in TAB_LABELS or desc in TAB_LABELS:
        items.append((txt or desc, r))
    if (r[2] - r[0]) > 0.9 * 1170 and 0.8 * 2532 < r[1] < 0.96 * 2532:
        bar_top = r[1] if bar_top is None else min(bar_top, r[1])
if bar_top is None:
    print(sys.argv[2] + ': مفيش شريط تنقل في الشجرة — الفحص مش قادر يحكم')
    raise SystemExit(1)
hits = [name for name, r in items if r[2] > fab[0] and r[0] < fab[2] and r[3] > fab[1] and r[1] < fab[3]]
if hits:
    print(sys.argv[2] + ': FAB OVERLAPS NAV ITEMS — ' + ', '.join(hits) + ' | fab ' + str(fab))
    raise SystemExit(1)
density = 3.0  # the run's 1170px over 390dp
gap_dp = (bar_top - fab[3]) / density
if abs(gap_dp - 24.0) > 1.0:
    print(sys.argv[2] + ': FAB GAP IS ' + ('%.1f' % gap_dp) + 'dp, expected 24±1 (fab bottom ' + str(fab[3]) + ', bar top ' + str(bar_top) + ')')
    raise SystemExit(1)
print(sys.argv[2] + ': FAB is ' + ('%.1f' % gap_dp) + 'dp above the bar (fab bottom ' + str(fab[3]) + ', bar top ' + str(bar_top) + ')')
PYFAB
}
# الضغط على أول عنصر من نوع معيّن (خانة كتابة، مثلاً) — الشرط بيبقى على النوع مش على النص.
tapclass() { local xy; xy=$(python3 - /tmp/ui.xml "$1" <<'PYTAP'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
for n in root.iter('node'):
    if sys.argv[2] in (n.get('class') or ''):
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            print((x1 + x2) // 2, (y1 + y2) // 2); break
PYTAP
); [ -n "${xy:-}" ] || return 1; set -- $xy; adb shell input tap "$1" "$2"; }
tap_scrolling() { # tap_scrolling <text> [<max_steps>] — يمشي القائمة خطوة خطوة ويدوّر على النص
  # scroll_to_end once and then tap is what lost 83-dark4-vault at 2.0 (run 51535522621): one long scroll can pass
  # straight over the card, and uiautomator only dumps what is on screen at that moment, so the tap then looks for
  # a label that was never in the tree. Small steps, a dump at each one.
  local t=$1 n=${2:-8} i w x
  w=$(adb shell wm size 2>/dev/null | tr -d '\r' | awk -F'[: x]+' '/Override|Physical/ {print $3; exit}')
  [ -n "$w" ] || w=1170
  x=$((w / 2))
  dump; tap "$t" >/dev/null 2>&1 && return 0
  for i in $(seq 1 "$n"); do
    adb shell input swipe "$x" 1700 "$x" 1100 300 >/dev/null 2>&1; sleep 1
    dump
    tap "$t" >/dev/null 2>&1 && return 0
  done
  return 1
}

# scroll_until() { # scroll_until <label> [<max_steps>] — يسكرول لحد ما النص يبان في الشجرة، من غير ما يدوس
# الفرق عن tap_scrolling إنه بيسكرول الأول وبعدين يدوس من مسار goto: عند 2.0 كارت الخزنة تحت الطية، فدوسة
# على الفراغ هي اللي ضيّعت 83 (main، ٢٤ ديسمبر). اللي بيقرر «بان ولا لأ» هو نفس اللي بيقرر مكان الدوس
# (scripts/tap-label.py)، فمفيش نظامين للبحث.
scroll_until() {
  local t=$1 n=${2:-10} i w x
  w=$(adb shell wm size 2>/dev/null | tr -d '\r' | awk -F'[: x]+' '/Override|Physical/ {print $3; exit}')
  [ -n "$w" ] || w=1170
  x=$((w / 2))
  # كل سكرة بتسيب شجرتها (main، ٢٤ ديسمبر): «الكارت مش في الشجرة النهائية» سؤال مختلف عن «الكارت ما بانش في
  # ولا سكرة». الرن 51562681084 خلّى ٨٣ مقطوعة والعقد الوحيدة اللي كانت بتتحفظ هي الأخيرة، فما كانش ممكن نعرف
  # إذا الكارت عدّ قدامنا ولا ما اتولدش أصلًا. دلوقتي كل خطوة بتتحفظ باسمها.
  dump; cp /tmp/ui.xml "$OUT/${t//\//_}-scroll-0.xml" 2>/dev/null || true
  [ -n "$(python3 scripts/tap-label.py /tmp/ui.xml "$t" 2>/dev/null || true)" ] && return 0
  for i in $(seq 1 "$n"); do
    adb shell input swipe "$x" 1700 "$x" 1100 300 >/dev/null 2>&1; sleep 1
    dump
    cp /tmp/ui.xml "$OUT/${t//\//_}-scroll-$i.xml" 2>/dev/null || true
    [ -n "$(python3 scripts/tap-label.py /tmp/ui.xml "$t" 2>/dev/null || true)" ] && return 0
  done
  return 1
}

scroll_top() { local i; for i in 1 2 3 4 5 6 7 8; do adb shell input swipe 585 900 585 1900 300 >/dev/null 2>&1; sleep 1; done; }
# tap_scrolled <label> [tries]: بعد السكرول، الشجرة اللي السكرول وقف عندها هي اللي تتضغط، بس القايمة بتستقر
# بين الدَمب والصباع والضغطة بترجع فاضية — «اسأل مجرب» بان في الشجرة ومااتداسش (main، ٢٤ ديسمبر). فبنجدّد الشجرة
# ونعيد، ولما نفشل بنطبع التسميات اللي على الشاشة فعلًا، عشان الرن الجاي يقول الشاشة كان فيها إيه بدل «فشلت».
tap_scrolled() {
  local t=$1 n=${2:-3} i labels
  for i in $(seq 1 "$n"); do
    dump
    tap "$t" >/dev/null 2>&1 && return 0
    sleep 2
  done
  labels=$(grep -o 'text="[^"]\{2,24\}"' /tmp/ui.xml 2>/dev/null | head -10 | tr '\n' ' ')
  log "tap_scrolled: «$t» مش موجود بعد $n محاولات — اللي على الشاشة: $labels"
  return 1
}
# «وصلنا لآخر السكرول» شرط مقاس: بنسحب لحد ما الشجرة تبطّل تتغير، مش عدد سحبات ثابت.
# scroll_to_end [عدد السحبات] [x] [y1] [y2] — الإحداثيات اختيارية لأن نقطة البداية لازم تكون جوّه منطقة
# السكرول. عند 320dp الرئيسية بتحجز شريط ٧٤dp تحت المحتوى، فسحبة بتبدأ من y=1900 بتبدأ بره السكرول
# ومابتلمسوش (run 51263408595: «وقف بعد 3 سحبة» والمحتوى واقف عند أول الشاشة).
scroll_to_end() { local n=${1:-12} sx=${2:-585} sy1=${3:-1900} sy2=${4:-900} i=0 prev="" cur="" stall=0
  while [ $i -lt $n ]; do
    dump
    cur=$(python3 - /tmp/ui.xml <<'PYEND'
import re, sys, xml.etree.ElementTree as ET
try: root = ET.parse(sys.argv[1]).getroot()
except Exception: print(""); raise SystemExit
ys = []
for n in root.iter('node'):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if m: ys.append(int(m.group(2)))
print(len(ys), sum(ys))
PYEND
)
    # سحبة واحدة من غير حركة مش معناها إن المحتوى خلص (run 51260878381: لقطة 118 اتصورت والمحتوى واقف
    # عند أول الشاشة، والسجل قال «وقف بعد 1 سحبة» — التطبيق كان لسه بيحمّل المحتوى فالسحبة ضاعت). بنستنى
    # ونعيد ٣ مرات قبل ما نصدّق إنه وقف.
    if [ "$cur" = "$prev" ]; then
      stall=$((stall + 1))
      if [ $stall -ge 3 ]; then log "scroll_to_end: المحتوى وقف بعد $i سحبة (٣ محاولات من غير حركة)"; return 0; fi
      sleep 3
    else
      stall=0
    fi
    prev=$cur
    adb shell input swipe "$sx" "$sy1" "$sx" "$sy2" 300 >/dev/null 2>&1; sleep 2
    i=$((i + 1))
  done
  log "scroll_to_end: وصلنا الحد الأقصى ($n سحبة) والمحتوى لسه بيتحرك"
}
# عنصر ممكن يكون تحت الطية: بنجرّب، ولو مش موجود بنسحب ونعيد، ٣ مرات.
tapscroll() { local i; for i in 1 2 3; do dump; tap "$@" && return 0; adb shell input swipe 585 1900 585 900 300 >/dev/null 2>&1; sleep 2; done; return 1; }
# رن 50342831600 (شيتات): أوفرلاي أول تشغيل «المصحب بيتحمّل أول مرة» أزراره Close / Got it بالإنجليزي،
# والقايمة كانت GOT IT / فهمت / إغلاق، فالأوفرلاي فضل واقف وقفل ٦ لقطات. الحروف الكبيرة/الصغيرة بتفرق.
# حوار «التطبيق مش بيستجيب» بتاع اللانشر (Quickstep) بيقعد فوق الشاشة ويمنع التمرير (run 51258160508: لقطة 118
# طلعت فيها نافذة Quickstep بدل الرئيسية، والجوب قال success). «Wait» بتسيبه يكمل، فبنضغطها أو بنرجّع بزر الرجوع.
clear_overlays() { local i; for i in 1 2 3; do dump; if tap "GOT IT" || tap "Got it" || tap "فهمت" || tap "إغلاق" || tap "Close" || tap "تخطى دلوقتي" || tap "تخطي دلوقتي"; then sleep 2; else return 1; fi; done; }
dismiss_anr() {
  local i
  for i in 1 2 3; do
    dump
    if grep -q 'isn.t responding\|لا يستجيب\|Wait' /tmp/ui.xml 2>/dev/null; then
      tap "Wait|انتظر" || adb shell input keyevent KEYCODE_BACK
      sleep 2
    else
      return 0
    fi
  done
  return 0
}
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

host_boxes() { # حدود كل LauncherAppWidgetHostView، سطر لكل ودجت (بيتستخدم للعدّ وللتأكد إن التحجيم غيّر الصندوق)
  python3 - /tmp/ui.xml <<'PYH'
import sys, re, xml.etree.ElementTree as ET
t=ET.parse(sys.argv[1])
for n in t.iter('node'):
    if 'LauncherAppWidgetHostView' not in (n.get('class') or ''): continue
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if m: print(" ".join(m.groups()))
PYH
}

on_launcher_home() { # 0 = الهوم وفيه ودجت رفيق ظاهر، 1 = لأ
  # (main، ٢٦ ديسمبر ١٠:٠٤) dumpsys activity قال «launcher» في 51999005237 والفريم كان شاشة التطبيق.
  # (main، ٢٦ ديسمبر ١٠:٣٢) رن 52002666430: الشرط بـLauncherAppWidgetHostView وحده خطّف باس الغامق
  # وباس ١٫٣ والودجت كان على الهوم. الشرط بقى: باكدج اللانشر + عقد من باكدج التطبيق (الـRemoteViews) مع بعض.
  dump
  grep -q 'package="com.android.launcher3"' /tmp/ui.xml 2>/dev/null && grep -q 'package="eg.rafeeq.app"' /tmp/ui.xml 2>/dev/null
}

adb wait-for-device
# العرض بالـdp مش بالبكسل (main, 20 Dec): القص بيبان على ٣٢٠ و٣٦٠ أكتر من ٣٩٠، فالهارنس
# بياخد WP_WIDTH_DP (افتراضي 390) ويحوّله بكسل على نفس الكثافة 480 (×3)، فالارتفاع ثابت.
WP_WIDTH_DP=${WP_WIDTH_DP:-390}
adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
adb shell wm density 480 >/dev/null 2>&1
# المنطقة الزمنية للجهاز = القاهرة (main, 20 Dec): المحاكي كان UTC، فساعة الحالة بتقول ٢:١٦
# والمغرب ٤:٥٩ (القاهرة) وعدّاد الصلاة بيقول ٤٣ دقيقة — والعدّاد كان صح والساعة هي اللي غلط.
# لقطة ساعة غلط بتخلّي كل عدّاد في التطبيق يبان عيب، فالجهاز يتظبط على نفس منطقة المستخدم.
adb shell setprop persist.sys.timezone Africa/Cairo >/dev/null 2>&1 || true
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

day_phase() {
# ============ ١) الودجت على الشاشة الرئيسية ============
# المحاولة التانية للمكان: geo fix وmock_location **قبل** ما التطبيق يشتغل (المحاولة الأولى كانت بعده
# والتطبيق كتب place فاضي).
adb shell appops set "$PKG" android:mock_location allow >/dev/null 2>&1 || true
adb emu geo fix 31.2357 30.0444 >/dev/null 2>&1 || true
sleep 2
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1
# The launch screen (plan 4.4) lives for about a second, so it is captured here by hand rather than through `shot`
# (whose conditions are screens, not moments): the frame right after the tap is the only evidence the splash exists.
sleep 1; adb exec-out screencap -p > "$OUT/02-cold-start.png" 2>/dev/null || true
sleep 13
clear_overlays || true
tap "الرئيسية" >/dev/null 2>&1 || true; sleep 4
log "snapshot seeded: $(adb shell run-as "$PKG" grep -c snapshot shared_prefs/rafeeq_widget.xml < /dev/null 2>/dev/null | tr -d '\r')"

# زر «اسأل رفيق»: دايرة R بلا نص (قرار أحمد 7 ديسمبر، تأكد 13 ديسمبر). بنقيس حدود اللمس من الشجرة
# ونطبع النص/الوصف، عشان الإثبات يكون من الواجهة نفسها مش من الأرقام في الكود.
dump; shot 01-ask-fab; keep 01-ask-fab; texts > "$OUT/01-ask-fab-text.txt"
# AskFabRule hides the pill at the top of a scrollable home, so 01-ask-fab alone can never show it standing in its
# band (472: the tree had it at [978,2016][1122,2160] while the frame had it at near-zero alpha). Drag the content
# and take the picture that can actually be judged, then drag back.
adb shell input swipe 585 1900 585 1500 400 >/dev/null 2>&1; sleep 3; clear_overlays || true
dump; shot 01b-ask-fab-scrolled; keep 01b-ask-fab-scrolled; texts > "$OUT/01b-ask-fab-scrolled-text.txt"
adb shell input swipe 585 1500 585 2100 400 >/dev/null 2>&1; sleep 3; clear_overlays || true
dump; shot 01c-ask-fab-top; keep 01c-ask-fab-top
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
# 77: عدّاد رمضان على الودجت على نفس الهاش (ميوز، ١٨ ديسمبر).
dump; shot 77-ramadan-widget; keep 77-ramadan-widget; texts > "$OUT/77-ramadan-widget-text.txt"
log "77-ramadan-widget: عدّاد رمضان على الودجت: $(grep -cE 'على رمضان|until Ramadan' /tmp/ui.xml || true)"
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
  navtab prayer >/dev/null 2>&1 || hard_fail "mushaf" "تاب صلاتك مش اتفتح"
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
# (main، ٢٥ ديسمبر) قاعدة بيانات الآيات: قراءة الحجم وانتظارها في مكان واحد، لأن أكتر من مرحلة بتستناها.
ayahinfo_bytes() { local s; s=$(db_size 2>/dev/null); case "$s" in ''|*[!0-9]*) s=0 ;; esac; echo "$s"; }
ayahinfo_wait() { # ayahinfo_wait <tries> <sleep> — النتيجة في AYAHINFO_BYTES
  local n=$1 sl=$2 k
  AYAHINFO_BYTES=$(ayahinfo_bytes)
  for ((k=1;k<=n;k++)); do
    log "ayahinfo wait $k/$n: bytes=$AYAHINFO_BYTES"
    [ "$AYAHINFO_BYTES" -gt 100000 ] && return 0
    sleep "$sl"
    AYAHINFO_BYTES=$(ayahinfo_bytes)
  done
  return 1
}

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
# الشريط بيظهر بس والكروم مفتوح، والكروم بيبدأ مقفول عشان الصفحة تاخد الشاشة كلها (قرار ١٦ ديسمبر).
# رن 50536283102 شاف «banner: 0» وهو مش عطل: الصفحة كانت مفتوحة بالكامل من غير كروم. ضغطة واحدة على
# نص الصفحة بتفتح الكروم (detectTapGestures(onTap) بتبدّل chromeVisible)، وبعدها الشريط بيتقري.
# ضغطة على نص الصفحة نفسها (مش تنقّل): بنحسب مركز الشاشة من الجهاز بدل رقم ثابت، فالضغطة تفضل
# في نفس المكان مهما كان مقاس الشاشة أو الـinsets.
read -r _SW _SH < <(adb shell wm size 2>/dev/null | sed -E 's/.*: ([0-9]+)x([0-9]+).*/\1 \2/')
adb shell input tap $(( ${_SW:-1080} / 2 )) $(( ${_SH:-2400} / 3 )) >/dev/null 2>&1; sleep 2; dump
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
navtab transit >/dev/null 2>&1 || hard_fail "transit" "تاب مواصلات مش اتفتح"
clear_overlays || true
# The screen's own title is «من مكان لمكان» now; «مخطط رحلة» was the old heading, so the probe kept saying the
# screen was wrong while the frame was the trip planner (run 51007556171: the tree carried محطة الركوب / محطة النزول).
probe 40-transit 'من مكان لمكان|محطة الركوب' || true
if tap "القطارات"; then
  # «يوم السفر» جوه كارت الرحلة، والكارت بيتحمّل بعد التاب بشوية: رن 50536283102 صوّر الشرايح بس
  # لأن الـdump اتاخد قبل ما المحتوى يترسم (والبروب من غير مهلة بيسيب الشاشة على طول). مهلة 20
  # وحاجز التاب، زي باقي البروبات.
  # The chips are «النهارده 19 ديسمبر» / «بكرة 20 ديسمبر» since 19 Dec, and «يوم السفر: …» sits in the
  # button under them - so the old condition was looking for a word this screen no longer prints. The
  # station field is on the screen from the first frame, which is what this shot is for.
  sleep 3; probe 41-trains-top 'محطة القيام' 20 'مواصلات|Transit' || true
  adb shell input swipe 585 1700 585 700 400; sleep 2
  # «يوم السفر» مش موجود على الشاشة: رن 50567771274 ساب شجرة كاملة فيها «النهارده» و«القيام: أي وقت»
  # و«اعرض القطارات»، ومفيش كلمة «يوم السفر» خالص — الشرط كان بيسأل عن كلمة الشاشة مابتطبعهاش.
  probe 41b-trains-scrolled 'النهارده|القيام|اعرض القطارات' || true
  # الزرار اسمه «اعرض القطارات» بالظبط، وبيبان بعد الطية — بنضغطه بالاسم الكامل ونستنى 12 ثانية
  if tap "اعرض القطارات" "اعرض"; then
    # بعد العصر مفيش رحلات معروضة للبيع والشاشة بتقول «مفيش رحلات معروضة» — الحالة دي هي نتيجة
    # البحث الصح، وكانت بتتسجّل فشل (رن 50080984861). نفس الحالة اللي 74-night-trains قبلها.
    # 12s was not enough for the board on 50540452885: the tree still showed the closed-day line. 30s.
    sleep 12; probe 42-trains-result 'رحلة معروضة|مقاعد|جنيه|مفيش رحلات معروضة|رحلة متبقية|في الجدول بس|قطار [0-9]' 30 || true
    fabcheck 42-trains-result
    if ! grep -qE "قطار [0-9]|رحلة|مقاعد|جنيه" /tmp/ui.xml; then
      log "no trips yet; scrolling and tapping again"
      adb shell input swipe 585 1800 585 900 400; sleep 3; dump
      tap "اعرض القطارات" "اعرض" >/dev/null 2>&1 || true; sleep 12
      # الشجرة اللي الرن ده حفظها (42-trains-result-failed-text.txt) فيها «قطار 23» و«درجة تانية عادية
      # 65 ج.م» — يعني النتيجة كانت على الشاشة والشرط هو اللي مالقهاش، لأن بديل «قطار [0-9]» كان في
      # المحاولة الأولى بس. اللقطة دي كانت بتضيع كل مرة.
      probe 42b-trains-result 'رحلة معروضة|مقاعد|جنيه|مفيش رحلات معروضة|رحلة متبقية|في الجدول بس|قطار [0-9]' || true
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
# رن 50080984861: الضغط على «القطارات» من شاشة النتيجة ما رجّعش للفورم، فالشيت ما فتحش واللقطة
# طلعت نسخة من 42. من تطبيق جديد الطريق واحد ومحدد — نفس طريق 84 اللي نجح في نفس الرن.
# رن 50184026717: restart_home + goto خلّت التطبيق على الرئيسية بخانة البحث، فشيت المحطة ما فتحش
# والبروب وقع. بنستخدم نفس المسار اللي نجح في ٤٠/٤١/٤٢: force-stop، فتح جديد، ضغطة تاب المواصلات
# بالإحداثيات، وبعدها شريحة القطارات.
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
clear_overlays || true
navtab transit >/dev/null 2>&1 || hard_fail "transit" "تاب مواصلات مش اتفتح"
clear_overlays || true
chip_tap '^القطارات$' || tap "القطارات" >/dev/null 2>&1 || true
sleep 3
# شجرة الفشل (رن 50106924172) وضّحت السبب: الشاشة كانت نتيجة البحث، والنتيجة مالهاش خانة محطة —
# فمهما دُست على «القاهرة» الشيت مش هيفتح. نرجع للفورم الأول (BACK مرة)، وبعدها ندوس الخانة نفسها.
dump
if ! grep -q 'اكتب اسم المحطة' /tmp/ui.xml && grep -qE 'رحلة متبقية|قطارات .* ←' /tmp/ui.xml; then
  log "44: إحنا على نتيجة البحث — بنرجع للفورم"
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 3; dump
fi
for _i in 1 2 3; do
  dump
  grep -q 'اكتب اسم المحطة' /tmp/ui.xml && break
  tapx "القاهرة" >/dev/null 2>&1 || tap "محطة القيام" >/dev/null 2>&1 || tapfirst '^القاهرة$' >/dev/null 2>&1 || true
  sleep 3
done
clear_overlays || true
# الشرط القديم كان فيه بديل `android.widget.EditText` — وخانة بحث الرئيسية كمان EditText، فالپروب
# قبل الرئيسية وصوّرها باسم شيت المحطة (أرتيفاكت 50116701660، اتأكد من البكسل). الشرط بقى نص
# الشيت نفسه بس: «اكتب اسم المحطة» مش موجود على الرئيسية.
# الورقة بتتفتح بأنيميشن بتمدّ حدّها العلوي لفوق، فاللقطة اللي بتتاخد في نص الطلعة بتقصّ العنوان من فوق
# (main، 20 Dec: «محطة القيام» مقطوع). بنستنى الورقة تستقر قبل اللقطة: البروب بيتأكد من الشجرة، مش من الأنيميشن.
sleep 3
probe 44-station-sheet 'اكتب اسم المحطة' 15 || true
tapclass EditText >/dev/null 2>&1 || true; sleep 1
log "forbidden words in the sheet: office=$(grep -c 'مكتب' /tmp/ui.xml || true) subs=$(grep -c 'اشتراكات' /tmp/ui.xml || true) tahs=$(grep -c 'متحصلات' /tmp/ui.xml || true)"
# «شبرا» بالعربي مش بتتبعت بـ`input text` (بيبعتها key events ASCII)، فبنجرّب اللاتيني الأول،
# ولو الخانة ما طلعتش نتايج بندوّر على «شبرا» في القايمة نفسها ونضغطها — الخانة بتتملى والنتايج تظهر.
# رن 50116701660: بعد ما ٤٤ فتح الشيت، اللي بعده وقع على كارت الخزنة. بنتأكد إن الشيت لسه مفتوح،
# وبنكتب بالدالة اللي بتقرا الخانة، وبنعيد فتح الشيت لو اتقفل.
if ! grep -q 'اكتب اسم المحطة' /tmp/ui.xml; then
  log "44b: الشيت مش مفتوح — بنعيد المسار كامل من تاب المواصلات"
  restart_home; transit_home || true
  chip_tap '^القطارات$' || tap "القطارات" >/dev/null 2>&1 || true; sleep 4; dump
  tapx "القاهرة" >/dev/null 2>&1 || tapfirst '^القاهرة$' >/dev/null 2>&1 || true; sleep 4
  probe 44b-reopen 'اكتب اسم المحطة' 15 || true
  tapclass EditText >/dev/null 2>&1 || true; sleep 1
fi
type_text "banha" 2 || log "44b: الكتابة ما ثبتتش"
sleep 3
dump
# اللقطة هي نتيجة البحث نفسها: اللاتيني لازم يطلّع «بنها» في القايمة. مفيش ضغط على الصف هنا —
# الطريق ده (ضغط + مسح + سحب) هو اللي كان بيسيب حرف زيادة في الخانة («banhau» في رن 50198222976)
# وبيضيّع اللقطة، والتطبيق نفسه كان صح وبيقول «0 محطة» للكلمة الغلط.
if ! grep -q 'بنها' /tmp/ui.xml; then
  log "44b: القايمة ما اتفلترتش — بنعيد التركيز والكتابة مرة واحدة"
  tapclass EditText >/dev/null 2>&1 || true; sleep 1
  type_text "banha" 1 || true
  sleep 3; dump
fi
# الكيبورد بيغطي نتيجة البحث: اللقطة كانت بتطلّع الخانة والكيبورد بس (رن 50201443388). بنقفل
# لوحة المفاتيح الأول عشان الصف «بنها» يبان في الصورة نفسها.
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1 || true; sleep 2; dump
if ! grep -q 'بنها' /tmp/ui.xml; then
  log "44b: القايمة اتقفلت مع الكيبورد — بنعيد المسار"
  tapclass EditText >/dev/null 2>&1 || true; sleep 1
  type_text "banha" 1 || true
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1 || true; sleep 2; dump
fi
probe 44b-station-search 'بنها' || true
# Selection, proven rather than assumed (main, 20 Dec): after the row is tapped the sheet must close and the field
# must carry the station. A picker that opens but does not select is a broken function, not a shape problem — and
# the harness has never checked this step, so the memory loop's flat reading could not say either way.
tap "بنها" >/dev/null 2>&1 || tapfirst '^بنها$' >/dev/null 2>&1 || true
sleep 3; dump
if grep -q 'اكتب اسم المحطة' /tmp/ui.xml; then
  log "PICK FAILED 44c: الورقة لسه مفتوحة بعد اختيار «بنها» — المنتقي مش بيختار"
else
  log "PICK OK 44c: الورقة اتقفلت بعد الاختيار"
  if grep -q 'بنها' /tmp/ui.xml; then
    log "PICK OK 44c: الحقل بقى «بنها»"
  else
    log "PICK FAILED 44c: الورقة اتقفلت والحقل ما بقاش «بنها»"
  fi
fi
log "forbidden words in results: office=$(grep -c 'مكتب' /tmp/ui.xml || true) subs=$(grep -c 'اشتراكات' /tmp/ui.xml || true) tahs=$(grep -c 'متحصلات' /tmp/ui.xml || true)"
log "banha rows on screen: $(grep -c 'بنها' /tmp/ui.xml || true)"

# حاسبة LRT: تبويب «قطار العاصمة» ← عدلي منصور ← مدينة الفنون والثقافة، والملحوظة تحت النتيجة.
# ٤٥ بقت مستقلة: رن 50116701660 ورّثها شاشة الخزنة من ٤٤ب. من تطبيق جديد على تاب المواصلات.
restart_home
navtab transit >/dev/null 2>&1 || hard_fail "transit" "تاب مواصلات مش اتفتح"
clear_overlays || true
scroll_top
dump
tapfirst '^قطار العاصمة$' >/dev/null 2>&1 || tap "قطار العاصمة" >/dev/null 2>&1 || true
sleep 4; dump
probe 45-lrt-tab 'حاسبة رحلات' || true
# The date picker (Ahmed, 22 Dec: «الأيام فوق بعضها»): the harness never photographed it, so nobody could say
# whether the Arabic weekday header still stacks. One shot of the calendar, on the same screen it is opened from.
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 1; dump
if grep -qE 'يوم السفر|اختر التاريخ|Select date' /tmp/ui.xml 2>/dev/null; then
  tap "يوم السفر" >/dev/null 2>&1 || true; sleep 3; clear_overlays || true
  adb exec-out screencap -p > "$OUT/46-date-picker.png" 2>/dev/null || true
  log "46-date-picker: captured (not in an expected list on purpose — it is evidence, not a gate)"
fi
tap "عدلي منصور" >/dev/null 2>&1 || true; sleep 3; dump
tap "مدينة الفنون والثقافة" >/dev/null 2>&1 || true; sleep 4; dump
# اختيار المحطة بيفتح ورقة اختيار (قايمة محطات) وبتفضل مفتوحة، فالبروب كان بيقرا القايمة نفسها ويقول
# «مفيش المونوريل» (رن 50604530370: الشاشة كانت عدلي منصور | العبور | المستقبل…). نقفل الورقة الأول.
if grep -qE 'ابحث|اكتب اسم المحطة|اختر محطة' /tmp/ui.xml 2>/dev/null; then
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 3; dump
  log "45-lrt-route: قفلنا ورقة اختيار المحطة قبل البروب"
fi
# السعر مش شرط هنا: تعريفة المونوريل مش معلنة على صفحة رسمية، والتطبيق نفسه بيقول كده في ملحوظة
# التبادل («تعريفة المونوريل مش معلنة على صفحة رسمية»). الحارس بيدوّر على العنوان اللي بيثبت إن الشاشة
# هي حاسبة المونوريل، مش على رقم ممكن ما يكونش موجود أصلًا (main، 20 Dec).
# The sheet carries the LRT stations, not the word «المونوريل» (run 51007556171: عدلي منصور | العبور | المستقبل |
# الشروق | نيو هليوبوليس | بدر | الروبيكي | حدائق العاصمة). Same screen, same shot, a string that is on it.
# The tab condition was the thing failing, not the text: the route screen carries the stations (run 51016177188
# logged «عدلي منصور | العبور | المستقبل | الشروق | …» in the very dump it called empty) while the selected-tab check
# could not find a selected tab on a full-screen route view — probe() reports both as «مفيش في الشجرة». The station
# list is the condition; the tab check is dropped here.
probe 45-lrt-route 'حدائق العاصمة|الروبيكي|الشروق|المونوريل' 12 || true

# آخر الشاشة: الحجز السفلي بقى في الـshell نفسه (AppHost بيحجز شريط الزر: 48 touch + 24 فجوة = 72dp)،
# مش في ScreenScaffold - الـ164dp القديمة (84+48+32) اتشالت مع الرقم الميت في 22 Dec. الملحوظة المفروض
# تطلع كاملة فوق الزر لما نوصل لآخر السكرول، والزر نفسه بيختفي مع النزول (AskFabRule).
# الإثبات من اللقطة مش من الكود: بنسحب ٣ مرات ونصوّر.
scroll_to_end 30
# «محطة|التعريفة» مكانوش على الشاشة عند آخر السكرول؛ اللي بيبان هو الملحوظة السفلية نفسها،
# وهي اللي بتحتاج تطلع كاملة فوق زر «اسأل رفيق» — فده هو الشرط (رن 50080984861).
probe 46-lrt-bottom 'الأسعار والمواعيد قد تتغير' || true
fabcheck 46-lrt-bottom

# «سوبر جيت» لوحدها مكتوبة على شريحة التاب، فالشرط ده كان بيقبل شاشة تانية (رن 50080984861 صوّر
# المونوريل وسمّاها سوبر جيت). من تطبيق جديد على التاب، والشرط عنوان اللوحة نفسه.
restart_home
# رن 50132009058: بعد restart التطبيق رجع على تاب LRT ومعاه نتيجة قديمة، فالشجرة كانت محطات
# المونوريل وصف الشرايح مش موجود — والضغط وقع على الفراغ. transit_home بيفكّ الحالة دي.
transit_home || true
probe 43a-transit 'مخطط رحلة|Route planner|قطار العاصمة' 20 'مواصلات|Transit' || true
if chip_tap '^سوبر جيت$'; then
  sleep 5
  probe 43-superjet 'سوبر جيت والشركات' 20 'مواصلات|Transit' || true
else
  log "PROBE FAILED 43-superjet: شريحة سوبر جيت مش ظاهرة في صف الشرايح — مفيش ملف اتكتب"
fi
log "done"

# ============ ٥) شاشة الاشتراك: الباقات التلاتة والربع سنوية ============
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
clear_overlays || true
navtab account >/dev/null 2>&1 || hard_fail "account" "تاب حسابي مش اتفتح"
clear_overlays || true
# من غير مهلة كان بيسيب الشاشة على طول لما التطبيق لسه بيرجع من الخلفية، والرن 50536283102 صوّر
# درج التطبيقات (Search/Gallery/Home) وسمّاه حسابي. مهلة 20 بتستنى رجوع التطبيق للمقدمة.
probe 50-account 'حسابي|الاشتراك' 20 || true
# The row is called «باقات Pro» (ProfileScreen.kt:90) - «Pro» alone never matched it, so 51/51b
  # photographed nothing on 50540452885. The full row name comes first now.
  if tap "باقات Pro" "رفيق Pro" "Pro" "الباقات" "اشترك" "ترقية"; then
  sleep 4; clear_overlays || true
  probe 51-subscription 'الباقات|رفيق Pro|اشترك' 12 || true
  adb shell input swipe 585 1700 585 900 400; sleep 2
  probe 51b-subscription-scrolled 'الباقات|رفيق Pro|اشترك' 12 || true
else
  log "NOT FOUND: the Pro row on the account screen"
fi
log "done"

# ============ ٦) شاشات العيوب الخمسة، كل واحدة بشرط وصول ============
# المصحف والرئيسية ودليل المنتجات مكانوش في السكربت أصلًا، فالعيوب ١ و٢ و٤ كان مالهمش دليل.
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
clear_overlays || true

# review20: الشاشات اللي حزمة المراجعة الخارجية بتلمسها، كل واحدة بإثبات نص من الشجرة.
# الحزمة (android-native.patch) بتعدّل HomeScreen · PrayerHero · WeatherFxStrip · ProductsScreen ·
# ServicesScreen · Fusion · ExpensesScreen · VaultScreen · WorshipScreen. الشاشات اللي ليها مسار
# تنقّل واضح بتتصوّر هنا؛ Fusion وشريط الطقس مكوّنات جوه الرئيسية مش شاشات، فمش بيتصوّروا لوحدهم.
if phase_allows review-vault; then
  clear_overlays || true
  if goto "الخزنة"; then
    probe review-vault 'الرقم السري|إضافة مستند|مستند' 15 || true
  else
    log "PROBE FAILED review-vault: مفيش كارت الخزنة"
  fi
fi
if phase_allows review-expenses; then
  navtab paper >/dev/null 2>&1 || hard_fail "review-expenses" "تاب ورقك مش اتفتح"
  probe review-expenses 'مصروف|المصاريف|جنيه' 15 || true
fi
if phase_allows review-worship; then
  navtab prayer >/dev/null 2>&1 || hard_fail "review-worship" "تاب صلاتك مش اتفتح"
  probe review-worship 'المصحف|المواقيت|مواقيت الصلاة' 15 || true
fi
if phase_allows review-home; then
  navtab home >/dev/null 2>&1 || hard_fail "review-home" "تاب الرئيسية مش اتفتح"
  probe review-home 'الخزنة' 15 || true
fi
if phase_allows review-products; then
  navtab home >/dev/null 2>&1 || true
  if tapscroll "دليل المنتجات"; then
    sleep 18
    clear_overlays || true
    probe review-products 'مش مقاطعة [0-9]+' 20 || true
  else
    log "PROBE FAILED review-products: مفيش كارت دليل المنتجات"
  fi
fi
if phase_allows review-services; then
  navtab home >/dev/null 2>&1 || true
  if tapscroll "دليل الخدمات"; then
    sleep 15
    clear_overlays || true
    probe review-services 'دليل الخدمات|الخدمات' 20 || true
  else
    log "PROBE FAILED review-services: مفيش كارت دليل الخدمات"
  fi
fi

# 60: الرئيسية — كارت المجتمع والخزنة والفراغات تحتهما (العيب ٤)
tap "الرئيسية" >/dev/null 2>&1 || true; sleep 3
probe 60-home 'الخزنة' || true
fabcheck 60-home
# 76: عدّاد رمضان على كارت اليوم (ميوز، ١٨ ديسمبر). اللقطة بتتحفظ بحالتها، والسطر بيسجّل العدّاد
# ظهر ولا لأ — العدّاد بيظهر جوه نافذة ٦٠ يوم بس (RamadanCountdown.WINDOW_DAYS).
dump; shot 76-ramadan-card; keep 76-ramadan-card; texts > "$OUT/76-ramadan-card-text.txt"
log "76-ramadan-card: عدّاد رمضان على الكارت: $(grep -cE 'على رمضان|until Ramadan' /tmp/ui.xml || true)"

# 62: دليل المنتجات — الأرقام لازم تجمع (العيب ٢)
dump
if tapscroll "دليل المنتجات"; then
  sleep 18
  clear_overlays || true
  # 19 Dec, 12:17: Ahmed decided every product takes one of two verdicts, so the third chip
  # «مش في قائمة المقاطعة — غير مؤكد» was removed from the screen. The probe kept looking for it and went red on a
  # screen that was right. It now looks for the chip the screen actually draws.
  if probe 62-products 'مش مقاطعة [0-9]+' 20 || { clear_overlays || true; probe 62-products 'مش مقاطعة [0-9]+' 20; }; then
    python3 - /tmp/ui.xml "$OUT/62-products-counts.txt" <<'PYPROD'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
texts = [(n.get('text') or '').strip() for n in root.iter('node')]
def num(pat):
    for t in texts:
        m = re.search(pat, t)
        if m: return int(m.group(1))
    return None
# The counts are one line under the verdict chips («الكل 6564 · مقاطعة 211 · مش مقاطعة 164»), so each figure
# is searched inside that node. The fourth chip («غير مؤكد») was removed by Ahmed's 12:17 decision.
total = num(r'الكل (\d+)')
boycott = num(r'مقاطعة (\d+)')
reviewed = num(r'مش مقاطعة (\d+)')
# «غير مؤكد» مش حالة في التطبيق: الشريحة اتشالت بقرار ١٢:١٧، والعدّاد بتاعها كان بيطبع None في اللوج
# فبيبان كإنه رقم ناقص. مفيش عدّاد رابع، والسطر بيقول الرقمين اللي على الشاشة وبس (main، 20 Dec).
line = 'الكل=%s مقاطعة=%s مش مقاطعة=%s' % (total, boycott, reviewed)
if None in (total, boycott, reviewed):
    line += ' | أرقام ناقصة على الشاشة'
else:
    # «unlisted» مالوش شريحة (من غير حكم، من غير بادج)، فمجموع الشرائح مش لازم يساوي الكل: الشرطين اللي
    # بيتحققوا هما إن الشرائح مش أكتر من الكل، وإن فيه صفوف ليها حكم.
    s = boycott + reviewed
    line += ' | اللي ليه حكم=%d ' % s + ('≤ الكل ✓' if s <= total else 'أكتر من الكل ✗')
    line += ' | من غير حكم=%d' % (total - s)
print(line)
open(sys.argv[2], 'w', encoding='utf-8').write(line + '\n')
PYPROD
    log "products counts: $(cat "$OUT/62-products-counts.txt")"
    fabcheck 62-products
  fi
else
  log "PROBE FAILED 62-products: مفيش كارت «دليل المنتجات» على الرئيسية"
fi
}

widget_size_shot() { # $1 اسم، $2 dw، $3 dh — بيعيد المحاولة لحد ما الصندوق يتغيّر فعلًا
  local name=$1 dw=$2 dh=$3 before after w h try_n=0
  # الودجت بيتقاس على شاشة المشغّل. رن 50343167873 قاس الصندوق والتطبيق في المقدمة، فطلع
  # (48,1502)-(1122,1646) = 1074x144 — صف «شارك المواقيت» جوه التطبيق، مش الودجت. بنروح للرئيسية الأول.
  adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 4; clear_overlays || true
  before=$(widget_box)
  log "widget_size_shot $name: الصندوق على المشغّل = ${before:-فاضي}"
  [ -n "$before" ] || { log "widget_size_shot $name: مفيش ودجت ظاهر على شاشة المشغّل"; return 1; }
  while [ $try_n -lt 3 ]; do
    set -- $before; local x1=$1 y1=$2 x2=$3 y2=$4
    adb shell input swipe $(( (x1+x2)/2 )) $(( (y1+y2)/2 )) $(( (x1+x2)/2 )) $(( (y1+y2)/2 )) 800; sleep 2
    adb shell input swipe "$x2" "$y2" $(( x2 + dw )) $(( y2 + dh )) 1400; sleep 3
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
    dump; after=$(widget_box)
    [ -n "$after" ] && [ "$after" != "$before" ] && break
    try_n=$((try_n+1)); log "widget_size_shot $name: الصندوق ما اتغيّرش ($before) — محاولة $try_n"
  done
  if [ -z "$after" ] || [ "$after" = "$before" ]; then
    log "widget_size_shot $name: فشل تغيير الحجم — الصندوق فضل $before"
    return 1
  fi
  set -- $after; w=$(( $3 - $1 )); h=$(( $4 - $2 ))
  log "widget_size_shot $name: ${w}x${h} (كان $before، بقى $after)"
  shot "${name}-${w}x${h}"; keep "${name}-${w}x${h}"
}

ensure_app() { # محاولة ١ زي باقي المراحل، وبعدها الخطة اللي الوركفلو نفسه بيفتح بيها التطبيق
  local i
  for i in 1 2 3; do
    if [ "$i" = "1" ]; then
      restart_home
    else
      adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
      sleep 12; clear_overlays || true
    fi
    dump
    if grep -q 'eg.rafeeq.app' /tmp/ui.xml 2>/dev/null; then return 0; fi
    # تطبيق تاني في المقدمة (شاشة إعدادات أندرويد، متصفح WebView، أي حاجة): BACK مرة وإعادة فتح رفيق،
    # وبعدها نكمل. من غير الحارس ده كل الفريمات بعد كده بتبقى صور لتطبيق مش بتاعنا (main، ٢٤ ديسمبر).
    local top
    top=$(adb shell dumpsys activity activities 2>/dev/null | grep -m1 'topResumedActivity' | tr -d '\r')
    if [ -n "$top" ] && ! printf '%s' "$top" | grep -q 'eg.rafeeq.app'; then
      log "ensure_app: في المقدمة حاجة تانية — $top"
      adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1 || true
      sleep 2
      adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1 || true
      sleep 8; clear_overlays || true
      dump
      if grep -q 'eg.rafeeq.app' /tmp/ui.xml 2>/dev/null; then return 0; fi
    fi
    log "ensure_app: التطبيق مش في المقدمة (محاولة $i) — الشاشة: $(grep -o 'text="[^"]*"' /tmp/ui.xml | head -4 | tr '\n' ' ')"
  done
  # مش بنحكم من غير سبب مكتوب: نتيجة am start والـlogcat بيتحفظوا قبل أي إعادة.
  adb shell am start -W -n "$PKG/.MainActivity" > "$OUT/am-start-output.txt" 2>&1 || true
  adb logcat -d > "$OUT/app-not-opening-logcat.txt" 2>/dev/null || true
  log "ensure_app: فشل — am start: $(tr '\n' ' ' < "$OUT/am-start-output.txt" 2>/dev/null | head -c 200)"
  return 1
}

enlight_phase() {
# التركيبة الرابعة: إنجليزي فاتح. الشاشات اللي بتفرق فيها الألوان فعلاً — الرئيسية والخدمات
# والمنتجات وحسابي والقطارات — عشان الأربع تركيبات تبقى مغطّية مش مفترضة (ميوز، ١٨ ديسمبر).
set_lang light en
ensure_app || log "enlight: التطبيق ما فتحش بعد ٣ محاولات"
probe 94b-home-en-light 'Main sections|Prayer times' 20 || true
restart_home
tapscroll "Get your paperwork done" "خلّص ورقك" >/dev/null 2>&1 || true
sleep 8; clear_overlays || true
probe 94c-services-en-light 'Services directory|دليل الخدمات' 20 || true
set_lang light en
products_sheet 94d-products-en-light "coca" 'Boycott' || true
set_lang light en
restart_home
goto "My account" >/dev/null 2>&1 || tap "حسابي" >/dev/null 2>&1 || true
sleep 6; clear_overlays || true
probe 94e-account-en-light 'My account|Settings|Profile' 20 || true
log "remaining on this phase: $(remaining_list scripts/expected-enlight.txt)"
}

delta_phase() {
# مرحلة الدلتا: الشغل اللي دخل بعد الطقم الأساسي (ميوز، ١٨ ديسمبر). لقطات قليلة لكل تغيير.
# 78: بطاقة مشاركة الصلاة في الوضع الإنجليزي — السطر اللي كان بيخليها عربي دايمًا.
set_lang dark en
ensure_app || log "delta: التطبيق ما فتحش بعد ٣ محاولات"
tap "صلاتك" >/dev/null 2>&1 || tap "Worship" >/dev/null 2>&1 || true; sleep 6; clear_overlays || true
tapscroll "شارك المواقيت" "Share prayer times" >/dev/null 2>&1 || true
sleep 3; clear_overlays || true
probe 78-share-en 'Times are to the nearest minute|Prayer times' 15 || true
# 80: أحجام الودجت — 2x2 و4x2 و4x3، وكل واحدة باسم الحجم الفعلي المقروء من الجهاز.
# الرن اللي فات: 4x3 و4x1 طلعوا بنفس صندوق 4x2 (860x746) والبايتات متطابقة، فالإثبات ماكانش قايم.
restart_home; sleep 4; clear_overlays || true
widget_size_shot 80-widget-4x2 0 0 || true
widget_size_shot 80b-widget-2x2 -400 0 || true
widget_size_shot 80c-widget-4x3 0 240 || true
# 79: شيت المصادر — مقفول (أيقونته في هيدر شيت المنتج) وبعدها مفتوح بلينكاته.
set_lang dark ar
log "delta: بداية 79-sources-closed"
products_sheet 79-sources-closed "coca" 'مقاطعة' || log "delta: products_sheet رجع بفشل"
log "delta: بعد 79-sources-closed — الشاشة: $(dump >/dev/null 2>&1; grep -o 'text="[^"]*"' /tmp/ui.xml | head -3 | tr '\n' ' ')"
tapx "المصادر" >/dev/null 2>&1 || tap "المصادر" >/dev/null 2>&1 || true; sleep 4
probe 79-sources-open 'المصادر' 15 || true
# الأحجام بتتسمّى بالحجم الفعلي، فمش بتتحسب من قايمة ثابتة
log "remaining on this phase: none-by-name (الأحجام بتتسمّى من الجهاز)"
}

# الطريق للقارئ خطوتين: شيب «المصحف» في «أقسام العبادات» بيفتح شاشة المصحف، و«كمّل من هنا» بيفتح القارئ.
# (main, 24 Dec) الدالة دي كانت متعرّفة جوه بلوك `if ! probe 61-mushaf` في mushaf_phase، فمرحلة
# mushafpress — اللي بتشتغل لوحدها — كانت بتنادي اسم مش موجود، و`enter_mushaf || log` كانت بتطبع
# «القارئ مش اتفتح» من غير ما تحاول أصلًا (رن 51616134041: 171/172 على شاشة «صلاتك»). اتطلّعت هنا
# عشان أي مرحلة تحتاج القارئ تلاقيها.
# (main, 24 Dec) القارئ بيفتح في ملء الشاشة: الشجرة فيها «Viewing full screen | To exit, swipe down from the
# top. | GOT IT» ونص الصفحة مرسوم على canvas، فمفيش «صفحة N من المصحف». قبل كده ده كان بيتقرا «القارئ مش
# اتفتح» (رن 51630122865 و51628781710) والضغطة الطويلة بتقع على canvas فما بتفتحش صف الإجراءات.
exit_full_screen() { # يخرج من ملء الشاشة ويستنى نص الصفحة (أو صف الإجراءات) يظهر في الشجرة
  local i=0 sw sh
  read -r sw sh < <(adb shell wm size 2>/dev/null | sed -E 's/.*: ([0-9]+)x([0-9]+).*/\1 \2/')
  sw=${sw:-1170}; sh=${sh:-2532}
  while [ "$i" -lt 4 ]; do
    dump
    if grep -qE 'صفحة [0-9٠-٩]+ من المصحف|نسخ|تفسير|استمع من هنا' /tmp/ui.xml; then return 0; fi
    tap "GOT IT" "فهمت" >/dev/null 2>&1 || true
    # (main، ٢٥ ديسمبر) الخروج من ملء الشاشة مش سحب من فوق: القارئ بيقلّب الكروم بضغطة على نص الصفحة
    # (onTap ← chromeVisible). السحب من فوق كان بيفتح شريط النظام ويسيب القارئ زي ما هو — الحالتين في
    # رن 51775218258 فشلوا والجوب بقى أحمر على MISSING SHOT 171.
    adb shell input tap $(( sw / 2 )) $(( sh * 46 / 100 )) >/dev/null 2>&1
    sleep 3; i=$((i+1))
  done
  dump
  grep -qE 'صفحة [0-9٠-٩]+ من المصحف|نسخ|تفسير|استمع من هنا' /tmp/ui.xml
}
enter_mushaf() {
  local i=0
  while [ "$i" -lt 5 ]; do
    dump
    if grep -qE 'صفحة [0-9٠-٩]+ من المصحف' /tmp/ui.xml; then log "mushaf: القارئ مفتوح (محاولة $i)"; return 0; fi
    if grep -qF 'Viewing full screen' /tmp/ui.xml; then
      log "mushaf: القارئ مفتوح في ملء الشاشة (محاولة $i) — الدليل بصري، والشجرة فيها تلميح ملء الشاشة"
      return 0
    fi
    if grep -qF 'كمّل من هنا' /tmp/ui.xml; then
      tap_after_scroll 'كمّل من هنا' && { log "mushaf: «كمّل من هنا» اتضغطت ($i)"; sleep 6; i=$((i+1)); continue; }
    fi
    if chip_tap '^المصحف$'; then sleep 6; i=$((i+1)); continue; fi
    log "mushaf: الشاشة الحالية: $(grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text="//;s/"$//' | tr '\n' '|' | cut -c1-200)"
    i=$((i+1)); sleep 3
  done
  return 1
}
mushaf_phase() {
# المرحلة دي بتشتغل لوحدها كمان، مش بعد النهاري: لازم التطبيق يفتح الأول، وإلا الشجرة تبقى شاشة
# اللانشر (رن 50252479898: «Search | Gallery | Home | Phone» والـ٣ لقطات وقعوا).
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string><string name="theme">dark</string></map>' > /tmp/rafeeq_local.xml
adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
adb shell run-as "$PKG" mkdir -p shared_prefs >/dev/null 2>&1 || true
adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
adb logcat -c >/dev/null 2>&1 || true
ensure_app || log "mushaf: التطبيق ما فتحش بعد ٣ محاولات"
# لو التطبيق ما فتحش، ده يا كراش يا الهارنس. الـlogcat بيتحفظ في الأرتيفاكت قبل أي حكم.
if ! adb shell dumpsys activity activities 2>/dev/null | grep -q "$PKG"; then
  adb logcat -d > "$OUT/mushaf-coldstart-logcat.txt" 2>/dev/null || true
  log "mushaf cold start: التطبيق مش في المقدمة — logcat محفوظ ($(grep -cE 'FATAL EXCEPTION|AndroidRuntime' "$OUT/mushaf-coldstart-logcat.txt" 2>/dev/null || echo 0) سطر كراش)"
fi
# 61: المصحف — الصفحة ٦٠٤ (العيب ١)
# كان فيه BACK هنا: بعد ما ensure_app بتفتح التطبيق على الرئيسية، BACK بيقفل التطبيق ويرجّع
# اللانشر، فالضغطات اللي بعده كلها على شاشة فاضية. شيلناه (تشخيص ١٨ ديسمبر، رن المصحف).
dump
tap "صلاتك" >/dev/null 2>&1 || true; sleep 3; dump
tapx "المصحف" >/dev/null 2>&1 || tap "المصحف" >/dev/null 2>&1 || true; sleep 6
# القارئ بيرسم الصفحة على canvas، فالبحث عن نص في الشجرة مش دليل على إن الصفحة فاضية (قرار الوالد،
# ١٨ ديسمبر). لو الشجرة بتقول «Viewing full screen» يبقى القارئ مفتوح وملء الشاشة — بنصوّر وبنسجّل إن
# الدليل بصري: اللي بيحكم بعد كده هو الصورة نفسها.
mushaf_canvas_shot() { # mushaf_canvas_shot <name>
  [ -s "$OUT/$1.png" ] && return 0
  dump
  # (main, 24 Dec) «Viewing full screen» سطر تلميح بيختفي لوحده: رن 51624455189 وصل القارئ فعلًا، والبديل
  # رفض يصوّر لأن التلميح كان اختفى قبل الـdump الجديد. شكل القارئ نفسه هو الإشارة اللي بتفضل: في ملء
  # الشاشة مفيش شريط تابات في الشجرة.
  if grep -q 'Viewing full screen' /tmp/ui.xml 2>/dev/null || ! grep -qE 'الرئيسية|حسابي' /tmp/ui.xml; then
    shot "$1"; keep "$1"
    log "$1: القارئ في ملء الشاشة (canvas) — اللقطة اتاخدت، والدليل بصري مش من الشجرة"
    return 0
  fi
  return 1
}
if ! probe 61-mushaf 'صفحة [0-9]+ من المصحف' 10; then
  # الطريق للقارئ خطوتين: شيب «المصحف» في «أقسام العبادات» بيفتح شاشة المصحف (كارت التحميل + كارت
  # الاستكمال)، وزرار «كمّل من هنا» هو اللي بيفتح القارئ. الرن 50569457435 وقف على «أقسام العبادات»
  # والشيب قدامه في الشجرة، فالضغطة الواحدة مش مضمونة. بنمشي الخطوتين في لوب بيقرأ الشجرة كل مرة،
  # وبنسجّل اللي حصل في اللوج بدل ما نفشل بصمت.
  enter_mushaf || log "PROBE FAILED 61-mushaf: ماعرفتش أوصل للقارئ"
  sleep 4; dump
  tap "فهمت" >/dev/null 2>&1 || true; sleep 2
  probe 61-mushaf 'صفحة [0-9]+ من المصحف' 15 || mushaf_canvas_shot 61-mushaf || true
fi

# 63/64: المصحف في الوضع الليلي — صفحة ١ وصفحة ٦٠٤ على نفس الهاش (طلب ميوز، ١٧ ديسمبر).
# رن 50012890711 فشل الاتنين لسبب سكربت مش عيب: إشعار أول تشغيل «المصحف بيتحمّل أول مرة»
# كان واقف فوق القارئ، و61 وقع على صفحة «أقسام العبادات» بدل القارئ. الاتنين بيتحلوا هنا.
# وكمان نرجّع قاعدة الآيات اللي اتمسحت في تجربة «من غير قاعدة» فوق، وإلا القارئ يطلب تنزيل.
if [ -s /tmp/ayahinfo.db ]; then
  adb push /tmp/ayahinfo.db /data/local/tmp/ayahinfo.db >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/ayahinfo.db files/mushaf/ayahinfo/ayahinfo_1280.db >/dev/null 2>&1
  adb shell run-as "$PKG" chmod 700 files/mushaf/ayahinfo >/dev/null 2>&1
  log "restored ayahinfo db: $(db_size)"
fi
into_reader() { # يدخل القارئ من أي حالة: يشيل إشعار أول تشغيل ويضغط «كمّل من هنا»
  tap "فهمت" >/dev/null 2>&1 || true; sleep 2; dump
  # مرحلة الليل بتشتغل لوحدها (بدون قسم ٣ النهاري)، فقاعدة الآيات مش موجودة على الجهاز — بننزّلها
  # من نفس القارئ بدل ما اللقطة تطلع على شاشة «محتاج بيانات الآيات».
  if grep -q 'نزّلها' /tmp/ui.xml; then tap "نزّلها" >/dev/null 2>&1 || true; sleep 15; dump; fi
  if grep -q 'كمّل من هنا' /tmp/ui.xml; then tap "كمّل من هنا" >/dev/null 2>&1 || true; sleep 6; dump; fi
}
mushaf_night() { # mushaf_night <page> <name>
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><string name=\"rfq_perms_done\">1</string><string name=\"theme\">dark</string><string name=\"rafeeq_last_mushaf_page\">$1</string><string name=\"rafeeq_mushaf_mode\">night</string></map>" > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  # مفتاح الوضع مكتوب صريح ومقروء تاني من ملف الجهاز — عشان اللقطة تتقال عليها «غامق» بالدليل
  MST=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -o '<string name="theme">[a-z]*' | sed 's/.*>//' | head -1)
  echo "mushaf_night page=$1 theme=$MST" >> "$OUT/theme-proof.txt"
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 8
  clear_overlays || true
  dump; tap "صلاتك" >/dev/null 2>&1 || true; sleep 3; dump
  tapx "المصحف" >/dev/null 2>&1 || tap "المصحف" >/dev/null 2>&1 || true; sleep 6
  into_reader
  if ! grep -q "صفحة $1 من المصحف" /tmp/ui.xml; then
    log "$2: مش في القارئ — محاولة تانية"
    adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
    adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 8
    clear_overlays || true
    dump; tap "صلاتك" >/dev/null 2>&1 || true; sleep 3; dump
    tapx "المصحف" >/dev/null 2>&1 || tap "المصحف" >/dev/null 2>&1 || true; sleep 6
    into_reader
  fi
  log "$2 state: $(grep -o "صفحة $1 من المصحف" /tmp/ui.xml | head -1) | night: $(grep -c 'ليلي' /tmp/ui.xml || true)"
  probe "$2" "صفحة $1 من المصحف" 20 || mushaf_canvas_shot "$2" || true
}
mushaf_night 1 63-mushaf-night-1
mushaf_night 604 64-mushaf-night-604

}

night_phase() {
# ============ ٧) الوضع الليلي: خمس شاشات على هاش واحد (طلب أحمد، ١٧ ديسمبر) ============
# الوضع الليلي إعداد جوه التطبيق نفسه، مش وضع النظام: المفتاح «theme» في rafeeq_local.xml،
# وقيمه light / dark / amoled / system (NightModes.kt). الافتراضي أول تشغيل dark.
# عشان نثبت إنه ليلي فعلًا مش «غامق افتراضي»: بنصوّر الرئيسية في light كشاهد، وبعدها بنكتب
# dark من جديد ونصوّر الخمسة — فالشاهد بيثبت إن نفس الشاشة بتتقلب بالإعداد ده بعينه.
set_lang_theme() { # set_lang_theme <lang> <theme> — اللغة والثيم في كتابة واحدة، لأن set_theme بيسقط rfq_lang
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string><string name="theme">%s</string><string name="rfq_lang">%s</string></map>' "$2" "$1" > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true
  echo "lang=$1 theme=$2 stored=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -o '<string name="theme">[a-z]*' | sed 's/.*>//' | head -1)" >> "$OUT/theme-proof.txt"
  log "set_lang_theme: lang=$1 theme=$2"
}
set_theme() { # set_theme <light|dark|amoled|system>
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><string name=\"rfq_perms_done\">1</string><string name=\"theme\">$1</string></map>" > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true
  STORED=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -o '<string name="theme">[a-z]*' | sed 's/.*>//' | head -1)
  echo "theme=$1 stored=$STORED" >> "$OUT/theme-proof.txt"
  log "theme=$1 stored=$STORED"
}
set_theme light
probe 70-home-light 'الخزنة' 20 || true
set_theme dark
probe 71-night-home 'الخزنة' 20 || true
fabcheck 71-night-home
# كل تبويب بيطلع «جولة تعريفية» أول مرة («فهمت» / «إغلاق»). رن 50025015882 صوّر الخزنة
# وفيها الجولة فوقها، وفشّل الصلاة والمواصلات لأن النص المستهدف كان متغطي. goto بيسحب
# الشجرة، يضغط، وبعد الضغط يقفل الجولة — وبعدها بس الپروب بيشوف الشاشة الحقيقية.
goto() { # goto <label> [<alt>]
  dump
  tap "$@" >/dev/null 2>&1 || return 1
  sleep 4
  clear_overlays || true
  sleep 1
  return 0
}
# 72: الخزنة — من كارت «الخزنة» على الرئيسية
if goto "الخزنة"; then probe 72-night-vault 'الرقم السري|إضافة مستند|مستند' 15 || true; else log "PROBE FAILED 72-night-vault: مفيش كارت الخزنة"; fi
# 73: الصلاة — قبل/بعد الممر الجانبي على نفس الهاش (قاعدة ٩ ديسمبر: تغيير الشكل يتعرض بصورة).
# الممر بيتقرأ من التفضيلات في بناء debug بس؛ في release دايمًا 64dp.
set_corridor() { # set_corridor <dp>
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><string name=\"rfq_perms_done\">1</string><string name=\"theme\">dark</string><string name=\"rfq_prayers_corridor\">$1</string></map>" > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true
  log "corridor=$1"
}
prayer_shot() { # prayer_shot <name>
  goto "صلاتك" || true
  # الهوية غيّرت عنوان تاب المواقيت من «مواقيت الصلاة» لـ«المواقيت» (رن 50325874608، 73/73b وقعوا).
  probe "$1" 'مواقيت الصلاة|المواقيت' 20 || true
  fabcheck "$1"
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
}
set_corridor 0
prayer_shot 73b-night-prayer-before
set_corridor 64
prayer_shot 73-night-prayer
# 74: المواصلات — نتيجة قطار (من رئيسية نضيفة: BACK من تبويب الصلاة ما رجّعش للرئيسية في رن 50040942795)
restart_home
goto "مواصلات" || true
goto "القطارات" || true
# «اعرض القطارات» تحت الطية — من غير السحبة دي الضغط بيقع على الفراغ والشاشة تفضل فورم
adb shell input swipe 585 1700 585 700 400 >/dev/null 2>&1; sleep 2
goto "اعرض القطارات" "اعرض" || true
sleep 12; clear_overlays || true
# بعد العصر مفيش رحلات معروضة للبيع، فالشاشة بتبقى «٢٢ في الجدول بس» — لازم الشرط يقبل الحالة دي،
# وإلا الشاشة الصح تتسجّل فشل (رن 50048444282).
probe 74-night-trains 'قطارات القاهرة|رحلة معروضة|جنيه|في الجدول بس' 20 || true
fabcheck 74-night-trains
# 75: المنتجات — دليل المنتجات من الرئيسية
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
clear_overlays || true
if tapscroll "دليل المنتجات"; then sleep 18; clear_overlays || true; # The row text sat below the fold; the screen was up (run 51007568183: «دليل المنتجات والبدائل | 6669 نتيجة |
# الكل 6669 | مقاطعة 1377 | مش مقاطعة 3689»). The header is the proof that this is the products directory.
    probe 75-night-products 'دليل المنتجات والبدائل|مقاطعة [0-9]+' 20 || true
else log "PROBE FAILED 75-night-products: مفيش كارت «دليل المنتجات»"; fi

# ============ ٨) ست شاشات لميوز في الوضع الغامق (طلب أحمد، ١٧ ديسمبر) ============
# الرئيسية هي 71-night-home على نفس الهاش — مفيش لقطة تانية بنفس الاسم لنفس الشاشة.
longpress() { local xy; xy=$(python3 scripts/tap-label.py /tmp/ui.xml "$@" 2>/dev/null || true); [ -n "${xy:-}" ] || return 1; set -- $xy; adb shell input swipe "$1" "$2" "$1" "$2" 900; }
# رن 50334323232: التطبيق ما فتحش؛ ورنَي 50337338858/50337343065 (مصحف/دلتا) كرّروا نفس الحكاية مع
# النسخة اللي كان فيها استنى ٤٠ ثانية + am start -W: يعني الإصلاح ده نفسه هو اللي كسر الفتح. رجّعنا
# الطريقة اللي كانت بتفتح فعلًا في النهاري والليلي (force-stop + am start + ١٠ ثواني)، والفتح بقى
# بخطة بديلة مجرّبة في نفس الوركفلو: monkey -p ... LAUNCHER (هي اللي بتفتح 00-first-run).
# الفتح بـmonkey مش بـam start: نفس الطريقة اللي الوركفلو بيفتح بيها 00-first-run، وبتنجح كل مرة.
# رن 50347661325 (دلتا): products_sheet رجع بفشل والشاشة كانت اللانشر — التطبيق ما فتحش من am start.

# 81: المصادر — «حسابي» ← «مصادر المعلومات»
restart_home
goto "حسابي" || { navtab account >/dev/null 2>&1 || hard_fail "account" "تاب حسابي مش اتفتح"; }
clear_overlays || true
# «مصادر المعلومات» تحت الطية في حسابي — بنسحب لها. وممنوع clear_overlays بعد الفتح:
# الشيت نفسه فيه زرار «إغلاق»، وclear_overlays كان بيقفله فورًا (رن 50055508023).
tapscroll "مصادر المعلومات" || true
sleep 4
dump
# الشرط لازم يكون نصًّا جوه الشيت نفسه: «مصادر المعلومات» مكتوبة كمان في صف «حسابي»،
# فرن 50048444282 صوّر قائمة الحساب وسمّاها المصادر. الجملة الافتتاحية للشيت مش موجودة غير جواه.
if ! probe 81-night-sources 'رفيق مبادرة مستقلة' 20; then
  # الصف اللي في «حسابي» مش دايماً بيفتح الشيت من أول ضغطة (رن 50215096382): بنضغطه تاني قبل الحكم.
  tap "مصادر المعلومات" >/dev/null 2>&1 || tapfirst '^مصادر المعلومات$' >/dev/null 2>&1 || true
  sleep 4; dump
  probe 81-night-sources 'رفيق مبادرة مستقلة' 20 || true
fi
fabcheck 81-night-sources

# 82: ترتيب الكروت — ضغطة مطوّلة على «الأقسام الرئيسية» بتفتح وضع الترتيب (HomeScreen.kt:153)
restart_home
adb shell input swipe 585 1900 585 900 300 >/dev/null 2>&1; sleep 2
adb shell input swipe 585 1900 585 900 300 >/dev/null 2>&1; sleep 2
dump
longpress "الأقسام الرئيسية" || longpress "اضغط مطوّل على أي قسم واسحبه للمكان اللي تحبه." || true
sleep 2; dump
probe 82-night-cardorder 'رجّع الترتيب الأصلي' 15 || true
fabcheck 82-night-cardorder

# 83: الودجت — بيتصوّر في القسم ١ على شاشة المشغّل (wproof-home-placed / wproof-size-*)؛
# خلفية الودجت بتيجي من إعداد الكارت مش من وضع التطبيق، فمش بيتغيّر مع theme.

# 84: المحطة — مواصلات ← القطارات ← خانة «محطة القيام»
restart_home
goto "مواصلات" || true
goto "القطارات" || true
dump; tapx "القاهرة" >/dev/null 2>&1 || true; sleep 3; clear_overlays || true
probe 84-night-station 'اكتب اسم المحطة|محطة القيام' 15 || true
fabcheck 84-night-station

# 85: الاشتراك — «حسابي» ← «باقات Pro»
restart_home
goto "حسابي" || { navtab account >/dev/null 2>&1 || hard_fail "account" "تاب حسابي مش اتفتح"; }
clear_overlays || true
goto "باقات Pro" "الباقات" "Pro" || true
probe 85-night-subscription 'الباقات|رفيق Pro|اشترك' 20 || true
fabcheck 85-night-subscription

# 86/87: قبل/بعد الممر الجانبي على «حسابي» و«الاشتراك» — الممر 64dp في الكود (fabLaneDp)،
# ومفتاح debug «rfq_corridor» بيسمح بتصوير «قبل» (0) و«بعد» (64) على نفس الهاش.
set_corridor_all() { # set_corridor_all <dp>
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><string name=\"rfq_perms_done\">1</string><string name=\"theme\">dark</string><int name=\"rfq_corridor\" value=\"$1\" /></map>" > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true
  log "corridor=$1"
}
fab_pair() { # fab_pair <before|after>
  restart_home
  goto "حسابي" || { navtab account >/dev/null 2>&1 || hard_fail "account" "تاب حسابي مش اتفتح"; }
  clear_overlays || true
  # «سياسة الخصوصية» آخر القائمة — سحبة واحدة ما بتوصلهاش (رن 50061321935)، وتلات سحبات وصلوها
  # في «قبل» وما وصلوهاش في «بعد» (رن 50080984861). بنسحب لحد ما المحتوى يقف، مش عدد ثابت.
  scroll_to_end 10
  dump
  # The second pass of this pair runs with the app in English (the language key is set before it),
  # so every anchor here is language-dependent: an Arabic-only anchor failed 86-account-after in run
  # 50080984861 and left no shot (17 Dec). Each one takes the English form as an alternative.
  # رن 50097869482: بعد ما القائمة وصلت آخرها الصف بقى فوق الشاشة، فالشرط ما اتحققش. بنجرّب،
  # ولو مش موجود بنرجع سحبة لفوق ونعيد — الشرط نفسه ما اتغيّرش.
  for _i in 1 2 3 4; do
    probe "86-account-$1" 'سياسة الخصوصية|Privacy policy' 5 && break
    adb shell input swipe 585 800 585 1800 300 >/dev/null 2>&1; sleep 2
  done
  fabcheck "86-account-$1"
  restart_home
  goto "حسابي" "Account" || { navtab account >/dev/null 2>&1 || hard_fail "account" "تاب حسابي مش اتفتح"; }
  clear_overlays || true
  goto "باقات Pro" "الباقات" "Pro" "Pro plans" || true
  scroll_to_end 8
  probe "87-subscription-$1" 'إرسال الطلب|Send the request' 15 || true
  fabcheck "87-subscription-$1"
}
set_corridor_all 0
fab_pair before
set_corridor_all 64
fab_pair after

# 88/89/90: شاشة الاشتراك بالدفع الجديد — غامق · فاتح · إنجليزي (طلب ميوز في حزمة الدفع).
# نفس المسار ونفس السكرول في التلاتة، والفرق بس المفتاحين theme وrfq_lang.
sub_shot() { # sub_shot <name> <theme> <lang>
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><string name=\"rfq_perms_done\">1</string><string name=\"theme\">$2</string><string name=\"rfq_lang\">$3</string></map>" > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true
  goto "حسابي" "My account" "Account" || { navtab account >/dev/null 2>&1 || hard_fail "account" "تاب حسابي مش اتفتح"; }
  clear_overlays || true
  goto "باقات Pro" "Pro plans" "الباقات" "Pro" || true
  scroll_to_end 8
  probe "$1" 'إرسال الطلب|Send the request|بنبعت الطلب' 20 || true
  fabcheck "$1"
}
sub_shot 88-sub-dark dark ar
sub_shot 89-sub-light light ar
sub_shot 90-sub-en dark en

}

# Helpers the sheet and language steps share. They used to be defined INSIDE english_phase, so any
# phase that did not run english_phase first died with «set_lang: command not found» — run 50569359768
# (e2, 20 Dec) reached its first line and had no set_lang to call.
welcome_guard() { # welcome_guard — بوابة الترحيب الأول بتتقفل بالواجهة، والبذرة تبقى للتانية
  # (٢٩ ديسمبر) على rel-09c70b60 الـprefs بقت مشفّرة (قيمها بتبدأ «rfq1:»)، فكتابة XML عادي مستحيل
  # تشتغل. وأسوأ: الشجرة بتتأخر عن الفريم — رن 52439103316 كان واقف على شاشة الترحيب والشجرة بتوري
  # الرئيسية اللي وراها («Adly Mansour العبور…»). فالحكم مش من dump واحد: بنعيد الـdump بعد ثانيتين،
  # ولو لسه الشجرة عميا و**شريط التابات مش موجود فيها**، بنضغط مكان «تخطّي» من الفريم نفسه.
  local i w h tx ty TABRE
  TABRE='text="(رئيسية|ورقك|مواصلات|صلاتك|حسابي|Home|Papers|Transit|Prayer|Account)"'
  w=$(adb shell wm size 2>/dev/null | tr -d '\r' | sed -n 's/.*: \([0-9]*\)x[0-9]*.*/\1/p' | tail -1)
  h=$(adb shell wm size 2>/dev/null | tr -d '\r' | sed -n 's/.*: [0-9]*x\([0-9]*\).*/\1/p' | tail -1)
  case "$w" in ''|*[!0-9]*) w=1170 ;; esac
  case "$h" in ''|*[!0-9]*) h=2532 ;; esac
  tx=$(( w * 736 / 1000 )); ty=$(( h * 877 / 1000 ))
  i=0
  while [ "$i" -lt 4 ]; do
    dump
    if grep -qE 'أهلًا بيك في رفيق|Welcome to Rafeeq|ظبط الأذونات|Set up permissions' /tmp/ui.xml 2>/dev/null; then
      log "welcome_guard: شاشة الترحيب في الشجرة — بنضغط «تخطّي» (محاولة $((i+1))/4)"
      tap "تخطّي" >/dev/null 2>&1 || tap "Skip" >/dev/null 2>&1 || true
      sleep 3; i=$((i+1)); continue
    fi
    sleep 2; dump
    if grep -qE 'أهلًا بيك في رفيق|Welcome to Rafeeq|ظبط الأذونات|Set up permissions' /tmp/ui.xml 2>/dev/null; then
      i=$((i+1)); continue
    fi
    if ! grep -qE "$TABRE" /tmp/ui.xml 2>/dev/null; then
      log "welcome_guard: مفيش شريط تابات في الشجرة — بنضغط «تخطّي» بالموقع ($tx,$ty) محاولة $((i+1))/4"
      adb shell input tap "$tx" "$ty" >/dev/null 2>&1
      sleep 3; i=$((i+1)); continue
    fi
    log "welcome_guard: شريط التابات ظاهر — مفيش بوابة ترحيب"
    return 0
  done
  dump
  if ! grep -qE "$TABRE" /tmp/ui.xml 2>/dev/null; then
    hard_fail "welcome" "شريط التابات مش في الشجرة بعد ٤ محاولات — الشاشة: $(texts | cut -c1-200)"
  fi
  return 0
}

set_lang() { # set_lang <theme> <lang>
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  # THEME_INPUT (main، ٢٤ ديسمبر): لما الرن يحدد light|dark، التطبيق بيتحط على theme=system والنظام هو
  # اللي بيقول فاتح ولا غامق (cmd uimode night). الفريم بيثبت إن التطبيق بيتبع النظام مش إن الهارنس كتب pref.
  local theme_val="$1"
  if [ -n "${THEME_INPUT:-}" ]; then
    case "$THEME_INPUT" in
      light) adb shell cmd uimode night no >/dev/null 2>&1; theme_val=system ;;
      dark)  adb shell cmd uimode night yes >/dev/null 2>&1; theme_val=system ;;
    esac
    echo "theme_input=$THEME_INPUT uimode=$(adb shell cmd uimode night 2>/dev/null | tr -d '\r') theme_written=$theme_val lang=$2" >> "$OUT/theme-proof.txt"
  fi
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><string name=\"rfq_seed_canary\">v27</string><boolean name=\"rfq_welcome_seen\" value=\"true\" /><string name=\"rfq_perms_done\">1</string><string name=\"theme\">$theme_val</string><string name=\"rfq_lang\">$2</string></map>" > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  # (٢٩ ديسمبر) الـcp كان بيفشل بصمت على rel-09c70b60: الملف اللي على الجهاز فضل ملف التطبيق المختوم
  # (قيمة theme بتبدأ بـ«rfq1:»)، والبذرة ما وصلتش، والتطبيق فضل واقف على شاشة الترحيب. بنمسح الأول
  # وبنكتب بالشل، وبنحط مفتاح كاناري التطبيق عمره ما بيكتبه — فالبذرة بقت مقيسة مش مفترضة.
  local seed_rc
  seed_rc=$(adb shell run-as "$PKG" sh -c 'rm -f shared_prefs/rafeeq_local.xml && cat /data/local/tmp/rafeeq_local.xml > shared_prefs/rafeeq_local.xml && echo SEED_WRITTEN' 2>&1 | tr -d '\r' | tail -1)
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true
  # (٢٩ ديسمبر) بذرة الـprefs كانت بتقع من غير ما حد يقول: رن 52435743103 (english على 65d3b2c9) طلع
  # prefs-written.txt فاضي والتطبيق واقف على شاشة الترحيب بالعربي، فأول فريم 91-sheet-en-boycotted
  # وقف على «مفيش خانة بحث» — صفر فريم إنجليزي، والسبب مش الأسماء. بنتحقق من اللي على الجهاز
  # بعد الكتابة، وبنكسر بوابة الترحيب نفسها لو ظهرت.
  local seed_keys
  seed_keys=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -o 'name="[a-z_]*"' | sed 's/name="//;s/"//' | tr '\n' ',')
  local canary
  canary=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -c 'rfq_seed_canary')
  echo "seed rc=[$seed_rc] canary=$canary keys: $seed_keys" >> "$OUT/theme-proof.txt"
  log "prefs seed: rc=[$seed_rc] canary=$canary keys=[$seed_keys]"
  if [ "${canary:-0}" != "1" ]; then
    log "PREFS SEED FAILED: الكاناري مش على الجهاز — الـprefs مشفّرة (rfq1:) والبذرة ما وصلتش؛ الترحيب بيتخطّى بالواجهة تحت"
    echo "PREFS SEED FAILED rc=[$seed_rc] canary=$canary" >> "$J"
  fi
  welcome_guard
  local stored
  stored=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -o '<string name="theme">[a-z]*' | sed 's/.*>//' | head -1)
  echo "stored=$stored" >> "$OUT/theme-proof.txt"
  log "lang=$2 theme=$theme_val stored=$stored uimode_input=${THEME_INPUT:-none}"
}

badge() { # badge <outfile> <regex> — الحكم من نفس شجرة اللقطة
  if grep -qE "$2" /tmp/ui.xml; then echo "$2: موجود" > "$OUT/$1"; else echo "$2: مش موجود" > "$OUT/$1"; fi
  log "badge $1: $(cat "$OUT/$1")"
}

products_sheet() { # products_sheet <name> <query> <badge-regex> [<title-to-tap>]
  restart_home
  # رن 50567767052: 91 اتصوّر على اللانشر من أول خطوة لآخرها — restart_home خرج من غير ما التطبيق يرجع،
  # فالكتابة راحت في الهوا والضغطات وقعت على الأيقونات، و92 اللي بعده نجح. بنتأكد من الـactivity
  # المستأنفة قبل أي خطوة، وبنعيد الفتح مرة واحدة لو اللانشر هو اللي رجع.
  local up=0
  while [ "$up" -lt 2 ]; do
    app_up && break
    log "products_sheet $1: التطبيق مش في المقدمة — إعادة فتح ($((up+1))/2)"
    restart_home
    up=$((up+1))
  done
  app_up || log "products_sheet $1: التطبيق لسه مش في المقدمة — اللقطة دي مش هتتحسب"
  # (main، ٢٥ ديسمبر) شاشة الترحيب/الأذونات بتقعد فوق التطبيق بعد أول تشغيل، وساعتها مفيش «دليل المنتجات»
  # ولا خانة بحث — رن 51790652893 فشل من أول لقطة بالشجرة اللي فيها «أهلًا بيك في رفيق | تخطّي | ظبط الأذونات»
  # ومحاولتين تنقّل وforce-stop ما وصلوش للدليل. بنقفلها بالاسم (تخطّي/Skip) قبل أي تنقّل.
  dump
  if grep -qE 'أهلًا بيك في رفيق|Welcome to Rafeeq' /tmp/ui.xml 2>/dev/null; then
    log "products_sheet $1: شاشة الترحيب مفتوحة — بنضغط تخطّي"
    tap "تخطّي" "Skip" >/dev/null 2>&1 || true
    sleep 4; clear_overlays || true; dump
    if grep -qE 'أهلًا بيك في رفيق|Welcome to Rafeeq' /tmp/ui.xml 2>/dev/null; then
      log "products_sheet $1: شاشة الترحيب لسه — إعادة فتح بحفظ التفضيلات"
      restart_home; sleep 8; clear_overlays || true; dump
    fi
  fi
  # (main، ٢٥ ديسمبر) التطبيق بيرجع على آخر تاب مفتوح بعد كل force-stop (رن 51796160584:
  # الشجرة «Transit | Place to place» تاني بعد إعادة الفتح) — فالرئيسية بتتطلب في كل محاولة.
  navtab home >/dev/null 2>&1 || true
  tapscroll "Products directory" "دليل المنتجات" >/dev/null 2>&1 || true
  # (main، ٢٥ ديسمبر) ١٤ ثانية مش كفاية دايمًا: كتالوج المنتجات بيتحمّل (6669 منتج) والخانة بتظهر
  # بعد ما الشاشة تجهز. بنستنى لحد ٣٠ ثانية بدل النومة الثابتة، وبنطلع أول ما الخانة تبان.
  local w=0
  while [ "$w" -lt 6 ]; do sleep 5; dump; grep -q 'EditText' /tmp/ui.xml 2>/dev/null && break; w=$((w + 1)); done
  clear_overlays || true
  # في رن 50302914067 (92) الشجرة كانت الرئيسية والخانة focused=false، فالكتابة راحت في الهوا
  # والبروب قال «الخانة فاضية» — وده كان بيتحسب عيب تطبيق وهو مش عيب تطبيق.
  local nav=0
  while [ $nav -lt 2 ]; do
    dump
    # (main، ٢٥ ديسمبر) كل محاولة بتقول الشاشة اللي وقفت عليها — الفشل القديم كان بيقول «مفيش خانة»
    # من غير نص، وأول ما طبعنا النص بان إن التطبيق كان على تاب المواصلات.
    log "products_sheet $1: محاولة $((nav+1)) — الشاشة: $(grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -8 | tr '\n' ' ')"
    # (main، ٢٥ ديسمبر) شيت المصادر بيفضل مفتوح فوق الدليل، فخانة البحث مش في الشجرة والمرحلة تفشل:
    # رن 51772176991 — HARD FAIL 92-sheet-en-notboycotted والشاشة «All sources | Close».
    if grep -qE 'All sources|كل المصادر' /tmp/ui.xml 2>/dev/null; then
      log "products_sheet $1: شيت المصادر مفتوح — بنقفله"
      tap "Close" >/dev/null 2>&1 || tap "إغلاق" >/dev/null 2>&1 || adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1
      sleep 2; dump
      # لسه فوق؟ BACK تاني — الشيت في رن 51772176991 فضل مفتوح بعد محاولة واحدة.
      if grep -qE 'All sources|كل المصادر' /tmp/ui.xml 2>/dev/null; then
        adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1 || true
        sleep 2; dump
      fi
    fi
    # (main، ٢٥ ديسمبر) شيت «All sources» فيه كلمة Products/المنتجات بنفسه، فشرط الخروج القديم كان
    # بيتحقق والشيت لسه مغطّي خانة البحث: رن 51772176991 كتب «coca» في بحث المصادر وصوّر
    # «Nothing matches this search» وحسبها فشل دليل المنتجات. الدليل ما يثبتش غير بخانة بحثه
    # وفوقها مفيش شيت مصادر.
    if ! grep -qE 'All sources|كل المصادر' /tmp/ui.xml 2>/dev/null && grep -q 'EditText' /tmp/ui.xml; then break; fi
    log "products_sheet $1: مش على دليل المنتجات — بنعيد التنقّل ($((nav+1))/2)"
    # (main، ٢٥ ديسمبر) التطبيق بيرجع على آخر تاب مفتوح بعد كل force-stop (رن 51796160584:
    # الشجرة «Transit | Place to place» تاني بعد إعادة الفتح) — فالرئيسية بتتطلب في كل محاولة.
    navtab home >/dev/null 2>&1 || true
    tapscroll "Products directory" "دليل المنتجات" >/dev/null 2>&1 || true
    sleep 10; clear_overlays || true
    nav=$((nav+1))
  done
  # لازم نكون على الدليل فعلًا قبل الكتابة: خانة البحث موجودة في الشجرة. الشيت اللي بيفضل مفتوح من
  # شغل سابق (رن 50610750427: الشجرة كانت شيت منتج، والكتابة راحت في الهوا والخانة فضلت فاضية) بيتقفل
  # بالـBACK، ولو الدليل ما رجعش بنفشل بالاسم بدل ما ندوس في العميان.
  # الـBACK مش علاج عام: من الدليل بيطلع من التطبيق لدرج التطبيقات (رن 50613666013 و50616286812:
  # الشجرة بقت Search | Gallery | Home | Phone …). بنرجع **بس** لما يكون شيت منتج مفتوح فعلاً، وبعد
  # الرجوع بنتأكد إن التطبيق لسه في المقدمة وإن الخانة بانت — وإلا بنفشل بالاسم بدل ما نكمل في العميان.
  dump
  if ! grep -q 'EditText' /tmp/ui.xml; then
    if grep -qE 'رجوع للدليل|حقوقك كمستهلك|Your consumer rights' /tmp/ui.xml; then
      log "products_sheet $1: شيت منتج مفتوح — رجوع واحد للدليل"
      adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1 || true
      sleep 3; dump
    fi
  fi
  if ! grep -q 'EditText' /tmp/ui.xml; then
    log "products_sheet $1: مفيش خانة بحث — بنفتح التطبيق من الأول ومن الدليل"
    adb shell am force-stop "$PKG" >/dev/null 2>&1 || true
    sleep 2
    adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1 || true
    # ١٢ ثانية مكانوش كفاية بعد force-stop (رن 50623751567: مفيش خانة بحث بعد الفتح) — بننتظر أطول
    # وبنجرب الوصول للدليل مرتين قبل ما نفشل.
    sleep 20; clear_overlays || true
    # (main، ٢٥ ديسمبر) التطبيق بيرجع على آخر تاب مفتوح بعد كل force-stop (رن 51796160584:
    # الشجرة «Transit | Place to place» تاني بعد إعادة الفتح) — فالرئيسية بتتطلب في كل محاولة.
    navtab home >/dev/null 2>&1 || true
    tapscroll "Products directory" "دليل المنتجات" >/dev/null 2>&1 || true
    sleep 14; clear_overlays || true
    dump
    if ! grep -q 'EditText' /tmp/ui.xml; then
      log "products_sheet $1: لسه مفيش خانة — محاولة تانية للوصول للدليل"
      # (main، ٢٥ ديسمبر) التطبيق بيرجع على آخر تاب مفتوح بعد كل force-stop (رن 51796160584:
      # الشجرة «Transit | Place to place» تاني بعد إعادة الفتح) — فالرئيسية بتتطلب في كل محاولة.
      navtab home >/dev/null 2>&1 || true
      tapscroll "Products directory" "دليل المنتجات" >/dev/null 2>&1 || true
      sleep 12; clear_overlays || true
      dump
    fi
  fi
  if ! grep -q 'EditText' /tmp/ui.xml; then
    # (main، ٢٥ ديسمبر) الفشل لازم يقول الشاشة اللي كان عليها — رن 51790652893 قال «مفيش خانة بحث»
    # من غير نص الشجرة، فماكانش فيه طريقة نعرف إن الترحيب هو اللي واقف في الطريق.
    log "products_sheet $1: نص الشجرة عند الفشل: $(grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -14 | tr '\n' ' ')"
    hard_fail "$1" "مش على دليل المنتجات — مفيش خانة بحث في الشجرة بعد إعادة الفتح"
  fi
  type_text "$2" 2 || log "products_sheet $1: الكتابة ما ثبتتش"
  sleep 5
  dump
  # الخانة بتستقبل حرف زيادة بعد التحقق (رن 50222831047: «coca» بقت «cocar»، ورن 50198222976:
  # «banha» بقت «banhau») — التطبيق بيدوّر على اللي اتكتب فعلًا وبيرجّع صفر. بنتأكد تاني قبل ما نكمل.
  if [ "$(field_text)" != "$2" ]; then
    log "products_sheet $1: الخانة فيها «$(field_text)» مش «$2» — بنعيد الكتابة"
    type_text "$2" 1 || true
    sleep 3; dump
  fi
  # الكيبورد لازم يتقفل قبل حساب مكان أول كارت: الضغطة كانت بتقع على مفتاح «r» فالبحث يبقى
  # «cocar» ويرجّع صفر (رن 50222831047 و50225292681).
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1 || true
  sleep 2; dump
  # أول كارت نتيجة تحت الشريط — بنضغط على أول نص عربي طويل تحت y=700
  # رن 50116701660: البحث رجّع «Results 16» بس قايمة النتايج مكانتش في الشجرة، فالضغط وقع على الفراغ.
  # بنسحب لحد ما اسم منتج يبان في الشجرة، وبعدها بس بندوس عليه.
  # رن 50132009058: النتايج مش متعرّضة في شجرة الـUI خالص — الشجرة بتقفز من هيدر «Results» للشريط
  # السفلي (شوف 95-directory-en.xml، ٢٣ عقدة بس). فالضغط بالاسم مستحيل مهما سحبنا. بنحسب مكان أول
  # كارت من تحت الهيدر نفسه وندوس بالإحداثيات، وبعدها بنطبع الشجرة كاملة لو الشيت ما فتحش.
  dump
  xy=$(python3 - /tmp/ui.xml <<'PYCARD'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
best = None
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    # الهوية بقت بتحط العدّ في نفس عقدة العنوان («النتائج 6564 · الكل 6564 …»)، فالمطابقة
    # الحرفية ما بقتش تلاقيه (رن 50331730693: 91/92/93 كلهم وقعوا). بنطابق البداية.
    # الهيدر بيتكتب بصيغتين: «النتائج 6564 · الكل …» في القايمة الكاملة، و«1 نتيجة» لما البحث يرجّع صف
    # واحد — والتانية كانت بتخلي products_sheet يقول «هيدر النتايج مش موجود» وما يدوسش (رن 50610756579).
    if re.match(r'^(Results|النتايج|النتائج|\d+ نتيجة|\d+ results?)\b', t):
        best = tuple(map(int, m.groups()))
if not best: raise SystemExit(1)
x1, y1, x2, y2 = best
# +140 كان بيقع على شريط التصنيفات (الشرائح تحت هيدر النتايج مباشرة) فالضغطة بتغيّر الفلتر
# والشيت ما بيفتحش (رن 50411160198: 91/92/93 كلهم). +320 بينزّل تحت الشرائح لأول كارت.
print(360, min(y2 + 320, 2050))
PYCARD
) || true
  # رن 50367845871: الضغط بالإحداثيات وقع على شريط التصنيفات وغيّر الفلتر (النتائج 16 ← 0).
# بنجيب أول اسم منتج حقيقي من الشجرة (نص لاتيني مش الشرائح) وندوس عليه بالاسم.
card=$(python3 - /tmp/ui.xml "$2" <<'PYNAME'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
q = (sys.argv[2] or '').lower()
chips = {'all','boycott','not boycotted','unconfirmed','كل','مقاطعة','مش مقاطعة'}
best = None
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if not t or t.lower() in chips: continue
    if not re.search(r'[A-Za-z]', t): continue
    if t.lower() == q: continue
    if len(t) < 3: continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    y1 = int(m.group(2))
    # 700 كان بيسيب كارت النتيجة الواحدة (تحت خانة البحث على طول) من غير دوس. 400 كفاية عشان
    # ما نلقطش شريط التنقّل العلوي.
    if y1 < 400: continue
    best = t; break
print(best or '')
PYNAME
) || true
# الكارت بيتدوس **باسمه** اللي جاي من الملف المشحون لما يكون معروف: اسم المنتج عربي في الغالب،
# وقايمة اللاتيني في الكارت مش مضمونة، والدوس بالإحداثيات وقع على الفراغ مرتين (رن 50612795602).
if [ -n "${4:-}" ] && tapfirst "$(printf '%s' "$4" | sed 's/[][\\.*^$/&]/\\&/g')" 400 >/dev/null 2>&1; then
    log "products_sheet $1: دوسنا على «$4» بالاسم"
elif [ -n "${card:-}" ] && tapx "^${card}$" >/dev/null 2>&1; then
    log "products_sheet $1: دوسنا على كارت «$card» بالاسم"
else
    # (main، ٢٥ ديسمبر) الضغط بالإحداثيات على (360, y2+320) اتشال: وقع على لينك خرائط جوّه المحتوى
    # وفتح WebView shell في المقدمة ووقّع الفاز كله (رن 51783345897 و51786052257). الكارت بيتدوس
    # باسمه أو مش بنضغطش خالص — الفشل بيتسجّل بالاسم.
    log "products_sheet $1: مفيش اسم منتج في الشجرة — مفيش ضغط بالإحداثيات"
    log "products_sheet $1: هيدر النتايج مش موجود — مفيش ضغط"
  fi
  sleep 6
  # لو الشيت ما فتحش لسه، نجرب أعمق تحت (كارت تاني) قبل ما نحكم على اللقطة.
  dump
  if ! grep -qE 'حقوقك كمستهلك|Your consumer rights' /tmp/ui.xml; then
    # (main، ٢٥ ديسمبر) الضغطة الأعمى على إحداثيات محسوبة وقعت على لينك خرائط جوّه المحتوى، فطلعت
    # intent خارجي وفتح WebView shell في المقدمة ووقّع الفاز كله صفر فريمات (رن 51783345897).
    # مفيش دوس في العميان: بنعيد على اسم الكارت اللي اتقرا من الشجرة، وإلا بنسجّل الفشل بالاسم.
    log "products_sheet $1: الشيت ما فتحش — مفيش دوس في العميان"
    if [ -n "${card:-}" ]; then
      tapx "^${card}$" >/dev/null 2>&1 || true
      sleep 4
    fi
    grep -qE 'حقوقك كمستهلك|Your consumer rights' /tmp/ui.xml || log "products_sheet $1: الشيت لسه مقفول بعد إعادة المحاولة على «${card:-—}»"
  fi
  probe "$1" 'حقوقك كمستهلك|Your consumer rights' 20 || true
  badge "$1-badge.txt" "$3"
  # قرار أحمد (١٩ ديسمبر): «غير مؤكد» مش تصنيف — الدليل هو غيابها من الشيت نفسه، في العربي والإنجليزي.
  if grep -qE 'غير مؤكد|not confirmed' /tmp/ui.xml; then
    echo "غير مؤكد: لسه موجودة في الشيت" > "$OUT/$1-noverdict.txt"
  else
    echo "غير مؤكد: مش موجودة في الشيت (صح)" > "$OUT/$1-noverdict.txt"
  fi
  log "noverdict $1: $(cat "$OUT/$1-noverdict.txt")"
}

share_clip() { # share_clip <name>
  adb shell rm -f /sdcard/share.mp4 >/dev/null 2>&1 || true
  adb shell screenrecord --time-limit 5 --bit-rate 4000000 /sdcard/share.mp4 >/dev/null 2>&1 &
  local rec=$!
  sleep 2
  tapfirst 'Share product card|شارك بطاقة المنتج' 0 >/dev/null 2>&1 || true
  sleep 7
  wait "$rec" 2>/dev/null || true
  adb pull /sdcard/share.mp4 "$OUT/$1.mp4" >/dev/null 2>&1 || true
  if [ -s "$OUT/$1.mp4" ]; then
    log "share clip $1: $(wc -c < "$OUT/$1.mp4") بايت"
  else
    log "share clip $1: الإنكودر ما كتبش ملف — بنسيب فريمات"
    for _i in 1 2 3 4 5 6; do shot "$1-frame-$_i"; sleep 1; done
  fi
}

english_phase() {

# ============ ٩) الدلتا الإنجليزية: حكم المنتج والليبلات (طلب ميوز، ١٧ ديسمبر) ============
# verdictLabel(product, english) بيطلع Boycotted / Not boycotted / Not on the boycott list — not
# confirmed. المنتجات بتتختار من البيانات المدمجة نفسها — كوكاكولا (listed)، سبيرو سباتس
# (reviewed/no)، Nutella (unknown) — مش أسماء مخترعة.
# اللقطة بتحط شرطها على عنصر موجود في الشيت بس («حقوقك كمستهلك»)، والحكم بيتأكد من نفس الشجرة
# في ملف جانبها — لأن الباجد نفسه مرسوم على كروت الدليل كمان، فلو كان هو الشرط اللقطة تقدر تبقى
# الدليل مش الشيت.
set_lang dark en
products_sheet 91-sheet-en-boycotted "coca" 'Boycotted'
products_sheet 92-sheet-en-notboycotted "spiro" 'Not boycotted'
products_sheet 93-sheet-en-unconfirmed "nutella" 'Not on the boycott list — not confirmed'
# Three screens in English (main, 22 Dec): the static sweep says no missing string, but nobody has LOOKED at the
# screens in English. The language comes from the app's own setting (set_lang writes rfq_lang into the app's prefs,
# never the device locale), and the screens are the ones that carry the Egyptian material — home, transit, products
# — so a flipped layout or a translated proper noun shows up in the frame instead of in an argument.
set_lang light en
restart_home
# (main، ٢٥ ديسمبر) التطبيق بيرجع على آخر تاب كان مفتوح، فـrestart_home وحدها ممكن تسيبنا على «حسابي»
# — رن 51786052257: اللقطة اسمها 94-home-en واللي فيها شاشة My account. البروب القديم
# 'Rafeeq|Home|Prayer|Ask' كان بيتطابق مع كلمة Home في شريط التابات، فالشاشة الغلط عدّت.
# القاعدة: شرط الشاشة يتطابق مع عنوان الشاشة نفسها، ونتحقق إن التاب النشط هو المطلوب (المعامل الرابع).
navtab home >/dev/null 2>&1 || log "94-home-en: home tab did not open"
clear_overlays || true
probe 94-home-en 'Search Rafeeq' 20 'Home' || true
navtab transit >/dev/null 2>&1 || log "94-transit-en: transit tab did not open"
sleep 8; clear_overlays || true
probe 95-transit-en 'Trip direction|Trip steps|From|To' 20 'Transit' || true
tapscroll "Products directory" "دليل المنتجات" >/dev/null 2>&1 || true
sleep 14; clear_overlays || true
probe 96-products-en 'Products directory' 20 || true
# (f) شيت الشير — ميوز طلبت سكرين ريكورد قصير مش لقطة (١٧ ديسمبر). بنسجّل على الجهاز نفسه؛
# لو إنكودر الإيميوليتر ما كتبش ملف، بنسيب فريمات بنفس الاسم بدل ما المكان يفضل فاضي — واللي
# اتشاف يبقى مقروء من الأرتيفاكت مش متوهّم.
share_clip f-share-sheet
}

sheets_phase() {
# 97/98: كتلة الاشتراك اليدوي — الممر بقى physical right في اللغتين (ميوز، ١٧ ديسمبر).
# التغيير تصميم مش إصلاح، فمطلوب لقطة إنجليزي ولقطة عربي على نفس الهاش.
manualpro() { # manualpro <name> <theme> <lang>
  set_lang "$2" "$3"
  restart_home
  goto "حسابي" "Account" || { navtab account >/dev/null 2>&1 || hard_fail "account" "تاب حسابي مش اتفتح"; }
  clear_overlays || true
  goto "باقات Pro" "الباقات" "Pro" "Pro plans" || true
  sleep 2
  # رن 50116701660: الشجرة كانت آخر شاشة حسابي، يعني شاشة الاشتراك ما اتفتحتش. بنثبتها بشرطها.
  # رن 50132009058: الشاشة كانت مفتوحة فعلًا (خطوات ١ و٢ و٣ ظاهرة في شجرة الفشل)، والشرط
  # «الاشتراك اليدوي» مش مكتوب عليها — الشرط اتصلّح على نص موجود فيها.
  probe "$1-step1" 'اختار الباقة|اختر الباقة|Choose a plan' 20 || true
  scroll_to_end 20
  probe "$1" 'صورة التحويل|transfer screenshot' 20 || true
  fabcheck "$1"
}
manualpro 97-manualpro-ar dark ar
manualpro 98-manualpro-en dark en

# 99: الممر ٦٤dp — قبل/بعد في اللغتين على نفس الهاش (تعميم الإصلاح على حسابي والصلاة).
# «قبل» هو نفس مفتاح debug اللي التطبيق بيقراه (rfq_lane_start=1 بيرجّع padding(start) القديم)،
# فالصورتين من نفس الـAPK — مش مقارنة بين نسختين.
lane_prefs() { # lane_prefs <theme> <lang> <start>
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><string name=\"rfq_perms_done\">1</string><string name=\"theme\">$1</string><string name=\"rfq_lang\">$2</string><int name=\"rfq_corridor\" value=\"64\" /><int name=\"rfq_lane_start\" value=\"$3\" /></map>" > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true
  log "lane prefs: theme=$1 lang=$2 start=$3"
}
lane_shot() { # lane_shot <name> <theme> <lang> <start> <profile|worship>
  lane_prefs "$2" "$3" "$4"
  if [ "$5" = profile ]; then
    # «قوة الاهتزاز» مش على شاشة حسابي نفسها — جوه «المظهر والاهتزاز»، والشاشة مسجّلة خروج
    # (سجّل دخولك) ومع ذلك الصف موجود. الرن 50132009058 وقف عند حسابي وخلاص.
    navtab account
    sleep 2; clear_overlays || true
    tap "المظهر والاهتزاز" "Appearance and vibration" >/dev/null 2>&1 || true
    sleep 3
    probe "$1" 'قوة الاهتزاز|Vibration strength|حسابي|My account' 20 || true
  else
    navtab prayer
    sleep 2; clear_overlays || true
    # «الشروق» صف موجود في شاشة المواقيت بس — مش على كارت الرئيسية.
    probe "$1" 'الشروق|Sunrise' 20 'صلاتك|Prayer' || true
  fi
  fabcheck "$1"
}
lane_shot 99-lane-profile-ar-before  dark ar 1 profile
lane_shot 99b-lane-profile-ar-after  dark ar 0 profile
lane_shot 99c-lane-profile-en-before  dark en 1 profile
lane_shot 99d-lane-profile-en-after   dark en 0 profile
lane_shot 99e-lane-worship-ar-before  dark ar 1 worship
lane_shot 99f-lane-worship-ar-after   dark ar 0 worship
lane_shot 99g-lane-worship-en-before  dark en 1 worship
lane_shot 99h-lane-worship-en-after   dark en 0 worship
# 95: كارت الدليل بالإنجليزي — الباجد والهيدج تحت الكارت
restart_home
tapscroll "Products directory" "دليل المنتجات" >/dev/null 2>&1 || true
sleep 14; clear_overlays || true
probe 95-directory-en 'Boycott [0-9]+' 20 || true
# 94: مسار خدمة بالإنجليزي — ليبلات المصدر العربي
restart_home
# رن 50106924172: «Services»/«خلّص ورقك» وقع على «بطاقة اليوم». بنفتح الدليل ونتأكد من عنوانه
# المميّز («دليل الخدمات»/«Services directory») قبل أي قياس، وبعدها بنفتح أول خدمة.
tapscroll "Get your paperwork done" "خلّص ورقك" >/dev/null 2>&1 || true
sleep 10; clear_overlays || true
probe 94a-service-directory-en 'Services directory|دليل الخدمات' 20 || true
tapfirst '^[^A-Za-z]{6,}$' 700 >/dev/null 2>&1 || true
sleep 6
probe 94-service-en '— Arabic source' 20 || true
# 88-offices-unofficial: صف مكتب مصدره غير رسمي — وسم «غير رسمي» لازم يبان جنب الاسم (ميوز، ١٨ ديسمبر).
# بنفتح دليل المكاتب من الرئيسية وبنسحب لحد ما الوسم يظهر في الشجرة، والشرط نص الوسم نفسه.
set_lang dark ar
restart_home
tapscroll "دليل المكاتب" >/dev/null 2>&1 || tapscroll "ورقك" >/dev/null 2>&1 || true
sleep 8; clear_overlays || true
dump
if ! grep -q 'غير رسمي' /tmp/ui.xml; then
  for _i in 1 2 3 4 5 6 7 8; do
    grep -q 'غير رسمي' /tmp/ui.xml && break
    adb shell input swipe 585 1700 585 900 400 >/dev/null 2>&1 || true; sleep 2; dump
  done
fi
probe 88-offices-unofficial 'غير رسمي' 20 || true

# 96: ريجريشن عربي — نفس الشيت بالإنجليزي اللي فوق، بس بالعربي: مفيش ليبل مصدر ولا باجد إنجليزي
set_lang dark ar
products_sheet 96-sheet-ar "coca" 'مقاطعة'
# الرئيسية بالإنجليزي (ميوز، ١٧ ديسمبر): لقطة مطلوبة على نفس الهاش، وهي كمان الإثبات الوحيد إن ممر
# الـFAB فيزيائي — الصورتين ar و en لازم يبانوا بنفس ناحية الفراغ. آخر السكربت عن قصد: تغيير اللغة
# هنا مش بيقلب لغة أي لقطة بعدها.
set_lang dark en
restart_home
sleep 3
clear_overlays || true
probe 60b-home-en 'Main sections' 20 'Home' || true
fabcheck 60b-home-en
log "done"

}

# phase: day | mushaf | night | english (all = one script, needs > 15 min on the emulator)
report_remaining() { # report_remaining <list> — what this phase still owes, by name
  local list=$1 miss=""
  [ -f "$list" ] || return 0
  while read -r n; do
    [ -n "$n" ] || continue
    have_shot "$n" && continue
    [ -s "$OUT/$n.png" ] || miss="$miss $n"
  done < "$list"
  log "remaining on this phase:$miss"
}
smoke_phase() {
# مسار واحد على النسخة الموقّعة نفسها اللي هتمشي لأحمد (قراره، ١٨ ديسمبر): تفتح، الرئيسية، وشاشة
# داخلية واحدة. مش طقم تاني — إثبات إن الباينري الموقّع بيفتح وبيشتغل، لأن اللقطات متصوّرة على
# debug والريليز بيتعمل عليه R8. البيلد الموقّع مش debuggable، فمفيش run-as ومفيش حقن تفضيلات:
# بنمشي زي المستخدم — أول تشغيل، وبعدها «فهمت» تفتح الرئيسية.
ensure_app || log "smoke: التطبيق ما فتحش"
# أول تشغيل في البيلد الحالي هو شاشة «أهلًا بيك في رفيق» بأزرار «ظبط الأذونات» و«تخطى دلوقتي»،
# مش الشيت القديم GOT IT (رن 50348217309: البروب وقع على الشاشة الصح لأن الشرط كان للشيت القديم).
probe smoke-01-first 'أهلًا بيك في رفيق|GOT IT|فهمت|الأقسام الرئيسية|Main sections' 30 || true
tap "تخطى دلوقتي" >/dev/null 2>&1 || tap "GOT IT" >/dev/null 2>&1 || tap "فهمت" >/dev/null 2>&1 || true
sleep 4; clear_overlays || true
restart_home
probe smoke-02-home 'الأقسام الرئيسية|Main sections' 30 || true
tapscroll "مواقيت الصلاة" "Prayer times" >/dev/null 2>&1 || goto "مواقيت الصلاة" "المواقيت" "Worship" >/dev/null 2>&1 || true
sleep 4; clear_overlays || true
probe smoke-03-inner 'مواقيت الصلاة|المواقيت|Prayer times' 20 || true
log "remaining on this phase: $(remaining_list scripts/expected-smoke.txt)"
}
diag_sources_phase() {
# تشخيص مخصوص لشيت المصادر (طلب ميوز/الوالد، ١٨ ديسمبر): مش بنصوّر طقم — بنمسك سبب الرفض.
# الشيت المقصود: eg.rafeeq.app.ui.kit.SourcesSheet (ModalBottomSheet) اللي بتفتح من ProductSheet.kt
# بزر في الهيدر الـcontentDescription بتاعه «المصادر». مش شيت البروفايل PfSheet("sources", «مصادر المعلومات»).
ensure_app || log "diag: التطبيق ما فتحش"
set_lang dark ar
adb logcat -c >/dev/null 2>&1 || true
adb logcat -b crash -c >/dev/null 2>&1 || true
products_sheet 79-sources-closed "coca" 'مقاطعة' || log "diag: products_sheet رجع بفشل"
dump; keep diag-before-tap
log "diag: قبل الضغط — $(grep -o 'text="[^"]*"' /tmp/ui.xml | head -8 | tr '\n' ' ')"
adb shell dumpsys activity activities 2>/dev/null | grep -E "mResumedActivity|topResumedActivity" > "$OUT/diag-resumed-before.txt" || true
tapx "المصادر" >/dev/null 2>&1 || tap "المصادر" >/dev/null 2>&1 || log "diag: زرار المصادر مش في الشجرة"
sleep 5
dump; keep diag-after-tap
log "diag: بعد الضغط — $(grep -o 'text="[^"]*"' /tmp/ui.xml | head -8 | tr '\n' ' ')"
adb shell dumpsys activity activities 2>/dev/null | grep -E "mResumedActivity|topResumedActivity" > "$OUT/diag-resumed-after.txt" || true
adb logcat -b crash -d > "$OUT/diag-crash.log" 2>&1 || true
adb logcat -d -v threadtime 2>/dev/null | grep -iE "eg\.rafeeq\.app|AndroidRuntime|FATAL|Exception" > "$OUT/diag-logcat.txt" 2>&1 || true
log "diag: crash buffer=$(wc -l < "$OUT/diag-crash.log" 2>/dev/null || echo 0) سطر · مفلتر=$(wc -l < "$OUT/diag-logcat.txt" 2>/dev/null || echo 0) سطر"
log "diag: التطبيق في المقدمة بعد الضغط؟ $(grep -c 'eg.rafeeq.app' "$OUT/diag-resumed-after.txt" 2>/dev/null || echo 0)"
}
diag_step() { # diag_step <n> <label> — بيسجّل الشاشة + الـresumed activity + crash buffer بعد كل خطوة
  dump; keep "diag2-$1"
  texts > "$OUT/diag2-$1-text.txt"
  adb shell dumpsys activity activities 2>/dev/null | grep -E "topResumedActivity|mResumedActivity" > "$OUT/diag2-$1-resumed.txt" || true
  adb logcat -b crash -d > "$OUT/diag2-$1-crash.log" 2>&1 || true
  adb logcat -d -v threadtime 2>/dev/null | grep -iE "eg\.rafeeq\.app|FATAL|AndroidRuntime: " > "$OUT/diag2-$1-logcat.txt" 2>&1 || true
  log "diag2 [$1] $2 | الشاشة: $(head -c 160 "$OUT/diag2-$1-text.txt") | crash=$(grep -cE 'FATAL|Exception' "$OUT/diag2-$1-crash.log" 2>/dev/null || echo 0)"
}
diag2_phase() {
# تشخيص تدريجي (طلب الوالد، ١٨ ديسمبر): كل خطوة بتتسجّل لوحدها، عشان يبان مين نجح ومين وقع.
ensure_app || log "diag2: التطبيق ما فتحش"
set_lang dark ar
adb logcat -c >/dev/null 2>&1 || true
adb logcat -b crash -c >/dev/null 2>&1 || true
diag_step 0 "بعد الفتح"
tapscroll "دليل المنتجات" "Products directory" >/dev/null 2>&1 || true
sleep 8; clear_overlays || true
diag_step 1 "بعد دوس كارت دليل المنتجات"
type_text "coca" 2 || log "diag2: الكتابة ما ثبتتش"
sleep 5
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1 || true
sleep 3; dump
diag_step 2 "بعد كتابة coca وقفل الكيبورد"
xy=$(python3 - /tmp/ui.xml <<'PYCARD2'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
best=None
for n in root.iter('node'):
    t=(n.get('text') or '').strip()
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    if re.match(r'^(Results|النتايج|النتائج)\b', t): best=tuple(map(int,m.groups()))
if not best: raise SystemExit(1)
x1,y1,x2,y2=best
print(360, min(y2+140, 2050))
PYCARD2
) || true
# رن 50367845871: الضغط بالإحداثيات (360,1072) وقع على شريط التصنيفات وغيّر الفلتر —
# النتائج بقت «النتائج 0 · ملقيناش منتج مطابق». الشجرة فيها أسماء المنتجات نفسها، فبندوس بالاسم.
if tapx "^Coca-Cola$" >/dev/null 2>&1 || tapx "^Coca$" >/dev/null 2>&1 || tap "Coca-Cola" >/dev/null 2>&1 || tap "Coca" >/dev/null 2>&1; then
  log "diag2: دوسنا على كارت المنتج بالاسم"
elif [ -n "${xy:-}" ]; then
  log "diag2: الاسم مش في الشجرة — ضغط بالإحداثيات $xy"
  adb shell input tap ${xy%% *} ${xy##* } || true
else
  log "diag2: مفيش كارت منتج في الشجرة"
fi
sleep 7; dump
diag_step 3 "بعد دوس أول نتيجة"
tapx "المصادر" >/dev/null 2>&1 || tap "المصادر" >/dev/null 2>&1 || log "diag2: زرار المصادر مش في الشجرة"
sleep 6; dump
diag_step 4 "بعد دوس المصادر"
# لو الشيت فتح، اللقطة دي هي المطلوبة
if grep -q "المصادر" /tmp/ui.xml; then
  probe 79-sources-open 'المصادر' 15 || true
else
  log "diag2: شيت المصادر مش في الشجرة بعد الضغط"
fi
adb logcat -b crash -d > "$OUT/diag2-crash-final.log" 2>&1 || true
adb logcat -d -v threadtime 2>/dev/null | grep -iE "eg\.rafeeq\.app|FATAL|Exception" > "$OUT/diag2-logcat-final.txt" 2>&1 || true
log "diag2: خلص — crash النهائي=$(grep -cE 'FATAL|Exception' "$OUT/diag2-crash-final.log" 2>/dev/null || echo 0)"
}
# ============ ١٠) قائمة الأوراق (التشيك ليست الواحدة، ١٩ ديسمبر) ============
# أحمد طلب شاشة واحدة تجمع أوراق كل خدمة، وميوز نفّذتها وعلاماتها هي نفس علامات شاشة الخدمة
# (DOC_HAVE_KEY + docKey). اللقطات بتثبت: فاضي، وبعد تعلّم ٥ من ٧، وإن نفس العلامة ظاهرة على
# شاشة الخدمة نفسها — في العربي والإنجليزي.
tapcheckable() { # tapcheckable [n] — nth unchecked checkable node, top-down
  local idx=${1:-0} xy
  xy=$(python3 - /tmp/ui.xml "$idx" <<'PYCHK'
import sys, re, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
idx = int(sys.argv[2]); cands = []
for n in root.iter('node'):
    if (n.get('checkable') or '') != 'true': continue
    if (n.get('checked') or '') == 'true': continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    cands.append(((x1 + x2) // 2, (y1 + y2) // 2))
cands.sort(key=lambda c: c[1])
if idx >= len(cands): raise SystemExit(1)
print(cands[idx][0], cands[idx][1])
PYCHK
  ) || return 1
  adb shell input tap ${xy% *} ${xy#* } >/dev/null 2>&1
}

# اللي بيطلب التثبيت وليه — من الـlogcat نفسه، مش من صورة النتيجة (main، ٢٤ ديسمبر).
capture_update_log() { # capture_update_log <name>
  adb shell logcat -d -v brief 2>/dev/null | grep -iE 'rafeeq|update|install|packageinstaller|MandatoryUpdate|UpdateInstall' | tail -300 > "$OUT/$1-update-logcat.txt" 2>/dev/null || true
  log "logcat: $(wc -l < "$OUT/$1-update-logcat.txt" 2>/dev/null || echo 0) lines"
}

checklist_phase() {
# ٢٤ ديسمبر: المرحلة كانت بتدوس بالاسم («استخراج البطاقة الضريبية») والكتالوج غيّر الأسماء، فبقت تفتح
# «استخراج أو تجديد السجل التجاري». بقت تدوس بالـbounds على الكيانات، وتقرا شجرة اللقطة نفسها، والإثبات
# مقاسات (صف ٥٦ · علبة ٢٤ · تارجت ٤٨) مش عدّاد خدمة بعينها.
set_lang dark ar
restart_home
shot 001-home-after-sheet
keep 001-home-after-sheet
# أول حاجة بعد الإقلاع: اللي حصل في الـlogcat قبل أي دوسة.
capture_update_log 001-launch
navtab paper
sleep 3; clear_overlays || true
tapscroll "قائمة الأوراق" >/dev/null 2>&1 || true
sleep 4; clear_overlays || true
probe 100-checklist-empty-ar 'خلّص ورقك|قائمة الأوراق' 20 'ورقك' || true

# شجرة اللقطة ١٠٠ نفسها، مش /tmp/ui.xml الحي: التطبيق بيرجع للرئيسية بعد اللقطة.
WALK_TREE="$OUT/100-checklist-empty-ar-tree.xml"
[ -s "$WALK_TREE" ] || WALK_TREE=/tmp/ui.xml
cp "$WALK_TREE" /tmp/ui.xml 2>/dev/null || true
# العلامة اللي بتقول «إحنا على شاشة فيها صفوف ورق» هي وجود مربعات تعلّم، مش عنوان. من الأرتيفاكت بتاع
# الرن 51503442834: `101-entity-tree-2.xml` عنوانه «خلّص ورقك» وفيه **٨ checkable** — يعني الصفوف على
# مستوى الكيان مش على مستوى تالت زي ما كنا بنفترض.
has_papers() {
  [ "$(grep -o 'checkable="true"' /tmp/ui.xml 2>/dev/null | wc -l)" -ge 1 ]
}

card_xy() { # card_xy <n> — مركز الكارت رقم <n> من فوق، أو فاضي
  python3 - "/tmp/ui.xml" "${1:-0}" <<'PYCARD'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); idx = int(sys.argv[2])
def b(n):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    return tuple(int(x) for x in m.groups()) if m else None
def sub(n):
    return ''.join((c.get('text') or '') for c in n.iter('node')).strip()
cards = []
for n in root.iter('node'):
    if (n.get('clickable') or '') != 'true':
        continue
    bb = b(n)
    # نص الكارت في الأبناء مش على النود (شجرة الرن 51489443404: ١١ نود clickable كلها text فاضي).
    if not bb or bb[3] - bb[1] < 140 or bb[3] > 2100:
        continue
    if len(sub(n)) < 6:
        continue
    cards.append((bb[1], bb, sub(n)))
cards.sort(key=lambda c: c[0])
if idx >= len(cards):
    sys.exit(1)
bb = cards[idx][1]
print((bb[0] + bb[2]) // 2, (bb[1] + bb[3]) // 2)
PYCARD
}

card_name() { # card_name <n>
  python3 - "/tmp/ui.xml" "${1:-0}" <<'PYNAME'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); idx = int(sys.argv[2])
def b(n):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    return tuple(int(x) for x in m.groups()) if m else None
def sub(n):
    return ''.join((c.get('text') or '') for c in n.iter('node')).strip()
cards = []
for n in root.iter('node'):
    if (n.get('clickable') or '') != 'true':
        continue
    bb = b(n)
    if not bb or bb[3] - bb[1] < 140 or bb[3] > 2100:
        continue
    if len(sub(n)) < 6:
        continue
    cards.append((bb[1], sub(n)))
cards.sort(key=lambda c: c[0])
print(cards[idx][1] if idx < len(cards) else '')
PYNAME
}

rows_proof() { # rows_proof <name> — الأرقام جنب الفريم
  local name=$1 d
  # الـoverride هو الكثافة اللي التخطيط بيتقاس بيها، مش الفيزيائية: `wm density` بيطبع
  # «Physical density: 420» و«Override density: 480»، وأول رقم في المخرَج هو الفيزيائي. الرن
  # 51505253555 قرا 420 وكتب touch_targets_48=0/1 على صف سليم (main، ٢٤ ديسمبر).
  d=$(adb shell wm density 2>/dev/null | grep -i 'override' | tr -dc '0-9' | head -c 3)
  [ -n "$d" ] || d=$(adb shell wm density 2>/dev/null | tr -dc '0-9' | head -c 3)
  [ -n "$d" ] || d=480
  python3 - "/tmp/ui.xml" "$OUT/$name-rows.txt" "$d" <<'PYROW' || true
import re, sys, xml.etree.ElementTree as ET
tree, out, density = sys.argv[1], sys.argv[2], int(sys.argv[3])
root = ET.parse(tree).getroot()
def b(n):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    return tuple(int(x) for x in m.groups()) if m else None
def dp(px):
    return round(px * 160.0 / density, 1)
checks = [n for n in root.iter('node') if (n.get('checkable') or '') == 'true']
# العتبة بالـdp مش بالبكسل: الجهاز بيطلع density=420 مش 480، فـ144px كانت 54.9dp مش 48 — وده اللي خلّى
# touch_targets_48=0/1 على صف سليم في الرن 51505253555.
min_px = 48 * density / 160.0
tall = [n for n in checks if b(n) and (b(n)[3] - b(n)[1]) >= min_px]
hs = [dp(b(n)[3] - b(n)[1]) for n in checks if b(n)]
lines = [f"rows={len(checks)}", f"row_heights_dp={hs}",
         f"touch_targets_48={len(tall)}/{len(checks)}", f"density={density}"]
ok = len(checks) > 0 and len(tall) == len(checks)
lines.append("PROOF " + ("OK" if ok else "FAILED"))
open(out, 'w', encoding='utf-8').write("\n".join(lines) + "\n")
print("\n".join(lines))
PYROW
}

opened=0; entity_name=""; service_name=""
for _e in 0 1 2 3 4 5; do
  xy=$(card_xy "$_e") || break
  entity_name=$(card_name "$_e")
  adb shell input tap $xy >/dev/null 2>&1 || break
  sleep 4; clear_overlays || true
  dump
  cp /tmp/ui.xml "$OUT/101-entity-tree-$_e.xml" 2>/dev/null || true
  if has_papers; then opened=1; break; fi
  xy2=$(card_xy 0) || xy2=""
  if [ -n "$xy2" ]; then
    service_name=$(card_name 0)
    adb shell input tap $xy2 >/dev/null 2>&1 || true
    sleep 4; clear_overlays || true
    dump
    cp /tmp/ui.xml "$OUT/101-service-tree-$_e.xml" 2>/dev/null || true
    if has_papers; then opened=1; break; fi
  fi
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2; clear_overlays || true
done
log "checklist: entity=«$entity_name» service=«$service_name» opened=$opened"
printf 'entity=%s\nservice=%s\n' "$entity_name" "$service_name" > "$OUT/101-checklist-open-ar-context.txt"
if [ "$opened" = 1 ]; then
  probe 101-checklist-open-ar 'الأوراق المطلوبة|جهّزت' 20 'الأوراق' || true
  rows_proof 101-checklist-open-ar
  for _k in 1 2 3; do
    dump
    tapcheckable 0 || log "checklist: مفيش مربع تعلّم رقم $_k"
    sleep 1
  done
  dump
  probe 102-checklist-half-ar 'الأوراق المطلوبة|جهّزت' 15 'الأوراق' || true
  rows_proof 102-checklist-half-ar
else
  log "PROBE FAILED 101/102: مفيش كيان فيه خدمة بعدّاد ورق"
fi
log "done"
}

# ============ ١١) حالات الخدمات (١٩ ديسمبر) ============
# ١٨ خدمة و٥٩ حالة اتوصلوا من الويب. اللقطة بتثبت حاجتين: خدمة كانت من غير حالات بقى عندها
# «اختار حالتك»، وإن اختيار حالة بيكشف أوراقها وخطواتها ورسومها. شهادة الميلاد كانت من غير حالات.
caseflows_phase() {
case_one() { # case_one <lang> <name-prefix> <service-name> <picker-text> <docs-text> <label>
  set_lang dark "$1"
  restart_home
  navtab paper
  sleep 3; clear_overlays || true
  tapscroll "$3" >/dev/null 2>&1 || true
  sleep 3; dump
  tapx "^$3$" >/dev/null 2>&1 || tap "$3" >/dev/null 2>&1 || true
  sleep 4; clear_overlays || true
  probe "$2-picker-$1" "$4" 20 "$3" || true
  tapfirst "^$6" 0 >/dev/null 2>&1 || true
  sleep 4; dump
  probe "$2-reveal-$1" "$5" 20 "$6" || true
}
case_one ar 110-case "شهادة الميلاد المميكنة" 'اختار حالتك' 'الأوراق المطلوبة' 'مولود جديد'
case_one en 112-case "شهادة الميلاد المميكنة" 'Choose your situation' 'Required Documents' 'مولود جديد'
log "done"
}
# ============ ١٢) أسعار النقل من المنشور (١٩ ديسمبر) ============
# اللوحة بقت تقرا الـindex من الموقع بدل الـasset، واللي المستخدم بيشوفه هو سطر التاريخ.
# اللقطة بتحمل السطر، واللوج بيطبع التاريخ اللي على الشاشة عشان يتقارن بالمنشور (19/12/2026).
prices_phase() {
set_lang dark ar
restart_home
navtab transit
sleep 3; clear_overlays || true
# The hub opens on whatever screen was used last: runs 50582877513 and 50584758147 both landed inside the metro
# screen («رجوع» on top, «اختر محطة» under it), which never carries the bus prices panel, so the shot was reported
# missing twice. «مخطط رحلة» is the hub's own title and the metro screen never prints it, so it is the condition.
for _b in 1 2 3 4; do
  dump
  grep -q 'مخطط رحلة' /tmp/ui.xml && break
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 3
done
# The bus price panel is rendered inside the «سوبر جيت» tab (TransitCatalogScreens.kt), not on the hub itself.
dump
grep -q 'أسعار أتوبيسات' /tmp/ui.xml || { tap "سوبر جيت" >/dev/null 2>&1 || true; sleep 5; clear_overlays || true; }
for _i in 1 2 3 4 5 6 7 8 9 10; do
  dump; grep -qE 'أسعار أتوبيسات' /tmp/ui.xml && break
  adb shell input swipe 585 1800 585 700 320 >/dev/null 2>&1 || true
  sleep 2
done
sleep 5; clear_overlays || true
# The panel's title is «أسعار أتوبيسات جو باص وسوبر جيت ليوم … (عينة)»: the old condition expected «ليوم» right
# after «أتوبيسات», which the title never prints, so the shot was reported missing even when the panel was on
# screen (run 50586556415: the tree carried «أسعار الأت…» and the probe still said no). The day line is what the
# shot exists for, so that is what is required.
# The dump is line-based, so a condition cannot span the title's two parts (run 50587360903 printed
# «prices date on screen: 20/12/2026» and still failed). The day line is what this shot exists for, so the
# condition is the day line itself, and «عينة» stays as the second proof that it is the sample panel.
# probe's fourth argument is the SELECTED TAB, not a second text proof: «عينة» was never a tab, so the condition
# could not pass even with the panel on screen (runs 50587360903 and 50588003012 both printed the panel's date and
# still failed). The tab is «سوبر جيت», and the text is the panel title or its day line.
# The panel opens COLLAPSED (run 50591178507's shot is the closed card with its day in the title), and the line this
# shot exists for — the publisher's running state — lives inside it. So the card is tapped open first, and the
# condition is that line itself: a shot of a closed card proves nothing about what the panel says.
tap "أسعار أتوبيسات" >/dev/null 2>&1 || tapfirst 'أسعار أتوبيسات' >/dev/null 2>&1 || true
sleep 3; clear_overlays || true
probe 120-prices-ar 'رحلات النهاردة اللي قامت خلاص|أسعار أتوبيسات.*ليوم [0-9]{2}/[0-9]{2}/[0-9]{4}' 25 || true
dump
log "prices date on screen: $(grep -oE '[0-9]{2}/[0-9]{2}/2026' /tmp/ui.xml | head -1)"
# Memory, measured not guessed (main, 20 Dec): the panel parses one chunk per origin and keeps six, so the number to
# watch is the one after walking several origins, not after the first. Above ~150MB total PSS, or a killed process,
# the LRU drops to 3; below that it stays as it is. Nothing here fails the shot — it reports.
meminfo() { adb shell dumpsys meminfo "$PKG" 2>/dev/null | grep -E "TOTAL PSS|TOTAL RSS|Native Heap|Dalvik Heap" | while read -r l; do log "  mem: $l"; done; }
log "meminfo: prices panel as opened"; meminfo
pick="اختار محطة"
for _n in 1 2 3 4 5 6 7; do
  dump
  tap "$pick" >/dev/null 2>&1 || { log "mem: origin picker not tappable at $_n"; break; }
  sleep 2; dump
  xy=$(python3 scripts/pick-nth.py /tmp/ui.xml "$_n" 300 2>/dev/null || true)
  [ -n "${xy:-}" ] || { log "mem: no row $_n in the picker"; break; }
  set -- $xy; adb shell input tap "$1" "$2"; sleep 3
  dump
  pick=$(python3 - /tmp/ui.xml <<'PYPICK'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
texts = [(n.get('text') or '').strip() for n in root.iter('node')]
for i, t in enumerate(texts):
    if t == 'من' and i + 1 < len(texts) and texts[i + 1]:
        print(texts[i + 1]); break
PYPICK
)
  [ -n "${pick:-}" ] || break
  log "meminfo after origin $_n («$pick»)"; meminfo
done
log "done"
}
# ============ شيت المصادر: بيوقّع؟ (٢٠ ديسمبر) ============
# عيب ميوز رقم ١ ولسه مفتوح: `SourcesSheet` بيتفتح من `ProductSheet`. بنفتح منتج حقيقي، بندوس أيقونة
# المصادر، وبنفحص الكراش بعد الفتح — والحالة الجديدة (`unlisted` و`identity: brand`) بتتجرّب كمان لأن
# الشيت بيقرا حقول من الملف الجديد.
srcsheet_phase() {
set_lang dark ar
pstate_samples
# المنتج بيتفتح بالباركود من الملف المشحون، مش بدوس على أول كارت في القايمة: الدوس على «مقاطعة» كان
# بيقع على شريحة الفلتر فوق القايمة فالفلتر يتغيّر والشيت ما يفتحش، والمنتج اللي بيتفتح ممكن يكون
# `unlisted` مالوش أي مصدر — والأيقونة مش بتترسم أصلاً (SourcesIconButton بترجع على قايمة فاضية).
q=$(query_for pv-decision)
[ -n "${q:-}" ] || hard_fail "123-sources-sheet" "مفيش صف قرار مسجّل في الملف المشحون"
products_sheet 123-product-sheet "$q" 'ده قرار مسجّل' "$(title_for pv-decision)" || log "srcsheet: products_sheet رجع بفشل"
dump
grep -qF "ده قرار مسجّل" /tmp/ui.xml \
  || hard_fail "123-product-sheet" "شيت المنتج مش مفتوح على صف القرار — مش هدوس على المصادر في العميان"
probe 123-product-sheet 'ده قرار مسجّل' 20 || true
crash_check "srcsheet product sheet"
# الأيقونة شايلة الاسم في content-desc — `tap` بيقرا `text` و`content-desc`، `tapx`/`tapfirst` لأ.
tap "المصادر" >/dev/null 2>&1 || hard_fail "123-sources-sheet" "أيقونة المصادر مش في الشجرة — الشيت ما اتفتحش"
sleep 4; dump
crash_check "srcsheet open sources"
grep -qF "مصدر القرار" /tmp/ui.xml || grep -qF "مصدر الحكم" /tmp/ui.xml \
  || hard_fail "123-sources-sheet" "دُسنا على المصادر والشيت مش مفتوح — مفيش سطر مصدر في الشجرة"
grep -qE '[a-z0-9-]+\.(org|com|net|eg|info|gov)' /tmp/ui.xml \
  || hard_fail "123-sources-sheet" "سطر الرابط مش في الشيت — الرابط نفسه مش ظاهر"
probe 123-sources-sheet 'مصدر القرار|مصدر الحكم' 20 || true
# صورتين لنفس الشاشة = دليل واحد بإسمين: بنقارن البكسلات مش البايتات.
sig_a=$(pixel_sig "$OUT/123-product-sheet.png")
sig_b=$(pixel_sig "$OUT/123-sources-sheet.png")
[ -n "$sig_a" ] && [ "$sig_a" = "$sig_b" ] \
  && hard_fail "123-sources-sheet" "الصورة زي صورة الشيت بالبكسل — الشيت مش مفتوح"
log "done"
}

# ============ حالات المنتج الأربع + شيت المصادر على قرار مسجّل (٢٠ ديسمبر) ============
# مراجعة main: الشعار والحالات لازم يتشافوا على الشاشة، مش في التستات بس. العيّنات بتتقرا من **الملف
# المشحون نفسه** (مش أسماء مكتوبة هنا): أول صف `reviewed`، أول `unlisted`، أول `listed` أساسه `decision`،
# وأول `identity: brand`. البحث بالباركود لأن `matchesQuery` بيطابق `gtin` لما الرقم ٦ أرقام أو أكتر،
# فأول نتيجة مضمونة. كل حالة: شرط نص في الشجرة + PNG على القرص (probe بيفشل بالاسم لو الـPNG مش موجود)،
# وبعدها crash_check — والكراش فشل، مش نجاح.
pstate_samples() { # بيملا $samples: اسم اللقطة، الاستعلام، التصنيف، الحكم، الأساس، الاسم — مفصولة بـTAB
samples=$(python3 - <<'PYPS'
import json
rows = json.load(open('app/src/main/assets/data/products.json'))['items']
def first(pred):
    for r in rows:
        if pred(r): return r
    return None
picks = {
    'pv-reviewed': first(lambda r: r['classification'] == 'reviewed' and r.get('verdict') == 'no'
                         and (r.get('gtin') or '').strip()),
    'pv-unlisted': first(lambda r: r['classification'] == 'unlisted' and not (r.get('verdict') or '').strip()
                         and (r.get('gtin') or '').strip()),
    'pv-decision': first(lambda r: r['classification'] == 'listed' and r.get('verdict') == 'yes'
                         and r.get('verdictBasis') == 'decision'
                         and (r.get('gtin') or '').strip()
                         and (r.get('source') or '').startswith('https://')),
}
# سجل العلامة مالوش باركود (المعرّف `name:...`)، فالبحث بالاسم اللاتيني الكامل — بس لازم يكون **فريد**:
# لو الاسم بيطابق أكتر من صف، أول كارت في النتايج ممكن يبقى منتج تاني والسجل ما يتفتحش. بنختار أول سجل
# علامة اسمه اللاتيني بيطابق صف واحد بس، وبالحروف والأرقام والمسافات (من غير & ورموز `input text` بتاكلها).
def hay(r):
    return ((r.get('nameEn') or '') + ' ' + (r.get('brand') or '') + ' ' + (r.get('name') or '')).lower()
H = [hay(r) for r in rows]
def unique_brand():
    for r in rows:
        if r.get('identity') != 'brand': continue
        ne = (r.get('nameEn') or '').strip()
        if not ne or any(c not in 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789 ' for c in ne):
            continue
        toks = [t for t in ne.lower().split() if len(t) >= 3]
        if not toks: continue
        if sum(1 for h in H if all(t in h for t in toks)) == 1:
            return r, ne
    return None, None
brand_row, brand_query = unique_brand()
if brand_row is not None:
    picks['pv-brand'] = brand_row
for name in ('pv-reviewed', 'pv-unlisted', 'pv-decision', 'pv-brand'):
    row = picks.get(name)
    if row is None:
        print('\t'.join([name, 'MISSING', '-', '-', '-', '-']))
        continue
    # استعلام قصير بحروف لاتينية لما الاسم الإنجليزي موجود: كتابة ١٢ رقم في الخانة كانت بتفقد حروف
    # (رن 50617755419: الخانة استلمت «20» بعد تلات محاولات) — والاسم اللاتيني بيدوّر بنفس النتيجة.
    name_en = (row.get('nameEn') or '').strip()
    latin = [w for w in name_en.split() if w and all(c.isalnum() or c in "-'" for c in w)]
    short = ' '.join(latin[:2]) if len(latin) >= 2 and all(c.isascii() for c in ''.join(latin[:2])) else ''
    query = brand_query if name == 'pv-brand' else (short or (row.get('gtin') or '').strip())
    print('\t'.join([name, query, (row.get('name') or '').strip(), row.get('classification') or '-',
                     row.get('verdict') or '-', row.get('verdictBasis') or '-']))
PYPS
)
}
# الاستعلام ممكن يكون جملة (سجل العلامة بيتكتب باسمه اللاتيني الكامل)، فالحقول مفصولة بـTAB مش بمسافة.
query_for() { printf '%s\n' "$samples" | awk -F'\t' -v k="$1" '$1==k && $2!="MISSING"{print $2}'; }
# اسم المنتج زي ما هو في الملف — الكارت في النتايج بيعرض الاسم ده، وده اللي يتدوس عليه بالاسم.
title_for() { printf '%s\n' "$samples" | awk -F'\t' -v k="$1" '$1==k && $2!="MISSING"{print $3}'; }

pstates_phase() {
set_lang dark ar
pstate_samples
log "pstates samples:"; printf '%s\n' "$samples" | while IFS= read -r line; do log "  $(printf '%s' "$line" | tr '\t' ' ')"; done
for state in pv-reviewed pv-unlisted pv-decision pv-brand; do
  q=$(query_for "$state")
  [ -n "${q:-}" ] || hard_fail "$state" "مفيش صف بالحالة دي في الملف المشحون — الحالة نفسها مش موجودة"
  case "$state" in
    pv-reviewed) want='مش في قائمة المقاطعة' ;;
    pv-unlisted) want='المنتج ده مش في قوايم المقاطعة اللي بنتبعها' ;;
    pv-decision) want='ده قرار مسجّل' ;;
    pv-brand)    want='ده سجل على مستوى العلامة' ;;
  esac
  t=$(title_for "$state")
  log "pstates $state: بحث بالباركود $q · العنوان «$t»"
  products_sheet "$state" "$q" "$want" "$t" || log "pstates $state: products_sheet رجع بفشل"
  dump
  grep -qE "$want" /tmp/ui.xml || hard_fail "$state" "الشيت مفتوح من غير الحالة دي: «$want» مش في الشجرة"
  probe "$state" "$want" 20 || true
  crash_check "pstates $state"
  # `unlisted` مالوش أي مصدر في الملف (لا `source` ولا حملة ولا بدائل)، فالأيقونة مش بتترسم أصلاً
  # (`SourcesIconButton` بترجع على قايمة فاضية) — ورقة مصادر فاضية مش حالة، ووجود الأيقونة هنا عيب.
  if [ "$state" = "pv-unlisted" ]; then
    # الحالة التالتة معناها: **مفيش شعار** + سطر واحد قائعي (main، ٢٠ ديسمبر: «سيب سطر واحد بس … والفرق بين
    # الحالتين يبقى الشعار»). سطر «مفيش حكم بمصدر» اتشال لأنه كان بيقول نفس الحاجة ويرجّع الشك.
    # (التحقق من غياب أيقونة المصادر كان غلط: صف `unlisted` بياخد مصادره من باك OFF المدموج، فالأيقونة
    #  موجودة بحق — رن 50614857888 وقف على الحارس الغلط ده.)
    grep -qE '>(مقاطعة|مش في قائمة المقاطعة)<' /tmp/ui.xml \
      && hard_fail "pv-unlisted" "شعار حكم ظاهر على صف من غير حكم"
    grep -qF "المنتج ده مش في قوايم المقاطعة اللي بنتبعها" /tmp/ui.xml \
      || hard_fail "pv-unlisted" "السطر القائعي مش موجود — الحالة التالتة مش واضحة"
    grep -qF "مفيش حكم بمصدر" /tmp/ui.xml \
      && hard_fail "pv-unlisted" "سطر «مفيش حكم بمصدر» رجع — الحالة بقت سطرين"
    log "pv-unlisted: مفيش شعار + سطر واحد «مش في قوايم المقاطعة»"
  fi
done
# شيت المصادر على منتج أساسه «قرار مسجّل»: لازم يبان سطر «مصدر القرار» والرابط اللي تحته.
# بنعيد فتح المنتج نفسه — الشيت اللي فاضل مفتوح دلوقتي هو بتاع الحالة الأخيرة، مش بتاع القرار.
q=$(query_for pv-decision)
[ -n "${q:-}" ] || hard_fail "pv-decision-sources" "مفيش صف قرار مسجّل في الملف المشحون"
products_sheet pv-decision-sources "$q" 'ده قرار مسجّل' || log "pv-decision-sources: products_sheet رجع بفشل"
dump
grep -qF "ده قرار مسجّل" /tmp/ui.xml \
  || hard_fail "pv-decision-sources" "شيت المنتج مش مفتوح على صف القرار — مش هدوس على المصادر في العميان"
tap "المصادر" >/dev/null 2>&1 || hard_fail "pv-decision-sources" "أيقونة المصادر مش في الشجرة"
sleep 4; dump
crash_check "pv-decision-sources"
grep -qF "مصدر القرار" /tmp/ui.xml \
  || hard_fail "pv-decision-sources" "شيت المصادر مش مفتوح، أو الرابط مش مسمّى بأساسه"
grep -qE '[a-z0-9-]+\.(org|com|net|eg|info|gov)' /tmp/ui.xml \
  || hard_fail "pv-decision-sources" "سطر الرابط مش في الشيت — الرابط نفسه مش ظاهر"
probe pv-decision-sources 'مصدر القرار' 20 || true
sig_a=$(pixel_sig "$OUT/pv-decision.png")
sig_b=$(pixel_sig "$OUT/pv-decision-sources.png")
[ -n "$sig_a" ] && [ "$sig_a" = "$sig_b" ] \
  && hard_fail "pv-decision-sources" "الصورة زي صورة الشيت بالبكسل — شيت المصادر مش مفتوح"
log "done"
}

# ============ pstates2: القرار المسجّل + شيت مصادره + سجل العلامة (٢٠ ديسمبر) ============
# `pstates` بقت بتاخد الحالتين الأول (reviewed/unlisted) وبتضرب سقف الـ١٥ دقيقة قبل التالتة. المرحلة دي
# بتاخد التلاتة الباقية بس، بنفس المنتقي ونفس الحراس.
pstates2_phase() {
set_lang dark ar
pstate_samples
q=$(query_for pv-decision); t=$(title_for pv-decision)
[ -n "${q:-}" ] || hard_fail "pv-decision" "مفيش صف قرار مسجّل في الملف المشحون"
log "pstates2 pv-decision: «$q» · العنوان «$t»"
products_sheet pv-decision "$q" 'ده قرار مسجّل' "$t" || log "pstates2: products_sheet رجع بفشل"
dump
grep -qF "ده قرار مسجّل" /tmp/ui.xml || hard_fail "pv-decision" "شيت المنتج مش مفتوح على صف القرار"
probe pv-decision 'ده قرار مسجّل' 20 || true
crash_check "pstates2 pv-decision"
tap "المصادر" >/dev/null 2>&1 || hard_fail "pv-decision-sources" "أيقونة المصادر مش في الشجرة"
sleep 4; dump
crash_check "pv-decision-sources"
grep -qF "مصدر القرار" /tmp/ui.xml || hard_fail "pv-decision-sources" "شيت المصادر مش مفتوح أو الرابط مش مسمّى بأساسه"
grep -qE '[a-z0-9-]+\.(org|com|net|eg|info|gov)' /tmp/ui.xml || hard_fail "pv-decision-sources" "سطر الرابط مش ظاهر"
probe pv-decision-sources 'مصدر القرار' 20 || true
sig_a=$(pixel_sig "$OUT/pv-decision.png"); sig_b=$(pixel_sig "$OUT/pv-decision-sources.png")
[ -n "$sig_a" ] && [ "$sig_a" = "$sig_b" ] && hard_fail "pv-decision-sources" "الصورة زي صورة الشيت بالبكسل"
q=$(query_for pv-brand); t=$(title_for pv-brand)
[ -n "${q:-}" ] || hard_fail "pv-brand" "مفيش سجل علامة في الملف المشحون"
log "pstates2 pv-brand: «$q» · العنوان «$t»"
products_sheet pv-brand "$q" 'ده سجل على مستوى العلامة' "$t" || log "pstates2 pv-brand: products_sheet رجع بفشل"
dump
grep -qF "ده سجل على مستوى العلامة" /tmp/ui.xml || hard_fail "pv-brand" "سطر سجل العلامة مش في الشجرة"
probe pv-brand 'ده سجل على مستوى العلامة' 20 || true
crash_check "pstates2 pv-brand"
log "done"
}

# ============ تاب حسابي: بيفتح ولا لأ؟ (٢٠ ديسمبر) ============
# `HARD FAIL account` في رن 50601015451 وقف `d1b`. الفرق بين «التاب بايظ» و«الحارس غلط» هو نص
# الشاشة: بنضغط «حسابي» بالاسم، ونسجّل نص الشجرة كلها، ولو التاب فتح نلقطه.
navaccount_phase() {
set_lang dark ar
restart_home
sleep 2; clear_overlays || true
dump
log "navaccount: before «$(head -c 200 "$OUT/../launch.txt" 2>/dev/null || true)»"
tap "حسابي" "Account" >/dev/null 2>&1 || log "navaccount: زر حسابي مش موجود في الشجرة"
sleep 4; dump
# The version line is the first child of the screen's body, so the page must be at the top for it to be on screen.
# A saved scroll position (the shell keeps one per tab now) could leave it behind the app bar; scrolling to the top
# removes that as a cause before anyone goes looking for a deeper one (main, 22 Dec).
scroll_top >/dev/null 2>&1 || true
sleep 2; dump
texts > "$OUT/navaccount-tree.txt" 2>/dev/null || true
log "navaccount: version line in tree = $(grep -c 'Rafeeq v' /tmp/ui.xml || true) · tag = $(grep -c 'profile-version' /tmp/ui.xml || true) · bounds = $(python3 - /tmp/ui.xml <<'PYVER'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
for n in root.iter('node'):
    t = (n.get('text') or '') + (n.get('content-desc') or '')
    if 'Rafeeq v' in t:
        print(repr(t[:60]), n.get('bounds')); break
else:
    print('ABSENT')
PYVER
)"
log "navaccount: markers found — sub=$(grep -c 'الاشتراك\|Subscription' /tmp/ui.xml || true) set=$(grep -c 'الإعدادات\|Settings' /tmp/ui.xml || true) about=$(grep -c 'عن التطبيق\|About' /tmp/ui.xml || true)"
log "navaccount: selected=$(tabsel 'حسابي|Account' >/dev/null 2>&1 && echo yes || echo no)"
shot 122-account-tab || true
log "done"
}


# ============ شيت خريطة كراسي جو باص بتلات ثيمات (٢٢ ديسمبر) ============
# main طلب الصورة من التطبيق نفسه على نفس الهاش: الشيت في الفاتح والغامق والأموليد.
# الشيت بيتفتح من كارت رحلة جو باص، ومفيش deep link في المانيفست، فالمسار كله لمس:
# مواصلات → البحث → كتابة اسم المحطة باللاتيني (input text مش بيكتب عربي) → نتيجة → «خريطة المقاعد».
# كل خطوة بتطبع اللي في الشجرة، فأول ما الرن يقف اللوج بيقول عند أي تسمية وقف — مش تخمين.
seat3_phase() {
  local th name
  for th in light dark amoled; do
    case "$th" in
      light)  name=90-seat-light ;;
      dark)   name=91-seat-dark ;;
      amoled) name=92-seat-amoled ;;
    esac
    set_lang "$th" ar
    restart_home
    sleep 2; clear_overlays || true
    navtab transit >/dev/null 2>&1 || hard_fail seat3 "تاب مواصلات مش اتفتح"
    sleep 3; clear_overlays || true
    dump
    log "seat3[$th]: entry tree — $(grep -o 'text="[^"]\{2,24\}"' /tmp/ui.xml | head -8 | tr '\n' ' ')"
    # The chips on this screen are المترو · القطارات · سوبر جيت · النقل العام · مواقف وميكروباص · الترددي BRT ·
    # قطار العاصمة - read from this run's own tree on 22 Dec, after a first attempt guessed «أتوبيس» and found
    # nothing. The bus board is «النقل العام».
    tap 'النقل العام' >/dev/null 2>&1 || hard_fail seat3 "شيب النقل العام مش موجود"
    sleep 4; dump
    log "seat3[$th]: bus board — $(grep -o 'text="[^"]\{2,24\}"' /tmp/ui.xml | head -12 | tr '\n' ' ')"
    # From and to by name from the board's own station list: `input text` cannot carry Arabic, so the picker is
    # tapped rather than typed.
    tap 'هتركب من|اختار مكان|اختار محطة|السفر من' >/dev/null 2>&1 || log "seat3[$th]: خانة «من» مش موجودة"
    sleep 3; dump
    tapfirst 'القاهرة' 700 >/dev/null 2>&1 || log "seat3[$th]: القاهرة مش في القايمة"
    sleep 2
    tap 'هتنزل في|اختار مكان|اختار محطة|الوصول' >/dev/null 2>&1 || true
    sleep 3; dump
    tapfirst 'الإسكندرية' 700 >/dev/null 2>&1 || log "seat3[$th]: الإسكندرية مش في القايمة"
    sleep 2
    tap 'دوّر|ابحث|اعرض الرحلات|شوف الرحلات' >/dev/null 2>&1 || log "seat3[$th]: زرار البحث مش موجود"
    sleep 8; dump
    # A GoBus card, then its seat sheet.
    tapfirst '^جو باص' 900 >/dev/null 2>&1 || tapfirst 'جو باص' 900 >/dev/null 2>&1 || log "seat3[$th]: كارت جو باص مش موجود"
    sleep 3; dump
    tap 'خريطة المقاعد|Seat map' >/dev/null 2>&1 || log "seat3[$th]: زرار خريطة المقاعد مش موجود"
    sleep 5; dump
    texts > "$OUT/$name-tree.txt" 2>/dev/null || true
    log "seat3[$th]: sheet markers — legend=$(grep -c 'متاح\|محجوز' /tmp/ui.xml || true) handoff=$(grep -c 'احجز أونلاين' /tmp/ui.xml || true)"
    probe "$name" 'متاح|محجوز|خريطة المقاعد|احجز أونلاين' 20 || true
    log "seat3[$th]: done"
  done
  log "done"
}

# ============ الصوت: طلب الإذن · «الإذن مرفوض» · نتيجة حقيقية (main، 22 ديسمبر) ============
# ورقة Data safety بتقول إن الصوت بيتعالج على الجهاز بس، ومينفعش تتقال من غير ما المسار يبان
# شغال على جهاز: الحوار اللي بيطلع عند اللمس، والرفض اللي بيتقال، والمحاولة الحقيقية بعد الإذن.
# الرفض بيتعمل بالرجوع (مفتاح ٤) مش بنص زر: نص أزرار النظام بيتغير مع لغة الجهاز.
audio1_phase() {
  set_lang light ar
  restart_home
  sleep 2; clear_overlays || true
  navtab paper >/dev/null 2>&1 || hard_fail audio1 "تاب ورقك مش اتفتح"
  sleep 3; clear_overlays || true
  adb shell pm revoke "$PKG" android.permission.RECORD_AUDIO >/dev/null 2>&1 || true
  dump
  # «بالصوت» في لوحة المصروفات؛ لو مش في الشاشة الأولى ننزل ليه مرة واحدة.
  if ! tap 'بالصوت' >/dev/null 2>&1; then
    adb shell input swipe 585 1900 585 900 300
    sleep 2; dump
  fi
  tap 'بالصوت' >/dev/null 2>&1 || hard_fail audio1 "زر «بالصوت» مش موجود"
  sleep 2; dump
  log "audio1: طلب الإذن — $(grep -o 'text="[^"]\{2,40\}"' /tmp/ui.xml | head -6 | tr '\n' ' ')"
  shot 93-audio-permission
  adb shell input keyevent 4
  sleep 3; dump
  log "audio1: بعد الرفض — $(texts | head -c 300)"
  shot 94-audio-denied
  adb shell pm grant "$PKG" android.permission.RECORD_AUDIO >/dev/null 2>&1 || true
  tap 'بالصوت' >/dev/null 2>&1 || true
  sleep 14; dump
  log "audio1: بعد الإذن — $(texts | head -c 300)"
  shot 95-audio-result
  log "done"
}

# ============ منتقي محطة الهَب: بيطبّق الاختيار ولا لأ؟ (٢٠ ديسمبر) ============
# لفة الذاكرة على الهَب جرّبت ٧ مرات والحقل فضل «اختار محطة». المنتقي اللي d1b أثبته هو
# StationPickerRow في تاب القطارات — ده منتقي تاني خالص (BusPlacePickerRow)، وإثبات واحد مش
# بيثبت التاني. هنا بنفتح منتقي الهَب ونضغط الصف بنصه بالظبط («أبوتشت»)، مش بإحداثيات من الـdump:
# قايمة الهَب بتتفتح جوّه الصفحة مش في ورقة، فتختة إحداثيات من الـdump بتضرب الـscrim أو الصف الغلط.
hub_field() {
  python3 - /tmp/ui.xml <<'PYHUB'
import sys, xml.etree.ElementTree as ET
try: root = ET.parse(sys.argv[1]).getroot()
except Exception: raise SystemExit(0)
texts = [(n.get('text') or '').strip() for n in root.iter('node')]
for i, t in enumerate(texts):
    if t == 'من' and i + 1 < len(texts) and texts[i + 1]:
        print(texts[i + 1]); break
PYHUB
}
# أول صف قابل للضغط تحت الحقل: القايمة بتتفتح جوّه الصفحة، فالصفوف بتتنقل لتحت الحقل مباشرة.
hub_first_row() {
  python3 - /tmp/ui.xml <<'PYROW'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
best = None
for n in root.iter('node'):
    if (n.get('clickable') or '') != 'true':
        continue
    t = (n.get('text') or '').strip()
    if not t:
        continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m:
        continue
    x1, y1, x2, y2 = map(int, m.groups())
    if y1 < 900:
        continue
    if best is None or y1 < best[1]:
        best = (x1 + x2) // 2, y1 + (y2 - y1) // 2, t
if best:
    print(best[0], best[1], best[2].split(chr(10))[0][:40])
PYROW
}
pickhub_phase() {
set_lang dark ar
restart_home
navtab transit
sleep 3
# فورم الباص (اللي فيه «الشركة» و«بدّل المحطتين») هو اللي لفة الذاكرة بتشتغل عليه، مش تاب المترو
# اللي كان بيفتح افتراضيًا — التختة كانت بتقع على حقول المترو والقايمة ما كانتش بتفتح أصلًا.
chip_tap '^سوبر جيت$' >/dev/null 2>&1 || tap 'سوبر جيت' >/dev/null 2>&1 || log "pickhub: شيب سوبر جيت مافتحش"
sleep 4; clear_overlays || true
dump
log "pickhub: field before «$(hub_field)»"
# ضغطة واحدة، وبعدها فحص: `||` هنا كان ممكن يدوس مرتين (الحقل بيبدّل expanded) فيفتح ويقفل في نفس اللحظة.
tap "اختار محطة" >/dev/null 2>&1 || log "pickhub: الحقل مش موجود"
sleep 4; dump
if ! grep -q 'اكتب اسم المحطة' /tmp/ui.xml 2>/dev/null; then
  log "pickhub: القايمة مقفولة بعد أول ضغطة — ضغطة تانية"
  tap "اختار محطة" >/dev/null 2>&1 || true
  sleep 4
fi
dump
# القايمة بتتفتح بأنيميشن: الرن 96709a57 صوّرها مفتوحة، والرن اللي بعده قرا الشجرة قبل ما ترسم
# فلقى صفر صفوف. بنستنى وندوّر تاني قبل ما نحكم إنها ما اتفتحتش.
if [ -z "$(hub_first_row)" ]; then sleep 4; dump; fi
log "pickhub: first clickable row under the field: $(hub_first_row)"
log "pickhub: rows visible in the tree: $(grep -c 'محطة' /tmp/ui.xml || true) nodes mention محطة"
shot 121-hub-picker-open || true
# الصف بالنص، مش بالإحداثيات: الصفوف في القايمة المفتوحة جوّه الصفحة، والـdump ساعات بيتاخد
# والقايمة لسه بتتفتح. «الإسكندرية» أول محافظة في القايمة، وبنقيس عليها الحقل بعدها.
tapfirst '^الإسكندرية$' >/dev/null 2>&1 || tap 'الإسكندرية' >/dev/null 2>&1 || log "pickhub: صف الإسكندرية مش موجود"
sleep 4; dump
log "pickhub: field after «$(hub_field)»"
shot 121-hub-picker-picked || true
log "done"
}
# ============ ١٣) مواقف الجمهورية (١٩ ديسمبر) ============
# ٣٣٨ موقف من GTFS المنشور. اللقطة بتفتح قايمة المواقف وتدوس أول موقف، فاللي بيتشوف هو الكارت
# نفسه: الاسم والمدينة والخطوط والمصدر.
terminals_phase() {
set_lang dark ar
restart_home
navtab transit
sleep 3; clear_overlays || true
for _i in 1 2 3 4 5 6 7 8; do
  dump; grep -qF 'المواقف' /tmp/ui.xml && break
  adb shell input swipe 585 1800 585 700 320 >/dev/null 2>&1 || true
  sleep 2
done
tap "المواقف" >/dev/null 2>&1 || true
sleep 4; clear_overlays || true
probe 130-terminals-ar 'المواقف والميكروباصات|كل موقف والخطوط' 20 'المواقف' || true
tapfirst '^[\u0600-\u06FF][^|]{3,}$' 700 >/dev/null 2>&1 || true
sleep 3; dump
probe 131-terminal-card-ar 'المصدر|الخطوط|موقف' 15 'الإسكندرية|القاهرة|الجيزة' || true
log "done"
}
# ============ ١٤) صفحة الورقة (١٩ ديسمبر) ============
# الورقة بقى ليها صفحة: «تطلعها منين / إزاي تطلعها / بكام» بنفس ترتيب الويب. اللقطة بتوصلها من
# قائمة الأوراق: خدمة «تصديق المستندات من الخارجية» (٧ أوراق)، وبعدين أول صف ورقة بيفتح صفحتها.
# main, 23 Dec 20:09: the two id-card cases Ahmed named, photographed on whatever head is installed, so the same
# phase on two shas is the before/after pair. The service page is reached through the papers directory, the case
# chip is tapped first (the papers and the notice differ per case), and each shot proves its own text before it is
# written - a case that opens on nothing leaves no file and says so.
idcard_phase() {
set_lang dark ar
restart_home
navtab paper
sleep 3; clear_overlays || true
# NOT «قائمة الأوراق» first: that opens the papers list, where the entries are papers, not services - which is why
# three runs found no «بطاقة الرقم القومي». The papers tab shows the services directory at its top level, and
# svcpage_phase reaches a service page from exactly here.
sleep 2; clear_overlays || true
# Two runs missed this card: 51403700922 tapped a card whose body mentions the ID card, and 51410480856's exact-node
# tap found nothing because the title is a child of the card, not the clickable node. This walks the list, taps the
# title node itself, and accepts the page only when its own case chips are on screen - otherwise it goes back and
# keeps scrolling. No shot is written on a page that is not the card.
opened=""
for _ in 1 2 3 4 5 6 7 8; do
  dump
  if grep -q "أقل من 15" /tmp/ui.xml; then opened=yes; break; fi
  if tapfirst '^بطاقة الرقم القومي$' 100 >/dev/null 2>&1; then
    sleep 3; dump
    if grep -q "أقل من 15" /tmp/ui.xml; then opened=yes; break; fi
    adb shell input keyevent 4 >/dev/null 2>&1 || true
    sleep 2
  fi
  adb shell input swipe 585 1700 585 900 350 >/dev/null 2>&1 || true
  sleep 2
done
if [ -z "$opened" ]; then
  # Three runs died here without saying what was on screen, which made the next attempt a guess. The tree goes to the
  # artifact now: every text the directory actually holds, in order.
  dump
  { echo "--- what the directory showed ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text="//;s/"$//' | grep -v '^$' | head -80; } > "$OUT/idcard-tree.txt" 2>&1 || true
  echo "::error::idcard: the national-ID card did not open after 8 attempts — see idcard-tree.txt"
  return 0
fi
clear_overlays || true
probe 190-idcard-under15 'شهادة الميلاد|أقل من 15|مفيش بطاقة' 40 'مش موجود' || true
tapfirst '15 سنة وأكتر' 200 >/dev/null 2>&1 || true
sleep 3; dump
probe 191-idcard-15plus 'استمارة الحصول على بطاقة الرقم القومي|إثبات الشخصية|بطاقة ضامن' 40 'مش موجود' || true
adb shell input swipe 585 1700 585 900 350 >/dev/null 2>&1 || true
sleep 2
probe 192-idcard-15plus-papers 'الأوراق المطلوبة|استمارة|ضامن' 40 'مش موجود' || true
}
papers_phase() {
set_lang dark ar
restart_home
navtab paper
sleep 3; clear_overlays || true
tapscroll "قائمة الأوراق" >/dev/null 2>&1 || true
sleep 4; clear_overlays || true
# المسار الصح (هيكل 19 ديسمبر): «قائمة الأوراق» → خدمة → «اختار حالتك» → صف ورقة.
# اختيار الحالة جزء من التصميم: الورق بيختلف حسب الحالة، والمستخدم بيدوسها الأول.
# وخانة البحث بتاخد ASCII بس (input text مش بيكتب عربي) — فمفيش بحث عربي في المسار.
tapscroll "تصريح السفر" >/dev/null 2>&1 || tapfirst '^(استخراج|تجديد|تصريح)' 400 >/dev/null 2>&1 || true
sleep 3; dump
tap "موظف أو عامل" >/dev/null 2>&1 || tap "طالب" >/dev/null 2>&1 || true
sleep 3; dump
xy=$(python3 - /tmp/ui.xml <<'PY2'
import sys, xml.etree.ElementTree as ET
try:
    r = ET.parse(sys.argv[1]).getroot()
except Exception:
    raise SystemExit(1)
seen = False
for n in r.iter('node'):
    t = (n.get('text') or '').strip()
    if t == 'الأوراق المطلوبة':
        seen = True
        continue
    if seen and n.get('clickable') == 'true' and len(t) > 3 and n.get('bounds'):
        b = n.get('bounds')
        x1, y1 = b.split('][')[0].strip('[').split(',')
        x2, y2 = b.split('][')[1].strip(']').split(',')
        print(int((int(x1) + int(x2)) / 2), int((int(y1) + int(y2)) / 2))
        break
PY2
) || true
if [ -n "${xy:-}" ]; then set -- $xy; adb shell input tap "$1" "$2" >/dev/null 2>&1 || true; fi
sleep 3; dump
# أول صف ورقة في القائمة بيفتح صفحة الورقة نفسها
# الكارت بيتفتح ويوري «الأوراق المطلوبة»، وبعدين صف ورقة بيفتح صفحتها (هيكل 19 ديسمبر).
tap "بطاقة الرقم القومي أو جواز السفر" >/dev/null 2>&1 || tapfirst '^[\u0600-\u06FF][^|]{6,}$' 620 >/dev/null 2>&1 || true
sleep 3; clear_overlays || true
probe 140-paper-where-ar 'تطلعها منين|الشروط|تعمل إيه' 30 'إزاي تطلعها|بكام|مفيش عندنا مصدر' || true
adb shell input swipe 585 1700 585 800 350 >/dev/null 2>&1 || true
sleep 2
probe 141-paper-fee-ar 'بكام|مفيش رسم منشور|الشروط|تعمل إيه' 30 'مش منشور|ج.م' || true
# نفس الصفحة بالإنجليزي: العنوانات من القاموس (Where it comes from / How it is issued / How much)
set_lang light en
restart_home
navtab paper
sleep 3; clear_overlays || true
tapscroll "قائمة الأوراق" >/dev/null 2>&1 || true
sleep 4; clear_overlays || true
for _j in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16; do
  dump
  grep -qF 'تصديق المستندات' /tmp/ui.xml && break
  adb shell input swipe 585 1700 585 950 350 >/dev/null 2>&1 || true
  sleep 1
done
tap "تصديق المستندات من الخارجية" >/dev/null 2>&1 || true
sleep 3; dump
tapfirst '^[\u0600-\u06FF][^|]{4,}$' 620 >/dev/null 2>&1 || true
sleep 3; clear_overlays || true
probe 142-paper-where-en 'Where it comes from' 30 'How it is issued|How much' || true
log "done"
}
avatar_phase() {
  set_lang light ar
  restart_home
  navtab account
  sleep 4; clear_overlays || true; dump; keep 150-account-tab-ar
  shot 150-account-tab-ar
  # رأس البروفايل في تاب حسابي بيفتح شاشة الملف الشخصي (قرار الوالد: الأفاتار من التطبيق مش Paparazzi)
  tap "الملف الشخصي" >/dev/null 2>&1 || tap "تعديل الملف الشخصي" >/dev/null 2>&1 || tap "تعديل البروفايل" >/dev/null 2>&1 || true
  sleep 3; clear_overlays || true; dump; keep 151-profile-ar
  shot 151-profile-ar
  tap "الصورة الشخصية" >/dev/null 2>&1 || tap "الأفاتار" >/dev/null 2>&1 || tap "تغيير الصورة" >/dev/null 2>&1 || true
  sleep 3; clear_overlays || true; dump; keep 152-avatar-ar
  shot 152-avatar-ar
  log "done"
}
proof_phase() {
  # أربع لقطات كان أحمد طلبها: قائمة الأوراق بحالة «جهّزت ٥ من ٧» + الإنجليزي، وقارئ المصحف بالتفسير.
  # كل خطوة محروسة: لو مسار وقع، اللقطة اللي بعده بتتحاول، واللي ما اتاخدش بيتقال صريح في التقرير.
  set_lang light ar
  restart_home
  navtab paper
  sleep 3; clear_overlays || true
  for _i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20; do
    dump
    grep -qF 'البطاقة الضريبية' /tmp/ui.xml && break
    adb shell input swipe 585 1700 585 950 350 >/dev/null 2>&1 || true
    sleep 1
  done
  tap "استخراج البطاقة الضريبية" >/dev/null 2>&1 || tapfirst '^استخراج البطاقة' 500 >/dev/null 2>&1 || true
  sleep 3; dump
  for _k in 1 2 3 4 5; do
    tapcheckable 0 || log "proof: مفيش مربع تعلّم رقم $_k"
    sleep 1
  done
  sleep 2; dump; keep 101-checklist-half-ar; shot 101-checklist-half-ar
  # الإنجليزي: نفس الشاشة بعد تبديل اللغة
  set_lang light en
  restart_home
  navtab paper
  sleep 4; clear_overlays || true; dump; keep 103-checklist-en; shot 103-checklist-en
  # قارئ المصحف: صفحة مفتوحة، وبعدها التفسير
  set_lang light ar
  restart_home
  navtab prayer
  sleep 3; dump
  # The reader's own text proves the reader opened: «المصحف» is also the name of a chip on the prayer screen,
  # and run 50562512942 filed that chip's screen as 160-mushaf-page-ar. A frame is kept only when the page
  # number or the ayah strip is on it.
  tap "المصحف" >/dev/null 2>&1 || tapx "المصحف" >/dev/null 2>&1 || true
  # «المصحف» is a sub-tab: it shows the page tiles, and the reader opens from a tile. Run 50565455376 stopped on
  # the worship home because the chip alone opens nothing.
  if ! probe 160-mushaf-page-ar 'صفحة [0-9٠-٩]+ من المصحف|آيات الصفحة' 20; then
    tapfirst 'صفحة|الفاتحة|افتح المصحف' 900 >/dev/null 2>&1 || true
    probe 160-mushaf-page-ar 'صفحة [0-9٠-٩]+ من المصحف|آيات الصفحة' 30 || log "PROBE FAILED 160: قارئ المصحف مافتحش"
  fi
  tap "آيات الصفحة" >/dev/null 2>&1 || tap "التفسير" >/dev/null 2>&1 || tapfirst 'تفسير' 300 >/dev/null 2>&1 || true
  probe 161-mushaf-tafsir-ar 'تفسير آيات صفحة|تفسير' 20 || log "PROBE FAILED 161: ورقة التفسير مافتحتش"
  log "proof done"
}
proof2_phase() {
  # قارئ المصحف: الرن اللي فات وقف على تولتيب أول فتح «المصحف بيتحمّل أول مرة…». بنقفل التولتيب الأول،
  # وبعدين نفتح المصحف ونستنى التحميل، وبعدها ورقة التفسير.
  set_lang light ar
  restart_home
  navtab prayer
  sleep 3; dump
  tap "فهمت" >/dev/null 2>&1 || tap "GOT IT" >/dev/null 2>&1 || true
  sleep 2; dump
  tap "المصحف" >/dev/null 2>&1 || tapx "المصحف" >/dev/null 2>&1 || true
  if ! probe 160-mushaf-page-ar 'صفحة [0-9٠-٩]+ من المصحف|آيات الصفحة' 20; then
    tapfirst 'صفحة|الفاتحة|افتح المصحف' 900 >/dev/null 2>&1 || true
    probe 160-mushaf-page-ar 'صفحة [0-9٠-٩]+ من المصحف|آيات الصفحة' 30 || log "PROBE FAILED 160: قارئ المصحف مافتحش"
  fi
  tap "آيات الصفحة" >/dev/null 2>&1 || tap "التفسير" >/dev/null 2>&1 || tapfirst 'تفسير' 300 >/dev/null 2>&1 || true
  probe 161-mushaf-tafsir-ar 'تفسير آيات صفحة|تفسير' 25 || log "PROBE FAILED 161: ورقة التفسير مافتحتش"
  log "proof2 done"
}
proof3_phase() {
  # «جهّزت ٥ من ٧»: خمس ضغطات على خمس بنود مختلفة. المربعات تحت الشاشة، فبعد كل علامة بنسحب شوية
  # عشان البند اللي بعده يبان، وبعدين بندوس أول مربع مش متعلّم.
  set_lang light ar
  restart_home
  navtab paper
  sleep 3; clear_overlays || true
  for _i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20; do
    dump
    grep -qF 'البطاقة الضريبية' /tmp/ui.xml && break
    adb shell input swipe 585 1700 585 950 350 >/dev/null 2>&1 || true
    sleep 1
  done
  tap "استخراج البطاقة الضريبية" >/dev/null 2>&1 || tapfirst '^استخراج البطاقة' 500 >/dev/null 2>&1 || true
  sleep 4; dump
  # ننزل لحد أول مربع تعلّم
  for _s in 1 2 3 4 5 6; do
    dump
    python3 - /tmp/ui.xml <<'PYCHK' && break
import sys, xml.etree.ElementTree as ET
r = ET.parse(sys.argv[1]).getroot()
sys.exit(0 if any((n.get('checkable') or '') == 'true' for n in r.iter('node')) else 1)
PYCHK
    adb shell input swipe 585 1600 585 1100 300 >/dev/null 2>&1 || true
    sleep 1
  done
  for _k in 1 2 3 4 5; do
    dump
    tapcheckable 0 || log "proof3: مفيش مربع مش متعلّم في الخطوة $_k"
    sleep 1
    # نسحب سطرين لتحت عشان البند اللي بعده يدخل الشاشة
    adb shell input swipe 585 1600 585 1250 300 >/dev/null 2>&1 || true
    sleep 1
  done
  sleep 2; dump; keep 101-checklist-half-ar; shot 101-checklist-half-ar
  log "proof3 done"
}
proof4_phase() {
  # (أ) ورقة التفسير: أوفرلاي النظام «Viewing full screen» لازم يتقفل الأول، وإلا اللمسة بتضيع عليه.
  set_lang light ar
  restart_home
  navtab prayer
  sleep 3; dump
  tap "فهمت" >/dev/null 2>&1 || true
  tap "المصحف" >/dev/null 2>&1 || tapx "المصحف" >/dev/null 2>&1 || true
  sleep 12; dump
  tap "GOT IT" >/dev/null 2>&1 || tap "Got it" >/dev/null 2>&1 || tap "حسناً" >/dev/null 2>&1 || true
  sleep 2; dump
  tap "تفسير" >/dev/null 2>&1 || tapfirst 'تفسير' 1200 >/dev/null 2>&1 || true
  sleep 4; dump; keep 161-mushaf-tafsir-ar; shot 161-mushaf-tafsir-ar
  # (ب) شاشة تسجيل الدخول: مش بنسجّل دخول، بنصوّر الطريق اللي التطبيق بيعرضه.
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1 || true
  sleep 2
  navtab account
  sleep 4; clear_overlays || true; dump
  tap "المتابعة بجوجل" >/dev/null 2>&1 || tap "سجّل دخولك" >/dev/null 2>&1 || true
  sleep 5; dump; keep 150-signin-flow-ar; shot 150-signin-flow-ar
  log "proof4 done"
}
before1_phase() {
  # لقطات «قبل» لأولويات ميوز ١ و٢، على 8374c209، قبل أي إصلاح.
  set_lang light ar
  restart_home
  sleep 3; clear_overlays || true; dump; keep 200-home-first-ar; shot 200-home-first-ar
  # قطار ٢٠٠٨: خانة البحث بتاخد أرقام، فبنكتبه وبنصوّر النتيجة زي ما هي (شيب المقاعد أو غيابه).
  navtab transit
  sleep 3; dump
  tap "قطارات" >/dev/null 2>&1 || tapfirst 'قطار' 300 >/dev/null 2>&1 || true
  sleep 3; dump
  type_text "2008" 1 || log "before1: البحث مشدّش 2008"
  sleep 5; dump; keep 201-train-2008-ar; shot 201-train-2008-ar
  # ورقة المصادر: من كارت منتج
  restart_home
  sleep 2
  tap "المنتجات" >/dev/null 2>&1 || tapfirst 'المنتجات' 400 >/dev/null 2>&1 || true
  sleep 4; clear_overlays || true; dump
  tapfirst '^[\u0600-\u06FF][^|]{4,}$' 500 >/dev/null 2>&1 || true
  sleep 4; dump; keep 202-product-sheet-ar; shot 202-product-sheet-ar
  tap "المصادر" >/dev/null 2>&1 || tapfirst 'مصادر' 300 >/dev/null 2>&1 || true
  sleep 3; dump; keep 203-sources-sheet-ar; shot 203-sources-sheet-ar
  log "before1 done"
}
t32_phase() {
  # The terminals merge (patches f4a620c9/f60a2bb9, main 20 Dec): «ألف مسكن» had 0 lines and now carries 22 from
  # four endpoints. The card is the proof.
  #
  # Run 50576232237 filed the trip planner instead: the chip tap did not open the stands list, and the probe
  # matched «الألف مسكن» inside a community tip on that screen. The step now waits for the stands screen itself
  # (its own search placeholder) before it looks for the name, and the probe requires that screen, so a frame of
  # some other page cannot pass again.
  set_lang light ar
  restart_home
  transit_home || { log "t32: تاب المواصلات مافتحش"; return 0; }
  chip_tap 'مواقف وميكروباص|stands' || log "t32: شيب المواقف مافتحش"
  local i=0
  while [ "$i" -lt 8 ]; do
    dump
    grep -q 'ابحث باسم الموقف أو الوجهة' /tmp/ui.xml && { log "t32: شاشة المواقف مفتوحة"; break; }
    sleep 3; i=$((i+1))
  done
  dump
  if ! grep -q 'ابحث باسم الموقف أو الوجهة' /tmp/ui.xml; then
    log "t32: شاشة المواقف مافتحتش — الشاشة: $(grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text="//;s/"$//' | tr '\n' '|' | cut -c1-200)"
    return 0
  fi
  tapscroll "ألف مسكن" "ألف مسكن" >/dev/null 2>&1 || true
  sleep 3; dump
  tap "ألف مسكن" >/dev/null 2>&1 || true; sleep 4; dump
  log "t32 screen: $(grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text="//;s/"$//' | tr '\n' '|' | cut -c1-400)"
  probe t-alf-maskan 'ابحث باسم الموقف أو الوجهة.*ألف مسكن|ألف مسكن' 15 || log "PROBE FAILED t-alf-maskan: الكارت مبانش"
  log "t32 done"
}

x36_phase() {
  # Item 36 (main, 20 Dec): the empty card with an icon was in no shot, so it was not proven. The products
  # directory with a query nothing matches is that card.
  #
  # Two hand-rolled attempts failed the same way (runs 50572761987 and 50574733861): the dump came back with no
  # text at all, so the step was never on the directory. products_sheet already owns that navigation — restart,
  # open the directory, wait, retry, type, verify the field — and it is what the working sheet shots use, so
  # this phase borrows it instead of writing a third copy of the walk. Its own probe (the sheet text) is
  # expected to fail on an empty result set; the frame is taken by the probe below.
  set_lang light ar
  products_sheet 36-empty-card-ar "zzzq" 'مفيش'
  sleep 3; dump
  log "x36 screen: $(grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text="//;s/"$//' | tr '\n' '|' | cut -c1-300)"
  probe 36-empty-card-ar 'مفيش منتج مطابق|مفيش نتايج|مفيش نتائج|No matching product found|مفيش منتج' 20 || log "PROBE FAILED 36-empty-card-ar: الكارت الفاضي مبانش"
  log "x36 done"
}

e2_phase() {
  # The sheet's end: the review's open question is whether the last line of «Your consumer rights» / «حقوقك
  # كمستهلك» is reachable at all, and the only proof is a frame taken after the sheet is scrolled to its end
  # (main, 20 Dec). The probe needs the last bullet, which is not on screen until the scroll reaches it.
  set_lang light ar
  products_sheet 96-sheet-ar "coca" 'مقاطعة'
  local _s=0
  while [ "$_s" -lt 5 ]; do
    adb shell input swipe 585 1650 585 650 300 >/dev/null 2>&1; sleep 2
    _s=$((_s+1))
  done
  probe 96-sheet-ar-end 'جهاز حماية المستهلك|الخط الساخن' 12 || log "PROBE FAILED 96-sheet-ar-end: آخر الشيت مش بيوصل"
  log "e2 done"
}

metro_phase() {
  # (main، ٢٧ ديسمبر ٩:٤١) نفس السبب: الفريم من الـrelease الموقّع.
  install_release_apk
  # The metro schematic, moved here from screens.sh (main, 20 Dec): screens.sh is never run by the workflow, so
  # every step it alone carried - 43-metro-schematic among them - could not be captured at all. The chips are
  # «المترو» (the sub-route chip), «خريطة المترو», then «رسم تخطيطي» inside the panel.
  set_lang light ar
  restart_home
  transit_home || { log "PROBE FAILED 43-metro-schematic: تاب المواصلات مافتحش"; return 0; }
  if chip_tap 'المترو|Metro'; then
    sleep 3
    # The panel chips («احسب تكلفة مشوارك · باقات المترو · مسار الخطوط · خريطة المترو») sit below the first
    # fold, so the map chip is looked for after a scroll, three times, before calling it missing
    # (run 50567769887 found «المترو» and then reported «خريطة المترو» absent without scrolling).
    local _m=0
    until chip_tap 'خريطة المترو|Metro map'; do
      _m=$((_m+1))
      [ "$_m" -lt 3 ] || break
      adb shell input swipe 585 1500 585 1000 300 >/dev/null 2>&1; sleep 2
    done
    if [ "$_m" -lt 3 ]; then
      # اللوحة بتفتح على «رسم تخطيطي» افتراضياً (MetroTab.kt: mapView = "schematic")، وصف الشرايح بتاعها
      # تحت y=2150 اللي chip_tap بيرفض يبص تحته — فاشتراط ضغطة على الشيب كان بيمنع اللقطة أصلاً (رن
      # 50568770466: «خريطة المترو» اتلقت، وبعدها «رسم تخطيطي» اتقال عليها غايبة). بنمرّر اللوحة لجوه
      # وبنسأل عن محتوى الرسم نفسه.
      sleep 4
      adb shell input swipe 585 1600 585 900 300 >/dev/null 2>&1; sleep 2
      dump
      log "metro panel: $(grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text="//;s/"$//' | tr '\n' '|' | cut -c1-420)"
      probe 43-metro-schematic 'رسم تخطيطي|Schematic|محطة تبادلية|الصورة' 15 || log "PROBE FAILED 43-metro-schematic: اللوحة مافتحتش"
      adb shell input swipe 585 1500 585 800 300 >/dev/null 2>&1; sleep 2
      probe 43b-metro-schematic-scrolled 'رسم تخطيطي|Schematic|محطة تبادلية|الصورة|خط ' 10 || log "PROBE FAILED 43b: السكرول مافتحش"
    else
      log "PROBE FAILED 43-metro-schematic: مفيش شيب «خريطة المترو»"
    fi
  else
    log "PROBE FAILED 43-metro-schematic: مفيش شيب «المترو»"
  fi
  log "metro done"
}

design_phase() {
# ============ شاشات القطارات بالتصميم المقفول (٢١ ديسمبر) ============
# الشاشة بقت شاشة مستقلة (main، ٤:٢١): شريطها ٥٢dp وعنوانها «القطارات»، والرجوع بيرجع لشبكة الأقسام.
# الأربع لقطات هي الأربع شاشات اللي أحمد قفل تصميمها: النتائج، تايم لاين المحطات، شيت المحطة، شيت الفلترة.
# التوقيت (main، ٤:٢٥): الشاشة بتترسم متأخر — ٤٥ ثانية بعد الدخول على التاب، و٢٠ ثانية بعد كل ضغطة تنقّل.
# ومفيش خطوة لقطات جوه شرط ضغط: الضغطة اللي بتفشل بتتكتب في اللوج، والبروب بيتنفّذ بعدها بمهلته الكاملة،
# عشان فشل ضغطة ما يبقاش فشل لقطة من غير سبب مكتوب.
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 14
clear_overlays || true
navtab transit >/dev/null 2>&1 || hard_fail "transit" "تاب مواصلات مش اتفتح"
clear_overlays || true
sleep 45
dump
tap "القطارات" || log "design: مفيش شيب «القطارات» — الشاشة مش مفتوحة"
# The search card before the board is asked for (24 Dec): items 7 and 8 are measured on this screen - the station
# label and the field under it - and no phase captured it, so the audit's numbers could only be re-checked against
# a build that no longer exists. Taken here, with its tree, before «اعرض القطارات» leaves the screen.
sleep 2; clear_overlays || true
dump; shot 69-trains-search; keep 69-trains-search
sleep 20
dump
log "design trains top: $(texts | cut -c1-260)"
tap "اعرض القطارات" "اعرض" || log "design: مفيش زرار «اعرض القطارات»"
sleep 20
probe 70-trains-design-results 'قطار [0-9]|مفيش قطار|في الجدول بس|مفيش رحلات' 60 || log "PROBE FAILED 70-trains-design-results: النتائج ماجاتش في المهلة"
fabcheck 70-trains-design-results || true
tap "عرض المحطات" || log "design: مفيش «عرض المحطات» على الكارت"
sleep 15
probe 71-trains-design-stops 'توقف|قيام|المواعيد من جدول' 60 || log "PROBE FAILED 71-trains-design-stops: تايم لاين المحطات مافتحش"
# الرجوع بسهم الشريط نفسه: زر الرجوع النظامي بيقفل التطبيق من هنا (الشاشة مش مسار في الـnav)
tap "رجوع" >/dev/null 2>&1 || true
sleep 6
dump
tap "القاهرة" || log "design: مفيش «القاهرة» في كارت المسار"
sleep 8
probe 72-trains-design-station 'محطة القيام|أبوتشت' 40 || log "PROBE FAILED 72-trains-design-station: شيت المحطة مافتحش"
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 5
dump
tap "فلترة" || log "design: مفيش شيب «فلترة»"
sleep 8
probe 73-trains-design-filter 'اعرض الرحلات|المتاح بس' 40 || log "PROBE FAILED 73-trains-design-filter: شيت الفلترة مافتحش"
# 74: يوم لسه بيتباع — كارت فيه سعر ومقاعد (مش «في الجدول بس»)
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 5
dump
tap "بكرة" || log "design: مفيش شيب «بكرة»"
sleep 25
probe 74-trains-design-sale 'ج\.م|مقعد متاح|في الجدول بس|مفيش قطار' 60 || log "PROBE FAILED 74-trains-design-sale: مفيش كارت بسعر"
# 75: نفس الشاشة في الوضع الفاتح
set_lang light ar
sleep 8
clear_overlays || true
navtab transit >/dev/null 2>&1 || log "design: تاب مواصلات مش اتفتح (فاتح)"
clear_overlays || true
sleep 45
dump
tap "القطارات" || log "design: مفيش شيب «القطارات» (فاتح)"
sleep 20
dump
tap "اعرض القطارات" "اعرض" || log "design: مفيش «اعرض القطارات» (فاتح)"
sleep 20
probe 75-trains-design-light 'قطار [0-9]|مفيش قطار|في الجدول بس' 60 || log "PROBE FAILED 75-trains-design-light: شاشة القطارات الفاتحة ماجاتش"
set_lang dark ar
log "design done"
}

mushafaudio_phase() {
# ============ التلاوة المسموعة (mp3quran v4) — ٢١ ديسمبر ============
# التلات لقطات: كارت القارئ في إعدادات المصحف، التحميل وهو شغال، والحالة بعد التحميل (زر المسح).
# القارئ مختار مسبقًا في تفضيلات الجهاز (rfq_mp3quran_recitation) عشان زر التحميل يبقى مفعّل من غير
# ما نضغط قائمة منسدلة — واللقطة بتقول القارئ اللي اتختار. السورة = سورة صفحة ١ (الفاتحة، أصغر ملف).
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string><string name="theme">dark</string><string name="rafeeq_last_mushaf_page">1</string><string name="rfq_mp3quran_recitation">mahmoud-husary/r1</string></map>' > /tmp/rafeeq_local.xml
adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
adb shell run-as "$PKG" mkdir -p shared_prefs >/dev/null 2>&1 || true
adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 14
clear_overlays || true
navtab prayer >/dev/null 2>&1 || log "mushafaudio: تاب صلاتك مش اتفتح"
clear_overlays || true
sleep 6; dump
tap "المصحف" >/dev/null 2>&1 || true; sleep 8; dump
probe 76-mushaf-audio-card 'إعدادات والتحميل' 40 || log "PROBE FAILED 76: شاشة المصحف مافتحتش"
tap "إعدادات والتحميل" >/dev/null 2>&1 || log "mushafaudio: مفيش «إعدادات والتحميل»"
# قائمة القراء بتيجي من الشبكة (mp3quran) — بنستنى ظهور اسم قارئ في الشجرة قبل اللقطة.
probe 76-mushaf-audio-card 'التلاوة المسموعة' 90 || log "PROBE FAILED 76: كارت التلاوة ماظهرش"
sleep 20; dump
log "mushafaudio card: $(texts | cut -c1-300)"
probe 76-mushaf-audio-card 'تحميل صوت السورة|مسح صوت السورة' 40 || log "PROBE FAILED 76: زر التحميل ماظهرش"
# 77: التحميل نفسه — الضغطة بتقيس الحجم الأول ثم بتنزّل، فاللقطة بعد ٢٥ ثانية بتوري الحالة الجارية.
if grep -qF 'تحميل صوت السورة' /tmp/ui.xml; then
  tap "تحميل صوت السورة" >/dev/null 2>&1 || log "mushafaudio: الضغط على التحميل فشل"
  sleep 25; dump
  # 180, not 60 (main, 24 Dec): the audio download did not finish inside a minute on the runner, so 77 failed and
  # 78 behind it never got its frame - the reader was the one screen the sweep could not show at all.
  probe 77-mushaf-audio-download 'بيتنزّل|اتحمّل|مسح صوت السورة|الحجم|تعذر|مفيش صوت' 180 || log "PROBE FAILED 77: حالة التحميل ماظهرتش"
fi
# 78: بعد ما يخلص، الزر بيبقى «مسح صوت السورة» — بنستنى لحد ٣ دقايق (سورة الفاتحة ~1.4 ميجا).
for i in 1 2 3 4 5 6; do
  dump
  grep -qF 'مسح صوت السورة' /tmp/ui.xml && break
  sleep 25
done
dump
if grep -qF 'مسح صوت السورة' /tmp/ui.xml; then
  shot 78-mushaf-audio-ready; keep 78-mushaf-audio-ready
  log "78-mushaf-audio-ready: الزر بقى «مسح صوت السورة»"
else
  log "PROBE FAILED 78: التحميل ماخلصش في المهلة — اللقطتين 76/77 هما الدليل"
fi
log "mushafaudio done"
}

mat_phase() { # mat_phase <light|dark|amoled|system> <suffix>
# مصفوفة الأوضاع (طلب أحمد، ٢٢ ديسمبر): ٤ أوضاع × ٦ شاشات = ٢٤ لقطة. كل وضع مرحلة لوحده لأن سقف الخطوة
# ١٥ دقيقة، والست لقطات بتخلص في حوالي ٤.
local mode=$1 sfx=$2
set_theme() {
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><string name=\"rfq_perms_done\">1</string><string name=\"theme\">$1</string></map>" > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" mkdir -p shared_prefs >/dev/null 2>&1 || true
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true
}
set_theme "$mode"
ensure_app || log "mat-$sfx: التطبيق ما فتحش"
probe "90-home-$sfx" 'الخزنة' 20 || true
navtab transit >/dev/null 2>&1 || true
probe "91-transit-$sfx" 'مخطط رحلة|قطار العاصمة|محطة الركوب' 20 || true
navtab paper >/dev/null 2>&1 || true
probe "92-paper-$sfx" 'خلص ورقك|ورقك' 20 || true
navtab prayer >/dev/null 2>&1 || true
probe "93-prayer-$sfx" 'مواقيت الصلاة|المواقيت' 20 || true
# المصحف من نفس التاب: القارئ بيرسم على canvas، فالدليل بصري والشرط نص الصفحة في الشجرة.
tapx "المصحف" >/dev/null 2>&1 || tap "المصحف" >/dev/null 2>&1 || true; sleep 6
# (main, 24 Dec) الدوسة الواحدة كانت بتوقف على شاشة إعدادات المصحف («كمّل من هنا»)، فالفريم 94-mushaf-*
# ماكانش بيتصوّر في المصفوفتين — نفس لوب enter_mushaf اللي في mushaf_phase، بس بالاسم ده.
mat_mushaf_i=0
while [ "$mat_mushaf_i" -lt 5 ]; do
  dump
  grep -qE 'صفحة [0-9٠-٩]+ من المصحف' /tmp/ui.xml && break
  if grep -qF 'كمّل من هنا' /tmp/ui.xml && tap_after_scroll 'كمّل من هنا' >/dev/null 2>&1; then
    sleep 6; mat_mushaf_i=$((mat_mushaf_i+1)); continue
  fi
  if chip_tap '^المصحف$' >/dev/null 2>&1; then sleep 6; fi
  sleep 3; mat_mushaf_i=$((mat_mushaf_i+1))
done
# (main, 24 Dec) القارئ بيرسم على canvas وفي «ملء الشاشة» نص الصفحة مش في الشجرة، فالفريم كان بيتفشل
# والـphase بيسيبه. نفس بديل mushaf_phase: لو الشجرة بتقول «Viewing full screen» يبقى القارئ مفتوح
# والدليل هو الصورة. وBACK مرتين: الأولى بتخرج من ملء الشاشة والتانية بتقفل القارئ، وإلا التاب
# اللي بعده (account) بيتحسب مش موجود و95 تفشل (رن 51618722299).
# (main, 24 Dec) وملء الشاشة بيتقفل قبل الـprobe: من غيره نص الصفحة مش في الشجرة والبديل ما اشتغلش،
# ف94 و95 وقعوا في رنَّي mat (51628781710 / 51628875018) والقارئ كان مفتوح فعلًا.
clear_overlays || true; sleep 1
exit_full_screen || log "mat-$sfx: ملء الشاشة ما خرجش — الفريم هيتصوّر بالبديل البصري"
probe "94-mushaf-$sfx" 'صفحة [0-9٠-٩]+ من المصحف' 20 || mushaf_canvas_shot "94-mushaf-$sfx" || true
# (main, 24 Dec) BACK مرتين مش كفاية: رن 51624455189 فضل جوّه القارئ و95 فشلت. بنسحب لحد ما شريط
# التابات يرجع، بحد أقصى ٤.
mat_back_i=0
while [ "$mat_back_i" -lt 4 ]; do
  dump; grep -qE 'حسابي|الرئيسية' /tmp/ui.xml && break
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2; mat_back_i=$((mat_back_i+1))
done
navtab account >/dev/null 2>&1 || true
probe "95-account-$sfx" 'حسابي|الاشتراك' 20 || true
log "mat-$sfx done"
}

voice_phase() {
# إثبات المسار الصوتي على الجهاز بعد ٤٧٤ (main، ٢٢ ديسمبر): الزر كان ميت قبل الصلاحية، فلازم يبان إن الضغط
# بيفتح طلب الإذن، وإن الرفض بيرجّع رسالة Denied حقيقية، وإن الموافقة بتوصّل نتيجة (Heard أو رسالة فشل حقيقية).
# التصوير على الحالات: 97 الطلب · 98 بعد الرفض · 99 بعد الموافقة.
set_theme() {
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><string name=\"rfq_perms_done\">1</string><string name=\"theme\">$1</string></map>" > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" mkdir -p shared_prefs >/dev/null 2>&1 || true
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true
}
open_expenses_add() {
  # The expenses screen opens from the home card whose content-desc is «المصروفات» (HomeScreen:321). The paper tab
  # was a guess and it left the run on the wrong screen (51049452238 logged no «بالصوت» at all).
  restart_home
  clear_overlays || true
  tapdesc '^المصروفات$' >/dev/null 2>&1 || tap "مصروفات" "المصروفات" >/dev/null 2>&1 || true
  sleep 4; clear_overlays || true
  # «بالصوت» تحت طية شاشة المصروفات: الرن 51051784734 وصل الشاشة («مصروفاتي | صرفت الشهر ده | إعدادات بداية
  # الشهر») وما لاقاش الزر لأنه محتاج سكرول، فبنمرّر لتحت ونبحث في كل مرة.
  local i
  for i in 1 2 3 4 5; do
    dump
    grep -qF 'بالصوت' /tmp/ui.xml && return 0
    log "voice: الشاشة الحالية (محاولة $i): $(texts | cut -c1-220)"
    adb shell input swipe 585 1800 585 900 350 >/dev/null 2>&1; sleep 2
  done
  dump
  grep -qF 'بالصوت' /tmp/ui.xml && return 0
  return 1
}
set_theme light
ensure_app || log "voice: التطبيق ما فتحش"
# الرفض بيحصل والتطبيق **متوقف**: سحب صلاحية وقت التشغيل بيقتل البروسيس، والرن اللي فات (51053875154) سحبها
# والتطبيق شغال، فالتطبيق قام من جديد وموضعه في الشاشة رجع لفوق، فـ«بالصوت» مكانش في الشجرة والضغطة راحت
# على الهوا (اللوج: الشجرة بعد الضغط مفيهاش «بالصوت» أصلًا). بنسحبها وهو واقف، وبعدها بنفتح الشاشة من الأول.
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell pm revoke "$PKG" android.permission.RECORD_AUDIO >/dev/null 2>&1 || true
if ! open_expenses_add; then
  log "PROBE FAILED voice: مفيش خانة «بالصوت» — المسار نفسه مش موجود"
else
  # ٩٧: إذن مرفوض من الأول — الضغط بيفتح طلب الصلاحية. اللقطة بـshot (بختم الهاش) مش screencap خام:
  # 97 كانت بتطلع stamp_missing كل رن لأنها كانت الصورة الوحيدة اللي مش بتاخد الختم.
  tap "بالصوت" >/dev/null 2>&1 || log "voice: الضغط على «بالصوت» مش لاقي الزرار"
  sleep 3
  shot 97-voice-permission || log "voice: لقطة 97 ماخدتش"
  log "97: الشجرة بعد الضغط: $(texts | cut -c1-200)"
  # لو الحوار ظهر، بنرفضه؛ ولو ماظهرش، الرفض اللي فوق كفاية والمكالمة بترجّع Denied
  # حوار النظام بيطلع بالإنجليزي وبحروف كبيرة وأبوستروفى منحنية: «DON’T ALLOW» (رن 51056272742 ساب الحوار
  # مفتوح لأنه كان بيدوّر على "Don't allow" بالشكل العادي، فالتطبيق ماوصلوش رفض أصلًا).
  tap "DON’T ALLOW" "DON'T ALLOW" "Don’t allow" "Don't allow" "Deny" "رفض" "مش دلوقتي" >/dev/null 2>&1 || true
  # الرسالة مش بتيجي في نفس الثانية: مستمع الصوت بيرجع بعد ما النظام يقفل الطلب. بنستنى لحد دقيقة
  # ونطبع اللي على الشاشة في كل محاولة بدل ما نحكم من دامب واحد.
  found=0
  for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20; do
    dump
    if grep -qF 'الإذن مرفوض' /tmp/ui.xml; then found=1; break; fi
    # حوار النظام ممكن يظهر متأخر؛ بنرفضه في كل محاولة
    tap "DON’T ALLOW" "DON'T ALLOW" "Don’t allow" "Don't allow" "Deny" "رفض" "مش دلوقتي" >/dev/null 2>&1 || true
    sleep 3
  done
  if [ "$found" = 1 ]; then
    shot 98-voice-denied; keep 98-voice-denied
    log "98-voice-denied: رسالة الرفض ظاهرة"
  else
    log "PROBE FAILED 98-voice-denied: مفيش رسالة «الإذن مرفوض» في الشجرة — آخر شاشة: $(texts | cut -c1-220)"
  fi
  # ٩٩: بعد الموافقة — لازم تظهر نتيجة حقيقية (سمع / تعذر / مفيش تعرّف محلي)
  adb shell pm grant "$PKG" android.permission.RECORD_AUDIO >/dev/null 2>&1 || true
  tap "بالصوت" >/dev/null 2>&1 || true; sleep 6; dump
  if grep -qE 'اتكلم دلوقتي|تعذر التقاط الصوت|مفيش فيه تعرّف صوت|تم تسجيل' /tmp/ui.xml; then
    shot 99-voice-after-grant; keep 99-voice-after-grant
    log "99-voice-after-grant: $(texts | cut -c1-200)"
  else
    log "PROBE FAILED 99-voice-after-grant: مفيش نتيجة صوتية في الشجرة"
  fi
fi
log "voice done"
}

acct_phase() {
# «حسابي» لوحدها (٢٢ ديسمبر): إعادة تصوير بعد تثبيت زرار R فوق شريط التنقل — لقطة واحدة بدل ستة.
set_theme() {
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><string name=\"rfq_perms_done\">1</string><string name=\"theme\">$1</string></map>" > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" mkdir -p shared_prefs >/dev/null 2>&1 || true
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true
}
set_theme light
ensure_app || log "acct: التطبيق ما فتحش"
navtab account >/dev/null 2>&1 || true
probe 82-account 'حسابي|الاشتراك' 20 || true
# The pill against the bar, on a screen that is not home: this is the check that did not exist when the pill sat on
# the bar (22 Dec). It fails the step rather than printing a line nobody reads.
fabcheck 82-account || hard_fail "82-account" "زرار R دخل في شريط التنقل"
# Font scale 1.3: the bar's height is its content and its labels are capped at 1.3x, so this is the case a constant
# would get wrong (main's reviewer, 22 Dec). Same screen, same check.
adb shell settings put system font_scale 1.3 >/dev/null 2>&1 || true
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
clear_overlays || true
navtab account >/dev/null 2>&1 || true
probe 96-account-font130 'حسابي|الاشتراك' 20 || true
fabcheck 96-account-font130 || hard_fail "96-account-font130" "زرار R دخل في شريط التنقل عند تكبير الخط"
adb shell settings put system font_scale 1.0 >/dev/null 2>&1 || true
log "acct done"
}

picker_phase() {
# منتقي التاريخ لوحده (٢٢ ديسمبر): في رن v475 على f11b684a الخمسة طلعوا واللقطة دي وحدها وقعت، لأن
# الطريق ليها ثلاث ضغطات («القطارات» ← «اعرض القطارات» ← «يوم السفر») وأي واحدة تفوت بترجّع فورم فاضي.
# مرحلة لوحدها بتخلّي إعادة المحاولة رخيصة بدل ما نعيد الخمسة كلهم.
set_theme() { # set_theme <light|dark|amoled|system>
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><string name=\"rfq_perms_done\">1</string><string name=\"theme\">$1</string></map>" > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" mkdir -p shared_prefs >/dev/null 2>&1 || true
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true
}
set_theme light
ensure_app || log "picker: التطبيق ما فتحش"
navtab transit >/dev/null 2>&1 || true
transit_home || true
sleep 3; clear_overlays || true
# منتقي التاريخ على شاشة حاسبة المونوريل (LRT)، مش على «القطارات»: day_phase بيوصلها بـ«قطار العاصمة» ثم
# «حاسبة رحلات»، والرنّين اللي فاتوا كانوا بيدوّروا على شيب «القطارات» فمش بيوصلوا. بنمشي نفس الطريق بالظبط.
# الشاشة بتوصل بثلاث حالات مختلفة حسب وين الضغطة وقعت، فمفيش BACK أعمى (رن 51054998413: الضغطة مادخلتش
# أصلًا، والـBACK اللي بعدها رجّعنا للرئيسية والحقل مكانش هناك). بنقرا الشجرة وبعدها نقرر:
#   «بدّل المحطتين»        = شاشة اختيار المحطات، والحقل على اللي قبلها → BACK مرة
#   «حاسبة رحلات … (LRT)»  = آسامي/بطاقة الحاسبة على شاشة المواصلات → دوس عليها
#   «يوم السفر»            = إحنا في المكان الصح
find_date_field() {
  local i
  for i in 1 2 3 4; do
    dump
    grep -qE 'يوم السفر|اختر التاريخ|Select date' /tmp/ui.xml 2>/dev/null && return 0
    adb shell input swipe 585 1800 585 900 400 >/dev/null 2>&1; sleep 2
  done
  dump
  grep -qE 'يوم السفر|اختر التاريخ|Select date' /tmp/ui.xml 2>/dev/null
}
reached=0
for route in 1 2; do
  restart_home
  transit_home || true
  scroll_top
  dump
  tapfirst '^قطار العاصمة$' >/dev/null 2>&1 || tap "قطار العاصمة" >/dev/null 2>&1 || true
  sleep 4; clear_overlays || true; dump
  log "picker: محاولة $route بعد «قطار العاصمة»: $(texts | cut -c1-200)"
  # نفس مسار day_phase: بعد «قطار العاصمة» بتيجي BACK واحدة قبل البحث عن الحقل. المحاولات اللي فاتت كانت
  # بتدوس على عنوان «حاسبة رحلات» وتفضل على نفس الشاشة من غير الـBACK، فالحقل ما ظهرش (رن 51057151122).
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2; clear_overlays || true; dump
  log "picker: محاولة $route بعد BACK: $(texts | cut -c1-200)"
  if find_date_field; then reached=1; break; fi
  log "picker: محاولة $route مالقيتش الحقل — الشاشة: $(texts | cut -c1-200)"
done
if [ "$reached" = 1 ]; then
  tap "يوم السفر" "اختر التاريخ" >/dev/null 2>&1 || true; sleep 4; clear_overlays || true
  shot 46-date-picker || log "picker: لقطة 46 ماخدتش"
  keep 46-date-picker
  log "46-date-picker: اللقطة اتاخدت"
else
  log "PROBE FAILED 46-date-picker: «يوم السفر» مش في الشجرة بعد محاولتين — الشاشة: $(texts | cut -c1-240)"
fi
}

v475_phase() {
# set_theme is defined inside night_phase, so a phase that runs alone never had it: the v475 run on daefff25 died
# at its first shot with the launcher on screen (Search | Gallery | Home | Phone) because nothing started the app.
# Same body, same prefs file, defined here so the phase stands on its own.
set_theme() { # set_theme <light|dark|amoled|system>
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><string name=\"rfq_perms_done\">1</string><string name=\"theme\">$1</string></map>" > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" mkdir -p shared_prefs >/dev/null 2>&1 || true
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true
  STORED=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -o '<string name="theme">[a-z]*' | sed 's/.*>//' | head -1)
  echo "theme=$1 stored=$STORED" >> "$OUT/theme-proof.txt"
  log "theme=$1 stored=$STORED"
}
ensure_app || log "v475: التطبيق ما فتحش بعد ٣ محاولات"
# ٢٢ ديسمبر، طلب أحمد عبر main: نسخة جاهزة على هاش واحد — الرئيسية بثلاث مظاهر (فاتح/غامق/أسود)،
# المواصلات، حسابي، والتقويم. المصحف مرحلة لوحده (mushaf) لأن القارئ بيرسم على canvas ومساره مختلف.
# نفس الشاشة بتتقلب بالإعداد، فالتلاتة بيتصوّروا بنفس الطريقة اللي night_phase بيستخدمها: كتابة
# المفتاح theme في rafeeq_local.xml وإعادة تشغيل التطبيق، والبروب بيتأكد إن الشاشة هي هي.
set_theme light
probe 80-home-light 'الخزنة' 20 || true
# المواصلات من الشريحة، مش من حالة سابقة: transit_home بيرجّع التاب لحالته الأولى.
navtab transit >/dev/null 2>&1 || true
transit_home || true
probe 81-transit 'مخطط رحلة|قطار العاصمة' 20 'مواصلات' || true
# التقويم هو منتقي التاريخ اللي أحمد سأل عنه («الأيام فوق بعضها»): بيطلع من «يوم السفر» في حاسبة
# القطارات، فالطريق ليه هو نفس طريق day_phase — ومن غير اللفة دي اللقطة بتبقى شاشة تانية.
dump
tap "القطارات" >/dev/null 2>&1 || true; sleep 4; clear_overlays || true
adb shell input swipe 585 1700 585 700 400 >/dev/null 2>&1; sleep 2
tap "اعرض القطارات" "اعرض" >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
if grep -qE 'يوم السفر|اختر التاريخ|Select date' /tmp/ui.xml 2>/dev/null; then
  tap "يوم السفر" >/dev/null 2>&1 || true; sleep 3; clear_overlays || true
  adb exec-out screencap -p > "$OUT/46-date-picker.png" 2>/dev/null || true
  log "46-date-picker: اللقطة اتاخدت"
else
  log "46-date-picker: «يوم السفر» مش على الشاشة — مفيش لقطة"
fi
restart_home
navtab account >/dev/null 2>&1 || true
probe 82-account 'حسابي|الاشتراك' 20 || true
set_theme dark
probe 83-home-dark 'الخزنة' 20 || true
set_theme amoled
probe 84-home-amoled 'الخزنة' 20 || true
log "v475 done"
}


# ============ bottom1: the end of the scroll, the guide, and a wrapped button (main, 22 Dec) ============
# The band above the tab bar is the one thing a unit test cannot settle: whether the last card really ends
# above it, and whether anything empty is left under it. These five frames are the evidence for that, plus
# the guide's scrim over a real section and one Arabic action whose label wraps to a second line.
clean_shot() { # clean_shot <name> — لقطة من غير ختم الهارنس (لصور المتجر). بتكتب .hash.txt عشان
  # stamp_missing مايجيش في الآخر ويختمها.
  local f="$OUT/$1.png" i
  phase_allows "$1" || { log "clean_shot $1: مش في مرحلة ${PHASE:-all}"; return 0; }
  adb shell rm -f /sdcard/s.png >/dev/null 2>&1
  for i in 1 2 3; do
    adb shell screencap -p /sdcard/s.png >/dev/null 2>&1
    adb pull /sdcard/s.png "$f" >/dev/null 2>&1
    [ -s "$f" ] && break
    sleep 1
  done
  [ -s "$f" ] || { log "clean_shot $1: FAILED — no frame"; return 1; }
  dump; keep "$1"
  printf '%s' "clean" > "${f%.png}.hash.txt"
  printf '%s' "clean" > "${f%.png}.apphash.txt"
  log "clean_shot $1: $(sha256sum "$f" | cut -c1-12) $(identify -format '%wx%h' "$f" 2>/dev/null)"
}
raw_shot() { # raw_shot <name> — no overlay guard: the guide IS the subject in one of these
  local f="$OUT/$1.png" i
  phase_allows "$1" || { log "raw_shot $1: مش في مرحلة ${PHASE:-all}"; return 0; }
  adb shell rm -f /sdcard/s.png >/dev/null 2>&1
  for i in 1 2 3; do
    adb shell screencap -p /sdcard/s.png >/dev/null 2>&1
    adb pull /sdcard/s.png "$f" >/dev/null 2>&1
    [ -s "$f" ] && break
    sleep 1
  done
  [ -s "$f" ] || { log "raw_shot $1: FAILED — no frame"; return 1; }
  dump; keep "$1"
  stamp "$f"
  log "raw_shot $1: $(sha256sum "$f" | cut -c1-12)"
}

bottom_phase() {
  set_lang light ar
  # ١) آخر كارت في الرئيسية
  restart_home; sleep 4
  scroll_to_end 16
  sleep 2; raw_shot 95-home-end
  # ٢) آخر كارت في «خلص ورقك»
  navtab paper || hard_fail bottom "تاب ورقك مش اتفتح"
  sleep 3; clear_overlays || true; sleep 2
  scroll_to_end 14
  sleep 2; raw_shot 96-papers-end
  # ٣) آخر كارت في المواصلات
  navtab transit || hard_fail bottom "تاب مواصلات مش اتفتح"
  sleep 3; clear_overlays || true; sleep 2
  scroll_to_end 14
  sleep 2; raw_shot 97-transit-end
  # ٤) التيتوريال مفتوح: نشيل علامة «شافه» من الستور (الملف بيتكتب من أول وجديد بالـ٣ مفاتيح بس)،
  # والتطبيق يفتح على الرئيسية فاللوحة تظهر — ومن غير clear_overlays، لأن اللوحة هي الموضوع.
  adb shell pm clear "$PKG" >/dev/null 2>&1; sleep 2
  printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string><string name="theme">light</string><string name="rfq_lang">ar</string></map>' > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  raw_shot 98-tutorial-open
  # ٥) زرار عربي بسطرين: تكبير الخط ١٫٣ (نفس الحد اللي البار بيتقاس عنده) على شاشة فيها أزرار أساسية.
  # ٥-أ) «خلّص ورقك» من أولها عند ١٫٠× (main, 22 Dec): اللقطة 99 بتصوّر آخر الشاشة عند ١٫٣ بس، والعيوب
  # اللي اتقالت عليها (جواز السفر المقصوص، اتجاه «١٠ سنة»، وصف بيكرر العنوان) في الكروت اللي فوق.
  restart_home; sleep 5
  navtab paper || true; sleep 3; clear_overlays || true; sleep 2
  raw_shot 99a-services-top
  # ونزلة واحدة في نفس الشاشة (main, 22 Dec): «جواز السفر» المقصوص و«١٠ سنة» اتجاهها ملخبط تحت الطية.
  # كل الشاشة لتحت (main, 22 Dec): نزلة واحدة وقفت عند «قانون ومحاكم» وكارت الجوازات لسه تحت.
  scroll_to_end 14; sleep 2
  raw_shot 99b-services-scrolled
  adb shell settings put system font_scale 1.3 >/dev/null 2>&1
  restart_home; sleep 5
  navtab paper || true; sleep 3; clear_overlays || true; sleep 2; scroll_to_end 10
  sleep 2; raw_shot 99-button-two-lines
  # ٦) نفس نهاية الشاشات التلاتة عند ١٫٣× (main, 22 Dec: الإثبات لازم عند ١× و١٫٣×).
  restart_home; sleep 4; clear_overlays || true; sleep 2; scroll_to_end 16; sleep 2
  raw_shot 95b-home-end-13
  navtab paper || true; sleep 3; clear_overlays || true; sleep 2; scroll_to_end 14; sleep 2
  raw_shot 96b-papers-end-13
  # أعلى المواصلات عند ١٫٣× (main, 22 Dec): «محطة الركوب» بتلف سطرين و«احسب تكلفة مش…» بتتقص، والاتنين
  # فوق الشاشة — لقطة النهاية مش بتشوفهم.
  # main's hypothesis (22 Dec): changing font_scale while the app is running leaves the root measured at the old
  # scale, so the bar is pushed under the window edge and the labels look cut. Test it: hard relaunch at the new
  # scale right before the shot, and print the numbers the judgement needs either way.
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 2
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true; sleep 2
  navtab transit || true; sleep 3; clear_overlays || true; sleep 2
  raw_shot 97c-transit-top-13
  {
    echo "wm size: $(adb shell wm size 2>/dev/null | tr -d '\r')"
    echo "wm density: $(adb shell wm density 2>/dev/null | tr -d '\r')"
    echo "font_scale: $(adb shell settings get system font_scale 2>/dev/null | tr -d '\r')"
  } > "$OUT/97c-scale.txt" 2>&1 || true
  dump
  grep -o 'text="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | grep -E 'الرئيسية|مواصلات|صلاتك|خلّص|حسابي' > "$OUT/97c-tabbar-bounds.txt" 2>&1 || true
  navtab transit || true; sleep 3; clear_overlays || true; sleep 2; scroll_to_end 14; sleep 2
  raw_shot 97b-transit-end-13
  # ٧) «تلقائي» في المواصلات عند ١٫٣×: النص اللي main شافه بيتقص، واللقطة هي اللي تقرر.
  chip_tap 'تلقائي|Auto' >/dev/null 2>&1 || true
  sleep 3; dump
  raw_shot 100-transit-auto-13
  # ٨) هيدر المساعد عند ١٫٣×.
  restart_home; sleep 4; clear_overlays || true; sleep 2
  fabcheck 'اسأل رفيق' >/dev/null 2>&1 || true
  sleep 4; dump
  raw_shot 101-assistant-header-13
  # ٩) نفس الرئيسية عند ١٫٣× بس كانفس أطول ٦٠px (main, 22 Dec): لو القص راح، الهارنس هو اللي بيقص
  # مش التطبيق. بنغيّر ارتفاع الـwm مؤقتًا وبعدين نرجّعه زي ما كان.
  adb shell wm size 1170x2592 >/dev/null 2>&1; sleep 3
  restart_home; sleep 4; clear_overlays || true; sleep 2; scroll_to_end 16; sleep 2
  raw_shot 95c-home-end-13-tall
  adb shell wm size 1170x2532 >/dev/null 2>&1; sleep 2
  # ١٠) عند ٢٫٠× (main, 22 Dec): إصلاح التاب بار لازم يظبط على ١٫٠ و١٫٣ و٢٫٠، مش على المقاس اللي
  # بنقف عنده. وبنلمّ سطر اللوج اللي التطبيق بيطبعه (المقيس مقابل المخصص) في نفس اللقطة.
  adb shell settings put system font_scale 2.0 >/dev/null 2>&1
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 2
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true; sleep 2
  raw_shot 102-tabbar-20
  {
    echo "wm size: $(adb shell wm size 2>/dev/null | tr -d '\r')"
    echo "wm density: $(adb shell wm density 2>/dev/null | tr -d '\r')"
    echo "font_scale: $(adb shell settings get system font_scale 2>/dev/null | tr -d '\r')"
    adb logcat -d -s RafeeqTabBar 2>/dev/null | tail -5
    adb logcat -d -s RafeeqTabBarLabel 2>/dev/null | tail -8
  } > "$OUT/102-tabbar-20-numbers.txt" 2>&1 || true
  dump
  grep -o 'text="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | grep -E 'رئيسية|ورقك|مواصلات|صلاتك|حسابي' > "$OUT/102-tabbar-20-bounds.txt" 2>&1 || true
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  log "bottom_phase: done"
}

tabbar_phase() {
# مصفوفة قبول التاب بار (muse, 22 Dec): 320 و390 × عربي/إنجليزي × فاتح/داكن × إيماءات/أزرار نظام،
# والمحتوى عند ٢٫٠ يفضل ٢٫٠. كل لقطة بتتنقل بلا ريلانش بعد تغيير المقياس، لأن التطبيق الشغال بيحتفظ
# بالقياس القديم.
  local n
  scale_shot() { # scale_shot <name> <size> <scale> <theme> <lang> [<home-regex>]
    local name=$1 size=$2 scale=$3 theme=$4 lang=$5 want=${6:-}
    adb shell wm size "$size" >/dev/null 2>&1; sleep 2
    adb shell settings put system font_scale "$scale" >/dev/null 2>&1
    set_lang "$theme" "$lang"
    restart_home; sleep 4; clear_overlays || true; sleep 2
    # (main, 24 Dec) 112 و115 كانوا بيتصوّروا تحت اسم «الرئيسية إنجليزي» وهما شاشة «My account»:
    # set_lang بيعيد تشغيل التطبيق، والتطبيق بيرجع لآخر تاب مفتوح. نفس فحص 118 بالحرف — والاسم
    # بيقول الحقيقة لو الشاشة مش الرئيسية.
    if [ -n "$want" ]; then
      navtab home >/dev/null 2>&1 || true
      sleep 3; clear_overlays || true
      expect_title "$name" "$want"
      if [ "${LAST_EXPECT_OK:-0}" != "1" ]; then
        log "tabbar $name: الشاشة مش الرئيسية — الفريم بيتسمى WRONG-SCREEN"
        name="$name-WRONG-SCREEN"
      fi
    fi
    raw_shot "$name"
    {
      echo "wm size: $(adb shell wm size 2>/dev/null | tr -d '\r' | tail -1)"
      echo "wm density: $(adb shell wm density 2>/dev/null | tr -d '\r' | tail -1)"
      echo "font_scale: $(adb shell settings get system font_scale 2>/dev/null | tr -d '\r')"
    } > "$OUT/$name-numbers.txt" 2>&1 || true
    dump
    grep -o 'text="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | grep -E 'رئيسية|ورقك|مواصلات|صلاتك|حسابي|Home|Papers|Transit|Prayer|Account' > "$OUT/$name-tabbar.txt" 2>&1 || true
    adb logcat -d -s RafeeqTabBarFit 2>/dev/null | tail -6 > "$OUT/$name-fit.txt" 2>&1 || true
    adb logcat -d -s RafeeqShave 2>/dev/null | tail -16 > "$OUT/$name-shave.txt" 2>&1 || true
    adb logcat -d -s RafeeqWidth 2>/dev/null | tail -12 > "$OUT/$name-width.txt" 2>&1 || true
    log "tabbar $name: $(cat "$OUT/$name-numbers.txt" | tr '\n' ' ')"
  }
  # 320dp هو الحالة الضيقة اللي فيها الخانة 64 والمتاح 60 — لو «مواصلات» اتقصّت هنا، السقف ينزل.
  adb shell wm density 480 >/dev/null 2>&1
  scale_shot 110-tabbar-320-13-ar-light 960x2400 1.3 light ar
  # أسوأ حالة للتسمية (main, 22 Dec): التاب المختار بيتكتب Bold، فلو «مواصلات» هي المختارة عند 320
  # لازم تتقاس وهي Bold. الصورة السابقة كانت وهوم مختار، وده مش أسوأ حالة. الضغط عليها وتصويرها.
  dump; tap 'مواصلات|Transit' || true; sleep 3; clear_overlays || true; sleep 1
  raw_shot 117-tabbar-320-13-ar-light-selected
  adb logcat -d -s RafeeqWidth 2>/dev/null | tail -12 > "$OUT/117-tabbar-320-13-ar-light-selected-width.txt" 2>&1 || true
  dump
  grep -o 'text="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | grep -E 'رئيسية|ورقك|مواصلات|صلاتك|حسابي' > "$OUT/117-tabbar-320-13-ar-light-selected-tabbar.txt" 2>&1 || true
  log "tabbar 117-tabbar-320-13-ar-light-selected: $(tail -3 "$OUT/117-tabbar-320-13-ar-light-selected-width.txt" | tr '\n' ' ')"
  scale_shot 111-tabbar-320-10-ar-light 960x2400 1.0 light ar
  scale_shot 112-tabbar-320-13-en-light 960x2400 1.3 light en 'A service, school, product|خدمة، مدرسة، منتج'
  # التمرير لآخر الرئيسية عند 320@1.3 (main, 23 Dec): كارت «اسأل مجرب» الإنجليزي بيبان مقطوع في 112 لأن
  # حدّ الـviewport بيقطع آخر حاجة في السكرول، مش لأن الكارت قصير. اللقطة دي بتنزل لآخر الشاشة وبتصور
  # الكارت كامل - لو ظهر سليم يبقى مفيش عيب، ولو ظهر مقطوع يبقى عيب حقيقي.
  # (main, 24 Dec) the frame is named home but nothing checked we were on home: the app restores the
  # last tab, and run 51618623409 photographed the account screen under the home name. Open the tab by
  # name, check its title, and name the frame WRONG-SCREEN when it is not home.
  navtab home >/dev/null 2>&1 || true
  sleep 3; clear_overlays || true
  # (main, 24 Dec) 'Rafeeq|Home|Ask|Prayer' matches the ACCOUNT screen too - its tab bar carries «Home» and
  # «Prayer» (run 51629390398's 112 xml: My account | Sign in | Home | Papers | Transit | Prayer | Account).
  # The home's own search placeholder is the anchor that only home has (HomeProfileChrome.kt:38).
  expect_title "home-en-320" 'A service, school, product|خدمة، مدرسة، منتج'
  if [ "${LAST_EXPECT_OK:-0}" = "1" ]; then
    dismiss_anr || true
    sleep 3
    scroll_to_end 14 480 1600 600 || true
    dismiss_anr || true
    sleep 2
    raw_shot 118-home-320-13-en-scrolled
  else
    log "tabbar 118: the screen is not the English home - naming the frame WRONG-SCREEN"
    raw_shot 118-home-320-13-en-scrolled-WRONG-SCREEN
  fi
  dump
  python3 - /tmp/ui.xml > "$OUT/118-home-320-13-en-scrolled-ask.txt" 2>&1 <<'PYASK' || true
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
for n in root.iter('node'):
    t = (n.get('text') or '') + ' ' + (n.get('content-desc') or '')
    if "tried" in t or "Ask" in t:
        print(repr(n.get('text')), repr(n.get('content-desc')), n.get('bounds'))
PYASK
  scale_shot 113-tabbar-320-13-ar-dark  960x2400 1.3 dark ar
  scale_shot 114-tabbar-390-20-ar-dark  1170x2532 2.0 dark ar
  scale_shot 115-tabbar-390-13-en-light 1170x2532 1.3 light en 'A service, school, product|خدمة، مدرسة، منتج'
  # أزرار النظام بدل الإيماءات على نفس الهاش.
  adb shell settings put secure navigation_mode 0 >/dev/null 2>&1 || true
  adb shell cmd overlay enable com.android.internal.systemui.navbar.threebutton >/dev/null 2>&1 || true
  scale_shot 116-tabbar-390-13-ar-3button 1170x2532 1.3 light ar
  adb shell settings put secure navigation_mode 2 >/dev/null 2>&1 || true
  adb shell cmd overlay enable com.android.internal.systemui.navbar.gestural >/dev/null 2>&1 || true
  adb shell wm size reset >/dev/null 2>&1; sleep 2
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  log "tabbar_phase: done"
}

# mushafpress (main, 23 Dec): the two states of the ayah long press, which Ahmed found dead on build 479.
#   (a) no ayahinfo coordinate DB on the device: the press must SAY so and start the one-time fetch, not sit silent.
#   (b) DB present: the press must open the selection actions row (استمع من هنا · تفسير · مشاركة · نسخ).
# Airplane mode gives (a) honestly - the reader fetches the DB on open, so with network it always lands in (b).
# scanvault (main، ٢٥ ديسمبر): الشاشتين اللي اتغيّروا في d4b77d86 وبيتصوّروا من برّه الألبوم.
#  • نتيجة المسح لما المنتج مش في الكتالوج: زرار «بلّغ عن الباركود ده للمراجعة» تحت «امسح تاني».
#  • الخزنة لما ملف المستندات نفسه مش قابل للقراءة.
# (٢) الخزنة اللي فيها صف مش مقروء مابتصوّرش هنا: الصفوف متقفلة بمفتاح مشتق من الرقم السري، والملف نفسه
# متقفل بمفتاح الجهاز (FileVaultDocuments + LocalSealProvider)، فمفيش طريقة من برّه التطبيق تعمل صف بيفشل
# في الفتح. الحالة اللي التطبيق نفسه بيوصلها هي الملف التالف — ودي اللي بتتصوّر.
# svcdetail (main، ٢٥ ديسمبر): شاشة تفاصيل الخدمة — المساحة تحت المحتوى وقبل شريط التنقل (U07 عند أحمد).
# القياس من الشجرة: آخر عنصر محتوى فوق شريط التنقل، والفرق بالـdp (الكثافة ٤٨٠ = ×٣).
svcdetail_phase() {
  local w th f
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for w in 320 390; do
    adb shell wm size $(( w * 3 ))x2532 >/dev/null 2>&1
    for th in light dark; do
      album_set_theme "$th"
      ensure_app || log "svcdetail: التطبيق ما فتحش ($w/$th)"
      restart_home; sleep 5; clear_overlays || true
      navtab paper >/dev/null 2>&1 || log "svcdetail: تاب ورقك مش اتفتح ($w/$th)"
      sleep 3; clear_overlays || true
      tapscroll "مخالفات المرور" >/dev/null 2>&1 || tapfirst 'مخالفات المرور' 300 >/dev/null 2>&1 || true
      sleep 4; clear_overlays || true
      tapfirst 'استعلام|سداد|تجديد|إصدار|بدل' 200 >/dev/null 2>&1 || true
      sleep 5; clear_overlays || true
      dump
      f="SD-service-$w-$th"
      if grep -qE 'الرئيسية|ورقك' /tmp/ui.xml 2>/dev/null; then
        python3 - /tmp/ui.xml "$f" >> "$OUT/svcdetail.txt" <<'PYSD'
import re,sys
x=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
tabs={'رئيسية','ورقك','مواصلات','صلاتك','حسابي'}
nodes=[]
for m in re.finditer(r'<node[^>]*text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x):
    t=m.group(1); a,b,c,d=map(int,m.groups()[1:])
    nodes.append((t,a,b,c,d))
tabtop=min([b for (t,a,b,c,d) in nodes if t.strip() in tabs] or [0])
content=[d for (t,a,b,c,d) in nodes if t.strip() not in tabs and t.strip() and (tabtop==0 or d < tabtop)]
last=max(content) if content else 0
gap=(tabtop-last) if (tabtop and last) else 0
print("%s tabbar_top=%d last_content_bottom=%d gap_px=%d gap_dp=%.1f" % (sys.argv[2], tabtop, last, gap, gap/3.0))
PYSD
      else
        log "svcdetail: $f — مفيش شريط تنقل في الشجرة"
      fi
      shot "$f" || log "svcdetail: لقطة $f ما اتخدتش"
      adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
      adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
    done
  done
  adb shell wm size reset >/dev/null 2>&1
  log "svcdetail: done"
}

scanvault_phase() {
  local th w=320 xy
  adb shell wm size $(( w * 3 ))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for th in light dark; do
    album_set_theme "$th"
    ensure_app || log "scanvault: التطبيق ما فتحش ($th)"
    # ---------- (١) نتيجة المسح: كود مش في الكتالوج ----------
    dump
    tapscroll "دليل المنتجات" >/dev/null 2>&1 || tap "دليل المنتجات" >/dev/null 2>&1 || true
    sleep 10; clear_overlays || true; dump
    probe "S1-scan-unknown-$w-$th" 'دليل المنتجات والبدائل|ابحث بالباركود|الباركود' 20 || true
    # الشريحة بتفتح حقل الكتابة اليدوية فوق القايمة (ProductsScreen: manualOpen)، والحقل بيتfocus لوحده.
    # (main، ٢٥ ديسمبر) الشريحة مرتين فشلت (51779094849 و51780606526): مرة النص راح في خانة البحث
    # ومرة الحقل مافتحش أصلًا. بنضغط بالاسم الحرفي، وبنستنى لحد ما يبقى في الشجرة أكتر من EditText واحد.
    local _try _ne
    for _try in 1 2 3; do
      tapx "أو اكتب أرقام الباركود" >/dev/null 2>&1 || tap "أو اكتب أرقام الباركود" >/dev/null 2>&1 || true
      sleep 3; clear_overlays || true; dump
      _ne=$(grep -c 'class="android.widget.EditText"' /tmp/ui.xml 2>/dev/null || echo 0)
      log "scanvault: عدد خانات الكتابة بعد المحاولة $_try = $_ne ($th)"
      [ "${_ne:-0}" -ge 2 ] && break
    done
    # (main، ٢٥ ديسمبر) خانة الباركود هي الـEditText اللي تحت، مش أول واحدة: أول واحدة هي خانة البحث،
    # والنص راح فيها في رن 51779094849 والفريم طلع قايمة المنتجات بدل نتيجة المسح.
    xy=$(python3 - <<'PY'
import re
try:
    x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
except Exception:
    x=''
best=None
for m in re.finditer(r'<node[^>]*class="android\.widget\.EditText"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x):
    a,b,c,d=map(int,m.groups())
    if best is None or b > best[1]:
        best=(a,b,c,d)
if best:
    print((best[0]+best[2])//2, (best[1]+best[3])//2)
PY
)
    if [ -n "$xy" ]; then adb shell input tap $xy >/dev/null 2>&1; sleep 1; else log "scanvault: حقل الباركود مش في الشجرة ($th)"; fi
    # كود GTIN-13 صحيح رياضيًا (check digit) ومش موجود في كتالوج التطبيق
    adb shell input keyevent KEYCODE_MOVE_END >/dev/null 2>&1
    for _d in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20; do adb shell input keyevent KEYCODE_DEL >/dev/null 2>&1; done
    adb shell input text "9999999999994" >/dev/null 2>&1; sleep 2
    adb shell input keyevent KEYCODE_ESCAPE >/dev/null 2>&1 || true
    dump
    tapx "ابحث بالباركود" >/dev/null 2>&1 || tap "ابحث بالباركود" >/dev/null 2>&1 || true
    sleep 7; clear_overlays || true; dump
    if grep -qF 'بلّغ عن الباركود ده للمراجعة' /tmp/ui.xml 2>/dev/null; then
      log "scanvault: زرار الإبلاغ ظاهر ($th)"
    else
      log "scanvault: زرار الإبلاغ مش في الشجرة ($th) — نص الشاشة: $(tr -d '\n' < /tmp/ui.xml 2>/dev/null | sed 's/<[^>]*>/ /g' | tr -s ' ' | cut -c1-200)"
    fi
    shot "S1-scan-unknown-$w-$th" || log "scanvault: لقطة نتيجة المسح ما اتخدتش ($th)"
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
    # ---------- (٣) الخزنة: ملف المستندات مش قابل للقراءة ----------
    printf 'this is not the vault documents file\n' > /tmp/vault_garbage.json
    adb push /tmp/vault_garbage.json /data/local/tmp/vault_garbage.json >/dev/null 2>&1
    adb shell run-as "$PKG" mkdir -p files >/dev/null 2>&1 || true
    adb shell run-as "$PKG" cp /data/local/tmp/vault_garbage.json files/vault_docs.json >/dev/null 2>&1
    log "scanvault: vault_docs.json bytes=$(adb shell run-as "$PKG" stat -c %s files/vault_docs.json 2>/dev/null | tr -d '\r') ($th)"
    restart_home; sleep 5; clear_overlays || true
    if scroll_until "الخزنة" 12; then tap_scrolled "الخزنة" 3 || true; else log "scanvault: «الخزنة» مش ظهرت على الرئيسية ($th)"; fi
    sleep 5; clear_overlays || true; dump
    if grep -qF 'ملف مستندات الخزنة مش قابل للقراءة' /tmp/ui.xml 2>/dev/null; then
      log "scanvault: كارت الملف التالف ظاهر ($th)"
    else
      log "scanvault: كارت الملف التالف مش في الشجرة ($th) — نص الشاشة: $(tr -d '\n' < /tmp/ui.xml 2>/dev/null | sed 's/<[^>]*>/ /g' | tr -s ' ' | cut -c1-200)"
    fi
    shot "V1-vault-unreadable-$w-$th" || log "scanvault: لقطة الخزنة ما اتخدتش ($th)"
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
  done
  # نضّف الملف عشان أي مرحلة بعدها تلاقي خزنة سليمة
  adb shell run-as "$PKG" rm -f files/vault_docs.json >/dev/null 2>&1 || true
  adb shell wm size reset >/dev/null 2>&1
  log "scanvault: done"
}

# (main، ٢٥ ديسمبر ٢٥) حالات المصحف الثلاث على هيد الريليز، كل واحدة فاز لوحده:
#   a = قاعدة الآيات موجودة + شبكة مقطوعة (حالة المستخدم الحقيقي بعد التحديث)
#   b = القاعدة ناقصة + شبكة مقطوعة
#   c = القاعدة ناقصة + شبكة شغالة
# الحكم على الصورة مش على اللوج: بعد الضغطة بنصوّر الشاشة ونسجّل نص الشجرة، وبنثبت إننا على القارئ
# («صفحة N من المصحف») **قبل** الضغط — الضغطة على شاشة القسم مش اختبار.
netstate() { echo "airplane=$(adb shell settings get global airplane_mode_on 2>/dev/null | tr -d '\r') wifi=$(adb shell dumpsys wifi 2>/dev/null | grep -m1 -o 'Wi-Fi is [a-z]*')"; }
net_off() { adb shell cmd connectivity airplane-mode enable >/dev/null 2>&1; adb shell svc wifi disable >/dev/null 2>&1; adb shell svc data disable >/dev/null 2>&1; sleep 3; }
net_on() { adb shell cmd connectivity airplane-mode disable >/dev/null 2>&1; adb shell svc wifi enable >/dev/null 2>&1; adb shell svc data enable >/dev/null 2>&1; sleep 3; }
open_mushaf_reader() {
  # (main، ٢٥ ديسمبر) الطريق اللي فشل في رنّات ms-a/b/c: دوسة «المصحف» من تاب صلاتك وقعت على
  # **شاشة اتجاه القبلة** (اللوج: «اتجاه القبلة | القاهرة | 136°»)، فالقارئ ما فتحش والصفحات ما اتنزّلتش.
  # الترتيب الصح: تاب صلاتك → أول الشاشة → شيب «المصحف» → نتأكد إننا على شيب المصحف («المصحف كامل»)
  # → «كمّل من هنا» → نتأكد من «صفحة N من المصحف».
  local i=0
  navtab prayer >/dev/null 2>&1 || tap "صلاتك" >/dev/null 2>&1 || true; sleep 4
  scroll_top >/dev/null 2>&1 || true; sleep 2; dump
  if ! grep -qF 'المصحف كامل' /tmp/ui.xml 2>/dev/null; then
    tapx "المصحف" >/dev/null 2>&1 || tap "المصحف" >/dev/null 2>&1 || true
    sleep 6; dump
  fi
  grep -qF 'المصحف كامل' /tmp/ui.xml 2>/dev/null && log "reader: على شيب المصحف" || log "reader: شيب المصحف مش ظاهر — الشاشة: $(texts 2>/dev/null | head -6 | tr '\n' ' ')"
  while [ "$i" -lt 6 ]; do
    dump
    grep -qE 'صفحة [0-9٠-٩]+ من المصحف' /tmp/ui.xml 2>/dev/null && { log "reader: $(grep -o 'صفحة [0-9]* من المصحف' /tmp/ui.xml | head -1)"; return 0; }
    grep -qF 'Viewing full screen' /tmp/ui.xml 2>/dev/null && { log "reader: full screen"; return 0; }
    tap "كمّل من هنا" >/dev/null 2>&1 || true
    sleep 4; dump
    if ! grep -qE 'صفحة [0-9٠-٩]+ من المصحف|Viewing full screen' /tmp/ui.xml 2>/dev/null; then
      tapx "المصحف" >/dev/null 2>&1 || true; sleep 3
    fi
    i=$((i + 1))
  done
  log "reader: مش اتفتح — الشاشة: $(texts 2>/dev/null | head -10 | tr '\n' ' ')"
  return 1
}
press_and_shot() { # press_and_shot <tag>
  local tag=$1
  exit_full_screen || log "$tag: ملء الشاشة ما خرجش"
  dump
  if grep -qE 'صفحة [0-9٠-٩]+ من المصحف' /tmp/ui.xml 2>/dev/null; then
    log "$tag: على القارئ قبل الضغط ✓ ($(grep -o 'صفحة [0-9]* من المصحف' /tmp/ui.xml | head -1))"
  else
    log "$tag: مش على القارئ قبل الضغط — الضغطة مش اختبار"
  fi
  # (main، ٢٥ ديسمبر) التلات ماركرز بتاعة فرع التشخيص: من غير لوج محفوظ في الأرتيفاكت مفيش طريقة
  # نعرف بعد الرن إذا كان openPage اتنادى ولا لأ — الجهاز بيروح مع الرن. بنمسح اللوج قبل الضغط
  # وبنحفظ المفلتر بعده، وبنحفظ كمان لوج التطبيق بالـpid.
  adb logcat -c >/dev/null 2>&1 || true
  adb shell input swipe 585 1250 585 1250 900 >/dev/null 2>&1
  sleep 6
  # (main، ٢٥ ديسمبر) الفلترة على التاج لوحدها رجّعت ملف فاضي في رن 51820225873 (الماركرز ولا سطر،
  # ولوج الـpid كمان فاضي) فماكانش فيه طريقة نعرف إذا التاج اتكتب ولا لأ. بنحفظ **اللوج الخام** كله
  # (٢٠٠٠ سطر) في الأرتيفاكت، ونفلتر بعد الرن مش قبله، ونسجّل الـpid وعدّاد كل ماركر.
  local apid; apid=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')
  echo "pid=$apid" > "$OUT/$tag-markers.txt"
  # (main، ٢٥ ديسمبر) `adb logcat -d -t 2000` رجّع ملف فاضي على الـemulator ده (رن 51821864570)،
  # فالفلاتر كانت بتشتغل على لوج مش موجود أصلًا. بنستخدم `-d` لوحده وبعدين tail.
  adb logcat -d > "$OUT/$tag-rawlog.txt" 2>"$OUT/$tag-rawlog.err" || true
  if [ ! -s "$OUT/$tag-rawlog.txt" ]; then adb shell logcat -d > "$OUT/$tag-rawlog.txt" 2>>"$OUT/$tag-rawlog.err" || true; fi
  tail -2000 "$OUT/$tag-rawlog.txt" > "$OUT/$tag-rawlog.tail" 2>/dev/null && mv "$OUT/$tag-rawlog.tail" "$OUT/$tag-rawlog.txt" || true
  { echo "-- MushafDiag --"; grep -i 'MushafDiag' "$OUT/$tag-rawlog.txt" 2>/dev/null | tail -100;
    echo "-- markers --"; grep -E 'openPage called|readerPage set to|host drawing|host mounted' "$OUT/$tag-rawlog.txt" 2>/dev/null | tail -100;
    echo "-- app pid lines --"; [ -n "$apid" ] && grep -E "^[0-9-]+ [0-9:.]+ +($apid) " "$OUT/$tag-rawlog.txt" 2>/dev/null | tail -200 || echo none; } >> "$OUT/$tag-markers.txt" 2>&1 || true
  cp "$OUT/$tag-rawlog.txt" "$OUT/$tag-applog.txt" 2>/dev/null || true
  log "$tag: ماركرز — $(grep -cE 'openPage called|readerPage set to|host drawing' "$OUT/$tag-markers.txt" 2>/dev/null || echo 0) سطر (openPage=$(grep -c 'openPage called' "$OUT/$tag-markers.txt" 2>/dev/null || echo 0) readerPage=$(grep -c 'readerPage set to' "$OUT/$tag-markers.txt" 2>/dev/null || echo 0) host=$(grep -c 'host drawing' "$OUT/$tag-markers.txt" 2>/dev/null || echo 0))"
  sleep 2; clear_overlays || true; dump
  raw_shot "$tag-press"
  cp /tmp/ui.xml "$OUT/$tag-press.xml" 2>/dev/null || true
  log "$tag: بعد الضغط — $(texts 2>/dev/null | head -12 | tr '\n' ' ')"
}
# (main، ٢٥ ديسمبر) ADBKeyboard: الطريق الوحيد لكتابة عربي من غير `input text` (ASCII بس).
# الرن ده بيحاول **مرة واحدة**: ينزّل الـAPK الرسمي، يفعّله كـIME، يبعت «القاهرة» على خانة المكان،
# ويوري إن النص دخل فعلًا من الشجرة. لو فشل، بيتكتب الفشل بسببه ومش بيكمّل.
adbkb_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  log "adbkb: المواصلات — $(texts 2>/dev/null | head -8 | tr '\n' ' ')"
  tap "من مكان لمكان" >/dev/null 2>&1 || tap "اقترح خط مواصلات" >/dev/null 2>&1 || true
  sleep 4; clear_overlays || true; dump
  log "adbkb: بعد فتح البحث — $(texts 2>/dev/null | head -10 | tr '\n' ' ')"
  # (١) نازل الـAPK الرسمي على الـrunner
  if curl -sSL -o /tmp/ADBKeyboard.apk https://raw.githubusercontent.com/senzhk/ADBKeyBoard/master/ADBKeyboard.apk; then
    log "adbkb: الـAPK نزل — $(stat -c %s /tmp/ADBKeyboard.apk) بايت · sha256=$(sha256sum /tmp/ADBKeyboard.apk | cut -d' ' -f1)"
  else
    log "adbkb: تنزيل الـAPK فشل — مش هكمّل"; LAST_EXPECT_OK=0; return 1
  fi
  adb install -r -t /tmp/ADBKeyboard.apk > "$OUT/adbkb-install.txt" 2>&1 || true
  log "adbkb: install — $(tail -1 "$OUT/adbkb-install.txt" 2>/dev/null)"
  adb shell ime enable com.android.adbkeyboard/.AdbIME > "$OUT/adbkb-ime.txt" 2>&1 || true
  adb shell ime set com.android.adbkeyboard/.AdbIME >> "$OUT/adbkb-ime.txt" 2>&1 || true
  log "adbkb: ime — $(tr '\n' ' ' < "$OUT/adbkb-ime.txt" 2>/dev/null | head -c 200)"
  # (٢) دوسة على خانة المكان، والتأكد إن المؤشر جواها
  tapclass EditText >/dev/null 2>&1 || log "adbkb: مفيش EditText في الشجرة"
  sleep 3; dump
  log "adbkb: بعد دوسة الخانة — focus=$(grep -o 'focused="true"[^>]*class="[^"]*"' /tmp/ui.xml 2>/dev/null | head -1)"
  # (٣) الكتابة بالبث
  adb shell am broadcast -a ADB_INPUT_TEXT --es msg 'القاهرة' > "$OUT/adbkb-broadcast.txt" 2>&1 || true
  log "adbkb: broadcast — $(tr '\n' ' ' < "$OUT/adbkb-broadcast.txt" 2>/dev/null | head -c 200)"
  sleep 4; dump
  cp /tmp/ui.xml "$OUT/adbkb-typed.xml" 2>/dev/null || true
  if grep -qF 'القاهرة' /tmp/ui.xml 2>/dev/null; then
    log "adbkb: النص دخل ✓ — الشجرة فيها «القاهرة»"
  else
    log "adbkb: النص ما دخلش — الشجرة: $(texts 2>/dev/null | head -14 | tr '\n' ' ')"
  fi
  raw_shot "adbkb-typed"
  # (٤) اقتراحات؟ دوس أول واحد واقرأ النتايج
  local sug
  for sug in "القاهرة" "القاهره" "محافظة القاهرة"; do
    if tap "$sug" >/dev/null 2>&1; then log "adbkb: اتختار «$sug»"; sleep 4; break; fi
  done
  local w=0
  while [ "$w" -lt 6 ]; do
    dump
    grep -qE 'رحلة|رحلات|خطوط|نتائج|الأسرع|الأرخص' /tmp/ui.xml 2>/dev/null && break
    sleep 5; w=$((w + 1))
  done
  log "adbkb: بعد الاختيار — $(texts 2>/dev/null | head -16 | tr '\n' ' ')"
  raw_shot "adbkb-results"
  log "adbkb: done"
}
# (main، ٢٥ ديسمبر ٧:٥٨) MUSHAF_TRACE على الهيد d2ecca26: الحالة زي ما الـnative طلب بالحرف —
# تجهيز أونلاين لحد ما القاعدة والصفحات تخلص، قطع الشبكة، `logcat -c`، **دوسة واحدة** على «كمّل من هنا»،
# ٣ ثواني، لقطة، وبعدها اللوج: `adb logcat -v threadtime -s MUSHAF_TRACE:I AndroidRuntime:E` من غير `-t`.
mstrace_phase() {
  set_lang light ar
  net_on
  printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string><string name="rafeeq_last_mushaf_page">604</string></map>' > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  restart_home; sleep 5; clear_overlays || true
  navtab prayer >/dev/null 2>&1 || tap "صلاتك" >/dev/null 2>&1 || true; sleep 4
  scroll_top >/dev/null 2>&1 || true; sleep 2; dump
  if ! grep -qE 'المصحف كامل|كمّل من هنا|صفحة محفوظة أوفلاين|استكمال القراءة' /tmp/ui.xml 2>/dev/null; then
    tapx "المصحف" >/dev/null 2>&1 || tap "المصحف" >/dev/null 2>&1 || true; sleep 6; dump
  fi
  if ! grep -qE 'المصحف كامل|كمّل من هنا|صفحة محفوظة أوفلاين|استكمال القراءة' /tmp/ui.xml 2>/dev/null; then
    log "mstrace: wrong screen — كارت المصحف مش في الشجرة: $(texts 2>/dev/null | head -12 | tr '\n' ' ')"
    raw_shot "mstrace-wrongscreen" || true; LAST_EXPECT_OK=0; return 1
  fi
  log "mstrace: على شيب المصحف ✓ — $(netstate)"
  tap "كمّل تحميل المصحف" >/dev/null 2>&1 && log "mstrace: دوسنا «كمّل تحميل المصحف»" || log "mstrace: زرار التحميل مش في الشجرة"
  sleep 8; dump
  open_mushaf_reader || log "mstrace: القارئ مش اتفتح بعد بدء التحميل"
  ayahinfo_wait 120 5 || log "mstrace: قاعدة الآيات ماوصلتش في ١٠ دقايق ($(ayahinfo_bytes))"
  { echo "--- ayahinfo bytes: $(ayahinfo_bytes) ---"; echo "--- عدد ملفات mushaf: $(adb shell run-as "$PKG" ls -R files/mushaf 2>/dev/null | wc -l) ---"; adb shell run-as "$PKG" ls -laR files cache databases shared_prefs 2>&1; } > "$OUT/mstrace-datatree.txt" 2>&1 || true
  log "mstrace: الداتا — ayahinfo=$(ayahinfo_bytes) · $(grep -c . "$OUT/mstrace-datatree.txt" 2>/dev/null || echo 0) سطر في ms-a-datatree"
  # (٢) قطع الشبكة وإعادة التشغيل — البوابة تاني قبل أي دوسة
  net_off
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  restart_home; sleep 4; clear_overlays || true
  navtab prayer >/dev/null 2>&1 || tap "صلاتك" >/dev/null 2>&1 || true; sleep 4
  scroll_top >/dev/null 2>&1 || true; sleep 2; dump
  if ! grep -qE 'المصحف كامل|كمّل من هنا|صفحة محفوظة أوفلاين|استكمال القراءة' /tmp/ui.xml 2>/dev/null; then
    tapx "المصحف" >/dev/null 2>&1 || true; sleep 6; dump
  fi
  if ! grep -qE 'المصحف كامل|كمّل من هنا|صفحة محفوظة أوفلاين|استكمال القراءة' /tmp/ui.xml 2>/dev/null; then
    log "mstrace: wrong screen بعد قطع الشبكة — مش هندوس: $(texts 2>/dev/null | head -12 | tr '\n' ' ')"
    raw_shot "mstrace-wrongscreen" || true; LAST_EXPECT_OK=0; return 1
  fi
  log "mstrace: على شيب المصحف قبل الضغطة ✓ — $(netstate)"
  cp /tmp/ui.xml "$OUT/mstrace-before-press.xml" 2>/dev/null || true
  # (٣) دوسة واحدة، لوج نضيف قبلها، ولقطة بعد ٣ ثواني
  adb logcat -c >/dev/null 2>&1 || log "mstrace: logcat -c فشل"
  tap "كمّل من هنا" >/dev/null 2>&1 && log "mstrace: دوسة واحدة على «كمّل من هنا»" || log "mstrace: «كمّل من هنا» مش في الشجرة"
  sleep 3
  raw_shot "mstrace-press"
  adb logcat -d -v threadtime -s MUSHAF_TRACE:I AndroidRuntime:E > "$OUT/mstrace-trace.txt" 2>&1 || true
  log "mstrace: اللوج — $(wc -l < "$OUT/mstrace-trace.txt" 2>/dev/null || echo 0) سطر"
  grep -m1 'MUSHAF_TRACE' "$OUT/mstrace-trace.txt" 2>/dev/null | tee "$OUT/mstrace-line.txt" || log "mstrace: مفيش سطر MUSHAF_TRACE"
  grep -m3 'AndroidRuntime' "$OUT/mstrace-trace.txt" 2>/dev/null | tee "$OUT/mstrace-crash.txt" || true
  dump; cp /tmp/ui.xml "$OUT/mstrace-after-press.xml" 2>/dev/null || true
  log "mstrace: بعد الضغطة — $(texts 2>/dev/null | head -12 | tr '\n' ' ')"
  log "mstrace: done"
}
# (main، ٢٥ ديسمبر ٨:٠٩) حالة أحمد بالحرف: ٦٠٤ صفحة نازلة، نشيل ٣٤ صفحة (005..038) ⇒ ٥٧٠/٦٠٤،
# والقاعدة تفضل. بعدها إعادة تشغيل، قطع الشبكة، `logcat -c`، **دوسة واحدة** على «كمّل من هنا»، ٣ ثواني.
# ونسجّل الصفحة المطلوبة والصفحة اللي فتحت. اللوج بيتجرّب تلات طرق قبل ما نقول فاضي.
pages_count() { adb shell run-as "$PKG" ls files/mushaf/pages 2>/dev/null | tr -d '\r' | grep -c . ; }
ms570_phase() {
  set_lang light ar
  net_on
  # صفحة الاستئناف المطلوبة = ١، عشان نقدر نقول المطلوب واللي فتح
  printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string><string name="rafeeq_last_mushaf_page">1</string><string name="rfq_wird_last_read">1</string></map>' > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  restart_home; sleep 5; clear_overlays || true
  navtab prayer >/dev/null 2>&1 || tap "صلاتك" >/dev/null 2>&1 || true; sleep 4
  scroll_top >/dev/null 2>&1 || true; sleep 2; dump
  if ! grep -qE 'المصحف كامل|كمّل من هنا|صفحة محفوظة أوفلاين|استكمال القراءة' /tmp/ui.xml 2>/dev/null; then
    tapx "المصحف" >/dev/null 2>&1 || tap "المصحف" >/dev/null 2>&1 || true; sleep 6; dump
  fi
  if ! grep -qE 'المصحف كامل|كمّل من هنا|صفحة محفوظة أوفلاين|استكمال القراءة' /tmp/ui.xml 2>/dev/null; then
    log "ms570: wrong screen — كارت المصحف مش في الشجرة: $(texts 2>/dev/null | head -12 | tr '\n' ' ')"
    raw_shot "ms570-wrongscreen" || true; LAST_EXPECT_OK=0; return 1
  fi
  log "ms570: على شيب المصحف ✓ · الصفحة المطلوبة=1"
  tap "كمّل تحميل المصحف" >/dev/null 2>&1 && log "ms570: دوسنا «كمّل تحميل المصحف»" || log "ms570: زرار التحميل مش في الشجرة"
  local i=0 n=0
  while [ "$i" -lt 36 ]; do
    n=$(pages_count); log "ms570: صفحات $n/604 (ayahinfo=$(ayahinfo_bytes))"
    [ "${n:-0}" -ge 604 ] && [ "$(ayahinfo_bytes)" -gt 100000 ] && break
    sleep 5; i=$((i + 1))
  done
  log "ms570: التنزيل وقف على $n صفحة · ayahinfo=$(ayahinfo_bytes)"
  # (١) نشيل ٣٤ صفحة بالظبط ⇒ ٥٧٠
  # (main، ٢٥ ديسمبر ٨:٤٢) الحذف بـ`run-as sh -c` فشل في رن 51829348932 (العدّ فضل ٦٠٤)، فبقى لوب
  # من الهوست، ملف ملف، وبعدها تأكيد العدّ.
  local d
  for d in $(seq 5 38); do
    adb shell run-as "$PKG" rm -f "files/mushaf/pages/$(printf '%03d' "$d").png" >/dev/null 2>&1 || true
  done
  local after; after=$(pages_count)
  log "ms570: بعد الحذف — $after صفحة (المطلوب 570)"
  # (٢) الكارت بيقول ٥٧٠؟ إعادة تشغيل وقراءة الشجرة
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  restart_home; sleep 4; clear_overlays || true
  navtab prayer >/dev/null 2>&1 || true; sleep 4; scroll_top >/dev/null 2>&1 || true; sleep 2; dump
  log "ms570: الشاشة بعد الحذف — $(texts 2>/dev/null | head -14 | tr '\n' ' ')"
  grep -oE '[0-9]+ ?/ ?604|604 صفحة|صفحة [0-9]+ من المصحف' /tmp/ui.xml 2>/dev/null | head -3 | tee "$OUT/ms570-card.txt" || true
  if ! grep -qE 'المصحف كامل|كمّل من هنا|صفحة محفوظة أوفلاين|استكمال القراءة' /tmp/ui.xml 2>/dev/null; then
    tapx "المصحف" >/dev/null 2>&1 || true; sleep 6; dump
  fi
  # (٣) قطع الشبكة وإعادة تشغيل وبوابة
  net_off
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  restart_home; sleep 4; clear_overlays || true
  navtab prayer >/dev/null 2>&1 || true; sleep 4; scroll_top >/dev/null 2>&1 || true; sleep 2; dump
  if ! grep -qE 'المصحف كامل|كمّل من هنا|صفحة محفوظة أوفلاين|استكمال القراءة' /tmp/ui.xml 2>/dev/null; then
    tapx "المصحف" >/dev/null 2>&1 || true; sleep 6; dump
  fi
  if ! grep -qE 'المصحف كامل|كمّل من هنا|صفحة محفوظة أوفلاين|استكمال القراءة' /tmp/ui.xml 2>/dev/null; then
    log "ms570: wrong screen بعد قطع الشبكة — مش هندوس: $(texts 2>/dev/null | head -12 | tr '\n' ' ')"
    raw_shot "ms570-wrongscreen" || true; LAST_EXPECT_OK=0; return 1
  fi
  log "ms570: على شيب المصحف قبل الضغطة ✓ · $(netstate) · صفحات=$after"
  cp /tmp/ui.xml "$OUT/ms570-before-press.xml" 2>/dev/null || true
  # (٤) دوسة واحدة + ٣ ثواني + لقطة
  adb logcat -c >/dev/null 2>&1 || log "ms570: logcat -c فشل"
  # (main، ٢٥ ديسمبر ٨:١٦) على b80a5617 الكارت بيقول «المصحف ناقص — نزّل باقي الصفحات»، فالدوسة
  # بتجرّب النصوص المحتملة بالترتيب، وبتقول أي واحد اشتغل — **دوسة واحدة بس**.
  local tapped=""
  for t in "كمّل من هنا" "نزّل باقي الصفحات" "كمّل تحميل المصحف" "المصحف ناقص" "استكمال القراءة والتدبر"; do
    if tap "$t" >/dev/null 2>&1; then tapped="$t"; break; fi
  done
  log "ms570: دوسة واحدة على «${tapped:-مفيش}»"
  sleep 3
  raw_shot "ms570-press"
  # (٥) اللوج: تلات طرق
  adb logcat -d -v threadtime > "$OUT/ms570-log-a.txt" 2>&1 || true
  [ -s "$OUT/ms570-log-a.txt" ] || adb shell "logcat -d -v threadtime" > "$OUT/ms570-log-a.txt" 2>&1 || true
  [ -s "$OUT/ms570-log-a.txt" ] || adb shell "su 0 logcat -d -v threadtime" > "$OUT/ms570-log-a.txt" 2>&1 || true
  log "ms570: اللوج — $(wc -l < "$OUT/ms570-log-a.txt" 2>/dev/null || echo 0) سطر"
  grep -m3 'MUSHAF_TRACE' "$OUT/ms570-log-a.txt" 2>/dev/null | tee "$OUT/ms570-line.txt" || log "ms570: مفيش سطر MUSHAF_TRACE في اللوج"
  dump; cp /tmp/ui.xml "$OUT/ms570-after-press.xml" 2>/dev/null || true
  log "ms570: بعد الضغطة — $(texts 2>/dev/null | head -12 | tr '\n' ' ')"
  grep -oE 'صفحة [0-9]+ من المصحف' /tmp/ui.xml 2>/dev/null | head -1 | tee "$OUT/ms570-opened-page.txt" || true
  # الحكم اللي main طلبه: ناقص + زرار تحميل جوّه القارئ، ومش «تحقّق من الاتصال»
  { echo "--- ms570 verdict ---"
    for w in "المصحف ناقص" "نزّل باقي الصفحات" "باقي الصفحات" "تحقّق من الاتصال" "تحقق من الاتصال" "لا يوجد اتصال" "التفسير الميسر" "صفحة [0-9]+ من المصحف"; do
      n=$(grep -cE "$w" /tmp/ui.xml 2>/dev/null || echo 0); echo "$w = $n";
    done
  } | tee "$OUT/ms570-verdict.txt" || true
  { echo "--- ayahinfo: $(ayahinfo_bytes) · pages: $(pages_count) ---"; adb shell run-as "$PKG" ls -laR files/mushaf 2>&1; } > "$OUT/ms570-datatree.txt" 2>&1 || true
  log "ms570: done"
}
# (main، ٢٥ ديسمبر ٨:١٨) تلات فريمات للأحمد: كارت ٥٧٠ قبل الضغطة · القارئ بعد الضغطة · الزرار اللي جوّاه.
ms570b_phase() {
  set_lang light ar
  net_on
  printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string><string name="rafeeq_last_mushaf_page">1</string><string name="rfq_wird_last_read">1</string></map>' > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  restart_home; sleep 5; clear_overlays || true
  navtab prayer >/dev/null 2>&1 || tap "صلاتك" >/dev/null 2>&1 || true; sleep 4
  scroll_top >/dev/null 2>&1 || true; sleep 2; dump
  if ! grep -qE 'المصحف كامل|كمّل من هنا|صفحة محفوظة أوفلاين|استكمال القراءة' /tmp/ui.xml 2>/dev/null; then
    tapx "المصحف" >/dev/null 2>&1 || true; sleep 6; dump
  fi
  log "ms570b: التجهيز — $(texts 2>/dev/null | head -10 | tr '\n' ' ')"
  tap "كمّل تحميل المصحف" >/dev/null 2>&1 || tap "كمّل من هنا" >/dev/null 2>&1 || true
  local i=0 n=0
  while [ "$i" -lt 36 ]; do
    n=$(pages_count); [ "${n:-0}" -ge 604 ] && [ "$(ayahinfo_bytes)" -gt 100000 ] && break
    sleep 5; i=$((i + 1))
  done
  log "ms570b: التنزيل — $n صفحة · ayahinfo=$(ayahinfo_bytes)"
  # (main، ٢٥ ديسمبر ٨:٥٥) رن 51831141371: الحذف نجح (٥٧٠) بس الكارت فضل يقول «604 صفحة محفوظة أوفلاين» —
  # التطبيق رجّع الـ٣٤ صفحة لأنه كان **أونلاين** وقت إعادة التشغيل. فالحذف بقى **بعد قطع الشبكة**.
  net_off
  log "ms570b: قطعنا الشبكة قبل الحذف — $(netstate)"
  local d
  for d in $(seq 5 38); do
    adb shell run-as "$PKG" rm -f "files/mushaf/pages/$(printf '%03d' "$d").png" >/dev/null 2>&1 || true
  done
  log "ms570b: بعد الحذف — $(pages_count) صفحة (المطلوب 570)"
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  restart_home; sleep 4; clear_overlays || true
  navtab prayer >/dev/null 2>&1 || true; sleep 4; scroll_top >/dev/null 2>&1 || true; sleep 2; dump
  if ! grep -qE 'المصحف كامل|كمّل من هنا|صفحة محفوظة أوفلاين|استكمال القراءة|المصحف ناقص' /tmp/ui.xml 2>/dev/null; then
    tapx "المصحف" >/dev/null 2>&1 || true; sleep 6; dump
  fi
  raw_shot "ms570b-card"
  cp /tmp/ui.xml "$OUT/ms570b-card.xml" 2>/dev/null || true
  log "ms570b: فريم الكارت — $(texts 2>/dev/null | head -12 | tr '\n' ' ')"
  grep -oE '[0-9]+ ?/ ?604|[0-9]+ صفحة محفوظة|المصحف ناقص|نزّل باقي الصفحات' /tmp/ui.xml 2>/dev/null | head -5 | tee "$OUT/ms570b-card-text.txt" || true
  cp /tmp/ui.xml "$OUT/ms570b-before-press.xml" 2>/dev/null || true
  adb logcat -c >/dev/null 2>&1 || true
  local tapped=""
  for t in "كمّل من هنا" "نزّل باقي الصفحات" "كمّل تحميل المصحف" "المصحف ناقص" "استكمال القراءة والتدبر"; do
    if tap "$t" >/dev/null 2>&1; then tapped="$t"; break; fi
  done
  log "ms570b: دوسة واحدة على «${tapped:-مفيش}»"
  sleep 3
  dump
  if grep -qF 'GOT IT' /tmp/ui.xml 2>/dev/null; then
    tapx "GOT IT" >/dev/null 2>&1 || tap "GOT IT" >/dev/null 2>&1 || true
    log "ms570b: دوسنا GOT IT (طبقة ملء الشاشة)"; sleep 2; dump
  fi
  raw_shot "ms570b-reader"
  cp /tmp/ui.xml "$OUT/ms570b-reader.xml" 2>/dev/null || true
  log "ms570b: بعد الضغطة — $(texts 2>/dev/null | head -16 | tr '\n' ' ')"
  grep -oE 'صفحة [0-9]+ من المصحف' /tmp/ui.xml 2>/dev/null | head -1 | tee "$OUT/ms570b-opened-page.txt" || true
  { echo "--- ms570b verdict ---"
    for w in "المصحف ناقص" "نزّل باقي الصفحات" "باقي الصفحات" "تحقّق من الاتصال" "تحقق من الاتصال" "لا يوجد اتصال" "التفسير الميسر" "صفحة [0-9]+ من المصحف"; do
      n=$(grep -cE "$w" /tmp/ui.xml 2>/dev/null || echo 0); echo "$w = $n";
    done
  } | tee "$OUT/ms570b-verdict.txt" || true
  local b=0
  for b in 1 2 3; do
    dump
    grep -qE 'نزّل باقي الصفحات|استكمال التحميل' /tmp/ui.xml 2>/dev/null && break
    adb shell input swipe 585 1700 585 900 300 >/dev/null 2>&1 || true; sleep 2
  done
  raw_shot "ms570b-button"
  cp /tmp/ui.xml "$OUT/ms570b-button.xml" 2>/dev/null || true
  log "ms570b: فريم الزرار — $(texts 2>/dev/null | head -18 | tr '\n' ' ')"
  { echo "--- ms570b verdict بعد التمرير ---"
    for w in "المصحف ناقص" "نزّل باقي الصفحات" "باقي الصفحات" "تحقّق من الاتصال" "تحقق من الاتصال" "التفسير الميسر" "صفحة [0-9]+ من المصحف"; do
      n=$(grep -cE "$w" /tmp/ui.xml 2>/dev/null || echo 0); echo "$w = $n";
    done
  } | tee -a "$OUT/ms570b-verdict.txt" || true
  adb logcat -d -v threadtime > "$OUT/ms570b-log.txt" 2>&1 || true
  log "ms570b: اللوج — $(wc -l < "$OUT/ms570b-log.txt" 2>/dev/null || echo 0) سطر"
  log "ms570b: done"
}
# (main، ٢٥ ديسمبر ٩:١٠) تلات دوسات في نفس الحالة (٥٧٠/٦٠٤ أوفلاين) عشان نعرف فين بالظبط بيتقطع:
# (١) «كمّل تحميل المصحف» (الكارت الكبير) · (٢) «انتقال سريع للسورة» + اختيار سورة بالدوس · (٣) «التفسير الميسر».
# (main، ٢٥ ديسمبر ٩:٢٠) البروتوكول الإلزامي: إثبات الـAPK المثبّت مش الختم.
# (main، ٢٥ ديسمبر ٩:٢٦) الدوس بالتاج (testTag) بدل النص — أدق ومش بيتأثر بالتمرير.
tapres() { # tapres <tag-substring>
  local xy
  xy=$(python3 - /tmp/ui.xml "$1" <<'PYT'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
for n in root.iter('node'):
    rid = (n.get('resource-id') or '')
    if sys.argv[2] and sys.argv[2] in rid:
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            print(x1, y1, x2, y2, (x1 + x2) // 2, (y1 + y2) // 2); break
PYT
)
  [ -n "${xy:-}" ] || return 1
  set -- $xy
  local x1=$1 y1=$2 x2=$3 y2=$4 cx=$5 cy=$6 inside=false
  [ "$cx" -ge "$x1" ] && [ "$cx" -le "$x2" ] && [ "$cy" -ge "$y1" ] && [ "$cy" -le "$y2" ] && inside=true
  log "tapres: bounds=[$x1,$y1][$x2,$y2] tap=($cx,$cy) inside=$inside"
  [ "$inside" = "true" ] || return 1
  adb shell input tap "$cx" "$cy"
}
apk_proof() {
  APK_PROOF_OK=0
  local built bsha dev dsha naqis
  built=$(ls app/build/outputs/apk/*/debug/*.apk 2>/dev/null | head -1)
  if [ -z "${built:-}" ]; then log "apk-proof: مفيش APK مبني في الشجرة"; return 1; fi
  bsha=$(sha256sum "$built" | cut -d' ' -f1)
  dev=$(adb shell pm path "$PKG" 2>/dev/null | tr -d '\r' | sed -n 's/^package://p' | head -1)
  if [ -z "${dev:-}" ]; then log "apk-proof: pm path فاضي"; return 1; fi
  adb pull "$dev" /tmp/device-base.apk >/dev/null 2>&1 || { log "apk-proof: سحب base.apk فشل"; return 1; }
  dsha=$(sha256sum /tmp/device-base.apk | cut -d' ' -f1)
  # (main، ٢٥ ديسمبر ٩:٤٤) الفحص القديم كان بيفكّ الـdex بـ`unzip` وطلع صفر ملفات على رنر
  # 51836366973 مع إن النص موجود (أكدته من نفس الأرتيفاكت). بقى بيثق في python3 zipfile.
  python3 - "$built" > /tmp/dexchk.txt <<'PYDEX'
import sys, zipfile
want = 'المصحف ناقص'.encode('utf-8')
hits = []
with zipfile.ZipFile(sys.argv[1]) as z:
    for n in z.namelist():
        if n.startswith('classes') and n.endswith('.dex'):
            try:
                if want in z.read(n):
                    hits.append(n)
            except Exception:
                pass
print('\n'.join(hits))
PYDEX
  [ -s /tmp/dexchk.txt ] || : > /tmp/dexchk.txt
  naqis=$(wc -l < /tmp/dexchk.txt 2>/dev/null || echo 0)
  { echo "built_sha=$bsha"; echo "device_sha=$dsha"; echo "device_path=$dev";
    echo "dex_naqis_files=$naqis"; cat /tmp/dexchk.txt 2>/dev/null; } | tee "$OUT/apk-proof.txt"
  log "apk-proof: built=$bsha · device=$dsha · naqis_dex=$naqis"
  if [ "$bsha" != "$dsha" ]; then log "apk-proof: FAILED — المثبّت مش المبني"; return 1; fi
  if [ "${naqis:-0}" = "0" ]; then log "apk-proof: FAILED — «المصحف ناقص» مش في ديكس الـAPK"; return 1; fi
  APK_PROOF_OK=1
  log "apk-proof: OK — المثبّت هو المبني، وفيه نص الإصلاح"
  return 0
}
assert_incomplete_card() {
  local tag=$1 missing=1 taf=0
  grep -qE 'ناقص' /tmp/ui.xml 2>/dev/null && missing=0
  grep -qF 'التفسير الميسر' /tmp/ui.xml 2>/dev/null && taf=1
  { echo "--- assert $tag ---"; echo "card_says_naqis=$([ $missing = 0 ] && echo yes || echo no)";
    echo "tafsir_present=$taf"; } | tee "$OUT/$tag-assert.txt"
  log "$tag: الحاجز — ناقص=$([ $missing = 0 ] && echo yes || echo no) · التفسير_الميسر=$taf"
  if [ "$missing" != "0" ] || [ "$taf" != "0" ]; then
    log "$tag: ASSERTION FAILED — الشجرة مش شجرة الهيد المطلوب (ناقص=$missing tafsir=$taf) · الرن مرفوض"
    LAST_EXPECT_OK=0
    return 1
  fi
  return 0
}
# (main، ٢٥ ديسمبر ٩:٥٩) الاختبار الأخير: الصفحة المطلوبة نفسها ناقصة — بنمسح ١..٣٤ (بدل ٥..٣٨)
# (main، ٢٥ ديسمبر ١١:٠٢) أربع فريمات للمواصلات على نفس الهيد: النتايج · شيت الفلتر · قايمة المحطات/المدن · منتقي التاريخ.
# (main، ٢٥ ديسمبر ١١:٠٢) فريم واحد بس: شيت الفلترة مفتوح على القطارات.
# (main، ٢٥ ديسمبر ١١:١٢) منتقي التاريخ: عربي · سهم الشهر الجاي · إنجليزي.
# (main، ٢٥ ديسمبر ١١:٣٥) منتقي التاريخ — بنفتحه من خانة التاريخ نفسها.
# (main، ٢٥ ديسمبر ١١:٤٥) الدوس على الصف القابل للدوس اللي جواه النص.
tap_into() { # tap_into <text>
  local out
  out=$(python3 - /tmp/ui.xml "$1" <<'PYT'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
want = sys.argv[2]
def bd(n):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    return tuple(map(int, m.groups())) if m else None
target = None
for n in root.iter('node'):
    if want in (n.get('text') or ''):
        b = bd(n)
        if b:
            target = b; break
if not target:
    print('NOTEXT'); raise SystemExit
cx, cy = (target[0] + target[2]) // 2, (target[1] + target[3]) // 2
best = None
for n in root.iter('node'):
    if (n.get('clickable') or '') != 'true':
        continue
    b = bd(n)
    if not b:
        continue
    x1, y1, x2, y2 = b
    if x1 <= cx <= x2 and y1 <= cy <= y2:
        area = (x2 - x1) * (y2 - y1)
        if best is None or area < best[0]:
            best = (area, b)
if not best:
    print('NOCLICK %d %d' % (cx, cy)); raise SystemExit
x1, y1, x2, y2 = best[1]
print('OK %d %d %d %d %d %d' % (x1, y1, x2, y2, (x1 + x2) // 2, (y1 + y2) // 2))
PYT
)
  case "$out" in
    OK*) set -- $out; log "tap_into: clickable=[$2,$3][$4,$5] tap=($6,$7)"; adb shell input tap "$6" "$7" ;;
    NOCLICK*) set -- $out; log "tap_into: مفيش عقدة قابلة للدوس جوه ($2,$3)"; return 1 ;;
    *) log "tap_into: النص «$1» مش في الشجرة"; return 1 ;;
  esac
}
# (main، ٢٥ ديسمبر ١١:٥٢) الدوس على حاجة عن طريق الـcontent-desc (زي سهم الشهر) — الأب القابل للدوس أو مركزها.
tap_desc() { # tap_desc <desc substring>
  local out
  out=$(python3 - /tmp/ui.xml "$1" <<'PYD'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
want = sys.argv[2]
parent = {c: p for p in root.iter('node') for c in p}
def bd(n):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    return tuple(map(int, m.groups())) if m else None
hit = None
for n in root.iter('node'):
    if want in (n.get('content-desc') or ''):
        hit = n; break
if hit is None:
    print('NODESC'); raise SystemExit
cur = hit; best = None
while cur is not None:
    if (cur.get('clickable') or '') == 'true' and bd(cur):
        best = bd(cur); break
    cur = parent.get(cur)
b = best or bd(hit)
if not b:
    print('NOBOUNDS'); raise SystemExit
x1, y1, x2, y2 = b
print('OK %d %d %d %d %d %d' % (x1, y1, x2, y2, (x1 + x2) // 2, (y1 + y2) // 2))
PYD
)
  case "$out" in
    OK*) set -- $out; log "tap_desc: [$2,$3][$4,$5] tap=($6,$7)"; adb shell input tap "$6" "$7" ;;
    *) log "tap_desc: «$1» مش في الشجرة ($out)"; return 1 ;;
  esac
}
dates2_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  local lang
  for lang in ar en; do
    set_lang light $lang
    restart_home; sleep 5; clear_overlays || true
    navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
    tap "القطارات" >/dev/null 2>&1 || tap "Trains" >/dev/null 2>&1 || log "dates2($lang): تاب القطارات مش في الشجرة"
    sleep 4; clear_overlays || true; dump
    log "dates2($lang): الفورم — $(texts 2>/dev/null | head -14 | tr '\n' ' ')"
    local opened=0 t
    for t in "26 ديسمبر" "26 December" "يوم السفر" "Travel date" "النهارده" "Today"; do
      if tap "$t" >/dev/null 2>&1; then opened=1; log "dates2($lang): دوسنا «$t»"; break; fi
    done
    [ "$opened" = 0 ] && log "dates2($lang): مفيش خانة تاريخ في الشجرة"
    sleep 4; clear_overlays || true; dump
    raw_shot "dates2-$lang"
    cp /tmp/ui.xml "$OUT/dates2-$lang.xml" 2>/dev/null || true
    log "dates2($lang): بعد الفتح — $(texts 2>/dev/null | head -40 | tr '\n' ' ')"
    { echo "--- منتقي $lang ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -100; } > "$OUT/dates2-$lang.txt" 2>&1 || true
    python3 - /tmp/ui.xml > "$OUT/dates2-$lang-nodes.txt" 2>&1 <<'PYN'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
for n in root.iter('node'):
    if (n.get('clickable') or '') != 'true':
        continue
    b = n.get('bounds') or ''
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', b)
    if not m:
        continue
    x1, y1, x2, y2 = map(int, m.groups())
    print("y=%d x=%d bounds=%s desc=%r text=%r cls=%s" % (y1, x1, b, n.get('content-desc') or '', n.get('text') or '', (n.get('class') or '').split('.')[-1]))
PYN
    log "dates2($lang): عقد قابلة للدوس — $(head -8 "$OUT/dates2-$lang-nodes.txt" | tr '\n' ' ; ')"
    local cx
    cx=$(python3 - "$OUT/dates2-$lang-nodes.txt" <<'PYC'
import re, sys
for ln in open(sys.argv[1], encoding='utf-8'):
    m = re.search(r'bounds=\[(\d+),(\d+)\]\[(\d+),(\d+)\]', ln)
    if not m:
        continue
    x1, y1, x2, y2 = map(int, m.groups())
    if y1 < 600:
        print((x1 + x2) // 2, (y1 + y2) // 2); break
PYC
)
    if [ -n "${cx:-}" ]; then
      set -- $cx
      log "dates2($lang): بندوس على ($1,$2) — أول عقدة قابلة للدوس فوق ٦٠٠"
      adb shell input tap "$1" "$2" >/dev/null 2>&1 || true
      sleep 3; clear_overlays || true; dump
      raw_shot "dates2-$lang-next"
      cp /tmp/ui.xml "$OUT/dates2-$lang-next.xml" 2>/dev/null || true
      log "dates2($lang): بعد الدوسة — $(texts 2>/dev/null | head -22 | tr '\n' ' ')"
      { echo "--- بعد دوسة السهم $lang ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -24; } > "$OUT/dates2-$lang-next.txt" 2>&1 || true
    else
      log "dates2($lang): مفيش عقدة قابلة للدوس فوق ٦٠٠"
    fi
    adb shell input keyevent 4 >/dev/null 2>&1; sleep 2
  done
  log "dates2: done"
}
# (main، ٢٥ ديسمبر ١١:٣٥) قايمة المحطات/المدن: من صف «محطة القيام» نفسه.
# (main، ٢٥ ديسمبر ١١:٤٦) قايمة المحطات: الدوس على الصف القابل للدوس اللي جواه «محطة القيام».
cities3_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  tap "القطارات" >/dev/null 2>&1 || log "cities3: تاب القطارات مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  tap_into "محطة القيام" || tap_into "القاهرة" || log "cities3: مفيش صف محطة"
  sleep 4; clear_overlays || true; dump
  raw_shot "cities3-list"
  cp /tmp/ui.xml "$OUT/cities3-list.xml" 2>/dev/null || true
  log "cities3: القايمة — $(texts 2>/dev/null | head -60 | tr '\n' ' ')"
  { echo "--- قايمة المحطات ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -140; } > "$OUT/cities3-list.txt" 2>&1 || true
  log "cities3: done"
}
# (main، ٢٥ ديسمبر ١١:٥٢) منتقي التاريخ: نسحب الشيت لفوق عشان الشبكة تبان، والسهم بالـdesc، وإنجليزي من حالة نضيفة.
dates3_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  tap "القطارات" >/dev/null 2>&1 || log "dates3(ar): تاب القطارات مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  local ok=0 d
  for d in "26 ديسمبر" "النهارده" "بكرة" "اليوم"; do
    if tap "$d" >/dev/null 2>&1; then ok=1; log "dates3(ar): دوسنا «$d»"; break; fi
  done
  [ "$ok" = 0 ] && log "dates3(ar): مفيش خانة تاريخ"
  sleep 4; clear_overlays || true; dump
  raw_shot "dates3-ar-top"
  adb shell input swipe 585 2300 585 1400 400 >/dev/null 2>&1; sleep 3; clear_overlays || true; dump
  raw_shot "dates3-ar-grid"
  cp /tmp/ui.xml "$OUT/dates3-ar-grid.xml" 2>/dev/null || true
  { echo "--- شبكة ar ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -160; } > "$OUT/dates3-ar-grid.txt" 2>&1 || true
  log "dates3(ar): الشبكة — $(texts 2>/dev/null | head -50 | tr '\n' ' ')"
  tap_desc "الشهر اللي جاي" || log "dates3(ar): مفيش سهم الشهر الجاي"
  sleep 3; clear_overlays || true; dump
  raw_shot "dates3-ar-next"
  { echo "--- بعد سهم ar ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -40; } > "$OUT/dates3-ar-next.txt" 2>&1 || true
  log "dates3(ar): بعد السهم — $(texts 2>/dev/null | head -20 | tr '\n' ' ')"
  adb shell input keyevent 4 >/dev/null 2>&1; sleep 2
  set_lang light en
  restart_home; sleep 5; clear_overlays || true
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  if texts 2>/dev/null | grep -q 'Adly Mansour'; then log "dates3(en): قايمة محطات مفتوحة — بنرجع"; adb shell input keyevent 4 >/dev/null 2>&1; sleep 2; dump; fi
  tap "Trains" >/dev/null 2>&1 || log "dates3(en): تاب Trains مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  log "dates3(en): الفورم — $(texts 2>/dev/null | head -14 | tr '\n' ' ')"
  local opened=0 t
  for t in "26 December" "Today" "Tomorrow" "December" "26"; do
    if tap "$t" >/dev/null 2>&1; then opened=1; log "dates3(en): دوسنا «$t»"; break; fi
  done
  [ "$opened" = 0 ] && log "dates3(en): مفيش خانة تاريخ"
  sleep 4; clear_overlays || true; dump
  raw_shot "dates3-en-top"
  adb shell input swipe 585 2300 585 1400 400 >/dev/null 2>&1; sleep 3; clear_overlays || true; dump
  raw_shot "dates3-en-grid"
  { echo "--- شبكة en ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -160; } > "$OUT/dates3-en-grid.txt" 2>&1 || true
  log "dates3(en): الشبكة — $(texts 2>/dev/null | head -50 | tr '\n' ' ')"
  tap_desc "Next month" || tap_desc "الشهر اللي جاي" || log "dates3(en): مفيش سهم الشهر الجاي"
  sleep 3; clear_overlays || true; dump
  raw_shot "dates3-en-next"
  { echo "--- بعد سهم en ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -40; } > "$OUT/dates3-en-next.txt" 2>&1 || true
  log "dates3(en): بعد السهم — $(texts 2>/dev/null | head -20 | tr '\n' ' ')"
  adb shell input keyevent 4 >/dev/null 2>&1
  log "dates3: done"
}
# (main، ٢٦ ديسمبر ١٢:٠١) قايمة المحطات في الواجهة الإنجليزية، وبنمرّر لآخرها ونلمّ كل الأسماء.
cities4_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light en
  restart_home; sleep 5; clear_overlays || true
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  tap "Railways" >/dev/null 2>&1 || log "cities4: كارت Railways مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  log "cities4: الفورم — $(texts 2>/dev/null | head -14 | tr '\n' ' ')"
  tap_into "From station" || tap_into "Cairo" || tap_into "محطة القيام" || log "cities4: مفيش صف محطة"
  sleep 4; clear_overlays || true; dump
  raw_shot "cities4-en-list"
  { echo "--- قايمة المحطات en (تمرير) ---"; } > "$OUT/cities4-en-list.txt" 2>&1 || true
  local i
  for i in 1 2 3 4 5 6 7 8; do
    grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' >> "$OUT/cities4-en-list.txt" 2>&1 || true
    echo "--- scroll $i ---" >> "$OUT/cities4-en-list.txt" 2>&1 || true
    adb shell input swipe 585 2200 585 900 400 >/dev/null 2>&1
    sleep 2; clear_overlays || true; dump
  done
  raw_shot "cities4-en-end"
  log "cities4: آخر الشاشة — $(texts 2>/dev/null | head -30 | tr '\n' ' ')"
  adb shell input keyevent 4 >/dev/null 2>&1
  log "cities4: done"
}
# (main، ٢٦ ديسمبر ١٢:٠٣) قايمة مدن/محافظات القيام في السوبر جيت — كاملة، مجمّعة، وبعددها.
cities5_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  log "cities5: الهَب — $(texts 2>/dev/null | head -24 | tr '\n' ' ')"
  local t opened=0
  for t in "سوبر جيت" "سوبرجيت" "SuperJet" "الأتوبيسات" "أتوبيسات" "الباصات"; do
    if tap "$t" >/dev/null 2>&1; then opened=1; log "cities5: دوسنا «$t»"; break; fi
  done
  [ "$opened" = 0 ] && log "cities5: كارت السوبر جيت مش في الشجرة"
  sleep 5; clear_overlays || true; dump
  log "cities5: شاشة السوبر جيت — $(texts 2>/dev/null | head -24 | tr '\n' ' ')"
  raw_shot "cities5-hub"
  { echo "--- سوبر جيت: الحالة الأولى ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/cities5-cities.txt" 2>&1 || true
  local o2=0 q
  for q in "اختار محطة" "المدينة كلها" "محطة محددة" "من"; do
    if tap_into "$q"; then o2=1; log "cities5: دوسنا «$q»"; break; fi
  done
  [ "$o2" = 0 ] && log "cities5: مفيش صف مدينة قيام"
  sleep 4; clear_overlays || true; dump
  raw_shot "cities5-cities-top"
  local i
  for i in 1 2 3 4 5 6 7 8 9 10; do
    echo "--- scroll $i ---" >> "$OUT/cities5-cities.txt" 2>&1 || true
    grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' >> "$OUT/cities5-cities.txt" 2>&1 || true
    adb shell input swipe 585 2200 585 900 400 >/dev/null 2>&1
    sleep 2; clear_overlays || true; dump
  done
  raw_shot "cities5-cities-end"
  log "cities5: آخر الشاشة — $(texts 2>/dev/null | head -30 | tr '\n' ' ')"
  adb shell input keyevent 4 >/dev/null 2>&1
  log "cities5: done"
}
# (main، ٢٦ ديسمبر ١٢:١١) شاشة النقل/الفلتر: بنوصل لنتايج القطارات وبعدين نفتح شيت الفلتر.
filter2_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  tap "القطارات" >/dev/null 2>&1 || log "filter2: تاب القطارات مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  tap "اعرض القطارات" >/dev/null 2>&1 || tap "اعرض الرحلات" >/dev/null 2>&1 || log "filter2: زرار اعرض القطارات مش في الشجرة"
  sleep 6; clear_overlays || true; dump
  raw_shot "filter2-results"
  { echo "--- نتايج القطارات ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -80; } > "$OUT/filter2-results.txt" 2>&1 || true
  log "filter2: النتايج — $(texts 2>/dev/null | head -30 | tr '\n' ' ')"
  local opened=0 f
  for f in "القيام: أي وقت" "الأقرب مغادرة" "فلتر" "ترتيب" "أي وقت"; do
    if tap_into "$f"; then opened=1; log "filter2: دوسنا «$f»"; break; fi
  done
  [ "$opened" = 0 ] && log "filter2: مفيش صف فلتر"
  sleep 4; clear_overlays || true; dump
  raw_shot "filter2-sheet"
  cp /tmp/ui.xml "$OUT/filter2-sheet.xml" 2>/dev/null || true
  { echo "--- شيت الفلتر ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -120; } > "$OUT/filter2-sheet.txt" 2>&1 || true
  log "filter2: الشيت — $(texts 2>/dev/null | head -40 | tr '\n' ' ')"
  adb shell input keyevent 4 >/dev/null 2>&1
  log "filter2: done"
}
# (main، ٢٦ ديسمبر ١:٤٠) دوس على العنصر القابل للدوس رقم N تحت y معيّن.
tap_row_index() { # tap_row_index <index> [minY]
  local out
  out=$(python3 - /tmp/ui.xml "$1" "${2:-700}" <<'PYI'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
idx = int(sys.argv[2]); miny = int(sys.argv[3])
rows = []
for n in root.iter('node'):
    if (n.get('clickable') or '') != 'true':
        continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m:
        continue
    x1, y1, x2, y2 = map(int, m.groups())
    if y1 < miny:
        continue
    rows.append((y1, x1, x2, y2, (n.get('text') or n.get('content-desc') or '')[:40]))
rows.sort()
if idx >= len(rows):
    print('NOIDX %d of %d' % (idx, len(rows))); raise SystemExit
y1, x1, x2, y2, label = rows[idx]
print('OK %d %d %s' % ((x1 + x2) // 2, (y1 + y2) // 2, label.replace(' ', '_') or '-'))
PYI
)
  case "$out" in
    OK*) set -- $out; log "tap_row_index[$1]: ($2,$3) «$4»"; adb shell input tap "$2" "$3" ;;
    *) log "tap_row_index: $out"; return 1 ;;
  esac
}
# (main، ٢٦ ديسمبر ١:٤٠) إصلاحات فيديو أحمد: العنوان، دليل الشركات، الكيبورد، والسحب جوه قايمة المحطات.
bus1_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  tap "سوبر جيت" >/dev/null 2>&1 || log "bus1: كارت سوبر جيت مش في الشجرة"
  sleep 5; clear_overlays || true; dump
  raw_shot "bus1-hub"
  { echo "--- hub بلا فلتر ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/bus1-hub.txt" 2>&1 || true
  log "bus1: hub — $(texts 2>/dev/null | head -26 | tr '\n' ' ')"
  # دليل الشركات
  { echo "--- دليل الشركات؟ ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | grep -n 'دليل\|أسعار\|مسجّلة\|مسجلة' ; } >> "$OUT/bus1-hub.txt" 2>&1 || true
  # شيت الشركة
  tap_into "الشركة: كل الشركات" || tap "كل الشركات" || log "bus1: صف الشركة مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  raw_shot "bus1-company-sheet"
  { echo "--- شيت الشركات ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/bus1-company-sheet.txt" 2>&1 || true
  log "bus1: شيت الشركات — $(texts 2>/dev/null | head -20 | tr '\n' ' ')"
  tap_row_index 1 700 || log "bus1: مفيش شركة تانية في الشيت"
  sleep 4; clear_overlays || true; dump
  raw_shot "bus1-company"
  { echo "--- بعد اختيار شركة ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -30; } > "$OUT/bus1-company.txt" 2>&1 || true
  log "bus1: بعد الشركة — $(texts 2>/dev/null | head -20 | tr '\n' ' ')"
  # منتقي المحطة + الكيبورد
  tap_into "اختار محطة" || log "bus1: صف اختار محطة مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  tap "اكتب اسم المحطة أو المدينة..." >/dev/null 2>&1 || tap_into "اكتب اسم المحطة أو المدينة..." || log "bus1: خانة البحث مش في الشجرة"
  sleep 3; clear_overlays || true; dump
  raw_shot "bus1-keyboard"
  log "bus1: الكيبورد — $(adb shell dumpsys input_method 2>/dev/null | grep -o 'mInputShown=[a-z]*' | head -1) · $(adb shell dumpsys window 2>/dev/null | grep -o 'mImeLayeringTarget[^ ]*' | head -1)"
  { echo "--- مع الكيبورد ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -40; } > "$OUT/bus1-keyboard.txt" 2>&1 || true
  # سحب حقيقي جوه القايمة (مش على الشرائح)
  local i
  for i in 1 2 3; do
    adb shell input swipe 585 2300 585 1200 500 >/dev/null 2>&1
    sleep 2; clear_overlays || true; dump
    { echo "--- بعد سحب $i ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -40; } >> "$OUT/bus1-scroll.txt" 2>&1 || true
    log "bus1: سحب $i — $(texts 2>/dev/null | head -18 | tr '\n' ' ')"
  done
  raw_shot "bus1-scroll"
  log "bus1: done"
}
# (main، ٢٦ ديسمبر ١:٥١) باص ٢: اختيار شركة بالنص، الكيبورد، والسحب جوه القايمة.
bus2_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  tap "سوبر جيت" >/dev/null 2>&1 || log "bus2: كارت سوبر جيت مش في الشجرة"
  sleep 5; clear_overlays || true; dump
  tap_into "الشركة: كل الشركات" || tap "كل الشركات" || log "bus2: صف الشركة مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  log "bus2: شيت الشركات — $(texts 2>/dev/null | head -18 | tr '\n' ' ')"
  tap "جو باص" >/dev/null 2>&1 || tap "هاي جيت" >/dev/null 2>&1 || log "bus2: أسماء الشركات مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  raw_shot "bus2-company"
  { echo "--- بعد اختيار شركة ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/bus2-company.txt" 2>&1 || true
  log "bus2: بعد الشركة — $(texts 2>/dev/null | head -24 | tr '\n' ' ')"
  tap_into "اختار محطة" || log "bus2: صف اختار محطة مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  raw_shot "bus2-picker"
  tap "اكتب اسم المحطة أو المدينة..." >/dev/null 2>&1 || tap_into "اكتب اسم المحطة أو المدينة..." || log "bus2: خانة البحث مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  raw_shot "bus2-keyboard"
  log "bus2: الكيبورد — $(adb shell dumpsys input_method 2>/dev/null | grep -o 'mInputShown=[a-z]*' | head -1)"
  { echo "--- مع الكيبورد ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -50; } > "$OUT/bus2-keyboard.txt" 2>&1 || true
  local i before after
  before=$(texts 2>/dev/null | head -40 | tr '\n' ' ')
  for i in 1 2 3; do
    adb shell input swipe 585 2250 585 1150 500 >/dev/null 2>&1
    sleep 2; clear_overlays || true; dump
    { echo "--- بعد سحب $i ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -50; } >> "$OUT/bus2-scroll.txt" 2>&1 || true
    log "bus2: سحب $i — $(texts 2>/dev/null | head -22 | tr '\n' ' ')"
  done
  after=$(texts 2>/dev/null | head -40 | tr '\n' ' ')
  if [ "$before" = "$after" ]; then log "bus2: القايمة مااتحركتش — نفس النص قبل وبعد"; else log "bus2: القايمة اتحركت — النص اتغيّر"; fi
  raw_shot "bus2-scroll"
  log "bus2: done"
}
# (main، ٢٦ ديسمبر ١:٥٣) باص ٣: كارت الكتالوج بعد سكرول الهَب، وسحب صف الشرائح أفقي.
bus3_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  tap "سوبر جيت" >/dev/null 2>&1 || log "bus3: كارت سوبر جيت مش في الشجرة"
  sleep 5; clear_overlays || true; dump
  local i
  for i in 1 2 3; do
    adb shell input swipe 585 2250 585 900 500 >/dev/null 2>&1
    sleep 2; clear_overlays || true; dump
    raw_shot "bus3-scroll$i"
    { echo "--- بعد سكرول $i ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/bus3-scroll$i.txt" 2>&1 || true
    log "bus3: سكرول $i — $(texts 2>/dev/null | head -30 | tr '\n' ' ')"
    grep -q 'دليل الشركات' /tmp/ui.xml 2>/dev/null && { log "bus3: كارت الكتالوج ظهر عند سكرول $i"; break; }
  done
  grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | grep -n 'دليل الشركات\|مسجّلة\|مسجلة\|رحلات النهارده' > "$OUT/bus3-catalog.txt" 2>&1 || true
  tap_into "الشركة: كل الشركات" || tap "كل الشركات" || log "bus3: صف الشركة مش في الشجرة"
  sleep 3; clear_overlays || true; dump
  raw_shot "bus3-chips-0"
  adb shell input swipe 950 1300 150 1300 500 >/dev/null 2>&1; sleep 2; clear_overlays || true; dump
  raw_shot "bus3-chips-1"
  { echo "--- شرائح بعد سحب يمين-لشمال ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -30; } > "$OUT/bus3-chips.txt" 2>&1 || true
  log "bus3: شرائح ١ — $(texts 2>/dev/null | head -18 | tr '\n' ' ')"
  adb shell input swipe 150 1300 950 1300 500 >/dev/null 2>&1; sleep 2; clear_overlays || true; dump
  raw_shot "bus3-chips-2"
  { echo "--- شرائح بعد سحب شمال-لليمين ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -30; } >> "$OUT/bus3-chips.txt" 2>&1 || true
  log "bus3: شرائح ٢ — $(texts 2>/dev/null | head -18 | tr '\n' ' ')"
  log "bus3: done"
}
# (main، ٢٦ ديسمبر ٢:٠٢) باص ٤: سحب نضيف جوه القايمة من غير كيبورد، وصف «وقت الوصول مش منشور».
bus4_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  tap "سوبر جيت" >/dev/null 2>&1 || log "bus4: كارت سوبر جيت مش في الشجرة"
  sleep 5; clear_overlays || true; dump
  tap_into "اختار محطة" || log "bus4: صف اختار محطة مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  adb shell input keyevent 111 >/dev/null 2>&1; sleep 1
  dump
  raw_shot "bus4-list-0"
  { echo "--- قبل السحب ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/bus4-scroll.txt" 2>&1 || true
  local before after i
  before=$(grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | tr '\n' '|')
  for i in 1 2 3 4; do
    adb shell input swipe 585 2100 585 900 600 >/dev/null 2>&1
    sleep 2; clear_overlays || true; dump
    { echo "--- بعد سحب $i ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } >> "$OUT/bus4-scroll.txt" 2>&1 || true
    log "bus4: سحب $i — $(texts 2>/dev/null | head -24 | tr '\n' ' ')"
  done
  after=$(grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | tr '\n' '|')
  if [ "$before" = "$after" ]; then log "bus4: القايمة مااتحركتش — نفس النص قبل وبعد ٤ سحبات (من غير كيبورد)"; else log "bus4: القايمة اتحركت — النص اتغيّر"; fi
  raw_shot "bus4-list-end"
  adb shell input keyevent 4 >/dev/null 2>&1; sleep 2
  tap_into "اختار محطة" || log "bus4: اختار محطة (تاني) مش في الشجرة"
  sleep 3; clear_overlays || true; dump
  tap_row_index 3 900 || log "bus4: مفيش صف محطة نختاره"
  sleep 3; clear_overlays || true; dump
  tap_into "إلى" || log "bus4: صف إلى مش في الشجرة"
  sleep 3; clear_overlays || true; dump
  tap_row_index 5 900 || log "bus4: مفيش صف وصول نختاره"
  sleep 3; clear_overlays || true; dump
  tap "اعرض الرحلات" >/dev/null 2>&1 || log "bus4: زرار اعرض الرحلات مش في الشجرة"
  sleep 7; clear_overlays || true; dump
  raw_shot "bus4-results"
  { echo "--- نتايج ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/bus4-results.txt" 2>&1 || true
  log "bus4: النتايج — $(texts 2>/dev/null | head -30 | tr '\n' ' ')"
  grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | grep -n 'وقت الوصول' > "$OUT/bus4-arrival.txt" 2>&1 || true
  log "bus4: done"
}
# (main، ٢٦ ديسمبر ٢:١٣) باص ٥: سكرول هَب المواصلات للكتالوج، سحب الشرائح على صفها الصح، وسحب القايمة من غير كيبورد.
bus5_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  local i
  for i in 1 2 3; do
    adb shell input swipe 585 2150 585 850 600 >/dev/null 2>&1
    sleep 2; clear_overlays || true; dump
    raw_shot "bus5-hub$i"
    log "bus5: هَب سكرول $i — $(texts 2>/dev/null | head -26 | tr '\n' ' ')"
    grep -q 'دليل الشركات' /tmp/ui.xml 2>/dev/null && { log "bus5: الكتالوج ظهر في الهَب عند سكرول $i"; break; }
  done
  grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | grep -n 'دليل الشركات' > "$OUT/bus5-catalog.txt" 2>&1 || true
  tap "سوبر جيت" >/dev/null 2>&1 || log "bus5: كارت سوبر جيت مش في الشجرة"
  sleep 5; clear_overlays || true; dump
  tap_into "الشركة: كل الشركات" || tap "كل الشركات" || log "bus5: صف الشركة مش في الشجرة"
  sleep 3; clear_overlays || true; dump
  raw_shot "bus5-chips-0"
  adb shell input swipe 900 1390 120 1390 600 >/dev/null 2>&1; sleep 2; clear_overlays || true; dump
  raw_shot "bus5-chips-1"
  { echo "--- شرائح بعد سحب ١ ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -24; } > "$OUT/bus5-chips.txt" 2>&1 || true
  log "bus5: شرائح ١ — $(texts 2>/dev/null | head -16 | tr '\n' ' ')"
  adb shell input swipe 120 1390 900 1390 600 >/dev/null 2>&1; sleep 2; clear_overlays || true; dump
  raw_shot "bus5-chips-2"
  { echo "--- شرائح بعد سحب ٢ ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -24; } >> "$OUT/bus5-chips.txt" 2>&1 || true
  log "bus5: شرائح ٢ — $(texts 2>/dev/null | head -16 | tr '\n' ' ')"
  tap_into "اختار محطة" || log "bus5: صف اختار محطة مش في الشجرة"
  sleep 4; clear_overlays || true
  adb shell input keyevent 111 >/dev/null 2>&1; sleep 2; dump
  raw_shot "bus5-list-0"
  local before after
  before=$(grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | tr '\n' '|')
  { echo "--- قبل السحب (من غير كيبورد) ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/bus5-list.txt" 2>&1 || true
  for i in 1 2 3; do
    adb shell input swipe 585 1900 585 800 600 >/dev/null 2>&1
    sleep 2; clear_overlays || true; dump
    { echo "--- بعد سحب $i ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } >> "$OUT/bus5-list.txt" 2>&1 || true
    log "bus5: قايمة سحب $i — $(texts 2>/dev/null | head -24 | tr '\n' ' ')"
  done
  after=$(grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | tr '\n' '|')
  if [ "$before" = "$after" ]; then log "bus5: القايمة مااتحركتش — نفس النص قبل وبعد ٣ سحبات من غير كيبورد"; else log "bus5: القايمة اتحركت — النص اتغيّر"; fi
  raw_shot "bus5-list-end"
  log "bus5: done"
}
# (main، ٢٦ ديسمبر ٢:٢٤) باص ٦: شاشة الكتالوج جوه الكارت، وسحب الشرائح والقايمة على صفهم الصح.
bus6_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  tap "سوبر جيت" >/dev/null 2>&1 || log "bus6: كارت سوبر جيت مش في الشجرة"
  sleep 5; clear_overlays || true
  adb shell input swipe 585 1900 585 1100 600 >/dev/null 2>&1; sleep 2; clear_overlays || true; dump
  tap_into "ابحث في كتالوج الشركات" || tap "كتالوج الشركات" || log "bus6: كارت الكتالوج مش في الشجرة"
  sleep 5; clear_overlays || true; dump
  raw_shot "bus6-catalog"
  { echo "--- شاشة الكتالوج ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -80; } > "$OUT/bus6-catalog.txt" 2>&1 || true
  log "bus6: الكتالوج — $(texts 2>/dev/null | head -30 | tr '\n' ' ')"
  adb shell input keyevent 4 >/dev/null 2>&1; sleep 3
  tap_into "اختار محطة" || log "bus6: صف اختار محطة مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  raw_shot "bus6-picker"
  local cy
  cy=$(python3 - /tmp/ui.xml <<'PYC'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
for n in root.iter('node'):
    if 'كل المحافظات' in (n.get('text') or ''):
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            print((y1 + y2) // 2); break
PYC
)
  log "bus6: صف الشرائح عند y=${cy:-؟}"
  if [ -n "${cy:-}" ]; then
    adb shell input swipe 950 "$cy" 150 "$cy" 600 >/dev/null 2>&1; sleep 2; clear_overlays || true; dump
    raw_shot "bus6-chips-1"
    { echo "--- شرائح بعد سحب ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -30; } > "$OUT/bus6-chips.txt" 2>&1 || true
    log "bus6: شرائح بعد السحب — $(texts 2>/dev/null | head -20 | tr '\n' ' ')"
  fi
  local before after i ly
  ly=$(( ${cy:-1400} + 500 ))
  before=$(grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | tr '\n' '|')
  for i in 1 2 3; do
    adb shell input swipe 585 "$ly" 585 $(( ly - 800 )) 600 >/dev/null 2>&1
    sleep 2; clear_overlays || true; dump
    { echo "--- قايمة بعد سحب $i ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -40; } >> "$OUT/bus6-list.txt" 2>&1 || true
    log "bus6: قايمة سحب $i (من y=$ly) — $(texts 2>/dev/null | head -22 | tr '\n' ' ')"
  done
  after=$(grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | tr '\n' '|')
  if [ "$before" = "$after" ]; then log "bus6: قايمة المحطات مااتحركتش (سحب من جوه القايمة y=$ly)"; else log "bus6: قايمة المحطات اتحركت"; fi
  raw_shot "bus6-list-end"
  log "bus6: done"
}
# (main، ٢٦ ديسمبر ٢:٤٠) باص ٧: سحب قايمة المحطات بمكان مقيس من الشجرة، وبعدها رحلة ووقت وصولها.
bus7_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  tap "سوبر جيت" >/dev/null 2>&1 || log "bus7: كارت سوبر جيت مش في الشجرة"
  sleep 5; clear_overlays || true; dump
  tap_into "اختار محطة" || log "bus7: صف اختار محطة مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  raw_shot "bus7-picker"
  local sy
  sy=$(python3 - /tmp/ui.xml <<'PYC'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
for n in root.iter('node'):
    t = (n.get('text') or '')
    if 'اكتب اسم المحطة' in t:
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            print((y1 + y2) // 2); break
PYC
)
  log "bus7: خانة البحث عند y=${sy:-؟}"
  local top bottom before after i
  if [ -n "${sy:-}" ]; then top=$(( sy + 620 )); bottom=$(( sy + 120 )); else top=2250; bottom=1800; fi
  [ "$top" -gt 2400 ] && top=2400
  log "bus7: هنسحب جوه القايمة من y=$top لـ$bottom"
  before=$(grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | tr '\n' '|')
  { echo "--- قبل السحب ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/bus7-list.txt" 2>&1 || true
  for i in 1 2 3; do
    adb shell input swipe 585 "$top" 585 "$bottom" 600 >/dev/null 2>&1
    sleep 2; clear_overlays || true; dump
    { echo "--- بعد سحب $i ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } >> "$OUT/bus7-list.txt" 2>&1 || true
    log "bus7: سحب $i — $(texts 2>/dev/null | head -24 | tr '\n' ' ')"
  done
  after=$(grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | tr '\n' '|')
  if [ "$before" = "$after" ]; then log "bus7: قايمة المحطات مااتحركتش (سحب جوه القايمة من $top لـ$bottom)"; else log "bus7: قايمة المحطات اتحركت"; fi
  raw_shot "bus7-list-end"
  tap_row_index 0 1500 || log "bus7: مفيش صف محطة للقيام"
  sleep 3; clear_overlays || true; dump
  tap_into "إلى" || log "bus7: صف إلى مش في الشجرة"
  sleep 3; clear_overlays || true; dump
  tap_row_index 1 1500 || log "bus7: مفيش صف محطة للوصول"
  sleep 3; clear_overlays || true; dump
  tap "اعرض الرحلات" >/dev/null 2>&1 || log "bus7: زرار اعرض الرحلات مش في الشجرة"
  sleep 8; clear_overlays || true; dump
  raw_shot "bus7-results"
  { echo "--- نتايج الأتوبيس ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/bus7-results.txt" 2>&1 || true
  log "bus7: النتايج — $(texts 2>/dev/null | head -30 | tr '\n' ' ')"
  log "bus7: done"
}
# (main، ٢٦ ديسمبر ٢:٤٨) باص ٨: كارت الأسعار بالعنوان الجديد + وقت الوصول + سحب القايمة، على الهيد النهائي.
bus8_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  tap "سوبر جيت" >/dev/null 2>&1 || log "bus8: كارت سوبر جيت مش في الشجرة"
  sleep 5; clear_overlays || true; dump
  adb shell input swipe 585 1900 585 1150 600 >/dev/null 2>&1; sleep 2; clear_overlays || true; dump
  raw_shot "bus8-fare-card"
  { echo "--- كارت الأسعار ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/bus8-fare.txt" 2>&1 || true
  log "bus8: كارت الأسعار — $(texts 2>/dev/null | head -30 | tr '\n' ' ')"
  adb shell input swipe 585 1150 585 1900 600 >/dev/null 2>&1; sleep 2; clear_overlays || true; dump
  tap_into "اختار محطة" || log "bus8: صف اختار محطة مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  raw_shot "bus8-picker"
  local sy top bottom before after i
  sy=$(python3 - /tmp/ui.xml <<'PYC'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
for n in root.iter('node'):
    if 'اكتب اسم المحطة' in (n.get('text') or ''):
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            print((y1 + y2) // 2); break
PYC
)
  log "bus8: خانة البحث عند y=${sy:-؟}"
  if [ -n "${sy:-}" ]; then top=$(( sy + 620 )); bottom=$(( sy + 120 )); else top=2250; bottom=1800; fi
  [ "$top" -gt 2400 ] && top=2400
  log "bus8: سحب جوه القايمة من y=$top لـ$bottom"
  before=$(grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | tr '\n' '|')
  { echo "--- قبل السحب ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/bus8-list.txt" 2>&1 || true
  for i in 1 2 3; do
    adb shell input swipe 585 "$top" 585 "$bottom" 600 >/dev/null 2>&1
    sleep 2; clear_overlays || true; dump
    { echo "--- بعد سحب $i ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } >> "$OUT/bus8-list.txt" 2>&1 || true
    log "bus8: سحب $i — $(texts 2>/dev/null | head -24 | tr '\n' ' ')"
  done
  after=$(grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | tr '\n' '|')
  if [ "$before" = "$after" ]; then log "bus8: قايمة المحطات مااتحركتش (سحب من $top لـ$bottom)"; else log "bus8: قايمة المحطات اتحركت"; fi
  raw_shot "bus8-list-end"
  tap_row_index 0 1500 || log "bus8: مفيش صف محطة للقيام"
  sleep 3; clear_overlays || true; dump
  tap_into "إلى" || log "bus8: صف إلى مش في الشجرة"
  sleep 3; clear_overlays || true; dump
  tap_row_index 1 1500 || log "bus8: مفيش صف محطة للوصول"
  sleep 3; clear_overlays || true; dump
  tap "اعرض الرحلات" >/dev/null 2>&1 || log "bus8: زرار اعرض الرحلات مش في الشجرة"
  sleep 8; clear_overlays || true; dump
  raw_shot "bus8-results"
  { echo "--- نتايج ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/bus8-results.txt" 2>&1 || true
  log "bus8: النتايج — $(texts 2>/dev/null | head -34 | tr '\n' ' ')"
  log "bus8: done"
}
# (main، ٢٦ ديسمبر ٢:٤٩) ودجت: نحاول نوصّله على اللانشر ونصوّر الهوم.
widget1_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  adb shell input keyevent 3 >/dev/null 2>&1; sleep 3; clear_overlays || true; dump
  raw_shot "widget1-home"
  log "widget1: الهوم — $(texts 2>/dev/null | head -24 | tr '\n' ' ')"
  adb shell input swipe 585 1750 585 1750 1500 >/dev/null 2>&1
  sleep 3; clear_overlays || true; dump
  raw_shot "widget1-longpress"
  log "widget1: بعد الضغط المطوّل — $(texts 2>/dev/null | head -24 | tr '\n' ' ')"
  { echo "--- شجرة الضغط المطوّل ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/widget1-longpress.txt" 2>&1 || true
  local t
  for t in "الودجات" "الودجت" "Widgets" "ودجات"; do
    if tap "$t" >/dev/null 2>&1; then log "widget1: دوسنا «$t»"; break; fi
  done
  sleep 4; clear_overlays || true; dump
  raw_shot "widget1-widgets"
  log "widget1: قايمة الودجات — $(texts 2>/dev/null | head -30 | tr '\n' ' ')"
  { echo "--- قايمة الودجات ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/widget1-widgets.txt" 2>&1 || true
  for t in "رفيق" "Rafeeq"; do
    if tap "$t" >/dev/null 2>&1; then log "widget1: دوسنا «$t» في القايمة"; break; fi
  done
  sleep 4; clear_overlays || true; dump
  raw_shot "widget1-app-widgets"
  log "widget1: ودجات رفيق — $(texts 2>/dev/null | head -26 | tr '\n' ' ')"
  { echo "--- ودجات رفيق ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/widget1-app-widgets.txt" 2>&1 || true
  local py
  py=$(python3 - /tmp/ui.xml <<'PYW'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
best = None
for n in root.iter('node'):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m:
        continue
    x1, y1, x2, y2 = map(int, m.groups())
    if y1 > 900 and (x2 - x1) > 300 and (y2 - y1) > 200:
        if best is None or y1 < best[0]:
            best = (y1, x1, x2, y2)
if best:
    print((best[1] + best[2]) // 2, (best[0] + best[3]) // 2)
PYW
)
  if [ -n "${py:-}" ]; then
    set -- $py
    log "widget1: معاينة عند ($1,$2) — بنسحب للهوم"
    adb shell input swipe "$1" "$2" 585 900 1800 >/dev/null 2>&1
    sleep 3; clear_overlays || true; dump
    raw_shot "widget1-drag"
    log "widget1: بعد السحب — $(texts 2>/dev/null | head -26 | tr '\n' ' ')"
    adb shell input keyevent 3 >/dev/null 2>&1; sleep 4; clear_overlays || true; dump
    raw_shot "widget1-home2"
    log "widget1: الهوم بعدين — $(texts 2>/dev/null | head -26 | tr '\n' ' ')"
    { echo "--- الهوم بعد السحب ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/widget1-home2.txt" 2>&1 || true
  else
    log "widget1: مفيش معاينة ودجت في الشجرة"
  fi
  # رحلة حقيقية: القاهرة → الإسكندرية، عشان صف وقت الوصول يبان
  adb shell am start -n eg.rafeeq.app/.MainActivity >/dev/null 2>&1; sleep 6; clear_overlays || true
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  tap "سوبر جيت" >/dev/null 2>&1 || log "widget1: كارت سوبر جيت مش في الشجرة (للرحلة)"
  sleep 5; clear_overlays || true; dump
  tap_into "اختار محطة" || log "widget1: صف اختار محطة مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  tap "القاهرة" >/dev/null 2>&1 || log "widget1: شريحة القاهرة مش في الشجرة"
  sleep 3; clear_overlays || true; dump
  tap_row_index 0 1200 || log "widget1: مفيش محطة قاهرة"
  sleep 3; clear_overlays || true; dump
  tap_into "إلى" || log "widget1: صف إلى مش في الشجرة"
  sleep 3; clear_overlays || true; dump
  tap "الإسكندرية" >/dev/null 2>&1 || log "widget1: شريحة الإسكندرية مش في الشجرة"
  sleep 3; clear_overlays || true; dump
  tap_row_index 0 1200 || log "widget1: مفيش محطة إسكندرية"
  sleep 3; clear_overlays || true; dump
  tap "اعرض الرحلات" >/dev/null 2>&1 || log "widget1: زرار اعرض الرحلات مش في الشجرة"
  sleep 8; clear_overlays || true; dump
  raw_shot "widget1-trips"
  { echo "--- رحلات القاهرة-الإسكندرية ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/widget1-trips.txt" 2>&1 || true
  log "widget1: الرحلات — $(texts 2>/dev/null | head -34 | tr '\n' ' ')"
  log "widget1: done"
}
# (main، ٢٦ ديسمبر ٣:٢٣) ودجت ٢: بنمرّر قايمة الودجات لحد «رفيق» وبعدين نسحب المعاينة.
widget2_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  adb shell input keyevent 3 >/dev/null 2>&1; sleep 3; clear_overlays || true; dump
  adb shell input swipe 585 1750 585 1750 1500 >/dev/null 2>&1; sleep 3; dump
  tap "Widgets" >/dev/null 2>&1 || tap "الودجات" >/dev/null 2>&1 || log "widget2: Widgets مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  raw_shot "widget2-list0"
  log "widget2: القايمة ٠ — $(texts 2>/dev/null | head -24 | tr '\n' ' ')"
  local i found=0
  for i in 1 2 3 4; do
    adb shell input swipe 585 2000 585 1000 500 >/dev/null 2>&1
    sleep 2; clear_overlays || true; dump
    raw_shot "widget2-list$i"
    log "widget2: القايمة $i — $(texts 2>/dev/null | head -24 | tr '\n' ' ')"
    if texts 2>/dev/null | grep -qE 'رفيق|Rafeeq'; then found=1; log "widget2: رفيق ظهر في القايمة عند تمرير $i"; break; fi
  done
  { echo "--- قايمة الودجات بعد التمرير ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/widget2-list.txt" 2>&1 || true
  if [ "$found" = 1 ]; then
    tap "رفيق" >/dev/null 2>&1 || tap "Rafeeq" >/dev/null 2>&1 || log "widget2: تاب رفيق مش في الشجرة"
    sleep 4; clear_overlays || true; dump
    raw_shot "widget2-app"
    log "widget2: ودجات رفيق — $(texts 2>/dev/null | head -26 | tr '\n' ' ')"
    { echo "--- ودجات رفيق ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/widget2-app.txt" 2>&1 || true
    local py
    py=$(python3 - /tmp/ui.xml <<'PYW'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
best = None
for n in root.iter('node'):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m:
        continue
    x1, y1, x2, y2 = map(int, m.groups())
    if y1 > 700 and (x2 - x1) > 300 and (y2 - y1) > 200:
        if best is None or y1 < best[0]:
            best = (y1, x1, x2, y2)
if best:
    print((best[1] + best[2]) // 2, (best[0] + best[3]) // 2)
PYW
)
    if [ -n "${py:-}" ]; then
      set -- $py
      log "widget2: معاينة عند ($1,$2) — ضغط مطوّل وسحب للهوم"
      adb shell input swipe "$1" "$2" "$1" "$2" 1200 >/dev/null 2>&1
      sleep 2
      adb shell input swipe "$1" "$2" 585 800 1500 >/dev/null 2>&1
      sleep 3; clear_overlays || true; dump
      raw_shot "widget2-drag"
      adb shell input keyevent 3 >/dev/null 2>&1; sleep 4; clear_overlays || true; dump
      raw_shot "widget2-home"
      log "widget2: الهوم — $(texts 2>/dev/null | head -30 | tr '\n' ' ')"
      { echo "--- الهوم ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/widget2-home.txt" 2>&1 || true
    else
      log "widget2: مفيش معاينة في الشجرة"
    fi
  else
    log "widget2: رفيق مش في قايمة الودجات بعد ٤ تمريرات"
  fi
  log "widget2: done"
}
# (main، ٢٦ ديسمبر ٣:٤٢) ودجت ٣: الصلاة ٤×٢ بمقابض التعديل.
widget3_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  adb shell input keyevent 3 >/dev/null 2>&1; sleep 3; dump
  adb shell input swipe 585 1750 585 1750 1500 >/dev/null 2>&1; sleep 3; dump
  tap "Widgets" >/dev/null 2>&1 || tap "الودجات" >/dev/null 2>&1 || log "widget3: Widgets مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  if ! texts 2>/dev/null | grep -qE 'رفيق|Rafeeq'; then
    adb shell input swipe 585 2000 585 1000 500 >/dev/null 2>&1; sleep 2; dump
  fi
  tap "رفيق" >/dev/null 2>&1 || tap "Rafeeq" >/dev/null 2>&1 || log "widget3: رفيق مش في القايمة"
  sleep 4; clear_overlays || true; dump
  raw_shot "widget3-app"
  log "widget3: ودجات رفيق — $(texts 2>/dev/null | head -26 | tr '\n' ' ')"
  { echo "--- ودجات رفيق ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/widget3-app.txt" 2>&1 || true
  local py
  py=$(python3 - /tmp/ui.xml "مواقيت الصلاة" <<'PYW'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
want = sys.argv[2]
best = None
for n in root.iter('node'):
    if want in (n.get('text') or ''):
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            best = ((x1 + x2) // 2, (y1 + y2) // 2); break
if best: print(*best)
PYW
)
  if [ -n "${py:-}" ]; then
    set -- $py
    log "widget3: معاينة الصلاة عند ($1,$2)"
    adb shell input swipe "$1" "$2" "$1" "$2" 1200 >/dev/null 2>&1; sleep 2
    adb shell input swipe "$1" "$2" 585 700 1500 >/dev/null 2>&1; sleep 4
    clear_overlays || true; dump
    raw_shot "widget3-prayer-placed"
    log "widget3: بعد وضع الصلاة — $(texts 2>/dev/null | head -24 | tr '\n' ' ')"
    adb shell input swipe 585 1500 585 1500 1500 >/dev/null 2>&1; sleep 3; dump
    raw_shot "widget3-resize-handles"
    log "widget3: بعد الضغط المطوّل (مقابض) — $(texts 2>/dev/null | head -20 | tr '\n' ' ')"
    adb shell input swipe 585 1980 585 1660 1500 >/dev/null 2>&1; sleep 3; dump
    raw_shot "widget3-resized"
    adb shell input keyevent 3 >/dev/null 2>&1; sleep 3; clear_overlays || true; dump
    raw_shot "widget3-prayer-42"
    log "widget3: الصلاة بعد التعديل — $(texts 2>/dev/null | head -24 | tr '\n' ' ')"
    { echo "--- الصلاة بعد التعديل ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/widget3-prayer.txt" 2>&1 || true
  else
    log "widget3: مفيش معاينة مواقيت الصلاة"
  fi
  log "widget3: done"
}
# (main، ٢٦ ديسمبر ٣:٥٧) ودجت ٤: نزّل التلاتة من غير أي سحب مقابض، وفريم هوم بعد كل واحد.
place_widget() { # place_widget <label> <shot>
  local label=$1 shot=$2 py
  py=$(python3 - /tmp/ui.xml "$label" <<'PYW'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
want = sys.argv[2]
best = None
for n in root.iter('node'):
    if want in (n.get('text') or ''):
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            best = ((x1 + x2) // 2, (y1 + y2) // 2); break
if best: print(*best)
PYW
)
  if [ -z "${py:-}" ]; then log "place_widget: «$label» مش في الشجرة"; return 1; fi
  set -- $py
  log "place_widget: «$label» عند ($1,$2)"
  adb shell input swipe "$1" "$2" "$1" "$2" 1200 >/dev/null 2>&1; sleep 2
  adb shell input swipe "$1" "$2" 585 620 1500 >/dev/null 2>&1; sleep 4
  adb shell input keyevent 3 >/dev/null 2>&1; sleep 3; clear_overlays || true; dump
  raw_shot "$shot"
  log "place_widget: الهوم بعد «$label» — $(texts 2>/dev/null | head -24 | tr '\n' ' ')"
  { echo "--- الهوم بعد $label ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/$shot.txt" 2>&1 || true
}
widget4_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  adb shell input keyevent 3 >/dev/null 2>&1; sleep 3; dump
  adb shell input swipe 585 1750 585 1750 1500 >/dev/null 2>&1; sleep 3; dump
  tap "Widgets" >/dev/null 2>&1 || tap "الودجات" >/dev/null 2>&1 || log "widget4: Widgets مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  if ! texts 2>/dev/null | grep -qE 'رفيق|Rafeeq'; then
    adb shell input swipe 585 2000 585 1000 500 >/dev/null 2>&1; sleep 2; dump
  fi
  tap "رفيق" >/dev/null 2>&1 || tap "Rafeeq" >/dev/null 2>&1 || log "widget4: رفيق مش في القايمة"
  sleep 4; clear_overlays || true; dump
  raw_shot "widget4-app"
  { echo "--- ودجات رفيق ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/widget4-app.txt" 2>&1 || true
  log "widget4: ودجات رفيق — $(texts 2>/dev/null | head -26 | tr '\n' ' ')"
  place_widget "مواقيت الصلاة" "widget4-prayer"
  adb shell input swipe 585 1750 585 1750 1500 >/dev/null 2>&1; sleep 3; dump
  tap "Widgets" >/dev/null 2>&1 || tap "الودجات" >/dev/null 2>&1 || true
  sleep 3; clear_overlays || true; dump
  if ! texts 2>/dev/null | grep -qE 'رفيق|Rafeeq'; then
    adb shell input swipe 585 2000 585 1000 500 >/dev/null 2>&1; sleep 2; dump
  fi
  tap "رفيق" >/dev/null 2>&1 || true; sleep 3; dump
  place_widget "4 × 2" "widget4-recitation"
  adb shell input swipe 585 1750 585 1750 1500 >/dev/null 2>&1; sleep 3; dump
  tap "Widgets" >/dev/null 2>&1 || tap "الودجات" >/dev/null 2>&1 || true
  sleep 3; clear_overlays || true; dump
  if ! texts 2>/dev/null | grep -qE 'رفيق|Rafeeq'; then
    adb shell input swipe 585 2000 585 1000 500 >/dev/null 2>&1; sleep 2; dump
  fi
  tap "رفيق" >/dev/null 2>&1 || true; sleep 3; dump
  place_widget "مصروفاتك" "widget4-expenses"
  log "widget4: done"
}
# (main، ٢٦ ديسمبر ٤:١٢) ودجت ٥: نفس التلاتة، بس السحب لوسط الهوم مع إعادة محاولة.
place2() { # place2 <label> <shot> <marker>
  local label=$1 shot=$2 marker=$3 py ok=0 try y
  for try in 1100 1500 800; do
    py=$(python3 - /tmp/ui.xml "$label" <<'PYW'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
want = sys.argv[2]
best = None
for n in root.iter('node'):
    if want in (n.get('text') or ''):
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            best = ((x1 + x2) // 2, (y1 + y2) // 2); break
if best: print(*best)
PYW
)
    [ -z "${py:-}" ] && { log "place2: «$label» مش في الشجرة"; return 1; }
    set -- $py
    log "place2: «$label» عند ($1,$2) → هنسحب لـ(585,$try)"
    adb shell input swipe "$1" "$2" "$1" "$2" 1300 >/dev/null 2>&1; sleep 2
    adb shell input swipe "$1" "$2" 585 "$try" 1800 >/dev/null 2>&1; sleep 4
    adb shell input keyevent 3 >/dev/null 2>&1; sleep 3; clear_overlays || true; dump
    if texts 2>/dev/null | grep -q "$marker"; then ok=1; log "place2: «$label» نزل على الهوم (محاولة y=$try)"; break; fi
    log "place2: «$label» مانزلش عند y=$try — بنعيد"
    adb shell input swipe 585 1750 585 1750 1500 >/dev/null 2>&1; sleep 3; dump
    tap "Widgets" >/dev/null 2>&1 || tap "الودجات" >/dev/null 2>&1 || true
    sleep 3; clear_overlays || true; dump
    if ! texts 2>/dev/null | grep -qE 'رفيق|Rafeeq'; then
      adb shell input swipe 585 2000 585 1000 500 >/dev/null 2>&1; sleep 2; dump
    fi
    tap "رفيق" >/dev/null 2>&1 || true; sleep 3; dump
  done
  raw_shot "$shot"
  { echo "--- الهوم بعد $label ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/$shot.txt" 2>&1 || true
  log "place2: الهوم بعد «$label» — $(texts 2>/dev/null | head -26 | tr '\n' ' ')"
  [ "$ok" = 1 ] && return 0 || return 1
}
widget5_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  adb shell input keyevent 3 >/dev/null 2>&1; sleep 3; dump
  adb shell input swipe 585 1750 585 1750 1500 >/dev/null 2>&1; sleep 3; dump
  tap "Widgets" >/dev/null 2>&1 || tap "الودجات" >/dev/null 2>&1 || log "widget5: Widgets مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  if ! texts 2>/dev/null | grep -qE 'رفيق|Rafeeq'; then
    adb shell input swipe 585 2000 585 1000 500 >/dev/null 2>&1; sleep 2; dump
  fi
  tap "رفيق" >/dev/null 2>&1 || tap "Rafeeq" >/dev/null 2>&1 || log "widget5: رفيق مش في القايمة"
  sleep 4; clear_overlays || true; dump
  raw_shot "widget5-app"
  { echo "--- ودجات رفيق ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/widget5-app.txt" 2>&1 || true
  place2 "مواقيت الصلاة" "widget5-prayer" "العشاء"
  place2 "4 × 2" "widget5-recitation" "التلاوة"
  place2 "مصروفاتك" "widget5-expenses" "سجّل مصروف"
  log "widget5: done"
}
# (main، ٢٦ ديسمبر ٤:٢٨) ودجت ٦: بنستخدم input draganddrop (ضغط مطوّل وسحب في أمر واحد).
place3() { # place3 <label> <shot> <marker>
  local label=$1 shot=$2 marker=$3 py
  py=$(python3 - /tmp/ui.xml "$label" <<'PYW'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
want = sys.argv[2]
best = None
for n in root.iter('node'):
    if want in (n.get('text') or ''):
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            best = ((x1 + x2) // 2, (y1 + y2) // 2); break
if best: print(*best)
PYW
)
  [ -z "${py:-}" ] && { log "place3: «$label» مش في الشجرة"; return 1; }
  set -- $py
  log "place3: «$label» عند ($1,$2) — draganddrop لـ(585,1000)"
  adb shell input draganddrop "$1" "$2" 585 1000 2500 >/dev/null 2>&1 || adb shell input swipe "$1" "$2" 585 1000 2500 >/dev/null 2>&1
  sleep 4
  adb shell input keyevent 3 >/dev/null 2>&1; sleep 3; clear_overlays || true; dump
  raw_shot "$shot"
  { echo "--- الهوم بعد $label ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/$shot.txt" 2>&1 || true
  log "place3: الهوم بعد «$label» — $(texts 2>/dev/null | head -26 | tr '\n' ' ')"
  texts 2>/dev/null | grep -q "$marker" && { log "place3: «$label» نزل ✅"; return 0; }
  log "place3: «$label» مانزلش"; return 1
}
widget6_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  adb shell input keyevent 3 >/dev/null 2>&1; sleep 3; dump
  adb shell input swipe 585 1750 585 1750 1500 >/dev/null 2>&1; sleep 3; dump
  tap "Widgets" >/dev/null 2>&1 || tap "الودجات" >/dev/null 2>&1 || log "widget6: Widgets مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  if ! texts 2>/dev/null | grep -qE 'رفيق|Rafeeq'; then
    adb shell input swipe 585 2000 585 1000 500 >/dev/null 2>&1; sleep 2; dump
  fi
  tap "رفيق" >/dev/null 2>&1 || tap "Rafeeq" >/dev/null 2>&1 || log "widget6: رفيق مش في القايمة"
  sleep 4; clear_overlays || true; dump
  raw_shot "widget6-app"
  place3 "مواقيت الصلاة" "widget6-prayer" "العشاء"
  log "widget6: done"
}
# (main، ٢٦ ديسمبر ٤:٢٩) ودجت ٧: فريمات معاينات الودجات التلاتة + حدود كل كارت عشان تتقص.
widget7_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  adb shell input keyevent 3 >/dev/null 2>&1; sleep 3; dump
  adb shell input swipe 585 1750 585 1750 1500 >/dev/null 2>&1; sleep 3; dump
  tap "Widgets" >/dev/null 2>&1 || tap "الودجات" >/dev/null 2>&1 || log "widget7: Widgets مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  if ! texts 2>/dev/null | grep -qE 'رفيق|Rafeeq'; then
    adb shell input swipe 585 2000 585 1000 500 >/dev/null 2>&1; sleep 2; dump
  fi
  tap "رفيق" >/dev/null 2>&1 || tap "Rafeeq" >/dev/null 2>&1 || log "widget7: رفيق مش في القايمة"
  sleep 4; clear_overlays || true; dump
  raw_shot "widget7-previews"
  cp /tmp/ui.xml "$OUT/widget7-previews.xml" 2>/dev/null || true
  python3 - /tmp/ui.xml > "$OUT/widget7-preview-bounds.txt" 2>&1 <<'PYW'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    d = (n.get('content-desc') or '').strip()
    if not (t or d):
        continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m:
        continue
    x1, y1, x2, y2 = map(int, m.groups())
    print("%d %d %d %d | %s | %s" % (x1, y1, x2, y2, t[:50], d[:50]))
PYW
  log "widget7: حدود المعاينات — $(head -20 "$OUT/widget7-preview-bounds.txt" | tr '\n' ' ; ')"
  adb shell input swipe 585 2000 585 1200 500 >/dev/null 2>&1; sleep 2; clear_overlays || true; dump
  raw_shot "widget7-previews2"
  cp /tmp/ui.xml "$OUT/widget7-previews2.xml" 2>/dev/null || true
  python3 - /tmp/ui.xml >> "$OUT/widget7-preview-bounds.txt" 2>&1 <<'PYW'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
print('--- بعد التمرير ---')
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if not t:
        continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m:
        continue
    x1, y1, x2, y2 = map(int, m.groups())
    print("%d %d %d %d | %s" % (x1, y1, x2, y2, t[:50]))
PYW
  log "widget7: بعد التمرير — $(texts 2>/dev/null | head -24 | tr '\n' ' ')"
  log "widget7: done"
}
# (main، ٢٦ ديسمبر ٤:٥٠) ودجت ٨: معاينات الودجات في الثيمين، مع تمرير لفوق عشان التلاوة تبان كاملة.
shoot_widget_previews() { # shoot_widget_previews <theme>
  local th=$1
  set_lang $th ar
  restart_home; sleep 5; clear_overlays || true
  adb shell input keyevent 3 >/dev/null 2>&1; sleep 3; dump
  adb shell input swipe 585 1750 585 1750 1500 >/dev/null 2>&1; sleep 3; dump
  tap "Widgets" >/dev/null 2>&1 || tap "الودجات" >/dev/null 2>&1 || log "widget8($th): Widgets مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  if ! texts 2>/dev/null | grep -qE 'رفيق|Rafeeq'; then
    adb shell input swipe 585 2000 585 1000 500 >/dev/null 2>&1; sleep 2; dump
  fi
  tap "رفيق" >/dev/null 2>&1 || tap "Rafeeq" >/dev/null 2>&1 || log "widget8($th): رفيق مش في القايمة"
  sleep 4; clear_overlays || true
  adb shell input swipe 585 900 585 2100 600 >/dev/null 2>&1; sleep 2; dump
  raw_shot "widget8-$th-top"
  cp /tmp/ui.xml "$OUT/widget8-$th-top.xml" 2>/dev/null || true
  python3 - /tmp/ui.xml > "$OUT/widget8-$th-bounds.txt" 2>&1 <<'PYW'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
for n in root.iter('node'):
    t = (n.get('text') or '').strip(); d = (n.get('content-desc') or '').strip()
    if not (t or d):
        continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m:
        continue
    x1, y1, x2, y2 = map(int, m.groups())
    print("%d %d %d %d | %s | %s" % (x1, y1, x2, y2, t[:60], d[:60]))
PYW
  log "widget8($th): فوق — $(texts 2>/dev/null | head -26 | tr '\n' ' ')"
  adb shell input swipe 585 2000 585 1100 600 >/dev/null 2>&1; sleep 2; dump
  raw_shot "widget8-$th-mid"
  cp /tmp/ui.xml "$OUT/widget8-$th-mid.xml" 2>/dev/null || true
  python3 - /tmp/ui.xml >> "$OUT/widget8-$th-bounds.txt" 2>&1 <<'PYW'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
print('--- mid ---')
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if not t:
        continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m:
        continue
    x1, y1, x2, y2 = map(int, m.groups())
    print("%d %d %d %d | %s" % (x1, y1, x2, y2, t[:60]))
PYW
  log "widget8($th): وسط — $(texts 2>/dev/null | head -26 | tr '\n' ' ')"
}
# (main، ٢٦ ديسمبر ٥:٢٥) arr1: صف «وقت الوصول» على رحلة حقيقية القاهرة → الإسكندرية.
arr1_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  navtab transit >/dev/null 2>&1 || log "arr1: تاب المواصلات مش اتفتح"
  sleep 4; clear_overlays || true; dump
  tap "سوبر جيت" >/dev/null 2>&1 || log "arr1: كارت سوبر جيت مش في الشجرة"
  sleep 5; clear_overlays || true; dump
  raw_shot "arr1-company"
  log "arr1: صفحة الشركة — $(texts 2>/dev/null | head -24 | tr '\n' ' ')"
  tap_into "اختار محطة" || log "arr1: صف اختار محطة مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  raw_shot "arr1-picker"
  tap "القاهرة" >/dev/null 2>&1 || log "arr1: شريحة القاهرة مش في الشجرة"
  sleep 3; clear_overlays || true; dump
  tap_row_index 0 1200 || log "arr1: مفيش صف محطة قاهرة"
  sleep 3; clear_overlays || true; dump
  tap_into "إلى" || log "arr1: صف إلى مش في الشجرة"
  sleep 3; clear_overlays || true; dump
  tap "الإسكندرية" >/dev/null 2>&1 || log "arr1: شريحة الإسكندرية مش في الشجرة"
  sleep 3; clear_overlays || true; dump
  tap_row_index 0 1200 || log "arr1: مفيش صف محطة إسكندرية"
  sleep 3; clear_overlays || true; dump
  raw_shot "arr1-both"
  log "arr1: المحطتين — $(texts 2>/dev/null | head -30 | tr '\n' ' ')"
  tap "اعرض الرحلات" >/dev/null 2>&1 || log "arr1: زرار اعرض الرحلات مش في الشجرة"
  sleep 8; clear_overlays || true; dump
  raw_shot "arr1-results"
  cp /tmp/ui.xml "$OUT/arr1-results.xml" 2>/dev/null || true
  { echo "--- نتايج الرحلات ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/arr1-results.txt" 2>&1 || true
  grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | grep -n 'وقت الوصول' > "$OUT/arr1-arrival.txt" 2>&1 || true
  log "arr1: الرحلات — $(texts 2>/dev/null | head -40 | tr '\n' ' ')"
  log "arr1: صف وقت الوصول — $(cat "$OUT/arr1-arrival.txt" 2>/dev/null | tr '\n' ' ')"
  log "arr1: done"
}
# (main، ٢٦ ديسمبر ٩:٤٥) home3: الودجتس التلاتة على الهوم سكرين نفسه، مش معاينات —
# عدّاد بيتحرك، اسم قارئ، سطر الميزانية، وبعدها مقاس ٤×١ بالسحب من المقبض.
touch_dev() { # touch_dev — جهاز اللمس: بنقرا getevent -pl لكل جهاز وندوّر على كود ABS_MT_POSITION_X (0035)
  if [ -s /tmp/touchdev ] && [ -n "$(cat /tmp/touchdev)" ]; then cat /tmp/touchdev; return 0; fi
  adb root >/dev/null 2>&1 || true
  sleep 3
  local d info
  for d in $(adb shell 'ls /dev/input/event*' 2>/dev/null | tr -d '\r'); do
    info=$(adb shell "getevent -pl $d" 2>/dev/null | tr -d '\r')
    case "$info" in
      *"ABS (0035)"*|*ABS_MT_POSITION_X*)
        log "touch_dev: $d"
        echo "$d" > /tmp/touchdev
        echo "$d"
        return 0 ;;
    esac
  done
  log "touch_dev: مفيش جهاز فيه ABS_MT_POSITION_X"
  : > /tmp/touchdev
  echo ""
  return 1
}
drag_ev() { # drag_ev <x1> <y1> <x2> <y2> — أحداث لمتعددة اللمس كاملة + تحويل الإحداثيات لمدى الجهاز.
  # جهاز اللمس في الإيموليتور مداه ٠..١٠٧٩ (العرض الفيزيائي) بينما الشاشة معرّفة ١١٧٠، فمن غير التحويل
  # اللمسة بتقع في مكان تاني خالص — وده اللي خلّى اللانشر مايبدأش السحب في الرن اللي فات.
  local d x1=$1 y1=$2 x2=$3 y2=$4 i nx ny
  d=$(touch_dev)
  if [ -z "$d" ]; then log "drag_ev: مفيش جهاز لمس"; return 1; fi
  local mx my sw sh
  mx=$(adb shell "getevent -pl $d" 2>/dev/null | tr -d '\r' | sed -n 's/.*ABS_MT_POSITION_X.*max \([0-9]*\).*/\1/p' | head -1)
  my=$(adb shell "getevent -pl $d" 2>/dev/null | tr -d '\r' | sed -n 's/.*ABS_MT_POSITION_Y.*max \([0-9]*\).*/\1/p' | head -1)
  sw=$(adb shell wm size 2>/dev/null | tr -d '\r' | sed -n 's/.*Override size: \([0-9]*\)x\([0-9]*\).*/\1/p' | head -1)
  sh=$(adb shell wm size 2>/dev/null | tr -d '\r' | sed -n 's/.*Override size: \([0-9]*\)x\([0-9]*\).*/\2/p' | head -1)
  mx=${mx:-1080}; my=${my:-2400}; sw=${sw:-1170}; sh=${sh:-2532}
  local sx1 sy1 sx2 sy2
  sx1=$(( x1 * mx / sw )); sy1=$(( y1 * my / sh ))
  sx2=$(( x2 * mx / sw )); sy2=$(( y2 * my / sh ))
  log "drag_ev: جهاز $d مدى ${mx}x${my} شاشة ${sw}x${sh} — (${x1},${y1})->(${sx1},${sy1}) ثم (${x2},${y2})->(${sx2},${sy2})"
  adb shell "sendevent $d 3 47 0; sendevent $d 3 57 1; sendevent $d 3 53 $sx1; sendevent $d 3 54 $sy1; sendevent $d 3 48 6; sendevent $d 3 58 50; sendevent $d 1 330 1; sendevent $d 0 0 0" >/dev/null 2>&1
  sleep 1
  for i in 1 2 3 4 5 6 7 8 9 10; do
    nx=$(( sx1 + (sx2 - sx1) * i / 10 )); ny=$(( sy1 + (sy2 - sy1) * i / 10 ))
    adb shell "sendevent $d 3 53 $nx; sendevent $d 3 54 $ny; sendevent $d 0 0 0" >/dev/null 2>&1
    sleep 0.08
  done
  sleep 0.5
  adb shell "sendevent $d 3 57 -1; sendevent $d 1 330 0; sendevent $d 0 0 0" >/dev/null 2>&1
  return 0
}
drag_hold() { # drag_hold <x1> <y1> <x2> <y2> — ضغط مطوّل حقيقي ثم سحب بخطوات، لأن input swipe مش بيمسك
  if drag_ev "$1" "$2" "$3" "$4"; then return 0; fi
  adb shell input motionevent DOWN "$1" "$2" >/dev/null 2>&1
  sleep 1
  local i nx ny
  for i in 1 2 3 4 5 6 7 8; do
    nx=$(( $1 + ($3 - $1) * i / 8 )); ny=$(( $2 + ($4 - $2) * i / 8 ))
    adb shell input motionevent MOVE "$nx" "$ny" >/dev/null 2>&1
    sleep 0.15
  done
  sleep 0.4
  adb shell input motionevent UP "$3" "$4" >/dev/null 2>&1
}
open_widgets_picker() {
  adb shell input keyevent 3 >/dev/null 2>&1; sleep 3; clear_overlays || true; dump
  adb shell input swipe 585 1750 585 1750 1500 >/dev/null 2>&1; sleep 3; dump
  tap "Widgets" >/dev/null 2>&1 || tap "الودجات" >/dev/null 2>&1 || log "home3: Widgets مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  if ! texts 2>/dev/null | grep -qE 'رفيق|Rafeeq'; then
    adb shell input swipe 585 2000 585 1000 500 >/dev/null 2>&1; sleep 2; dump
  fi
  tap "رفيق" >/dev/null 2>&1 || tap "Rafeeq" >/dev/null 2>&1 || log "home3: رفيق مش في القايمة"
  sleep 4; clear_overlays || true; dump
}
widget_center() { # widget_center <label> — أطول عقدة بتحمل اسم الودجت هي كارت المعاينة
  python3 - /tmp/ui.xml "$1" <<'PYC'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
label = sys.argv[2]
best = None
for n in root.iter('node'):
    d = (n.get('content-desc') or '').strip(); t = (n.get('text') or '').strip()
    if label not in d and label not in t:
        continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m:
        continue
    x1, y1, x2, y2 = map(int, m.groups())
    if (y2 - y1) < 300:
        continue
    if best is None or (y2 - y1) > best[0]:
        best = ((y2 - y1), x1, y1, x2, y2)
if best:
    print((best[1] + best[3]) // 2, (best[2] + best[4]) // 2)
PYC
}
# (main، ٢٦ ديسمبر ١١:٤٢) sweep495: لفّة انحدار على النسخة الموقّعة المثبَّتة — الرئيسية والمصروفات
# والتلاوة/المصحف وحسابي والودجتس — بضغطات عادية بس (من غير أي سحب في اللانشر).
install_release_apk() { # install_release_apk — يثبّت الـAPK الموقّع الموجود في RELAPK_PATH ويثبت البصمة في الأثر
  # (main، ٢٦ ديسمبر ١١:١٤) تثبيت الـAPK الموقّع من جوه المرحلة: سكربت الإيموليتور بيموت قبل التثبيت،
  # والمرحلة دي بتنفّذ ومخرجها بيتسجل، فالتثبيت هنا هو اللي بيتحقق منه فعلًا.
  if [ -n "${RELAPK_PATH:-}" ] && [ -f "${RELAPK_PATH}" ]; then
    {
      echo "mark=phase-install-start ${RELAPK_PATH}"
      sha256sum "${RELAPK_PATH}"
      adb uninstall "$PKG" >/dev/null 2>&1 || true
      adb install "${RELAPK_PATH}" 2>&1 | tail -3
      adb shell pm clear "$PKG" >/dev/null 2>&1 || true
      adb shell pm list packages | grep -c "$PKG"
      # الأذونات: السكربت اللي في الـworkflow بيموت قبلها، فشاشة «خطوتين سريعين» بتفضل فوق كل شاشة.
      for perm in android.permission.ACCESS_FINE_LOCATION android.permission.ACCESS_COARSE_LOCATION android.permission.POST_NOTIFICATIONS; do
        adb shell pm grant "$PKG" "$perm" >/dev/null 2>&1 || true
      done
      adb shell appops set "$PKG" REQUEST_INSTALL_PACKAGES ignore >/dev/null 2>&1 || true
    } >> "$OUT/progress.txt" 2>&1
    sha256sum "${RELAPK_PATH}" | tee "$OUT/installed-apk-sha256.txt"
    echo "mark=phase-install-done" >> "$OUT/progress.txt"
  else
    echo "mark=phase-install-skipped relapk=${RELAPK_PATH:-unset}" >> "$OUT/progress.txt"
  fi
}

# (main، ٢٦ ديسمبر ١:٣٦) uatest: يشغّل connectedAndroidTest (تيست UiAutomator بتاع السحب والتحجيم)
# ويسحب كل صورة كتبها التيست على الجهاز، وكمان نتيجة التيست نفسها.
# (main، ٢٦ ديسمبر ١:٣٦) hostshot: شاشة الـAppWidgetHost في الـdebug — كل مقاس في كل ثيم.
# أسماء المقاسات/الثيمات مش معروفة قبل ما الشاشة تتعمل، فالمرحلة بتطبع الشجرة كاملة وبتصوّر كل ضغطة.
allow_widget_host() { # allow_widget_host — أول ربط لودجت في الـAppWidgetHost بيطلع حوار نظام
  # «Create widget and allow access?» بـCANCEL/CREATE. من غير ما ندوس CREATE، الشاشة بتفضل على الحوار
  # وكل المقاسات بتتصوّر كحوار واحد (رن 51950112735).
  dump
  if grep -q 'CREATE' /tmp/ui.xml 2>/dev/null; then
    tap "Always allow" >/dev/null 2>&1 || true
    if tap "CREATE"; then log "allow_widget_host: دوّسنا CREATE"; sleep 3; clear_overlays || true; dump; return 0; fi
    log "allow_widget_host: حوار موجود بس CREATE ماتدعسش"
    return 1
  fi
  return 0
}
hostshot_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  local th t
  for th in light dark amoled; do
    # الثيم هنا من إعداد التطبيق نفسه (light/dark/amoled)، مش من وضع النظام، عشان الرن الواحد يغطي التلاتة.
    set_lang_theme ar "$th"
    restart_home; sleep 5; clear_overlays || true; dump
    tap "تخطّي" >/dev/null 2>&1 || true; sleep 2
    # (main، ٢٦ ديسمبر ١:٤٥) الشاشة بتتفتح بالـcomponent مباشرة: أضمن من الدخول من الدرج.
    adb shell am start -n "$PKG/eg.rafeeq.app.debug.WidgetGalleryActivity" >/dev/null 2>&1
    sleep 5; clear_overlays || true; dump
    raw_shot "host-$th-0"
    log "hostshot($th): المعرض — $(texts 2>/dev/null | head -24 | tr '\n' ' ')"
    allow_widget_host || log "hostshot($th): حوار الـhost ماتحلش"
    local opened=0
    for t in "الودجتس" "ودجتس" "معاينة الودجت" "AppWidgetHost" "Widgets"; do
      if tap "$t" >/dev/null 2>&1; then opened=1; log "hostshot($th): دوسنا «$t»"; break; fi
    done
    [ "$opened" = 0 ] && log "hostshot($th): مفيش مدخل للشاشة في الشجرة"
    sleep 3; clear_overlays || true; dump
    raw_shot "host-$th-1"
    cp /tmp/ui.xml "$OUT/host-$th-1.xml" 2>/dev/null || true
    log "hostshot($th): الشاشة — $(texts 2>/dev/null | head -30 | tr '\n' ' ')"
    local sz
    # (main، ٢٦ ديسمبر ٥:٣٥) أزرار المعرض بأرقام لاتينية («2×2» «4×2») زي ما شفناها في رن 51956386746؛
    # القايمة القديمة كانت عربية-هندية بس، فكانت ممكن تلف على صفر مقاس.
    for sz in "2×2" "4×2" "4×1" "4×3" "٤ × ٢" "٤×٢" "4 × 2" "4x2" "٢ × ٢" "٢×٢" "2 × 2" "2x2" "٤ × ١" "٤×١" "4 × 1" "4x1"; do
      if tap "$sz" >/dev/null 2>&1; then
        sleep 2; dump
        allow_widget_host >/dev/null 2>&1 || true
        raw_shot "host-$th-$(echo "$sz" | tr -d ' ×')"
        log "hostshot($th): مقاس «$sz» — $(texts 2>/dev/null | head -16 | tr '\n' ' ')"
      fi
    done
    if tap "تغيير الخلفية" >/dev/null 2>&1 || tap "الخلفية" >/dev/null 2>&1; then
      sleep 2; dump; raw_shot "host-$th-bg"
      log "hostshot($th): الخلفية — $(texts 2>/dev/null | head -20 | tr '\n' ' ')"
    fi
  done
  log "hostshot: done"
}
# (main، ٢٦ ديسمبر ١:٣٦) relexclude: يتأكد إن التيست وشاشة الـdebug مش في الـAPK الموقّع اللي بيتوزّع.
relexclude_phase() {
  install_release_apk
  {
    echo "== instrumentation على الجهاز"
    adb shell pm list instrumentation 2>&1 | head -10
    echo "== حزم التيست"
    adb shell pm list packages 2>&1 | grep -i "$PKG" || true
  } > "$OUT/relexclude.txt" 2>&1
  set_lang light ar
  restart_home; sleep 6; clear_overlays || true; dump
  tap "تخطّي" >/dev/null 2>&1 || true; sleep 2; dump
  raw_shot "rel-home"
  local hits
  hits=$(grep -oiE 'AppWidgetHost|معاينة الودجت|WidgetPreview|hostpreview' /tmp/ui.xml 2>/dev/null | sort -u | tr '\n' ' ')
  { echo "== نص الشاشة فيه أثر للشاشة الـdebug؟"; echo "hits: ${hits:-لا شيء}"; } >> "$OUT/relexclude.txt" 2>&1
  log "relexclude: أثر الشاشة الـdebug في الـUI — ${hits:-لا شيء}"
  if [ -n "${RELAPK_PATH:-}" ] && [ -f "$RELAPK_PATH" ]; then
    python3 - "$RELAPK_PATH" >> "$OUT/relexclude.txt" 2>&1 <<'PYR'
import sys, zipfile
p = sys.argv[1]
z = zipfile.ZipFile(p)
needles = [b'AppWidgetHost', b'androidTest', b'AndroidJUnitRunner']
print("apk:", p)
for n in z.namelist():
    if not n.endswith('.dex'):
        continue
    b = z.read(n)
    for needle in needles:
        if needle in b:
            print("FOUND", needle.decode(), "in", n)
print("dex scan done")
PYR
  fi
  { echo "== كراشات"; adb logcat -d 2>/dev/null | grep -iE 'FATAL|AndroidRuntime.*eg.rafeeq' | tail -20; } >> "$OUT/relexclude.txt" 2>&1 || true
  log "relexclude: done — $(tail -3 "$OUT/relexclude.txt" 2>/dev/null | tr '\n' ' ')"
}
# (main، ٢٦ ديسمبر ١:٤٣) pinwidgets: الودجتس على اللانشر من غير أي سحب —
# شاشة الـdebug بتنادي requestPinAppWidget، واللانشر بيحط الودجت بعد موافقة حوار. الضغطات كلها تابات.
tap_on_screen() { # tap_on_screen <label> — يضغط الليبل بس لو مركزه جوه الشاشة، وإلا بيسحب ويحاول تاني.
  # في شاشة المعرض التلات أزرار تحت بعض؛ اللي برّه الشاشة بيرجع إحداثيات سالبة أو أكبر من الطول،
  # والضغط بيروح على أول زرار — وده اللي خلّى «الصلاة» تتثبت مرتين في رن 51948520436.
  local label=$1 i h
  h=$(adb shell wm size 2>/dev/null | tr -d '\r' | sed -n 's/.*Override size: [0-9]*x\([0-9]*\).*/\1/p' | head -1); h=${h:-2532}
  for i in 1 2 3 4; do
    dump
    local xy y
    xy=$(python3 scripts/tap-label.py /tmp/ui.xml "$label" 2>/dev/null || true)
    if [ -n "$xy" ]; then
      y=$(echo "$xy" | awk '{print $2}')
      if [ "$y" -gt 200 ] && [ "$y" -lt $((h - 300)) ]; then
        set -- $xy; adb shell input tap "$1" "$2"; log "tap_on_screen: «$label» عند ($1,$2)"; return 0
      fi
      log "tap_on_screen: «$label» مركزه y=$y برّه المدى — بنسحب"
    else
      log "tap_on_screen: «$label» مش في الشجرة — بنسحب"
    fi
    adb shell input swipe 585 1900 585 1100 500 >/dev/null 2>&1; sleep 2
  done
  return 1
}
# (main، ٢٦ ديسمبر ٢:٥٨) playshots: صور صفحة المتجر — ١٠٨٠×٢٤٠٠، عربي، من غير ختم الهارنس،
# ومن غير إشعارات أو ساعة مزدحمة (demo mode بيثبت الساعة ١٢:٠٠ والبطارية ١٠٠).
playshots_phase() {
  adb shell wm size 1080x2400 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  # (main، ٢٧ ديسمبر ٢:٠٧) ثيم فاتح من النظام: الـrelease مش debuggable فـrun-as بيفشل وكتابة الـprefs
  # مابتوصلهوش (رن 52027792560 طلع غامق). اللي بيشتغل هو cmd uimode night no.
  adb shell cmd uimode night no >/dev/null 2>&1 || true
  adb shell settings put global sysui_demo_allowed 1 >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command enter >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 1200 >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4 >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false >/dev/null 2>&1 || true
  local th
  for th in dark light; do
    set_lang_theme ar "$th"
    restart_home; sleep 6; clear_overlays || true; dump
    tap "تخطّي" >/dev/null 2>&1 || true; sleep 2; clear_overlays || true; dump
    clean_shot "play-$th-1-home"
    navtab transit >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
    clean_shot "play-$th-2-transit"
    navtab prayer >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
    clean_shot "play-$th-3-prayer"
    if tap "المصحف" >/dev/null 2>&1; then sleep 6; clear_overlays || true; dump; clean_shot "play-$th-4-mushaf"; fi
    navtab home >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
    if tap "مصروفاتك" >/dev/null 2>&1 || tap "المصروفات" >/dev/null 2>&1; then sleep 4; clear_overlays || true; dump; clean_shot "play-$th-5-expenses"; adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2; fi
    navtab paper >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
    clean_shot "play-$th-6-paper"
    # (main، ٢٦ ديسمبر ٣:٠٣) شاشة Pro: السعر اللي في التطبيق لازم يطابق اللي على المتجر — الأرقام كلها تبان.
    navtab account >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
    if tap "باقات Pro" >/dev/null 2>&1 || tap "الاشتراك والمزايا" >/dev/null 2>&1 || tap "Pro" >/dev/null 2>&1; then
      sleep 4; clear_overlays || true; dump
      clean_shot "play-$th-7-pro"
      log "play($th): Pro — $(texts 2>/dev/null | head -30 | tr '\n' ' ')"
      adb shell input swipe 585 1900 585 1100 500 >/dev/null 2>&1; sleep 2; dump
      clean_shot "play-$th-7b-pro-scrolled"
      log "play($th): Pro بعد السحب — $(texts 2>/dev/null | head -30 | tr '\n' ' ')"
      adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
    else
      log "play($th): مدخل Pro مش في الشجرة"
    fi
    log "play($th): $(ls "$OUT" | grep -c "^play-$th-") لقطات"
  done
  adb shell am broadcast -a com.android.systemui.demo -e command exit >/dev/null 2>&1 || true
  log "playshots: done"
}
# (main، ٢٦ ديسمبر ٣:٠٦) boxread: أرقام صندوق اللانشر الحقيقية لودجت الصلاة ٤×٢، نص الشاشة زي ما هو.
boxread_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  adb shell am start -n "$PKG/eg.rafeeq.app.debug.WidgetGalleryActivity" >/dev/null 2>&1
  sleep 6; clear_overlays || true; dump
  raw_shot "box-1-gallery"
  { echo "--- شاشة المعرض قبل التثبيت ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/box-1-gallery.txt" 2>&1 || true
  log "boxread: قبل — $(texts 2>/dev/null | head -20 | tr '\n' ' ')"
  # تثبيت الصلاة ٤×٢
  tap_on_screen "تثبيت ودجت الصلاة" || tap_on_screen "ودجت الصلاة ٤×٢" || log "boxread: زر التثبيت مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  tap "ADD TO HOME SCREEN" || tap "ADD" || log "boxread: حوار اللانشر مش في الشجرة"
  sleep 4; clear_overlays || true
  # رجوع للمعرض — الأرقام بتتحدث بعد الربط
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  adb shell am start -n "$PKG/eg.rafeeq.app.debug.WidgetGalleryActivity" >/dev/null 2>&1
  sleep 6; clear_overlays || true; dump
  raw_shot "box-2-after-pin"
  { echo "--- شاشة المعرض بعد التثبيت ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/box-2-after-pin.txt" 2>&1 || true
  { echo "=== كل سطر فيه dp أو # أو × ==="; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | grep -E 'dp|#|×' ; } > "$OUT/boxread.txt" 2>&1 || true
  log "boxread: السطور بالأرقام — $(cat "$OUT/boxread.txt" 2>/dev/null | tr '\n' ' ')"
  # ونفس الأرقام من dumpsys كاحتياط
  { echo "=== dumpsys appwidget ==="; adb shell dumpsys appwidget 2>/dev/null | grep -E 'minWidth|minHeight|maxWidth|maxHeight|provider|eg.rafeeq' | head -40; } >> "$OUT/boxread.txt" 2>&1 || true
  log "boxread: done"
}
pinwidgets_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  # نسخة واحدة بس: الـdebug والـrelease نفس applicationId، فبنمسح قبل التثبيت.
  adb uninstall "$PKG" >/dev/null 2>&1 || true
  adb install /tmp/prebuilt.apk 2>&1 | tail -2 | tee -a "$OUT/pin-install.txt"
  for perm in android.permission.ACCESS_FINE_LOCATION android.permission.ACCESS_COARSE_LOCATION android.permission.POST_NOTIFICATIONS; do
    adb shell pm grant "$PKG" "$perm" >/dev/null 2>&1 || true
  done
  adb shell appops set "$PKG" REQUEST_INSTALL_PACKAGES ignore >/dev/null 2>&1 || true
  set_lang light ar
  sleep 2; clear_overlays || true
  # شاشة الـdebug مباشرة بالـcomponent
  adb shell am start -n "$PKG/eg.rafeeq.app.debug.WidgetGalleryActivity" 2>&1 | tee -a "$OUT/pin-install.txt"
  sleep 6; clear_overlays || true; dump
  raw_shot "pin-gallery"
  log "pin: شاشة المعرض — $(texts 2>/dev/null | head -20 | tr '\n' ' ')"
  local b n=0
  # (main، ٢٦ ديسمبر ١:٤٨) أسماء أزرار التثبيت في الهيد الجديد: «تثبيت ودجت … على الهوم».
  for b in "تثبيت ودجت الصلاة" "تثبيت ودجت التلاوة" "تثبيت ودجت المصروفات" "ودجت الصلاة ٤×٢" "ودجت التلاوة ٤×٢" "ودجت المصروفات ٤×٢"; do
    if tap_on_screen "$b" >/dev/null 2>&1; then
      n=$((n+1))
      sleep 4; clear_overlays || true; dump
      raw_shot "pin-dialog-$n"
      log "pin: بعد «$b» — $(texts 2>/dev/null | head -14 | tr '\n' ' ')"
      # حوار اللانشر: «إضافة» / «إضافة تلقائية» / Add
      # (main، ٢٦ ديسمبر ٢:٠٠) حوار اللانشر على الإيموليتور إنجليزي كبير: ADD TO HOME SCREEN / CANCEL.
      # المطابقة حساسة لحالة الحرف، فـ«Add» مش بتلاقي «ADD TO HOME SCREEN».
      # (main، ٢٦ ديسمبر ٦:٣٠) الحوار بيتأخر عن الضغط: في رن 51973306520 مالقيناهوش في اللقطة اللي بعدها،
      # فالتطبيق فضل في المقدمة والفريم طلع «المعرض» مش الهوم. بنستنى الحوار لحد ١٢ ثانية.
      local dlg=0 w
      for w in 1 2 3 4 5 6; do
        dump
        if tap "ADD TO HOME SCREEN" || tap "ADD" || tap "Add to Home" || tap "إضافة إلى الشاشة الرئيسية" || tap "إضافة"; then dlg=1; break; fi
        sleep 2
      done
      if [ "$dlg" = 1 ]; then log "pin: وافقنا على الحوار"; else log "pin: حوار الموافقة مظهرش في ١٢ ثانية"; fi
      sleep 4; clear_overlays || true
      adb shell input keyevent 3 >/dev/null 2>&1; sleep 3
      # الفريم لازم يبقى الهوم: بنتأكد مين في المقدمة قبل ما نصوّر، وإلا اللقطة بتتسمّى «الهوم» وهي المعرض.
      local fg
      fg=$(adb shell dumpsys activity activities 2>/dev/null | grep -iE 'topResumedActivity|mResumedActivity' | head -1 | tr -d '\r')
      case "$fg" in
        *launcher*) : ;;
        *) log "pin: اللانشر مش في المقدمة ($fg) — بنضغط هوم تاني"; adb shell input keyevent 3 >/dev/null 2>&1; sleep 3 ;;
      esac
      dump
      raw_shot "pin-home-$n"
      log "pin: الهوم بعد $n — $(texts 2>/dev/null | head -26 | tr '\n' ' ')"
      { echo "--- الهوم بعد $n ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/pin-home-$n.txt" 2>&1 || true
      # رجوع لشاشة المعرض من أولها (force-stop عشان السكرول مايفضلش منزّل)
      adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
      adb shell am start -n "$PKG/eg.rafeeq.app.debug.WidgetGalleryActivity" >/dev/null 2>&1; sleep 5; dump
      log "pin: المعرض رجع — $(texts 2>/dev/null | head -12 | tr '\n' ' ')"
    fi
  done
  # (main، ٢٦ ديسمبر ٣:٤٤) أرقام صندوق كل مقاس: نرجع للمعرض وندوس كل مقاس ونسجّل السطر اللي فيه dp.
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  adb shell am start -n "$PKG/eg.rafeeq.app.debug.WidgetGalleryActivity" >/dev/null 2>&1
  sleep 6; clear_overlays || true; dump
  allow_widget_host >/dev/null 2>&1 || true
  local sz
  for sz in "2×2" "4×2" "4×1" "4×3"; do
    if tap_on_screen "$sz" >/dev/null 2>&1; then
      sleep 3; dump
      # (main، ٢٦ ديسمبر ٤:٠٥) أول ضغطة على مقاس بتطلّع حوار «Create widget and allow access?»
      # اللي بيغطي المعرض، فباقي المقاسات مش بتلاقيها في الشجرة وكلها بتتسحب (رن 51956386746:
      # ١٢ سطر «مش في الشجرة»، وأرقام 4×2 و4×1 و4×3 ماتقاستش). النداء قبل اللوب مش كفاية
      # لأن الحوار بيطلع جوه اللوب؛ بنستدعيها بعد كل ضغطة، وهي بتدوّس «Always allow» + CREATE.
      allow_widget_host >/dev/null 2>&1 || true
      sleep 2; dump
      { echo "--- مقاس $sz ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | grep -E 'dp|#'; } >> "$OUT/pin-boxes.txt" 2>&1
      log "pin: $sz — $(grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | grep -E 'dp|#' | head -2 | tr '\n' ' ')"
      raw_shot "pin-box-$sz"
    fi
  done
  { echo "=== dumpsys options ==="; adb shell dumpsys appwidget 2>/dev/null | grep -A12 'eg.rafeeq' | grep -E 'minWidth|minHeight|maxWidth|maxHeight|options|provider' | head -30; } >> "$OUT/pin-boxes.txt" 2>&1 || true
  adb shell input keyevent 3 >/dev/null 2>&1; sleep 2
  raw_shot "pin-home-all-1"
  sleep 1
  # (harness، ٢٨ ديسمبر ٥:٥٤) الهوم النهائي بيتصوّر نضيف من غير ختم: ده الفريم اللي بيروح المتجر.
  # ممنوع ندوس HOME تاني قبلها — الضغطة التانية بترجّع اللانشر لأول صفحة والودجتس بتختفي
  # (رن 52218183524: الفريم النضيف طلع هوم فاضي).
  clean_shot "pin-home-all-2"
  dump
  { echo "--- الهوم النهائي ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/pin-home-all.txt" 2>&1 || true
  { echo "== ودجتس مربوطة"; adb shell dumpsys appwidget 2>/dev/null | grep -E 'provider|bound|eg.rafeeq' | head -30; } > "$OUT/pin-appwidget.txt" 2>&1 || true
  log "pin: الهوم النهائي — $(texts 2>/dev/null | head -40 | tr '\n' ' ')"
  log "pin: done"
}
# (main، ٢٦ ديسمبر ٦:١٥) pinsys: ودجت الصلاة من قايمة ودجات اللانشر على الـAPK **المنشور** نفسه.
# شاشة المعرض اللي بنستخدمها في pinwidgets موجودة في الـdebug source set بس، فالفريم كان من بناء
# debug لنفس الشجرة. المرحلة دي بتثبّت الـrelease وبتسحب الودجت من قايمة اللانشر بـdraganddrop —
# نفس اللي المستخدم بيعمله — عشان الفريم يبقى من الملف اللي هيتنشر بالظبط.
pinsys_place() { # pinsys_place <match1|match2|...> <expected-widget-desc> — يسحب معاينة ويتأكد إن اللي اتحط هو المطلوب
  local cands=$1 marker=$2 opened=0 pt PT i nb na want
  for pt in "585 1500" "585 1750" "585 400" "200 2200"; do
    set -- $pt
    adb shell input swipe "$1" "$2" "$1" "$2" 1400; sleep 3
    dump
    if tap "الودجات" "ودجات" "Widgets" "Widget"; then opened=1; log "pinsys: القايمة فتحت من $1,$2"; break; fi
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 1
  done
  [ "$opened" = 0 ] && { echo "picker not opened for $want" >> "$OUT/pinsys.txt"; return 1; }
  sleep 3; dump
  for i in 1 2 3 4 5 6; do dump; grep -q "رفيق" /tmp/ui.xml && break; adb shell input swipe 585 1900 585 900 300; sleep 2; done
  tap "رفيق" >/dev/null 2>&1 || true
  sleep 2; dump
  # (main، ٢٦ ديسمبر ٨:٣٠) المعاينات بتبقى تحت الشاشة: في رن 51988105123 البحث بدون scroll لقى
  # معاينة الصلاة تاني فسحب صلاة بدل المصروفات. بنلف على الشيت ونستنى الرسم في كل خطوة.
  # (main، ٢٦ ديسمبر ٨:٣٤) التلاوة اسمها في المنتقي «التلاوة» (strings_widget.xml، 0x7f0f0090)،
  # مش «إذاعة القرآن» ومش الوصف. بنجرّب مرشّحين بالترتيب بدل ما نعتمد على واحد.
  local PT="" cand
  while IFS= read -r cand; do
    [ -z "$cand" ] && continue
    want="$cand"
    for i in 1 2 3 4 5 6 7 8; do
      sleep 2; dump
      PT=$(python3 - /tmp/ui.xml "$want" <<'PYA'
import sys, re, xml.etree.ElementTree as ET
tree, want = sys.argv[1], sys.argv[2]
t=ET.parse(tree); best=None
for n in t.iter('node'):
    hay=((n.get('content-desc') or '')+' '+(n.get('text') or ''))
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1,y1,x2,y2=map(int,m.groups())
    if want in hay and (y2 - y1) > 150 and (x2 - x1) > 300:
        if best is None or (x2 - x1) * (y2 - y1) > (best[2] - best[0]) * (best[3] - best[1]):
            best=(x1,y1,x2,y2)
print(" ".join(map(str,best)) if best else "")
PYA
)
      if [ -n "${PT:-}" ]; then break; fi
      adb shell input swipe 585 1900 585 1100 400 >/dev/null 2>&1
    done
    # (main، ٢٦ ديسمبر ٩:٠٨) «[ ... ] && break» كآخر أمر في جسم الحلقة بيرجّع ١ مع set -e فيقتل
    # السكربت كله (رن 51992912434 مات بعد ما القايمة فتحت). لازم if صريحة.
    if [ -n "${PT:-}" ]; then break; fi
  done < <(printf '%s\n' "$cands" | tr '|' '\n')
  { echo "preview for «$cands»: ${PT:-NOT-IN-TREE} (matched: ${want:-none})"; } >> "$OUT/pinsys.txt"
  if [ -z "${PT:-}" ]; then
    log "pinsys: معاينة «${want:-}» مش في الشجرة — بنكتب شجرة المنتقي كلها"
    { echo "== picker tree, looking for «$want»"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g';
      grep -o 'content-desc="[^"]*"' /tmp/ui.xml | sed 's/content-desc=//;s/"//g'; } >> "$OUT/pinsys.txt" 2>&1 || true
    return 1
  fi
  set -- $PT
  local PCX=$(( ($1+$3)/2 )) PCY=$(( ($2+$4)/2 ))
  # (main، ٢٦ ديسمبر ٨:٣٠) قبل السحب بنعدّ الودجتس على الهوم، وبعدين بنتأكد إن واحد جديد ظهر
  # ووصفه فيه العلامة المتوقعة — عشان ما نعدّش سحب صلاة بدل مصروفات كدليل.
  # (main، ٢٦ ديسمبر ١٠:٠٤) العدّ كان من شجرة المنتقي، والمعاينات نفسها LauncherAppWidgetHostView،
  # فـ nb طلع ١ والودجت الحقيقي ١ كمان والفرق اتدفن (رن 51999005237: hosts 1 → 1). العدّ من الهوم والمنتقي مقفول.
  adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 3
  nb=$(host_boxes | wc -l)
  log "pinsys: سحب «$want» من ($PCX,$PCY) — على الهوم $nb ودجت"
  # (main، ٢٦ ديسمبر ١٠:٣٢) محاولتين للسحب: في 52002666430 الصلاة والفلوس الاتنين ماحطّوش، والودجت
  # اللي ظهر بعدين ظهر لوحده — يعني السحب بيروح هدر أحيانًا. بنعيده مرة تانية قبل ما نعلن الفشل.
  local got=0 att
  for att in 1 2; do
    adb shell input draganddrop "$PCX" "$PCY" 585 900 1800 >/dev/null 2>&1
    sleep 6
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
    adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 4
    dump
    na=$(host_boxes | wc -l)
    got=0
    if [ "${na:-0}" -gt "${nb:-0}" ] && grep -q "$marker" /tmp/ui.xml 2>/dev/null; then got=1; break; fi
    log "pinsys: محاولة السحب $att لـ«$want» — الودجتس $nb → ${na:-0}، العلامة مش موجودة"
    if [ "$att" = 1 ]; then
      tap "الودجات" "ودجات" "Widgets" "Widget" >/dev/null 2>&1 || true; sleep 3
      for i in 1 2 3; do dump; grep -q "رفيق" /tmp/ui.xml && break; adb shell input swipe 585 1900 585 900 300; sleep 2; done
      tap "رفيق" >/dev/null 2>&1 || true; sleep 2
    fi
  done
  { echo "placed $want -> hosts $nb -> $na, marker «$marker» found: $got"; } >> "$OUT/pinsys.txt"
  if [ "$got" = 0 ]; then
    log "pinsys: «$want» ماحطّش ودجت جديد بعلامة «$marker» (الودجتس $nb → $na)"
    return 1
  fi
  return 0
}
# (main، ٢٦ ديسمبر ٦:١٥) pinsys: الودجتس التلاتة من قايمة ودجات اللانشر على الـAPK **المنشور** نفسه.
# شاشة المعرض موجودة في الـdebug source set بس، فالفريم كان من بناء debug لنفس الشجرة. المرحلة دي
# بتثبّت الـrelease وبتسحب التلاتة بـdraganddrop — نفس اللي المستخدم بيعمله.
# (main، ٢٦ ديسمبر ٩:١٦) qamatrix: مسار qaMatrix في شاشة الـdebug — بيبعت المقاس **صريح**
# (OPTION_APPWIDGET_SIZES = SizeF(250,40)…) بدل حساب 70*cells-30، فمفيش host padding بيخصم منه.
# والمهم: التطبيق نفسه بيسجّل في RafeeqWidgetQA المقاس المتوقع والمقاس اللي وصل فعلًا، وكمان لكل
# TextView: النص، حجمه، عدد سطوره، وهل فيه ellipsis. ده قياس من التطبيق مش من البكسل.
qamatrix_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  # (main، ٢٦ ديسمبر ١١:١٥) QA_FONT: مقاس الخط في المعرض نفسه. ٥١٧ ضاف لايوت 4x2_compact_accessible
  # اللي بيطلع على خط ١٫٥ وخانة ١١٠–١٤٤dp، فبنقيسه بمقاسات ١١٠/١٢٨/١٤٤ على خط ١٫٥.
  local QA_FONT_V="${QA_FONT:-1.0}"
  adb shell settings put system font_scale "$QA_FONT_V" >/dev/null 2>&1
  set_lang light ar
  adb uninstall "$PKG" >/dev/null 2>&1 || true
  adb install /tmp/prebuilt.apk 2>&1 | tail -2 | tee -a "$OUT/qa-install.txt"
  for perm in android.permission.ACCESS_FINE_LOCATION android.permission.ACCESS_COARSE_LOCATION android.permission.POST_NOTIFICATIONS; do
    adb shell pm grant "$PKG" "$perm" >/dev/null 2>&1 || true
  done
  set_lang light ar
  # (main، ٢٦ ديسمبر ١٠:٤٤) أول ربط في عمر العملية بيتلغي مهما دوّسنا CREATE: رن 52004896483 طلع برضه
  # «الربط اتلغى لـالمصروفات» وصفر سطور على ١١٠×١١٠، وباقي المقاسات اشتغلت (١٣/٣٣/٣٢ سطر). بنعمل ربط
  # تجريبي ونقفله الأول، فبعدها علم «Always allow» بيبقى محفوظ وكل مقاس بيربط من أول مرة.
  adb shell am force-stop "$PKG" >/dev/null 2>&1 || true
  adb shell am start -n "$PKG/eg.rafeeq.app.debug.WidgetGalleryActivity" --ei qa_width_dp 250 --ei qa_height_dp 110 >/dev/null 2>&1
  local wi
  for wi in 1 2 3; do
    sleep 5; dump
    if grep -q 'Create widget and allow access' /tmp/ui.xml 2>/dev/null; then
      tap "Always allow" >/dev/null 2>&1 || true
      tap "CREATE" >/dev/null 2>&1 || true
      sleep 3
    else
      break
    fi
  done
  adb shell am force-stop "$PKG" >/dev/null 2>&1 || true
  sleep 2
  log "qamatrix: ربط تجريبي اتاخد وقفلناه (warm-up) قبل قياس المقاسات"
  local s w h
  local -a QSIZES
  if [ "$QA_FONT_V" = "1.0" ]; then
    QSIZES=("110 110" "250 110" "250 40" "250 180")
  else
    QSIZES=("250 110" "250 128" "250 144" "250 180")
  fi
  for s in "${QSIZES[@]}"; do
    set -- $s; w=$1; h=$2
    adb shell am force-stop "$PKG" >/dev/null 2>&1 || true
    adb logcat -c >/dev/null 2>&1 || true
    adb shell am start -n "$PKG/eg.rafeeq.app.debug.WidgetGalleryActivity" --ei qa_width_dp "$w" --ei qa_height_dp "$h" >/dev/null 2>&1
    # (main، ٢٦ ديسمبر ١٠:٠٣) رن 51998947146: الأربع فريمات طلعوا حوار النظام «Create widget and allow access?»
    # ومفيش ولا سطر RafeeqWidgetQA — يعني المعرض مارسمش أصلًا. الحوار بيتنادى مع كل محاولة ربط، فبندوّر
    # عليه في لوب قبل الفريم. وبعدها بنشترط سطر من التطبيق نفسه؛ لو مفيش، الفريم يتسمى INVALID مش قياس.
    local tries dlg=0
    for tries in 1 2 3 4 5; do
      sleep 6; dump
      if grep -q 'Create widget and allow access' /tmp/ui.xml 2>/dev/null; then
        tap "Always allow" >/dev/null 2>&1 || true
        tap "CREATE" >/dev/null 2>&1 || true
        dlg=$((dlg + 1)); sleep 3; dump
        # (main، ٢٦ ديسمبر ١٠:٣٢) رن 52002732118: أول مقاس (110×110) طلع «الربط اتلغى لـالمصروفات»
        # وصفر سطور — يعني الضغط على CREATE مامسكش والحوار اتقفل بإلغاء. بنعيد الضغط ونتأكد.
        if grep -q 'Create widget and allow access' /tmp/ui.xml 2>/dev/null; then
          tap "CREATE" >/dev/null 2>&1 || true; sleep 3; dump
        fi
      else
        break
      fi
    done
    sleep 4; clear_overlays || true; dump
    local qan qtag=""
    qan=$(adb logcat -d -s RafeeqWidgetQA 2>/dev/null | grep -c 'RafeeqWidgetQA' || true)
    if [ "${qan:-0}" -eq 0 ]; then
      qtag="-INVALID"
      log "qamatrix ${w}x${h}: صفر سطر من التطبيق (الحوار اتشال $dlg مرة) — الفريم ده مش قياس"
    fi
    raw_shot "qa-${w}x${h}${qtag}"
    { echo "== RafeeqWidgetQA ${w}x${h}  (app lines: ${qan:-0}, dialogs dismissed: $dlg, frame: qa-${w}x${h}${qtag})"; adb logcat -d -s RafeeqWidgetQA 2>/dev/null | tr -d '\r';
      echo "== الشجرة (النص الظاهر، ومنها شريط التشخيص)";
      grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g';
      echo "== content-desc"; grep -o 'content-desc="[^"]*"' /tmp/ui.xml | sed 's/content-desc=//;s/"//g'; } > "$OUT/qa-${w}x${h}.txt" 2>&1
    log "qamatrix ${w}x${h}: $(grep -c 'RafeeqWidgetQA' "$OUT/qa-${w}x${h}.txt" 2>/dev/null || echo 0) سطر من التطبيق"
  done
  log "qamatrix: done"
}
# (main، ٢٧ ديسمبر ١:٥٢) storemushaf: لقطة متجر خام واحدة — المصحف على الفاتحة، ١٠٨٠×٢٤٠٠،
# ثيم فاتح، ضيف (من غير حساب)، من غير ختم الهارنس ومن غير أدوات على الشاشة.
storemushaf_phase() {
  adb shell wm size 1080x2400 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  adb shell settings put global sysui_demo_allowed 1 >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command enter >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 1200 >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4 >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false >/dev/null 2>&1 || true
  # (main، ٢٧ ديسمبر ٢:٥٨) STORE_DEBUG=1: نفس اللقطة على بناء الـdebug لنفس الهاش. الـrelease مش debuggable
  # فـrun-as بيفشل والثيم والصفحة مابيتكتبوش؛ والصور الأصلية للستور نفسها كانت من debug.
  if [ "${STORE_DEBUG:-0}" = 1 ]; then
    adb uninstall "$PKG" >/dev/null 2>&1 || true
    adb install /tmp/prebuilt.apk 2>&1 | tail -2 | tee -a "$OUT/storemushaf.txt"
    sha256sum /tmp/prebuilt.apk | tee -a "$OUT/storemushaf.txt"
  else
    install_release_apk
  fi
  # (main، ٢٧ ديسمبر ٣:١٠) رن 52034952421: حوار إذن الإشعارات قعد على الشاشة وقفل المسار. بنمنح الأذونات
  # قبل التشغيل بدل ما نستنى الحوار.
  for perm in android.permission.POST_NOTIFICATIONS android.permission.ACCESS_FINE_LOCATION android.permission.ACCESS_COARSE_LOCATION; do
    adb shell pm grant "$PKG" "$perm" >/dev/null 2>&1 || true
  done
  { echo "== storemushaf"; echo "wm size: $(adb shell wm size 2>/dev/null | tr -d '\r')"; echo "wm density: $(adb shell wm density 2>/dev/null | tr -d '\r')"; } > "$OUT/storemushaf.txt" 2>&1
  # ضيف + فاتح + عربي + الصفحة ١ (الفاتحة). الصفحة بتتقرأ من الـprefs فمفيش داعي نلف في الفهرس.
  # (main، ٢٧ ديسمبر ٣:٢٣) القارئ ليه ورق خاص بيه (rafeeq_mushaf_mode، الافتراضي night) — عشان كده الفريم
  # طلع غامق والتطبيق فاتح. وبيقدّم rfq_wird_last_read على rafeeq_last_mushaf_page، فبنكتب الاتنين.
  local now_ms; now_ms=$(($(date +%s) * 1000))
  printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string><string name="theme">light</string><string name="rfq_lang">ar</string><string name="rafeeq_last_mushaf_page">'"${STORE_PAGE:-1}"'</string><string name="rafeeq_mushaf_mode">day</string><string name="rfq_wird_last_read">{"page":'"${STORE_PAGE:-1}"',"surahNum":0,"surahName":"","at":'"$now_ms"'}</string></map>' > /tmp/store_prefs.xml
  adb push /tmp/store_prefs.xml /data/local/tmp/store_prefs.xml >/dev/null 2>&1
  adb shell run-as "$PKG" mkdir -p shared_prefs >/dev/null 2>&1 || true
  adb shell run-as "$PKG" cp /data/local/tmp/store_prefs.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  echo "prefs: $(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r')" >> "$OUT/storemushaf.txt"
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 2
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 12
  # (main، ٢٧ ديسمبر ٢:٢١) رن 52029389822 وقف عند «القارئ مافتحش على صفحة ١». الشيت التعريفي بيرجع
  # بعد تغيير وضع النظام (الـrelease مش debuggable فـrfq_perms_done مابيتكتبش)، فبنقفل الشيت في لوب
  # وبنكتب الشجرة في اللوج عشان أي فشل يبان سببه.
  local k2
  for k2 in 1 2 3; do
    clear_overlays || true; dump
    tap "تخطّي" >/dev/null 2>&1 || true; sleep 2
    tap "إغلاق" >/dev/null 2>&1 || true; sleep 1
    tap "فهمت" >/dev/null 2>&1 || true; sleep 1
    tap "ALLOW" >/dev/null 2>&1 || true; sleep 1
  done
  { echo "== بعد قفل الشيت"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -20; } >> "$OUT/storemushaf.txt" 2>&1
  # (main، ٢٧ ديسمبر ٢:٤٦) الثيم من الشاشة نفسها: الـrelease مش debuggable فـrun-as بيفشل وprefs
  # مابتوصلش، والتطبيق بيفضل على الغامق/الأسود مهما عملنا cmd uimode night no (رن 52032208620: النظام
  # «Night mode: no» والسطوع ٣١). الطريق اللي بيشتغل: حسابي → صف المظهر → «فاتح».
  if [ "${STORE_DEBUG:-0}" != 1 ]; then
    navtab account >/dev/null 2>&1 || true; sleep 4; clear_overlays || true
    if tap_on_screen "فاتح"; then log "storemushaf: الثيم اتغيّر لفاتح من الشاشة"; else log "storemushaf: «فاتح» مش اتلقى"; fi
    sleep 5; clear_overlays || true; dump
    { echo "== بعد اختيار فاتح"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | grep -E 'فاتح|غامق|أسود|تلقائي|المظهر' | head -6; } >> "$OUT/storemushaf.txt" 2>&1
  fi
  navtab prayer >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  tap "المصحف" >/dev/null 2>&1 || true; sleep 10; clear_overlays || true; dump
  { echo "== بعد المصحف"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -20; } >> "$OUT/storemushaf.txt" 2>&1
  tap "كمّل من هنا" >/dev/null 2>&1 || true; sleep 15; clear_overlays || true; dump
  local i onpage=0
  for i in 1 2 3 4 5 6; do
    dump
    if grep -q "صفحة ${STORE_PAGE:-1} من المصحف" /tmp/ui.xml; then onpage=1; break; fi
    tap "صلاتك" >/dev/null 2>&1 || true; sleep 3
    tap "المصحف" >/dev/null 2>&1 || true; sleep 6
    tap "كمّل من هنا" >/dev/null 2>&1 || true; sleep 6
  done
  { echo "on page 1: $onpage"; grep -o 'صفحة [0-9]* من المصحف' /tmp/ui.xml 2>/dev/null | head -2;
    echo "-- سطور فيها الفاتحة/البسملة:"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | grep -E 'الفاتحة|بسم الله|الحمد|رب العالمين' | head -6;
    echo "-- علامات تحميل:"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | grep -E 'جارٍ|تحميل|بننزل|كمّل من هنا' | head -4; } >> "$OUT/storemushaf.txt" 2>&1
  if [ "$onpage" != 1 ]; then
    { echo "STOPPED: reader did not open on page 1";
      echo "-- الشجرة وقت الوقوف:"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -30; } >> "$OUT/storemushaf.txt"
    log "storemushaf: القارئ مافتحش على صفحة ١ — مفيش لقطة"
    return 0
  fi
  # (main، ٢٧ ديسمبر ٢:٣٣) مش عارفين إذا كان القارئ بيفتح مخفي الأدوات ولا لأ، ولا إذا كان «ليلي» بيقلب
  # لنهاري — فبنصوّر تلات حالات ونختار واحدة بالعين بدل ما نخمّن: زي ما فتح، بعد «ليلي»، وبعد لمسة صفحة.
  { echo "== uimode: $(adb shell cmd uimode night 2>/dev/null | tr -d '\r')"; } >> "$OUT/storemushaf.txt" 2>&1
  clean_shot "store-04-a-asopened"
  tap "ليلي" >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  clean_shot "store-04-b-daytoggle"
  { echo "b-daytoggle: $(grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -6 | tr '\n' ' ')"; } >> "$OUT/storemushaf.txt" 2>&1
  adb shell input tap 540 1200; sleep 3; dump
  clean_shot "store-04-c-pagetap"
  { echo "c-pagetap: $(grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -6 | tr '\n' ' ')"; } >> "$OUT/storemushaf.txt" 2>&1
  cp "$OUT/store-04-a-asopened.png" "$OUT/store-04-mushaf-raw.png" 2>/dev/null || true
  { echo "shot: store-04-mushaf-raw.png $(stat -c %s "$OUT/store-04-mushaf-raw.png" 2>/dev/null || echo missing)"; } >> "$OUT/storemushaf.txt"
  log "storemushaf: done"
}
# (main، ٢٧ ديسمبر ١٠:٠٠) passport: صفحة خدمة جواز السفر من تاب «خلّص ورقك» على الـAPK الموقّع.
# رن 52074781855 (audit1) و52076635749 (p1fix) الاتنين طلعوا «جواز السفر مش اتلقى» لأنهم بيدوروا في
# دليل المكاتب مش في قايمة الخدمات. المرحلة دي بتفتح تاب ورقك، بتلف على الأقسام، وبتصوّر اللي بتلاقيه.
passport_phase() {
  install_release_apk
  set_lang light ar
  restart_home; sleep 6; clear_overlays || true; dump
  local k
  for k in 1 2 3; do
    dump
    tap "تخطّي" >/dev/null 2>&1 || true; sleep 2
    tap "ظبط الأذونات" >/dev/null 2>&1 || true; sleep 2
    tap "إغلاق" >/dev/null 2>&1 || true; sleep 1
  done
  navtab paper || log "passport: تاب ورقك مش اتفتح"
  sleep 4; clear_overlays || true; dump
  { echo "== تاب خلّص ورقك"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -40; } > "$OUT/passport-tree.txt" 2>&1
  local hit=0 i
  for i in 1 2 3 4 5 6 7 8; do
    if tapscroll "جواز السفر"; then hit=1; break; fi
    { echo "-- محاولة $i: مش موجود، الأقسام الظاهرة:"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | grep -vE '^$' | head -12; } >> "$OUT/passport-tree.txt" 2>&1
    adb shell input swipe 540 1900 540 900 400 >/dev/null 2>&1; sleep 3
  done
  if [ "$hit" = 1 ]; then
    sleep 4; clear_overlays || true; dump
    { echo "== بعد دوس جواز السفر"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -30; } >> "$OUT/passport-tree.txt" 2>&1
    if grep -qE 'الأوراق المطلوبة|اختار حالتك|الرسوم|المكاتب|جواز السفر' /tmp/ui.xml; then
      raw_shot "passport-service"
      cp /tmp/ui.xml "$OUT/passport-service.xml" 2>/dev/null || true
      log "passport: الصفحة اتفتحت"
    else
      raw_shot "passport-service-UNCLEAR"
      log "passport: دوسنا بس العنوان مش واضح"
    fi
  else
    raw_shot "passport-NOT-FOUND"
    log "passport: جواز السفر مش موجود في تاب ورقك"
  fi
}
# (main، ٢٧ ديسمبر ١٠:٣٢) review531: الشاشات اللي العيوب المفتوحة عايشة فيها — تاب صلاتك (صف المغرب
# وكارت 0/5) والرئيسية والخزنة (الفراغ الميت). كل فريم من الـAPK الموقّع.
review531_phase() {
  install_release_apk
  set_lang light ar
  restart_home; sleep 6; clear_overlays || true; dump
  local k
  for k in 1 2 3; do
    dump
    tap "تخطّي" >/dev/null 2>&1 || true; sleep 2
    tap "ظبط الأذونات" >/dev/null 2>&1 || true; sleep 2
    tap "إغلاق" >/dev/null 2>&1 || true; sleep 1
  done
  dump; raw_shot "r531-home-top"
  adb shell input swipe 540 1800 540 1000 400 >/dev/null 2>&1; sleep 3; dump; raw_shot "r531-home-mid"
  adb shell input swipe 540 1800 540 1000 400 >/dev/null 2>&1; sleep 3; dump; raw_shot "r531-home-bottom"
  { echo "== الرئيسية (آخر شجرة)"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -40; } > "$OUT/r531-tree.txt" 2>&1
  adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 1
  navtab home >/dev/null 2>&1 || true; sleep 3; dump
  if goto "الخزنة"; then
    sleep 4; dump; raw_shot "r531-vault"
    cp /tmp/ui.xml "$OUT/r531-vault.xml" 2>/dev/null || true
    { echo "== الخزنة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -40; } >> "$OUT/r531-tree.txt" 2>&1
    adb shell input swipe 540 1800 540 1000 400 >/dev/null 2>&1; sleep 3; dump; raw_shot "r531-vault-scrolled"
  else
    raw_shot "r531-vault-NOT-FOUND"
    log "review531: كارت الخزنة مش اتلقى"
  fi
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
  navtab prayer >/dev/null 2>&1 || log "review531: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true; dump
  raw_shot "r531-prayer-top"
  cp /tmp/ui.xml "$OUT/r531-prayer.xml" 2>/dev/null || true
  { echo "== تاب صلاتك"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -50; } >> "$OUT/r531-tree.txt" 2>&1
  adb shell input swipe 540 1800 540 1000 400 >/dev/null 2>&1; sleep 3; dump; raw_shot "r531-prayer-scrolled"
  { echo "== صلاتك بعد السحب"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -50; } >> "$OUT/r531-tree.txt" 2>&1
  log "review531: done"
}
# (main، ٢٧ ديسمبر ١١:٠٠) store7: السبع صور بتاعة المتجر على البناء النهائي — ١٠٨٠×١٩٢٠، عربي، غامق،
# من الـAPK الموقّع، من غير ختم الهارنس. الترتيب زي المسودة على Play:
# 01 خلّص ورقك · 02 المواصلات · 03 مسار مترو · 04 أذكار · 05 المصروفات · 06 خدمة الرقم القومي · 07 خريطة المترو
store7_phase() {
  adb shell wm size 1080x1920 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  adb shell settings put global sysui_demo_allowed 1 >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command enter >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 1200 >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4 >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false >/dev/null 2>&1 || true
  install_release_apk
  # (main، ٦:٥٢) بدل set_lang: set_lang بيكتب prefs بـrun-as (مش شغال على build موقّع) وبعدها بيعيد
  # التشغيل؛ على ٥٣٧ العملية كانت بتختفي بعدها في رنّين متتاليين. measured_theme بيعمل force-stop
  # وam start وبيتحقق من الـuimode، وهو المسار اللي اشتغل على ٥٣٦.
  measured_theme dark
  measured_sheet_clean
  dump
  local k
  for k in 1 2 3; do
    dump
    tap "تخطّي" >/dev/null 2>&1 || true; sleep 2
    tap "ظبط الأذونات" >/dev/null 2>&1 || true; sleep 2
    tap "إغلاق" >/dev/null 2>&1 || true; sleep 1
  done
  { echo "== store7"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"; echo "uimode: $(adb shell cmd uimode night 2>/dev/null | tr -d '\r')"; } > "$OUT/store7.txt" 2>&1
  navtab paper >/dev/null 2>&1 || log "store7: تاب ورقك مش اتفتح"
  sleep 4; clear_overlays || true; dump; clean_shot "store-01-papers"
  { echo "== 01 papers"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -14; } >> "$OUT/store7.txt" 2>&1
  navtab transit >/dev/null 2>&1 || log "store7: تاب مواصلات مش اتفتح"
  sleep 4; clear_overlays || true; dump; clean_shot "store-02-transit"
  { echo "== 02 transit"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -14; } >> "$OUT/store7.txt" 2>&1
  if chip_tap 'المترو|Metro'; then
    sleep 3; adb shell input swipe 540 1500 540 1000 300 >/dev/null 2>&1; sleep 2
    chip_tap 'مسار الخطوط|Route' >/dev/null 2>&1 || log "store7: شيب مسار الخطوط مش اتلقى"
    sleep 4; clear_overlays || true; dump; clean_shot "store-03-metro-route"
    { echo "== 03 metro route"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -16; } >> "$OUT/store7.txt" 2>&1
  else
    clean_shot "store-03-metro-route-NOT-FOUND"
  fi
  navtab prayer >/dev/null 2>&1 || log "store7: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true
  tapscroll "الأذكار" >/dev/null 2>&1 || log "store7: قسم الأذكار مش اتلقى"
  sleep 4; clear_overlays || true; dump; clean_shot "store-04-adhkar"
  { echo "== 04 adhkar"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -16; } >> "$OUT/store7.txt" 2>&1
  navtab home >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
  if goto "مصروفاتك"; then
    sleep 4; clear_overlays || true; dump
    local e
    for e in 1 2; do
      tap "+" >/dev/null 2>&1 || tap "سجّل مصروف" >/dev/null 2>&1 || log "store7: زرار الإضافة مش اتلقى"
      sleep 3; clear_overlays || true; dump
      adb shell input text "125" >/dev/null 2>&1; sleep 2
      tap "حفظ" >/dev/null 2>&1 || tap "إضافة" >/dev/null 2>&1 || log "store7: حفظ مش اتلقى"
      sleep 3; clear_overlays || true; dump
    done
    { echo "== 05 expenses tree"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -20; } >> "$OUT/store7.txt" 2>&1
    clean_shot "store-05-expenses"
  else
    clean_shot "store-05-expenses-NOT-FOUND"
  fi
  navtab paper >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  if tapscroll "بطاقة الرقم القومي"; then
    sleep 4; clear_overlays || true; dump; clean_shot "store-06-national-id"
    { echo "== 06 national id"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -16; } >> "$OUT/store7.txt" 2>&1
  else
    clean_shot "store-06-national-id-NOT-FOUND"
  fi
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  if chip_tap 'المترو|Metro'; then
    local m=0
    until chip_tap 'خريطة المترو|Metro map'; do
      m=$((m+1)); [ "$m" -lt 3 ] || break
      adb shell input swipe 540 1500 540 1000 300 >/dev/null 2>&1; sleep 2
    done
    sleep 5; clear_overlays || true; dump; clean_shot "store-07-metro-map"
    { echo "== 07 metro map"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -16; } >> "$OUT/store7.txt" 2>&1
  else
    clean_shot "store-07-metro-map-NOT-FOUND"
  fi
  adb shell am broadcast -a com.android.systemui.demo -e command exit >/dev/null 2>&1 || true
  log "store7: done"
}

# (main، ٢٧ ديسمبر ١٢:٠١) store7b: التلاتة اللي محتاجين تمرير أو مدخل تاني — 03 مسار المترو (المحتوى
# تحت الطية)، 05 المصروفات (كارت الرئيسية مش «مصروفاتك» بالظبط)، 07 خريطة المترو (الخريطة تحت الطية).
store7b_phase() {
  adb shell wm size 1080x1920 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  adb shell settings put global sysui_demo_allowed 1 >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command enter >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 1200 >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false >/dev/null 2>&1 || true
  install_release_apk
  set_lang dark ar
  adb shell cmd uimode night yes >/dev/null 2>&1 || true
  restart_home; sleep 8; clear_overlays || true; dump
  local k
  for k in 1 2 3; do
    dump
    tap "تخطّي" >/dev/null 2>&1 || true; sleep 2
    tap "ظبط الأذونات" >/dev/null 2>&1 || true; sleep 2
    tap "إغلاق" >/dev/null 2>&1 || true; sleep 1
  done
  { echo "== store7b"; } > "$OUT/store7b.txt" 2>&1
  # 03 مسار المترو — بعد اختيار الشيب بنمرّر عشان خطوط المسار تبان
  navtab transit >/dev/null 2>&1 || log "store7b: تاب مواصلات مش اتفتح"
  sleep 4; clear_overlays || true; dump
  if chip_tap 'المترو|Metro'; then
    sleep 3; adb shell input swipe 540 1500 540 1000 300 >/dev/null 2>&1; sleep 2
    chip_tap 'مسار الخطوط|Route' >/dev/null 2>&1 || log "store7b: شيب مسار الخطوط مش اتلقى"
    sleep 4
    adb shell input swipe 540 1600 540 800 400 >/dev/null 2>&1; sleep 3; dump
    clean_shot "store-03-metro-route"
    { echo "== 03 route scrolled"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -20; } >> "$OUT/store7b.txt" 2>&1
  fi
  # 05 المصروفات — كارت الرئيسية، وبعدها إضافة مصروفين
  navtab home >/dev/null 2>&1 || log "store7b: تاب الرئيسية مش اتفتح"
  sleep 4; clear_overlays || true; dump
  { echo "== شجرة الرئيسية"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -30; } >> "$OUT/store7b.txt" 2>&1
  local opened=0
  if tapscroll "مصروفاتك"; then opened=1; fi
  if [ "$opened" = 0 ] && tapscroll "مصروفات اليوم"; then opened=1; fi
  if [ "$opened" = 0 ] && tap "مصروفات"; then opened=1; fi
  if [ "$opened" = 1 ]; then
    sleep 4; clear_overlays || true; dump
    { echo "== شاشة المصروفات"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -24; } >> "$OUT/store7b.txt" 2>&1
    local e
    for e in 1 2 3; do
      if tap "+"; then
        sleep 3; clear_overlays || true; dump
        { echo "== شيت الإضافة $e"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -16; } >> "$OUT/store7b.txt" 2>&1
        adb shell input text "125" >/dev/null 2>&1; sleep 2
        tap "حفظ" >/dev/null 2>&1 || tap "إضافة" >/dev/null 2>&1 || tap "تم" >/dev/null 2>&1 || log "store7b: حفظ مش اتلقى"
        sleep 3; clear_overlays || true; dump
      else
        break
      fi
    done
    clean_shot "store-05-expenses"
    { echo "== 05 بعد الإضافة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -20; } >> "$OUT/store7b.txt" 2>&1
  else
    clean_shot "store-05-expenses-NOT-FOUND"
    log "store7b: كارت المصروفات مش اتلقى"
  fi
  # 07 خريطة المترو — نمرّر للخريطة نفسها
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  if chip_tap 'المترو|Metro'; then
    local m=0
    until chip_tap 'خريطة المترو|Metro map'; do
      m=$((m+1)); [ "$m" -lt 3 ] || break
      adb shell input swipe 540 1500 540 1000 300 >/dev/null 2>&1; sleep 2
    done
    sleep 4
    adb shell input swipe 540 1600 540 800 400 >/dev/null 2>&1; sleep 3
    adb shell input swipe 540 1600 540 900 400 >/dev/null 2>&1; sleep 3; dump
    clean_shot "store-07-metro-map"
    { echo "== 07 map scrolled"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -20; } >> "$OUT/store7b.txt" 2>&1
  fi
  adb shell am broadcast -a com.android.systemui.demo -e command exit >/dev/null 2>&1 || true
  log "store7b: done"
}

# (main، ٢٧ ديسمبر ١٢:٠٣) review533: نفس فكرة review531 بس مع ضمان إن التطبيق في المقدمة قبل كل خطوة —
# رن 52089880356 صوّر لانشر فاضي لأن ضغطة BACK طلّعت التطبيق والشجرة كانت سطح المكتب.
review533_phase() {
  install_release_apk
  set_lang dark ar
  adb shell cmd uimode night yes >/dev/null 2>&1 || true
  sleep 2
  ensure_app() {
    dump
    if ! grep -q 'package="eg.rafeeq.app"' /tmp/ui.xml 2>/dev/null; then
      adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 7
      clear_overlays || true
      dump
      log "review533: التطبيق كان في الخلفية — رجّعناه"
    fi
  }
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 8
  local k
  for k in 1 2 3; do
    dump
    tap "تخطّي" >/dev/null 2>&1 || true; sleep 2
    tap "ظبط الأذونات" >/dev/null 2>&1 || true; sleep 2
    tap "إغلاق" >/dev/null 2>&1 || true; sleep 1
  done
  { echo "== review533"; echo "uimode: $(adb shell cmd uimode night 2>/dev/null | tr -d '\r')"; } > "$OUT/review533.txt" 2>&1
  # الرئيسية
  ensure_app
  navtab home >/dev/null 2>&1 || log "review533: تاب الرئيسية مش اتفتح"
  sleep 4; clear_overlays || true; dump; raw_shot "r533-home-top"
  { echo "== الرئيسية"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -30; } >> "$OUT/review533.txt" 2>&1
  adb shell input swipe 540 1800 540 1000 400 >/dev/null 2>&1; sleep 3; dump; raw_shot "r533-home-mid"
  # الخزنة من كارت الرئيسية
  ensure_app
  adb shell input swipe 540 1000 540 1800 400 >/dev/null 2>&1; sleep 2; dump
  if tapscroll "الخزنة"; then
    sleep 5; clear_overlays || true; dump; raw_shot "r533-vault"
    cp /tmp/ui.xml "$OUT/r533-vault.xml" 2>/dev/null || true
    { echo "== الخزنة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -30; } >> "$OUT/review533.txt" 2>&1
    adb shell input swipe 540 1800 540 1000 400 >/dev/null 2>&1; sleep 3; dump; raw_shot "r533-vault-scrolled"
  else
    raw_shot "r533-vault-NOT-FOUND"
    log "review533: كارت الخزنة مش اتلقى"
  fi
  # تاب صلاتك — صف المغرب وكارت 0/5
  ensure_app
  navtab prayer >/dev/null 2>&1 || log "review533: تاب صلاتك مش اتفتح"
  sleep 5; clear_overlays || true; dump; raw_shot "r533-prayer-top"
  cp /tmp/ui.xml "$OUT/r533-prayer.xml" 2>/dev/null || true
  { echo "== صلاتك"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -40; } >> "$OUT/review533.txt" 2>&1
  adb shell input swipe 540 1800 540 1000 400 >/dev/null 2>&1; sleep 3; dump; raw_shot "r533-prayer-scrolled"
  { echo "== صلاتك بعد السحب"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -40; } >> "$OUT/review533.txt" 2>&1
  log "review533: done"
}

# (main، ٢٧ ديسمبر ١٢:٢٠) store7c: المصروفات بس. store7b فتح الشاشة لكن النموذج فضل فاضي
# (زر «+» مش موجود — الفورم جوّه الشاشة) فالفريم طلع empty state. هنا بنكتب المبلغ في الخانة،
# بنختار تصنيف، بنمرّر لزر الحفظ، وبعدها مصروف تاني.
store7c_phase() {
  adb shell wm size 1080x1920 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  adb shell settings put global sysui_demo_allowed 1 >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command enter >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 1200 >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false >/dev/null 2>&1 || true
  install_release_apk
  set_lang dark ar
  adb shell cmd uimode night yes >/dev/null 2>&1 || true
  restart_home; sleep 8; clear_overlays || true; dump
  local k
  for k in 1 2 3; do
    dump
    tap "تخطّي" >/dev/null 2>&1 || true; sleep 2
    tap "ظبط الأذونات" >/dev/null 2>&1 || true; sleep 2
    tap "إغلاق" >/dev/null 2>&1 || true; sleep 1
  done
  { echo "== store7c"; } > "$OUT/store7c.txt" 2>&1
  navtab home >/dev/null 2>&1 || log "store7c: تاب الرئيسية مش اتفتح"
  sleep 4; clear_overlays || true; dump
  tapscroll "مصروفات" >/dev/null 2>&1 || log "store7c: كارت المصروفات مش اتلقى"
  sleep 5; clear_overlays || true; dump
  { echo "== شاشة المصروفات"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7c.txt" 2>&1

  add_expense() {
    local amount="$1" cat="$2" tag="$3"
    dump
    if ! tap "صرفت كام"; then log "store7c: خانة المبلغ مش اتلقت ($tag)"; return 1; fi
    sleep 3
    adb shell input text "$amount" >/dev/null 2>&1; sleep 2
    adb shell input keyevent 111 >/dev/null 2>&1; sleep 2
    dump
    { echo "== بعد كتابة $amount ($tag)"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7c.txt" 2>&1
    chip_tap "$cat" >/dev/null 2>&1 || tap "$cat" >/dev/null 2>&1 || log "store7c: تصنيف $cat مش اتلقى ($tag)"
    sleep 2
    local s=0
    while [ $s -lt 4 ]; do
      dump
      if tap "سجّل المصروف"; then break; fi
      if tap "سجل المصروف"; then break; fi
      if tap "حفظ"; then break; fi
      if tap "إضافة"; then break; fi
      adb shell input swipe 540 1500 540 1000 300 >/dev/null 2>&1; sleep 2
      s=$((s+1))
    done
    log "store7c: حفظ ($tag) بعد $s سحب"
    sleep 4; clear_overlays || true; dump
    { echo "== بعد الحفظ ($tag)"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7c.txt" 2>&1
  }
  add_expense 125 "تسوق" "أول"
  add_expense 40 "مواصلات" "تاني"
  # نرجّع لأول الشاشة ونصوّر
  local u
  for u in 1 2 3 4; do adb shell input swipe 540 900 540 1700 300 >/dev/null 2>&1; sleep 1; done
  sleep 3; clear_overlays || true; dump
  { echo "== آخر شجرة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7c.txt" 2>&1
  clean_shot "store-05-expenses"
  adb shell am broadcast -a com.android.systemui.demo -e command exit >/dev/null 2>&1 || true
  log "store7c: done"
}

# (main، ٢٧ ديسمبر ١٢:٢٠) defects533: العيوب التلاتة اللي محتاجة عرض/تمرير —
# «المغرب» بيتكسر وشيب 0/5 على ٣٢٠ (كارت متابعة صلوات اليوم تحت الطيّة)، ووصف «جواز السفر» المقصوص على ٣٢٠.
defects533_phase() {
  adb shell wm size 720x1560 >/dev/null 2>&1
  adb shell wm density 360 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  adb shell settings put global sysui_demo_allowed 1 >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command enter >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 1200 >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false >/dev/null 2>&1 || true
  install_release_apk
  set_lang dark ar
  adb shell cmd uimode night yes >/dev/null 2>&1 || true
  restart_home; sleep 8; clear_overlays || true; dump
  local k
  for k in 1 2 3; do
    dump
    tap "تخطّي" >/dev/null 2>&1 || true; sleep 2
    tap "ظبط الأذونات" >/dev/null 2>&1 || true; sleep 2
    tap "إغلاق" >/dev/null 2>&1 || true; sleep 1
  done
  { echo "== defects533"; echo "size: $(adb shell wm size | tr -d '\r') / $(adb shell wm density | tr -d '\r')"; } > "$OUT/defects533.txt" 2>&1

  # ---- جواز السفر على ٣٢٠
  navtab paper >/dev/null 2>&1 || log "defects533: تاب ورقك مش اتفتح"
  sleep 4; clear_overlays || true
  if tapscroll "جواز السفر"; then
    sleep 5; clear_overlays || true; dump
    raw_shot "d533-passport-320"
    { echo "== جواز ٣٢٠"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/defects533.txt" 2>&1
  else
    raw_shot "d533-passport-320-NOT-FOUND"
    log "defects533: جواز السفر مش اتلقى"
  fi

  # ---- كارت متابعة صلوات اليوم على ٣٢٠
  navtab prayer >/dev/null 2>&1 || log "defects533: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true; dump
  local s=0 found=0
  while [ $s -lt 6 ]; do
    dump
    if grep -q 'من 5 صلوات' /tmp/ui.xml 2>/dev/null; then found=1; break; fi
    adb shell input swipe 540 1300 540 700 300 >/dev/null 2>&1; sleep 2
    s=$((s+1))
  done
  log "defects533: كارت الصلوات على ٣٢٠ بعد $s سحب (found=$found)"
  adb shell input swipe 540 1300 540 900 300 >/dev/null 2>&1; sleep 2; dump
  raw_shot "d533-prayer-tracker-320"
  { echo "== صلوات ٣٢٠"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/defects533.txt" 2>&1

  # ---- نفس الكارت على ٣٩٠
  adb shell wm size 1080x1920 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 3
  navtab prayer >/dev/null 2>&1 || true
  sleep 4; clear_overlays || true; dump
  s=0
  while [ $s -lt 6 ]; do
    dump
    if grep -q 'من 5 صلوات' /tmp/ui.xml 2>/dev/null; then break; fi
    adb shell input swipe 540 1500 540 800 300 >/dev/null 2>&1; sleep 2
    s=$((s+1))
  done
  log "defects533: كارت الصلوات على ٣٩٠ بعد $s سحب"
  adb shell input swipe 540 1500 540 1000 300 >/dev/null 2>&1; sleep 2; dump
  raw_shot "d533-prayer-tracker-390"
  { echo "== صلوات ٣٩٠"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/defects533.txt" 2>&1
  adb shell am broadcast -a com.android.systemui.demo -e command exit >/dev/null 2>&1 || true
  log "defects533: done"
}

# (main، ٢٧ ديسمبر ١٢:٢٠) vault533: الفراغ الميت في الخزنة. الشاشة اللي بتفتح هي شاشة التعيين،
# فالفراغ بيبان بعد الإنشاء (قايمة مستندات فاضية). بنعمل رقم + سؤال أمان + إجابة، وبنصوّر اللي بعده.
vault533_phase() {
  adb shell wm size 1080x1920 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  install_release_apk
  set_lang dark ar
  adb shell cmd uimode night yes >/dev/null 2>&1 || true
  restart_home; sleep 8; clear_overlays || true; dump
  local k
  for k in 1 2 3; do
    dump
    tap "تخطّي" >/dev/null 2>&1 || true; sleep 2
    tap "ظبط الأذونات" >/dev/null 2>&1 || true; sleep 2
    tap "إغلاق" >/dev/null 2>&1 || true; sleep 1
  done
  { echo "== vault533"; } > "$OUT/vault533.txt" 2>&1
  navtab home >/dev/null 2>&1 || log "vault533: تاب الرئيسية مش اتفتح"
  sleep 4; clear_overlays || true; dump
  if ! tapscroll "الخزنة"; then log "vault533: كارت الخزنة مش اتلقى"; raw_shot "v533-NOT-FOUND"; return 0; fi
  sleep 5; clear_overlays || true; dump
  { echo "== شاشة الخزنة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/vault533.txt" 2>&1

  # الرقم السري + تأكيده
  if tap "6 أرقام على الأقل"; then
    sleep 2; adb shell input text "123456" >/dev/null 2>&1; sleep 2
    adb shell input keyevent 111 >/dev/null 2>&1; sleep 1
  else
    log "vault533: خانة الرقم مش اتلقت"
  fi
  dump
  { echo "== بعد الرقم"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/vault533.txt" 2>&1
  if tap "تأكيد الرقم"; then
    sleep 2; adb shell input text "123456" >/dev/null 2>&1; sleep 2
    adb shell input keyevent 111 >/dev/null 2>&1; sleep 1
  else
    log "vault533: خانة التأكيد مش اتلقت"
  fi
  # سؤال الأمان
  tap "اسم أول مدرسة دخلتها؟" >/dev/null 2>&1 || log "vault533: سؤال الأمان مش اتلقى"
  sleep 3; clear_overlays || true; dump
  { echo "== بعد اختيار السؤال"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/vault533.txt" 2>&1
  local a=0
  for q in "إجابتك" "الإجابة" "اكتب إجابتك" "إجابة السؤال"; do
    if tap "$q"; then a=1; break; fi
  done
  if [ "$a" = 1 ]; then
    sleep 2; adb shell input text "giza" >/dev/null 2>&1; sleep 2
    adb shell input keyevent 111 >/dev/null 2>&1; sleep 2
  else
    log "vault533: خانة الإجابة مش اتلقت"
  fi
  dump
  { echo "== بعد الإجابة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/vault533.txt" 2>&1
  # زر الإنشاء
  local s=0 done=0
  while [ $s -lt 5 ]; do
    dump
    for b in "أنشئ الخزنة" "إنشاء الخزنة" "افتح الخزنة" "تأكيد" "تم"; do
      if tap "$b"; then done=1; break; fi
    done
    [ "$done" = 1 ] && break
    adb shell input swipe 540 1500 540 1000 300 >/dev/null 2>&1; sleep 2
    s=$((s+1))
  done
  log "vault533: زر الإنشاء done=$done بعد $s سحب"
  sleep 6; clear_overlays || true; dump
  { echo "== بعد الإنشاء"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/vault533.txt" 2>&1
  raw_shot "v533-after-create"
  adb shell input swipe 540 1600 540 800 400 >/dev/null 2>&1; sleep 3; dump
  raw_shot "v533-after-create-scrolled"
  { echo "== بعد الإنشاء (سحب)"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/vault533.txt" 2>&1
  log "vault533: done"
}

# (main، ٢٧ ديسمبر ١٢:٢٤) store7clean: السبع صور كلها في رن واحد، من غير شريط حالة ولا ساعة ولا شريط تنقّل
# (immersive.full)، ١٠٨٠×١٩٢٠، عربي، غامق، من الـAPK الموقّع. ٠٥ بتحفظ مصروفين حقيقيين، ولو الحفظ فشل
# الفريم بيتكتب NOT-FOUND-EMPTY ومش بيتسلّم كصورة متجر.
store7clean_phase() {
  adb shell wm size 1080x1920 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  adb shell settings put global sysui_demo_allowed 1 >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command enter >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 1200 >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4 >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false >/dev/null 2>&1 || true
  # البارات تتشال من الجذر — مش ديمو مود
  adb shell settings put global policy_control immersive.full=* >/dev/null 2>&1 || true
  install_release_apk
  set_lang dark ar
  adb shell cmd uimode night yes >/dev/null 2>&1 || true
  adb shell settings put global policy_control immersive.full=* >/dev/null 2>&1 || true
  restart_home; sleep 8; clear_overlays || true; dump
  local k
  for k in 1 2 3; do
    dump
    tap "تخطّي" >/dev/null 2>&1 || true; sleep 2
    tap "ظبط الأذونات" >/dev/null 2>&1 || true; sleep 2
    tap "إغلاق" >/dev/null 2>&1 || true; sleep 1
  done
  { echo "== store7clean"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"; echo "uimode: $(adb shell cmd uimode night 2>/dev/null | tr -d '\r')"; echo "policy: $(adb shell settings get global policy_control 2>/dev/null | tr -d '\r')"; } > "$OUT/store7clean.txt" 2>&1

  # 01 خلّص ورقك
  navtab paper >/dev/null 2>&1 || log "store7clean: تاب ورقك مش اتفتح"
  sleep 4; clear_overlays || true; dump; clean_shot "store-01-papers"
  { echo "== 01 papers"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -14; } >> "$OUT/store7clean.txt" 2>&1

  # 02 المواصلات
  navtab transit >/dev/null 2>&1 || log "store7clean: تاب مواصلات مش اتفتح"
  sleep 4; clear_overlays || true; dump; clean_shot "store-02-transit"
  { echo "== 02 transit"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -14; } >> "$OUT/store7clean.txt" 2>&1

  # 03 مسار المترو (وصفة store7b اللي طلعت كاملة)
  if chip_tap 'المترو|Metro'; then
    sleep 3; adb shell input swipe 540 1500 540 1000 300 >/dev/null 2>&1; sleep 2
    chip_tap 'مسار الخطوط|Route' >/dev/null 2>&1 || log "store7clean: شيب مسار الخطوط مش اتلقى"
    sleep 4
    adb shell input swipe 540 1600 540 800 400 >/dev/null 2>&1; sleep 3; dump
    clean_shot "store-03-metro-route"
    { echo "== 03 route"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -16; } >> "$OUT/store7clean.txt" 2>&1
  else
    clean_shot "store-03-metro-route-NOT-FOUND"
  fi

  # 04 أذكار
  navtab prayer >/dev/null 2>&1 || log "store7clean: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true
  tapscroll "الأذكار" >/dev/null 2>&1 || log "store7clean: قسم الأذكار مش اتلقى"
  sleep 4; clear_overlays || true; dump; clean_shot "store-04-adhkar"
  { echo "== 04 adhkar"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -16; } >> "$OUT/store7clean.txt" 2>&1

  # 05 المصروفات — مصروفين حقيقيين
  navtab home >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
  if tapscroll "مصروفات"; then
    sleep 5; clear_overlays || true; dump
    { echo "== 05 شاشة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7clean.txt" 2>&1
    add_one() {
      local amt="$1" cat="$2" tag="$3" s=0 hit=0
      dump
      if tap "صرفت كام"; then
        sleep 3; adb shell input text "$amt" >/dev/null 2>&1; sleep 2
        adb shell input keyevent 111 >/dev/null 2>&1; sleep 2
      else
        log "store7clean: خانة المبلغ مش اتلقت ($tag)"
      fi
      dump
      { echo "== 05 بعد المبلغ $amt ($tag)"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7clean.txt" 2>&1
      chip_tap "$cat" >/dev/null 2>&1 || tap "$cat" >/dev/null 2>&1 || log "store7clean: تصنيف $cat مش اتلقى ($tag)"
      sleep 2
      while [ $s -lt 5 ]; do
        dump
        for b in "سجّل المصروف" "سجل المصروف" "سجّل" "حفظ" "إضافة" "تم"; do
          if tap "$b"; then hit=1; break; fi
        done
        [ "$hit" = 1 ] && break
        adb shell input swipe 540 1500 540 1000 300 >/dev/null 2>&1; sleep 2
        s=$((s+1))
      done
      log "store7clean: حفظ ($tag) hit=$hit بعد $s سحب"
      sleep 4; clear_overlays || true; dump
      { echo "== 05 بعد الحفظ ($tag)"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7clean.txt" 2>&1
      return 0
    }
    add_one 125 "تسوق" "أول"
    add_one 40 "مواصلات" "تاني"
    local u
    for u in 1 2 3 4; do adb shell input swipe 540 900 540 1700 300 >/dev/null 2>&1; sleep 1; done
    sleep 3; clear_overlays || true; dump
    { echo "== 05 آخر شجرة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7clean.txt" 2>&1
    # لازم أرقام حقيقية في الشاشة — غير كده الفريم مش صورة متجر
    if grep -q 'لسه مفيش مصروفات' /tmp/ui.xml 2>/dev/null; then
      clean_shot "store-05-expenses-NOT-FOUND-EMPTY"
      log "store7clean: المصروفات لسه فاضية — الفريم اترفض"
    else
      clean_shot "store-05-expenses"
    fi
  else
    clean_shot "store-05-expenses-NOT-FOUND"
    log "store7clean: كارت المصروفات مش اتلقى"
  fi

  # 06 خدمة الرقم القومي
  navtab paper >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  if tapscroll "بطاقة الرقم القومي"; then
    sleep 4; clear_overlays || true; dump; clean_shot "store-06-national-id"
    { echo "== 06 national id"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -16; } >> "$OUT/store7clean.txt" 2>&1
  else
    clean_shot "store-06-national-id-NOT-FOUND"
  fi

  # 07 خريطة المترو (وصفة store7b)
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  if chip_tap 'المترو|Metro'; then
    local m=0
    until chip_tap 'خريطة المترو|Metro map'; do
      m=$((m+1)); [ "$m" -lt 3 ] || break
      adb shell input swipe 540 1500 540 1000 300 >/dev/null 2>&1; sleep 2
    done
    sleep 4
    adb shell input swipe 540 1600 540 800 400 >/dev/null 2>&1; sleep 3
    adb shell input swipe 540 1600 540 900 400 >/dev/null 2>&1; sleep 3; dump
    clean_shot "store-07-metro-map"
    { echo "== 07 map"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -16; } >> "$OUT/store7clean.txt" 2>&1
  else
    clean_shot "store-07-metro-map-NOT-FOUND"
  fi
  adb shell settings put global policy_control null >/dev/null 2>&1 || true
  adb shell am broadcast -a com.android.systemui.demo -e command exit >/dev/null 2>&1 || true
  log "store7clean: done"
}

# (main، ٢٧ ديسمبر ١٢:٥٢) store7final: السبع صور، من غير بارات، ومصروفات حقيقية.
# ١) البارات: policy_control immersive مش بيأثر على تطبيق targetSdk 30+، فبنعطّل SystemUI نفسه
#    (مفيش شريط حالة ولا شريط تنقّل خالص) — وبنرجّعه في الآخر.
# ٢) الكيبورد: بنعطّل الـIME قبل أي كتابة، و`input text` بيكتب من غير كيبورد يغطّي الشاشة.
#    (ده اللي كان بيخلي الفورم ياخد أرقام غلط في store7c/store7clean/vault533.)
store7final_phase() {
  adb shell wm size 1080x1920 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  set_lang dark ar
  adb shell cmd uimode night yes >/dev/null 2>&1 || true
  restart_home; sleep 8; clear_overlays || true; dump
  local k
  for k in 1 2 3; do
    dump
    tap "تخطّي" >/dev/null 2>&1 || true; sleep 2
    tap "ظبط الأذونات" >/dev/null 2>&1 || true; sleep 2
    tap "إغلاق" >/dev/null 2>&1 || true; sleep 1
  done
  # البارات: نعطّل SystemUI
  adb shell pm disable-user --user 0 com.android.systemui >/dev/null 2>&1 || log "store7final: تعطيل SystemUI فشل"
  sleep 8
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 6
  { echo "== store7final"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "sysui: $(adb shell pm list packages -d 2>/dev/null | tr -d '\r' | grep systemui | tr '\n' ' ')";
    echo "ime: $(adb shell ime list -s 2>/dev/null | tr -d '\r' | tr '\n' ' ')"; } > "$OUT/store7final.txt" 2>&1
  clear_overlays || true; dump; raw_shot "probe-no-systemui"
  { echo "== probe"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7final.txt" 2>&1

  # 01 خلّص ورقك
  navtab paper >/dev/null 2>&1 || log "store7final: تاب ورقك مش اتفتح"
  sleep 4; clear_overlays || true; dump; clean_shot "store-01-papers"
  { echo "== 01"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -12 | tr '\n' '|'; echo; } >> "$OUT/store7final.txt" 2>&1

  # 02 المواصلات
  navtab transit >/dev/null 2>&1 || log "store7final: تاب مواصلات مش اتفتح"
  sleep 4; clear_overlays || true; dump; clean_shot "store-02-transit"
  { echo "== 02"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -12 | tr '\n' '|'; echo; } >> "$OUT/store7final.txt" 2>&1

  # 03 مسار المترو
  if chip_tap 'المترو|Metro'; then
    sleep 3; adb shell input swipe 540 1500 540 1000 300 >/dev/null 2>&1; sleep 2
    chip_tap 'مسار الخطوط|Route' >/dev/null 2>&1 || log "store7final: شيب مسار الخطوط مش اتلقى"
    sleep 4
    adb shell input swipe 540 1600 540 800 400 >/dev/null 2>&1; sleep 3; dump
    clean_shot "store-03-metro-route"
  else
    clean_shot "store-03-metro-route-NOT-FOUND"
  fi

  # 04 أذكار
  navtab prayer >/dev/null 2>&1 || log "store7final: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true
  tapscroll "الأذكار" >/dev/null 2>&1 || log "store7final: قسم الأذكار مش اتلقى"
  sleep 4; clear_overlays || true; dump; clean_shot "store-04-adhkar"

  # 05 المصروفات — مصروفين حقيقيين، من غير كيبورد
  navtab home >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
  if tapscroll "مصروفات"; then
    sleep 5; clear_overlays || true; dump
    { echo "== 05 شاشة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7final.txt" 2>&1
    add_one() {
      local amt="$1" cat="$2" tag="$3" s=0 hit=0
      dump
      if tap "صرفت كام"; then
        sleep 2; adb shell input text "$amt" >/dev/null 2>&1; sleep 2
      else
        log "store7final: خانة المبلغ مش اتلقت ($tag)"
      fi
      dump
      { echo "== 05 المبلغ $amt ($tag)"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7final.txt" 2>&1
      chip_tap "$cat" >/dev/null 2>&1 || tap "$cat" >/dev/null 2>&1 || log "store7final: تصنيف $cat مش اتلقى ($tag)"
      sleep 2; dump
      if tap "سجّل المصروف"; then hit=1; fi
      while [ "$hit" = 0 ] && [ $s -lt 4 ]; do
        adb shell input swipe 540 1500 540 1000 300 >/dev/null 2>&1; sleep 2; dump
        for b in "سجّل المصروف" "سجل المصروف" "سجّل" "حفظ" "إضافة"; do
          if tap "$b"; then hit=1; break; fi
        done
        s=$((s+1))
      done
      log "store7final: حفظ ($tag) hit=$hit بعد $s سحب"
      sleep 4; clear_overlays || true; dump
      { echo "== 05 بعد الحفظ ($tag)"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7final.txt" 2>&1
      return 0
    }
    add_one 125 "تسوق" "أول"
    add_one 40 "مواصلات" "تاني"
    local u
    for u in 1 2 3 4; do adb shell input swipe 540 900 540 1700 300 >/dev/null 2>&1; sleep 1; done
    sleep 3; clear_overlays || true; dump
    { echo "== 05 آخر شجرة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7final.txt" 2>&1
    if grep -q 'لسه مفيش مصروفات' /tmp/ui.xml 2>/dev/null; then
      clean_shot "store-05-expenses-NOT-FOUND-EMPTY"
      log "store7final: المصروفات لسه فاضية — الفريم اترفض"
    else
      clean_shot "store-05-expenses"
    fi
  else
    clean_shot "store-05-expenses-NOT-FOUND"
    log "store7final: كارت المصروفات مش اتلقى"
  fi

  # 06 خدمة الرقم القومي — بنمرّر لحد ما نلاقيها
  navtab paper >/dev/null 2>&1 || true; sleep 4; clear_overlays || true
  local q=0 f6=0
  while [ $q -lt 6 ]; do
    dump
    if tapscroll "بطاقة الرقم القومي"; then f6=1; break; fi
    if tapscroll "الرقم القومي"; then f6=1; break; fi
    adb shell input swipe 540 1500 540 800 400 >/dev/null 2>&1; sleep 2
    q=$((q+1))
  done
  log "store7final: الرقم القومي f6=$f6 بعد $q سحب"
  if [ "$f6" = 1 ]; then
    sleep 4; clear_overlays || true; dump; clean_shot "store-06-national-id"
    { echo "== 06"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | head -14 | tr '\n' '|'; echo; } >> "$OUT/store7final.txt" 2>&1
  else
    clean_shot "store-06-national-id-NOT-FOUND"
  fi

  # 07 خريطة المترو
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  if chip_tap 'المترو|Metro'; then
    local m=0
    until chip_tap 'خريطة المترو|Metro map'; do
      m=$((m+1)); [ "$m" -lt 3 ] || break
      adb shell input swipe 540 1500 540 1000 300 >/dev/null 2>&1; sleep 2
    done
    sleep 4
    adb shell input swipe 540 1600 540 800 400 >/dev/null 2>&1; sleep 3
    adb shell input swipe 540 1600 540 900 400 >/dev/null 2>&1; sleep 3; dump
    clean_shot "store-07-metro-map"
  else
    clean_shot "store-07-metro-map-NOT-FOUND"
  fi
  adb shell pm enable com.android.systemui >/dev/null 2>&1 || true
  log "store7final: done"
}

# (main، ٢٧ ديسمبر ١٢:٥٣) defects533b: كارت «متابعة صلوات اليوم» (0/5 + صف الخمس صلوات) على ٣٢٠ و٣٩٠،
# وجواز السفر على ٣٢٠. الكيبورد متعطّل عشان مفيش كتابة هنا، والسحب أطول وأبطأ عشان الصفحة تنزل فعلاً.
defects533b_phase() {
  adb shell wm size 720x1560 >/dev/null 2>&1
  adb shell wm density 360 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  set_lang dark ar
  adb shell cmd uimode night yes >/dev/null 2>&1 || true
  restart_home; sleep 8; clear_overlays || true; dump
  local k
  for k in 1 2 3; do
    dump
    tap "تخطّي" >/dev/null 2>&1 || true; sleep 2
    tap "ظبط الأذونات" >/dev/null 2>&1 || true; sleep 2
    tap "إغلاق" >/dev/null 2>&1 || true; sleep 1
  done
  { echo "== defects533b"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"; } > "$OUT/defects533b.txt" 2>&1

  # ---- كارت متابعة صلوات اليوم على ٣٢٠
  navtab prayer >/dev/null 2>&1 || log "defects533b: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true; dump
  local s=0 found=0
  while [ $s -lt 10 ]; do
    dump
    if grep -q 'من 5 صلوات' /tmp/ui.xml 2>/dev/null; then found=1; break; fi
    adb shell input swipe 360 1300 360 500 800 >/dev/null 2>&1; sleep 3
    s=$((s+1))
  done
  log "defects533b: كارت ٣٢٠ found=$found بعد $s سحب"
  sleep 2; dump
  { echo "== كارت ٣٢٠"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/defects533b.txt" 2>&1
  raw_shot "d533b-tracker-320"

  # ---- جواز السفر على ٣٢٠ (بسحب أطول)
  navtab paper >/dev/null 2>&1 || log "defects533b: تاب ورقك مش اتفتح"
  sleep 4; clear_overlays || true; dump
  local p=0 f=0
  while [ $p -lt 8 ]; do
    dump
    if tapscroll "جواز السفر"; then f=1; break; fi
    adb shell input swipe 360 1300 360 500 800 >/dev/null 2>&1; sleep 3
    p=$((p+1))
  done
  log "defects533b: جواز ٣٢٠ f=$f بعد $p سحب"
  if [ "$f" = 1 ]; then
    sleep 5; clear_overlays || true; dump
    raw_shot "d533b-passport-320"
    { echo "== جواز ٣٢٠"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/defects533b.txt" 2>&1
  else
    raw_shot "d533b-passport-320-NOT-FOUND"
  fi

  # ---- نفس الكارت على ٣٩٠
  adb shell wm size 1080x1920 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 3
  navtab prayer >/dev/null 2>&1 || true
  sleep 4; clear_overlays || true; dump
  s=0; found=0
  while [ $s -lt 10 ]; do
    dump
    if grep -q 'من 5 صلوات' /tmp/ui.xml 2>/dev/null; then found=1; break; fi
    adb shell input swipe 540 1600 540 700 800 >/dev/null 2>&1; sleep 3
    s=$((s+1))
  done
  log "defects533b: كارت ٣٩٠ found=$found بعد $s سحب"
  sleep 2; dump
  { echo "== كارت ٣٩٠"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/defects533b.txt" 2>&1
  raw_shot "d533b-tracker-390"
  log "defects533b: done"
}

# (main، ٢٧ ديسمبر ١:١١) store7x: نفس store7final بس بإصلاحين:
# ١) SystemUI بيتقتل كمان (مش بس يتعطّل) — التعطيل لوحده ساب العمليّة شغالة والبارات ظاهرة في الفريم.
# ٢) زر الحفظ: «سجّل المصروف» موجود مرتين — واحدة فوق في الكارت بتعمل focus للخانة، والتانية تحت الفورم
#    هي اللي بتحفظ (onClick = submit). الهارنس كان بيضغط اللي فوق، فمفيش حاجة بتتحفظ. بنضغط الأدنى.
store7x_phase() {
  adb shell wm size 1080x1920 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  set_lang dark ar
  adb shell cmd uimode night yes >/dev/null 2>&1 || true
  restart_home; sleep 8; clear_overlays || true; dump
  local k
  for k in 1 2 3; do
    dump
    tap "تخطّي" >/dev/null 2>&1 || true; sleep 2
    tap "ظبط الأذونات" >/dev/null 2>&1 || true; sleep 2
    tap "إغلاق" >/dev/null 2>&1 || true; sleep 1
  done
  # البارات: تعطيل + قتل SystemUI
  adb shell pm disable-user --user 0 com.android.systemui >/dev/null 2>&1 || log "store7x: تعطيل SystemUI فشل"
  adb shell am force-stop com.android.systemui >/dev/null 2>&1 || true
  adb shell pkill -f com.android.systemui >/dev/null 2>&1 || true
  sleep 8
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 6
  { echo "== store7x"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "disabled: $(adb shell pm list packages -d 2>/dev/null | tr -d '\r' | grep systemui | tr '\n' ' ')";
    echo "sysui-proc: $(adb shell ps -A 2>/dev/null | tr -d '\r' | grep -c systemui)";
    echo "insets:"; adb shell dumpsys window 2>/dev/null | tr -d '\r' | grep -E 'mStableInsets|stableInsets|mContentInsets|InsetsSource.*(statusBars|navigationBars)' | head -12;
  } > "$OUT/store7x.txt" 2>&1
  clear_overlays || true; dump; raw_shot "probe-no-systemui"

  # زر الحفظ الأدنى
  tap_last() {
    local want="$1" xy
    dump
    xy=$(python3 - /tmp/ui.xml "$want" <<'PYLAST'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); want = sys.argv[2]
best = None
for n in root.iter('node'):
    if (n.get('text') or '').strip() != want: continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    cy = (y1 + y2) // 2
    if best is None or cy > best[1]: best = ((x1 + x2) // 2, cy)
if best: print(*best)
PYLAST
)
    [ -n "${xy:-}" ] || return 1
    set -- $xy; adb shell input tap "$1" "$2"; log "tap_last $want @ $1,$2"; return 0
  }

  # 01 خلّص ورقك
  navtab paper >/dev/null 2>&1 || log "store7x: تاب ورقك مش اتفتح"
  sleep 4; clear_overlays || true; dump; clean_shot "store-01-papers"

  # 02 المواصلات
  navtab transit >/dev/null 2>&1 || log "store7x: تاب مواصلات مش اتفتح"
  sleep 4; clear_overlays || true; dump; clean_shot "store-02-transit"

  # 03 مسار المترو
  if chip_tap 'المترو|Metro'; then
    sleep 3; adb shell input swipe 540 1500 540 1000 300 >/dev/null 2>&1; sleep 2
    chip_tap 'مسار الخطوط|Route' >/dev/null 2>&1 || log "store7x: شيب مسار الخطوط مش اتلقى"
    sleep 4; adb shell input swipe 540 1600 540 800 400 >/dev/null 2>&1; sleep 3; dump
    clean_shot "store-03-metro-route"
  else
    clean_shot "store-03-metro-route-NOT-FOUND"
  fi

  # 04 أذكار
  navtab prayer >/dev/null 2>&1 || log "store7x: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true
  tapscroll "الأذكار" >/dev/null 2>&1 || log "store7x: قسم الأذكار مش اتلقى"
  sleep 4; clear_overlays || true; dump; clean_shot "store-04-adhkar"

  # 05 المصروفات — مصروفين، وبنضغط زر الحفظ اللي تحت
  navtab home >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
  if tapscroll "مصروفات"; then
    sleep 5; clear_overlays || true; dump
    add_one() {
      local amt="$1" cat="$2" tag="$3" s=0 hit=0
      dump
      tap "صرفت كام" >/dev/null 2>&1 || log "store7x: خانة المبلغ مش اتلقت ($tag)"
      sleep 2; adb shell input text "$amt" >/dev/null 2>&1; sleep 2
      dump
      { echo "== 05 مبلغ $amt ($tag)"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7x.txt" 2>&1
      chip_tap "$cat" >/dev/null 2>&1 || log "store7x: تصنيف $cat مش اتلقى ($tag)"
      sleep 2
      adb shell input swipe 540 1400 540 900 400 >/dev/null 2>&1; sleep 2
      while [ "$hit" = 0 ] && [ $s -lt 4 ]; do
        if tap_last "سجّل المصروف"; then hit=1; break; fi
        adb shell input swipe 540 1400 540 900 400 >/dev/null 2>&1; sleep 2
        s=$((s+1))
      done
      sleep 4; clear_overlays || true; dump
      { echo "== 05 بعد الحفظ ($tag) hit=$hit"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7x.txt" 2>&1
      return 0
    }
    add_one 125 "تسوق" "أول"
    local u
    for u in 1 2 3; do adb shell input swipe 540 900 540 1700 300 >/dev/null 2>&1; sleep 1; done
    sleep 2; dump
    add_one 40 "مواصلات" "تاني"
    for u in 1 2 3 4; do adb shell input swipe 540 900 540 1700 300 >/dev/null 2>&1; sleep 1; done
    sleep 3; clear_overlays || true; dump
    { echo "== 05 آخر شجرة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7x.txt" 2>&1
    if grep -q 'لسه مفيش مصروفات' /tmp/ui.xml 2>/dev/null; then
      clean_shot "store-05-expenses-NOT-FOUND-EMPTY"
      log "store7x: المصروفات لسه فاضية — الفريم اترفض"
    else
      clean_shot "store-05-expenses"
    fi
  else
    clean_shot "store-05-expenses-NOT-FOUND"
    log "store7x: كارت المصروفات مش اتلقى"
  fi

  # 06 خدمة الرقم القومي
  navtab paper >/dev/null 2>&1 || true; sleep 4; clear_overlays || true
  local q=0 f6=0
  while [ $q -lt 6 ]; do
    dump
    if tapscroll "بطاقة الرقم القومي"; then f6=1; break; fi
    if tapscroll "الرقم القومي"; then f6=1; break; fi
    adb shell input swipe 540 1500 540 800 400 >/dev/null 2>&1; sleep 2
    q=$((q+1))
  done
  if [ "$f6" = 1 ]; then
    sleep 4; clear_overlays || true; dump; clean_shot "store-06-national-id"
  else
    clean_shot "store-06-national-id-NOT-FOUND"
  fi

  # 07 خريطة المترو
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  if chip_tap 'المترو|Metro'; then
    local m=0
    until chip_tap 'خريطة المترو|Metro map'; do
      m=$((m+1)); [ "$m" -lt 3 ] || break
      adb shell input swipe 540 1500 540 1000 300 >/dev/null 2>&1; sleep 2
    done
    sleep 4
    adb shell input swipe 540 1600 540 800 400 >/dev/null 2>&1; sleep 3
    adb shell input swipe 540 1600 540 900 400 >/dev/null 2>&1; sleep 3; dump
    clean_shot "store-07-metro-map"
  else
    clean_shot "store-07-metro-map-NOT-FOUND"
  fi
  adb shell pm enable com.android.systemui >/dev/null 2>&1 || true
  log "store7x: done"
}

# (main، ٢٧ ديسمبر ١:١٤) review533c: اللي فاضل من المراجعة.
# ٣٢٠: كارت «متابعة صلوات اليوم» (صف الخمس صلوات: «المغرب» بيتكسر ولا لأ) + جواز السفر (القص).
# ٣٩٠: الخزنة بعد إنشائها — «فعّل القفل» بعد رقم + سؤال أمان + إجابة، والشاشة اللي بعدها فيها «مفيش مستندات».
review533c_phase() {
  adb shell wm size 720x1560 >/dev/null 2>&1
  adb shell wm density 360 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  set_lang dark ar
  adb shell cmd uimode night yes >/dev/null 2>&1 || true
  restart_home; sleep 8; clear_overlays || true; dump
  local k
  for k in 1 2 3; do
    dump
    tap "تخطّي" >/dev/null 2>&1 || true; sleep 2
    tap "ظبط الأذونات" >/dev/null 2>&1 || true; sleep 2
    tap "إغلاق" >/dev/null 2>&1 || true; sleep 1
  done
  { echo "== review533c"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"; } > "$OUT/review533c.txt" 2>&1

  # ---- ٣٢٠: كارت متابعة صلوات اليوم
  navtab prayer >/dev/null 2>&1 || log "review533c: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true; dump
  local s=0 found=0
  while [ $s -lt 12 ]; do
    dump
    if grep -q 'من 5 صلوات' /tmp/ui.xml 2>/dev/null; then found=1; break; fi
    case $((s % 3)) in
      0) adb shell input swipe 360 1200 360 400 300 >/dev/null 2>&1 ;;
      1) adb shell input swipe 360 1000 360 700 150 >/dev/null 2>&1 ;;
      2) adb shell input swipe 360 900 360 300 600 >/dev/null 2>&1 ;;
    esac
    sleep 3
    s=$((s+1))
  done
  log "review533c: كارت ٣٢٠ found=$found بعد $s سحب"
  sleep 2; dump
  { echo "== كارت ٣٢٠"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/review533c.txt" 2>&1
  raw_shot "d533c-tracker-320"

  # ---- ٣٢٠: جواز السفر
  navtab paper >/dev/null 2>&1 || log "review533c: تاب ورقك مش اتفتح"
  sleep 4; clear_overlays || true; dump
  local p=0 f=0
  while [ $p -lt 10 ]; do
    dump
    if tapscroll "جواز السفر"; then f=1; break; fi
    adb shell input swipe 360 1200 360 400 300 >/dev/null 2>&1; sleep 3
    p=$((p+1))
  done
  log "review533c: جواز ٣٢٠ f=$f بعد $p سحب"
  if [ "$f" = 1 ]; then
    sleep 5; clear_overlays || true; dump
    raw_shot "d533c-passport-320"
    { echo "== جواز ٣٢٠"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/review533c.txt" 2>&1
  else
    raw_shot "d533c-passport-320-NOT-FOUND"
  fi

  # ---- ٣٩٠: الخزنة بعد الإنشاء
  adb shell wm size 1080x1920 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 3
  navtab home >/dev/null 2>&1 || log "review533c: تاب الرئيسية مش اتفتح"
  sleep 4; clear_overlays || true; dump
  if tapscroll "الخزنة"; then
    sleep 5; clear_overlays || true; dump
    { echo "== شاشة الخزنة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/review533c.txt" 2>&1
    tap "6 أرقام على الأقل" >/dev/null 2>&1 || log "review533c: خانة الرقم مش اتلقت"
    sleep 2; adb shell input text "123456" >/dev/null 2>&1; sleep 2
    tap "تأكيد الرقم" >/dev/null 2>&1 || log "review533c: خانة التأكيد مش اتلقت"
    sleep 2; adb shell input text "123456" >/dev/null 2>&1; sleep 2
    tap "اسم أول مدرسة دخلتها؟" >/dev/null 2>&1 || log "review533c: سؤال الأمان مش اتلقى"
    sleep 3; dump
    { echo "== بعد السؤال"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/review533c.txt" 2>&1
    tap "إجابتك" >/dev/null 2>&1 || log "review533c: خانة الإجابة مش اتلقت"
    sleep 2; adb shell input text "giza" >/dev/null 2>&1; sleep 2
    dump
    { echo "== بعد الإجابة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/review533c.txt" 2>&1
    local c=0 hit=0
    while [ "$hit" = 0 ] && [ $c -lt 4 ]; do
      if tap "فعّل القفل"; then hit=1; break; fi
      adb shell input swipe 540 1500 540 900 400 >/dev/null 2>&1; sleep 2
      c=$((c+1))
    done
    log "review533c: فعّل القفل hit=$hit بعد $c سحب"
    sleep 6; clear_overlays || true; dump
    { echo "== بعد فعّل القفل"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/review533c.txt" 2>&1
    raw_shot "v533c-vault-open"
    adb shell input swipe 540 1600 540 900 400 >/dev/null 2>&1; sleep 3; dump
    raw_shot "v533c-vault-open-scrolled"
  else
    log "review533c: كارت الخزنة مش اتلقى"
    raw_shot "v533c-NOT-FOUND"
  fi
  log "review533c: done"
}

# (main، ٢٧ ديسمبر ١:٣١) store7y: السبع صور، وبارات النظام مقصوصة بدقة.
# SystemUI مش بيتعطّل (بيتعاد تشغيله)، والبارات شفافة فوق التطبيق — فبنصوّر على 1080×(1920+102+132)=1080×2154
# (الـinsets من dumpsys: statusBars 102px، navigationBars 132px) عشان مربّع محتوى التطبيق يبقى 1920 بالظبط،
# وبعدين نقص الـ102 فوق والـ132 تحت → فريم 1080×1920 من محتوى التطبيق نفسه، من غير ساعة ولا بارات.
store7y_phase() {
  adb shell wm size 1080x2154 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  set_lang dark ar
  adb shell cmd uimode night yes >/dev/null 2>&1 || true
  restart_home; sleep 8; clear_overlays || true; dump
  local k
  for k in 1 2 3; do
    dump
    tap "تخطّي" >/dev/null 2>&1 || true; sleep 2
    tap "ظبط الأذونات" >/dev/null 2>&1 || true; sleep 2
    tap "إغلاق" >/dev/null 2>&1 || true; sleep 1
  done
  { echo "== store7y"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "insets:"; adb shell dumpsys window 2>/dev/null | tr -d '\r' | grep -E 'InsetsSource id=.*(statusBars|navigationBars)' | head -4;
  } > "$OUT/store7y.txt" 2>&1

  tap_last() {
    local want="$1" xy
    dump
    xy=$(python3 - /tmp/ui.xml "$want" <<'PYLAST'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); want = sys.argv[2]
best = None
for n in root.iter('node'):
    if (n.get('text') or '').strip() != want: continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    cy = (y1 + y2) // 2
    if best is None or cy > best[1]: best = ((x1 + x2) // 2, cy)
if best: print(*best)
PYLAST
)
    [ -n "${xy:-}" ] || return 1
    set -- $xy; adb shell input tap "$1" "$2"; log "tap_last $want @ $1,$2"; return 0
  }
  # لو فتح منتقي تاريخ، نقفله
  close_picker() {
    if grep -q 'text="21"' /tmp/ui.xml 2>/dev/null; then
      tap "إلغاء" >/dev/null 2>&1 || adb shell input keyevent 4 >/dev/null 2>&1
      log "store7y: منتقي تاريخ اتقفل"
      sleep 2; dump
    fi
  }

  # 01 خلّص ورقك
  navtab paper >/dev/null 2>&1 || log "store7y: تاب ورقك مش اتفتح"
  sleep 4; clear_overlays || true; dump; clean_shot "store-01-papers"

  # 02 المواصلات
  navtab transit >/dev/null 2>&1 || log "store7y: تاب مواصلات مش اتفتح"
  sleep 4; clear_overlays || true; dump; clean_shot "store-02-transit"

  # 03 مسار المترو
  if chip_tap 'المترو|Metro'; then
    sleep 3; adb shell input swipe 540 1600 540 1100 300 >/dev/null 2>&1; sleep 2
    chip_tap 'مسار الخطوط|Route' >/dev/null 2>&1 || log "store7y: شيب مسار الخطوط مش اتلقى"
    sleep 4; adb shell input swipe 540 1800 540 1000 400 >/dev/null 2>&1; sleep 3; dump
    clean_shot "store-03-metro-route"
  else
    clean_shot "store-03-metro-route-NOT-FOUND"
  fi

  # 04 أذكار
  navtab prayer >/dev/null 2>&1 || log "store7y: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true
  tapscroll "الأذكار" >/dev/null 2>&1 || log "store7y: قسم الأذكار مش اتلقى"
  sleep 4; clear_overlays || true; dump; clean_shot "store-04-adhkar"

  # 05 المصروفات
  navtab home >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
  if tapscroll "مصروفات"; then
    sleep 5; clear_overlays || true; dump
    add_one() {
      local amt="$1" cat="$2" tag="$3" s=0 hit=0
      dump; close_picker
      tap "صرفت كام" >/dev/null 2>&1 || tap "مثال: 150" >/dev/null 2>&1 || log "store7y: خانة المبلغ مش اتلقت ($tag)"
      sleep 2; adb shell input text "$amt" >/dev/null 2>&1; sleep 2
      dump
      { echo "== 05 مبلغ $amt ($tag)"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7y.txt" 2>&1
      chip_tap "$cat" >/dev/null 2>&1 || log "store7y: تصنيف $cat مش اتلقى ($tag)"
      sleep 2
      adb shell input swipe 540 1700 540 1100 400 >/dev/null 2>&1; sleep 2
      while [ "$hit" = 0 ] && [ $s -lt 4 ]; do
        if tap_last "سجّل المصروف"; then hit=1; break; fi
        adb shell input swipe 540 1700 540 1100 400 >/dev/null 2>&1; sleep 2
        s=$((s+1))
      done
      sleep 4; clear_overlays || true; dump; close_picker
      { echo "== 05 بعد الحفظ ($tag) hit=$hit"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7y.txt" 2>&1
      # نرجع لأول الصفحة قبل المصروف التاني
      local u
      for u in 1 2 3; do adb shell input swipe 540 900 540 1800 300 >/dev/null 2>&1; sleep 1; done
      dump
      return 0
    }
    add_one 125 "تسوق" "أول"
    add_one 40 "مواصلات" "تاني"
    local u
    for u in 1 2 3; do adb shell input swipe 540 900 540 1800 300 >/dev/null 2>&1; sleep 1; done
    sleep 3; clear_overlays || true; dump; close_picker
    { echo "== 05 آخر شجرة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7y.txt" 2>&1
    if grep -q 'لسه مفيش مصروفات' /tmp/ui.xml 2>/dev/null; then
      clean_shot "store-05-expenses-NOT-FOUND-EMPTY"
      log "store7y: المصروفات لسه فاضية — الفريم اترفض"
    else
      clean_shot "store-05-expenses"
    fi
  else
    clean_shot "store-05-expenses-NOT-FOUND"
    log "store7y: كارت المصروفات مش اتلقى"
  fi

  # 06 خدمة الرقم القومي
  navtab paper >/dev/null 2>&1 || true; sleep 4; clear_overlays || true
  local q=0 f6=0
  while [ $q -lt 6 ]; do
    dump
    if tapscroll "بطاقة الرقم القومي"; then f6=1; break; fi
    if tapscroll "الرقم القومي"; then f6=1; break; fi
    adb shell input swipe 540 1700 540 900 400 >/dev/null 2>&1; sleep 2
    q=$((q+1))
  done
  if [ "$f6" = 1 ]; then
    sleep 4; clear_overlays || true; dump; clean_shot "store-06-national-id"
  else
    clean_shot "store-06-national-id-NOT-FOUND"
  fi

  # 07 خريطة المترو
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  if chip_tap 'المترو|Metro'; then
    local m=0
    until chip_tap 'خريطة المترو|Metro map'; do
      m=$((m+1)); [ "$m" -lt 3 ] || break
      adb shell input swipe 540 1600 540 1100 300 >/dev/null 2>&1; sleep 2
    done
    sleep 4
    adb shell input swipe 540 1800 540 1000 400 >/dev/null 2>&1; sleep 3
    adb shell input swipe 540 1800 540 1100 400 >/dev/null 2>&1; sleep 3; dump
    clean_shot "store-07-metro-map"
  else
    clean_shot "store-07-metro-map-NOT-FOUND"
  fi
  log "store7y: done"
}

# (main، ٢٧ ديسمبر ١:٣٤) final533d: حاجتين فاضلين في المراجعة.
# ١) كارت «جواز السفر» في دليل الخدمات على ٣٢٠ — القص اللي اتسجل زمان («بدل فاق..») مكانه في الكارت ده
#    مش في صفحة الخدمة. الهارنس كان بيسحب بإحداثيات 1080x1920 على شاشة 720x1560، فمكانش بينزل خالص.
# ٢) الخزنة بعد الإنشاء: خانة الإجابة بتتعمل بعد اختيار السؤال، وبنضغط آخر EditText فاضي (مش بالنص).
final533d_phase() {
  adb shell wm size 720x1560 >/dev/null 2>&1
  adb shell wm density 360 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  set_lang dark ar
  adb shell cmd uimode night yes >/dev/null 2>&1 || true
  restart_home; sleep 8; clear_overlays || true; dump
  local k
  for k in 1 2 3; do
    dump
    tap "تخطّي" >/dev/null 2>&1 || true; sleep 2
    tap "ظبط الأذونات" >/dev/null 2>&1 || true; sleep 2
    tap "إغلاق" >/dev/null 2>&1 || true; sleep 1
  done
  { echo "== final533d"; } > "$OUT/final533d.txt" 2>&1

  # ---- كارت جواز السفر في الدليل على ٣٢٠
  navtab paper >/dev/null 2>&1 || log "final533d: تاب ورقك مش اتفتح"
  sleep 4; clear_overlays || true; dump
  local p=0 found=0
  while [ $p -lt 10 ]; do
    dump
    if grep -q 'text="جواز السفر"' /tmp/ui.xml 2>/dev/null; then found=1; break; fi
    adb shell input swipe 360 1200 360 500 300 >/dev/null 2>&1; sleep 3
    p=$((p+1))
  done
  log "final533d: كارت جواز السفر على ٣٢٠ found=$found بعد $p سحب"
  sleep 2; dump
  { echo "== الدليل ٣٢٠"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/final533d.txt" 2>&1
  raw_shot "d533d-papers-passport-card-320"

  # ---- الخزنة بعد الإنشاء على ٣٩٠
  adb shell wm size 1080x1920 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 3
  navtab home >/dev/null 2>&1 || log "final533d: تاب الرئيسية مش اتفتح"
  sleep 4; clear_overlays || true; dump
  if tapscroll "الخزنة"; then
    sleep 5; clear_overlays || true; dump
    tap "6 أرقام على الأقل" >/dev/null 2>&1 || log "final533d: خانة الرقم مش اتلقت"
    sleep 2; adb shell input text "123456" >/dev/null 2>&1; sleep 2
    tap "تأكيد الرقم" >/dev/null 2>&1 || log "final533d: خانة التأكيد مش اتلقت"
    sleep 2; adb shell input text "123456" >/dev/null 2>&1; sleep 2
    tap "اسم أول مدرسة دخلتها؟" >/dev/null 2>&1 || log "final533d: سؤال الأمان مش اتلقى"
    sleep 4; dump
    { echo "== بعد السؤال"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/final533d.txt" 2>&1
    # آخر EditText فاضي = خانة الإجابة
    local xy
    xy=$(python3 - /tmp/ui.xml <<'PYEDIT'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
cands = []
for n in root.iter('node'):
    if 'EditText' not in (n.get('class') or ''): continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    cands.append(((y1 + y2) // 2, (x1 + x2) // 2, (n.get('text') or '').strip()))
cands.sort()
if cands:
    cy, cx, t = cands[-1]
    print(cx, cy, len(cands), t.replace(' ', '_')[:12])
PYEDIT
)
    log "final533d: آخر EditText = ${xy:-none}"
    if [ -n "${xy:-}" ]; then
      set -- $xy; adb shell input tap "$1" "$2"; sleep 2
      adb shell input text "giza" >/dev/null 2>&1; sleep 3
    fi
    dump
    { echo "== بعد الإجابة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/final533d.txt" 2>&1
    local c=0 hit=0
    while [ "$hit" = 0 ] && [ $c -lt 4 ]; do
      if tap "فعّل القفل"; then hit=1; break; fi
      adb shell input swipe 540 1500 540 900 400 >/dev/null 2>&1; sleep 2
      c=$((c+1))
    done
    log "final533d: فعّل القفل hit=$hit بعد $c سحب"
    sleep 6; clear_overlays || true; dump
    { echo "== بعد فعّل القفل"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/final533d.txt" 2>&1
    raw_shot "v533d-vault-open"
    adb shell input swipe 540 1600 540 900 400 >/dev/null 2>&1; sleep 3; dump
    raw_shot "v533d-vault-open-scrolled"
  else
    log "final533d: كارت الخزنة مش اتلقى"
    raw_shot "v533d-NOT-FOUND"
  fi
  log "final533d: done"
}

# (main، ٢٧ ديسمبر ١:٥٢) store7z: آخر رن للسبع + الخزنة.
# ١) الصور على 1080×2167 عشان مربّع محتوى التطبيق يطلع 1920 بعد قص البارات (بنقرا الـinsets من dumpsys).
# ٢) المصروفات: الحفظ بيرجّع للرئيسية، فبعد كل مصروف بنفتح الشاشة تاني، واللقطة في الآخر بعد مصروفين.
# ٣) الخزنة: خانة «إجابتك» تحت الطيّة — لازم نسحب قبل ما نضغطها، وبعدها «فعّل القفل».
store7z_phase() {
  adb shell wm size 1080x2167 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  set_lang dark ar
  adb shell cmd uimode night yes >/dev/null 2>&1 || true
  restart_home; sleep 8; clear_overlays || true; dump
  local k
  for k in 1 2 3; do
    dump
    tap "تخطّي" >/dev/null 2>&1 || true; sleep 2
    tap "ظبط الأذونات" >/dev/null 2>&1 || true; sleep 2
    tap "إغلاق" >/dev/null 2>&1 || true; sleep 1
  done
  { echo "== store7z"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "insets-2167:"; adb shell dumpsys window 2>/dev/null | tr -d '\r' | grep -E 'InsetsSource id=.*type=(statusBars|navigationBars)' | head -2;
  } > "$OUT/store7z.txt" 2>&1

  tap_last() {
    local want="$1" xy
    dump
    xy=$(python3 - /tmp/ui.xml "$want" <<'PYLAST'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); want = sys.argv[2]
best = None
for n in root.iter('node'):
    if (n.get('text') or '').strip() != want: continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    cy = (y1 + y2) // 2
    if best is None or cy > best[1]: best = ((x1 + x2) // 2, cy)
if best: print(*best)
PYLAST
)
    [ -n "${xy:-}" ] || return 1
    set -- $xy; adb shell input tap "$1" "$2"; log "tap_last $want @ $1,$2"; return 0
  }

  # 01
  navtab paper >/dev/null 2>&1 || log "store7z: تاب ورقك مش اتفتح"
  sleep 4; clear_overlays || true; dump; clean_shot "store-01-papers"
  # 02
  navtab transit >/dev/null 2>&1 || log "store7z: تاب مواصلات مش اتفتح"
  sleep 4; clear_overlays || true; dump; clean_shot "store-02-transit"
  # 03
  if chip_tap 'المترو|Metro'; then
    sleep 3; adb shell input swipe 540 1600 540 1100 300 >/dev/null 2>&1; sleep 2
    chip_tap 'مسار الخطوط|Route' >/dev/null 2>&1 || log "store7z: شيب مسار الخطوط مش اتلقى"
    sleep 4; adb shell input swipe 540 1800 540 1000 400 >/dev/null 2>&1; sleep 3; dump
    clean_shot "store-03-metro-route"
  else
    clean_shot "store-03-metro-route-NOT-FOUND"
  fi
  # 04
  navtab prayer >/dev/null 2>&1 || log "store7z: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true
  tapscroll "الأذكار" >/dev/null 2>&1 || log "store7z: قسم الأذكار مش اتلقى"
  sleep 4; clear_overlays || true; dump; clean_shot "store-04-adhkar"

  # 05 المصروفات: مصروفين، وكل مرة بنرجع نفتح الشاشة
  add_one() {
    local amt="$1" cat="$2" tag="$3" s=0 hit=0
    navtab home >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
    tapscroll "مصروفات" >/dev/null 2>&1 || log "store7z: كارت المصروفات مش اتلقى ($tag)"
    sleep 5; clear_overlays || true; dump
    { echo "== 05 شاشة ($tag)"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7z.txt" 2>&1
    tap "صرفت كام" >/dev/null 2>&1 || tap "مثال: 150" >/dev/null 2>&1 || log "store7z: خانة المبلغ مش اتلقت ($tag)"
    sleep 2; adb shell input text "$amt" >/dev/null 2>&1; sleep 2
    chip_tap "$cat" >/dev/null 2>&1 || log "store7z: تصنيف $cat مش اتلقى ($tag)"
    sleep 2
    adb shell input swipe 540 1700 540 1100 400 >/dev/null 2>&1; sleep 2
    while [ "$hit" = 0 ] && [ $s -lt 4 ]; do
      if tap_last "سجّل المصروف"; then hit=1; break; fi
      adb shell input swipe 540 1700 540 1100 400 >/dev/null 2>&1; sleep 2
      s=$((s+1))
    done
    sleep 5; clear_overlays || true; dump
    { echo "== 05 بعد الحفظ ($tag) hit=$hit"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7z.txt" 2>&1
    return 0
  }
  add_one 125 "تسوق" "أول"
  add_one 40 "مواصلات" "تاني"
  # ندخل الشاشة تاني للقطة
  navtab home >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
  tapscroll "مصروفات" >/dev/null 2>&1 || log "store7z: الشاشة مش اتفتحت للقطة"
  sleep 5; clear_overlays || true; dump
  local u
  for u in 1 2 3; do adb shell input swipe 540 1000 540 1900 300 >/dev/null 2>&1; sleep 1; done
  sleep 2; dump
  { echo "== 05 اللقطة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7z.txt" 2>&1
  if grep -q 'لسه مفيش مصروفات' /tmp/ui.xml 2>/dev/null; then
    clean_shot "store-05-expenses-NOT-FOUND-EMPTY"
    log "store7z: المصروفات لسه فاضية — الفريم اترفض"
  else
    clean_shot "store-05-expenses"
  fi

  # 06
  navtab paper >/dev/null 2>&1 || true; sleep 4; clear_overlays || true
  local q=0 f6=0
  while [ $q -lt 6 ]; do
    dump
    if tapscroll "بطاقة الرقم القومي"; then f6=1; break; fi
    if tapscroll "الرقم القومي"; then f6=1; break; fi
    adb shell input swipe 540 1700 540 900 400 >/dev/null 2>&1; sleep 2
    q=$((q+1))
  done
  if [ "$f6" = 1 ]; then
    sleep 4; clear_overlays || true; dump; clean_shot "store-06-national-id"
  else
    clean_shot "store-06-national-id-NOT-FOUND"
  fi
  # 07
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  if chip_tap 'المترو|Metro'; then
    local m=0
    until chip_tap 'خريطة المترو|Metro map'; do
      m=$((m+1)); [ "$m" -lt 3 ] || break
      adb shell input swipe 540 1600 540 1100 300 >/dev/null 2>&1; sleep 2
    done
    sleep 4
    adb shell input swipe 540 1800 540 1000 400 >/dev/null 2>&1; sleep 3
    adb shell input swipe 540 1800 540 1100 400 >/dev/null 2>&1; sleep 3; dump
    clean_shot "store-07-metro-map"
  else
    clean_shot "store-07-metro-map-NOT-FOUND"
  fi

  # ---- الخزنة بعد الإنشاء على ٣٩٠
  adb shell wm size 1080x1920 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 3
  { echo "insets-1920:"; adb shell dumpsys window 2>/dev/null | tr -d '\r' | grep -E 'InsetsSource id=.*type=(statusBars|navigationBars)' | head -2; } >> "$OUT/store7z.txt" 2>&1
  navtab home >/dev/null 2>&1 || log "store7z: تاب الرئيسية مش اتفتح"
  sleep 4; clear_overlays || true; dump
  if tapscroll "الخزنة"; then
    sleep 5; clear_overlays || true; dump
    tap "6 أرقام على الأقل" >/dev/null 2>&1 || log "store7z: خانة الرقم مش اتلقت"
    sleep 2; adb shell input text "123456" >/dev/null 2>&1; sleep 2
    tap "تأكيد الرقم" >/dev/null 2>&1 || log "store7z: خانة التأكيد مش اتلقت"
    sleep 2; adb shell input text "123456" >/dev/null 2>&1; sleep 2
    tap "اسم أول مدرسة دخلتها؟" >/dev/null 2>&1 || log "store7z: سؤال الأمان مش اتلقى"
    sleep 3
    # خانة الإجابة تحت الطيّة: نسحب الأول وبعدين نضغطها
    adb shell input swipe 540 1500 540 1000 400 >/dev/null 2>&1; sleep 3; dump
    { echo "== بعد سحب الخزنة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7z.txt" 2>&1
    tap "إجابتك" >/dev/null 2>&1 || log "store7z: خانة الإجابة مش اتلقت"
    sleep 2; adb shell input text "giza" >/dev/null 2>&1; sleep 3; dump
    { echo "== بعد الإجابة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7z.txt" 2>&1
    local c=0 hit=0
    while [ "$hit" = 0 ] && [ $c -lt 4 ]; do
      if tap "فعّل القفل"; then hit=1; break; fi
      adb shell input swipe 540 1500 540 900 400 >/dev/null 2>&1; sleep 2
      c=$((c+1))
    done
    sleep 6; clear_overlays || true; dump
    { echo "== بعد فعّل القفل hit=$hit"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/store7z.txt" 2>&1
    raw_shot "v533z-vault-open"
    adb shell input swipe 540 1600 540 900 400 >/dev/null 2>&1; sleep 3; dump
    raw_shot "v533z-vault-open-scrolled"
  else
    log "store7z: كارت الخزنة مش اتلقى"
  fi
  log "store7z: done"
}

# (main، ٢٧ ديسمبر ١:٥٦) final535: كل حاجة على الهيد الجديد في رن واحد.
# (أ) السبع صور بتاعة المتجر على 1080×2167 عشان بعد قص البارات يطلعوا 1080×1920.
# (ب) العيوب التلاتة على الهيد الجديد: كارت متابعة الصلوات ٣٢٠ و٣٩٠، وكارت جواز السفر في الدليل ٣٢٠.
# (ج) الخزنة بعد الإنشاء (خانة «إجابتك» تحت الطيّة: نسحب قبل ما نضغطها).
final535_phase() {
  adb shell wm size 1080x2167 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  set_lang dark ar
  adb shell cmd uimode night yes >/dev/null 2>&1 || true
  restart_home; sleep 8; clear_overlays || true; dump
  local k
  for k in 1 2 3; do
    dump
    tap "تخطّي" >/dev/null 2>&1 || true; sleep 2
    tap "ظبط الأذونات" >/dev/null 2>&1 || true; sleep 2
    tap "إغلاق" >/dev/null 2>&1 || true; sleep 1
  done
  { echo "== final535"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "insets-2167:"; adb shell dumpsys window 2>/dev/null | tr -d '\r' | grep -E 'InsetsSource id=.*type=(statusBars|navigationBars)' | head -2;
  } > "$OUT/final535.txt" 2>&1

  tap_last() {
    local want="$1" xy
    dump
    xy=$(python3 - /tmp/ui.xml "$want" <<'PYLAST'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); want = sys.argv[2]
best = None
for n in root.iter('node'):
    if (n.get('text') or '').strip() != want: continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    cy = (y1 + y2) // 2
    if best is None or cy > best[1]: best = ((x1 + x2) // 2, cy)
if best: print(*best)
PYLAST
)
    [ -n "${xy:-}" ] || return 1
    set -- $xy; adb shell input tap "$1" "$2"; log "tap_last $want @ $1,$2"; return 0
  }

  # ---------- (أ) صور المتجر ----------
  navtab paper >/dev/null 2>&1 || log "final535: تاب ورقك مش اتفتح"
  sleep 4; clear_overlays || true; dump; clean_shot "store-01-papers"
  navtab transit >/dev/null 2>&1 || log "final535: تاب مواصلات مش اتفتح"
  sleep 4; clear_overlays || true; dump; clean_shot "store-02-transit"
  if chip_tap 'المترو|Metro'; then
    sleep 3; adb shell input swipe 540 1600 540 1100 300 >/dev/null 2>&1; sleep 2
    chip_tap 'مسار الخطوط|Route' >/dev/null 2>&1 || log "final535: شيب مسار الخطوط مش اتلقى"
    sleep 4; adb shell input swipe 540 1800 540 1000 400 >/dev/null 2>&1; sleep 3; dump
    clean_shot "store-03-metro-route"
  else
    clean_shot "store-03-metro-route-NOT-FOUND"
  fi
  navtab prayer >/dev/null 2>&1 || log "final535: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true
  tapscroll "الأذكار" >/dev/null 2>&1 || log "final535: قسم الأذكار مش اتلقى"
  sleep 4; clear_overlays || true; dump; clean_shot "store-04-adhkar"

  add_one() {
    local amt="$1" cat="$2" tag="$3" s=0 hit=0
    navtab home >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
    tapscroll "مصروفات" >/dev/null 2>&1 || log "final535: كارت المصروفات مش اتلقى ($tag)"
    sleep 5; clear_overlays || true; dump
    tap "صرفت كام" >/dev/null 2>&1 || tap "مثال: 150" >/dev/null 2>&1 || log "final535: خانة المبلغ مش اتلقت ($tag)"
    sleep 2; adb shell input text "$amt" >/dev/null 2>&1; sleep 2
    chip_tap "$cat" >/dev/null 2>&1 || log "final535: تصنيف $cat مش اتلقى ($tag)"
    sleep 2
    adb shell input swipe 540 1700 540 1100 400 >/dev/null 2>&1; sleep 2
    while [ "$hit" = 0 ] && [ $s -lt 4 ]; do
      if tap_last "سجّل المصروف"; then hit=1; break; fi
      adb shell input swipe 540 1700 540 1100 400 >/dev/null 2>&1; sleep 2
      s=$((s+1))
    done
    sleep 5; clear_overlays || true; dump
    { echo "== 05 بعد الحفظ ($tag) hit=$hit"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/final535.txt" 2>&1
    return 0
  }
  add_one 125 "تسوق" "أول"
  add_one 40 "مواصلات" "تاني"
  navtab home >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
  tapscroll "مصروفات" >/dev/null 2>&1 || log "final535: الشاشة مش اتفتحت للقطة"
  sleep 5; clear_overlays || true; dump
  local u
  for u in 1 2 3; do adb shell input swipe 540 1000 540 1900 300 >/dev/null 2>&1; sleep 1; done
  sleep 2; dump
  { echo "== 05 اللقطة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/final535.txt" 2>&1
  if grep -q 'لسه مفيش مصروفات' /tmp/ui.xml 2>/dev/null; then
    clean_shot "store-05-expenses-NOT-FOUND-EMPTY"
    log "final535: المصروفات لسه فاضية — الفريم اترفض"
  else
    clean_shot "store-05-expenses"
  fi

  navtab paper >/dev/null 2>&1 || true; sleep 4; clear_overlays || true
  local q=0 f6=0
  while [ $q -lt 6 ]; do
    dump
    if tapscroll "بطاقة الرقم القومي"; then f6=1; break; fi
    if tapscroll "الرقم القومي"; then f6=1; break; fi
    adb shell input swipe 540 1700 540 900 400 >/dev/null 2>&1; sleep 2
    q=$((q+1))
  done
  if [ "$f6" = 1 ]; then
    sleep 4; clear_overlays || true; dump; clean_shot "store-06-national-id"
  else
    clean_shot "store-06-national-id-NOT-FOUND"
  fi
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  if chip_tap 'المترو|Metro'; then
    local m=0
    until chip_tap 'خريطة المترو|Metro map'; do
      m=$((m+1)); [ "$m" -lt 3 ] || break
      adb shell input swipe 540 1600 540 1100 300 >/dev/null 2>&1; sleep 2
    done
    sleep 4
    adb shell input swipe 540 1800 540 1000 400 >/dev/null 2>&1; sleep 3
    adb shell input swipe 540 1800 540 1100 400 >/dev/null 2>&1; sleep 3; dump
    clean_shot "store-07-metro-map"
  else
    clean_shot "store-07-metro-map-NOT-FOUND"
  fi

  # ---------- (ب) العيوب على ٣٢٠ ----------
  adb shell wm size 720x1560 >/dev/null 2>&1
  adb shell wm density 360 >/dev/null 2>&1
  sleep 3
  navtab prayer >/dev/null 2>&1 || log "final535: تاب صلاتك مش اتفتح (٣٢٠)"
  sleep 4; clear_overlays || true; dump
  local s=0 found=0
  while [ $s -lt 12 ]; do
    dump
    if grep -q 'من 5 صلوات' /tmp/ui.xml 2>/dev/null; then found=1; break; fi
    case $((s % 3)) in
      0) adb shell input swipe 360 1200 360 400 300 >/dev/null 2>&1 ;;
      1) adb shell input swipe 360 1000 360 700 150 >/dev/null 2>&1 ;;
      2) adb shell input swipe 360 900 360 300 600 >/dev/null 2>&1 ;;
    esac
    sleep 3; s=$((s+1))
  done
  log "final535: كارت الصلوات ٣٢٠ found=$found بعد $s سحب"
  sleep 2; dump
  { echo "== كارت ٣٢٠"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/final535.txt" 2>&1
  raw_shot "d535-tracker-320"

  navtab paper >/dev/null 2>&1 || log "final535: تاب ورقك مش اتفتح (٣٢٠)"
  sleep 4; clear_overlays || true; dump
  local p=0 fp=0
  while [ $p -lt 10 ]; do
    dump
    if grep -q 'text="جواز السفر"' /tmp/ui.xml 2>/dev/null; then fp=1; break; fi
    adb shell input swipe 360 1200 360 500 300 >/dev/null 2>&1; sleep 3
    p=$((p+1))
  done
  log "final535: كارت الجواز ٣٢٠ fp=$fp بعد $p سحب"
  sleep 2; dump
  { echo "== دليل ٣٢٠"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/final535.txt" 2>&1
  raw_shot "d535-papers-passport-card-320"

  # ---------- (ب٢) الكارت على ٣٩٠ ----------
  adb shell wm size 1080x2167 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 3
  navtab prayer >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  s=0; found=0
  while [ $s -lt 10 ]; do
    dump
    if grep -q 'من 5 صلوات' /tmp/ui.xml 2>/dev/null; then found=1; break; fi
    adb shell input swipe 540 1800 540 800 800 >/dev/null 2>&1; sleep 3
    s=$((s+1))
  done
  log "final535: كارت الصلوات ٣٩٠ found=$found بعد $s سحب"
  sleep 2; dump
  { echo "== كارت ٣٩٠"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/final535.txt" 2>&1
  raw_shot "d535-tracker-390"

  # ---------- (ج) الخزنة ----------
  navtab home >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  if tapscroll "الخزنة"; then
    sleep 5; clear_overlays || true; dump
    tap "6 أرقام على الأقل" >/dev/null 2>&1 || log "final535: خانة الرقم مش اتلقت"
    sleep 2; adb shell input text "123456" >/dev/null 2>&1; sleep 2
    tap "تأكيد الرقم" >/dev/null 2>&1 || log "final535: خانة التأكيد مش اتلقت"
    sleep 2; adb shell input text "123456" >/dev/null 2>&1; sleep 2
    tap "اسم أول مدرسة دخلتها؟" >/dev/null 2>&1 || log "final535: سؤال الأمان مش اتلقى"
    sleep 3
    adb shell input swipe 540 1700 540 1100 400 >/dev/null 2>&1; sleep 3; dump
    tap "إجابتك" >/dev/null 2>&1 || log "final535: خانة الإجابة مش اتلقت"
    sleep 2; adb shell input text "giza" >/dev/null 2>&1; sleep 3; dump
    { echo "== بعد الإجابة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/final535.txt" 2>&1
    local c=0 hit=0
    while [ "$hit" = 0 ] && [ $c -lt 4 ]; do
      if tap "فعّل القفل"; then hit=1; break; fi
      adb shell input swipe 540 1700 540 1000 400 >/dev/null 2>&1; sleep 2
      c=$((c+1))
    done
    sleep 6; clear_overlays || true; dump
    { echo "== بعد فعّل القفل hit=$hit"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/final535.txt" 2>&1
    raw_shot "v535-vault-open"
    adb shell input swipe 540 1800 540 1000 400 >/dev/null 2>&1; sleep 3; dump
    raw_shot "v535-vault-open-scrolled"
  else
    log "final535: كارت الخزنة مش اتلقى"
  fi
  log "final535: done"
}

# (main، ٢٧ ديسمبر ٢:٥١) tracker535: كارت «متابعة صلوات اليوم» على ٣٢٠ و٣٩٠ على الهيد الجديد.
# الرن اللي فات سحب ١٢ مرة عدّى الكارت ووصل الأذكار، فبنعمل سحب صغير (٣٠٠px) وبنسأل الشجرة بعد كل سحب،
# وأول ما «من 5 صلوات» تبان بنصوّر على طول من غير أي سحب زيادة.
tracker535_phase() {
  adb shell wm size 720x1560 >/dev/null 2>&1
  adb shell wm density 360 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  set_lang dark ar
  adb shell cmd uimode night yes >/dev/null 2>&1 || true
  restart_home; sleep 8; clear_overlays || true; dump
  local k
  for k in 1 2 3; do
    dump
    tap "تخطّي" >/dev/null 2>&1 || true; sleep 2
    tap "ظبط الأذونات" >/dev/null 2>&1 || true; sleep 2
    tap "إغلاق" >/dev/null 2>&1 || true; sleep 1
  done
  { echo "== tracker535"; echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)"; } > "$OUT/tracker535.txt" 2>&1

  navtab prayer >/dev/null 2>&1 || log "tracker535: تاب صلاتك مش اتفتح"
  sleep 5; clear_overlays || true; dump
  local s=0 found=0
  while [ $s -lt 16 ]; do
    dump
    if grep -q 'من 5 صلوات' /tmp/ui.xml 2>/dev/null; then found=1; break; fi
    adb shell input swipe 360 1100 360 800 250 >/dev/null 2>&1; sleep 2
    s=$((s+1))
  done
  log "tracker535: ٣٢٠ found=$found بعد $s سحب"
  dump
  { echo "== ٣٢٠"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/tracker535.txt" 2>&1
  raw_shot "d535b-tracker-320"

  adb shell wm size 1080x2167 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 3
  navtab prayer >/dev/null 2>&1 || true
  sleep 5; clear_overlays || true; dump
  s=0; found=0
  while [ $s -lt 16 ]; do
    dump
    if grep -q 'من 5 صلوات' /tmp/ui.xml 2>/dev/null; then found=1; break; fi
    adb shell input swipe 540 1600 540 1200 250 >/dev/null 2>&1; sleep 2
    s=$((s+1))
  done
  log "tracker535: ٣٩٠ found=$found بعد $s سحب"
  dump
  { echo "== ٣٩٠"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/tracker535.txt" 2>&1
  raw_shot "d535b-tracker-390"
  log "tracker535: done"
}

# (main، ٢٧ ديسمبر ٢:٥٧) storeFinal: السبعة على البناء النهائي + عيوب ٣٢٠/٣٩٠ على نفس الهيد.
# (أ) صور المتجر لازم تبدأ عند حد كارت، مش في نص كارت: بنقرأ حدود الكروت من الشجرة وبنحرّك
#     أقرب حدّ كارت لحدّ أعلى الفريم بالظبط (116px = شريط الحالة المقصوص). مفيش تخمين تمرير.
# (ب) لكل شاشة بتتمرّر (٠٣ و٠٥ و٠٧) تلات فريمات: من غير تمرير، وعند حد الكارت، وواحد فوقه 100px،
#     عشان نختار الأنضف من البكسلات مش من الرقم.
# (ج) عيوب الهيد الجديد: كارت المتابعة عند ٣٢٠ و٣٩٠، وكارت جواز السفر عند ٣٢٠.
# storeset541 (main، ٢٧ ديسمبر ١١:٠٥): مجموعة المتجر على ٥٤١ — فريم واحد لكل فكرة، ومفيش فريمين
# شاشتهما واحدة. وكل فريم بيعدّي «فحص الزرار»: زرار «اسأل رفيق» العايم ممنوع يقف فوق نص أو فوق حاجة
# تتضغط — بنقرا الشجرة، ولو فوق حاجة بنمرّر خطوة صغيرة لحد ما يقع على فراغ.
# storeset541 (main، ٢٧ ديسمبر ١١:٢٧ — النسخة التانية): مجموعة المتجر على ٥٤١، فريم واحد لكل فكرة.
# النسخة الأولى كانت بتمرّر ١٢٠ بكسل كل مرة لحد ما الزرار العايم يبقى نضيف، فالهِيدر اتقصّ من فوق
# في الرئيسية والمواقيت والمصحف. القاعدة دلوقتي اتّجاهين، وبنختار موضع التمرير بالقراءة مش بالتخمين:
#   (١) مفيش صف مقصوص عند حدّ أعلى الفريم (مفيش عقدة نص بتعدّي خط ١١٦).
#   (٢) زرار «اسأل رفيق» العايم مش فوق أي نص ظاهر (فوق فراغ أو حشو الكارت مقبول).
# بنجرّب المواضع ٠، ٦٠، ١٢٠، ١٨٠، ٢٤٠، ٣٠٠ بالترتيب وأول موضع بيعدّي الاتنين هو اللي بيتصوّر.
# expensesave (main، ٢٧ ديسمبر ١١:٤٨): المصروف مش بيتحفظ. المرحلة دي بتعيد الحفظ عمدًا وبتحيط اللحظة
# بـlogcat، وبعدين بتقرا الشجرة تاني: هل المبلغ اتحوّل لصف في اللستة، ولا لسه في خانة الإدخال؟
# مش بنحكم من شكل الزرار — بنحكم من الشجرة + اللوج.
expensesave_phase() {
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  measured_theme dark
  measured_sheet_clean
  adb shell wm size 1080x2167 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 3
  measured_theme dark
  measured_sheet_clean
  dump
  { echo "== expensesave"; echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)"; } > "$OUT/expensesave.txt" 2>&1
  tree() { { echo "== $1"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/expensesave.txt" 2>&1; }

  navtab home >/dev/null 2>&1 || log "expensesave: تاب الرئيسية مش اتفتح"
  sleep 4; clear_overlays || true; dump
  tapscroll "مصروفات" >/dev/null 2>&1 || log "expensesave: كارت المصروفات مش اتلقى"
  sleep 5; clear_overlays || true; dump; tree "قبل أي حاجة"
  tap "فهمت" >/dev/null 2>&1 || true; sleep 1; clear_overlays || true; dump

  tap "صرفت كام" >/dev/null 2>&1 || tap "مثال: 150" >/dev/null 2>&1 || log "expensesave: خانة المبلغ مش اتلقت"
  sleep 2; adb shell input text "125" >/dev/null 2>&1; sleep 2; dump; tree "بعد كتابة 125"

  python3 - /tmp/ui.xml <<'PYCHIP' > /tmp/chipxy.txt 2>/dev/null
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
best = None
for n in root.iter('node'):
    if (n.get('text') or '').strip() != 'تسوق': continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    best = ((x1 + x2) // 2, (y1 + y2) // 2)
print('%d %d' % best if best else '')
PYCHIP
  read -r CX CY < /tmp/chipxy.txt 2>/dev/null || true
  if [ -n "${CX:-}" ]; then adb shell input tap "$CX" "$CY"; log "expensesave: تصنيف تسوق @ $CX,$CY"; else log "expensesave: تصنيف تسوق مش في الشجرة"; fi
  sleep 3; dump; tree "بعد اختيار التصنيف"
  { echo "== اختيار التصنيف من الشجرة:"; python3 - /tmp/ui.xml <<'PYSEL' 2>/dev/null
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if t in ('تسوق','أكل وشرب','مواصلات','البيت','صحة','الأولاد','خروج وترفيه','أخرى'):
        print('%s selected=%s checked=%s bounds=%s' % (t, n.get('selected'), n.get('checked'), n.get('bounds')))
PYSEL
  } >> "$OUT/expensesave.txt" 2>&1

  adb logcat -c >/dev/null 2>&1 || true
  python3 - /tmp/ui.xml <<'PYBTN' > /tmp/btnxy.txt 2>/dev/null
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
cands = []
for n in root.iter('node'):
    if (n.get('text') or '').strip() != 'سجّل المصروف': continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    cands.append((y1, (x1 + x2) // 2, (y1 + y2) // 2, n.get('clickable')))
for c in sorted(cands, reverse=True):
    print('%d %d clickable=%s' % (c[1], c[2], c[3]))
PYBTN
  cat /tmp/btnxy.txt >> "$OUT/expensesave.txt" 2>&1
  read -r BX BY REST < /tmp/btnxy.txt 2>/dev/null || true
  if [ -n "${BX:-}" ]; then adb shell input tap "$BX" "$BY"; log "expensesave: سجّل المصروف @ $BX,$BY $REST"; else log "expensesave: زرار الحفظ مش في الشجرة"; fi
  sleep 6
  dump; tree "بعد الحفظ (١)"
  adb logcat -d 2>/dev/null | tr -d '\r' | grep -iE "rafeeq|expense|sqlite|exception|firestore|validation" | tail -80 > "$OUT/save-logcat.txt" 2>/dev/null || true
  { echo "== عدد سطور اللوج: $(wc -l < "$OUT/save-logcat.txt" 2>/dev/null)"; } >> "$OUT/expensesave.txt" 2>&1

  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2; dump; tree "بعد إغلاق الكيبورد"
  read -r BX2 BY2 REST2 < /tmp/btnxy.txt 2>/dev/null || true
  if [ -n "${BX2:-}" ]; then adb shell input tap "$BX2" "$BY2"; log "expensesave: محاولة حفظ تانية @ $BX2,$BY2"; fi
  sleep 6; dump; tree "بعد الحفظ (٢)"
  adb logcat -d 2>/dev/null | tr -d '\r' | grep -iE "rafeeq|expense|sqlite|exception" | tail -80 > "$OUT/save-logcat2.txt" 2>/dev/null || true
  clean_shot "expensesave-after"
  log "expensesave: done"
}
storeset541_phase() {
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  measured_theme dark
  measured_sheet_clean
  adb shell wm size 1080x2167 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 3
  measured_theme dark
  measured_sheet_clean
  dump
  { echo "== storeset541 v2"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
    echo "insets-2167:"; adb shell dumpsys window 2>/dev/null | tr -d '\r' | grep -E 'InsetsSource id=.*type=(statusBars|navigationBars)' | head -2;
  } > "$OUT/storeset541.txt" 2>&1

  swipe_up_by() {
    local d=${1:-0}
    while [ "$d" -gt 0 ]; do
      local s=$d; [ "$s" -gt 900 ] && s=900
      adb shell input swipe 540 1750 540 $((1750 - s)) 500 >/dev/null 2>&1; sleep 1
      d=$((d - s))
    done
  }
  swipe_down_by() {
    local d=${1:-0}
    while [ "$d" -gt 0 ]; do
      local s=$d; [ "$s" -gt 900 ] && s=900
      adb shell input swipe 540 800 540 $((800 + s)) 500 >/dev/null 2>&1; sleep 1
      d=$((d - s))
    done
  }
  logtree() { { echo "== $1"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/storeset541.txt" 2>&1; }
  tap_last() {
    local want="$1" xy
    dump
    xy=$(python3 - /tmp/ui.xml "$want" <<'PYLAST'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); want = sys.argv[2]
best = None
for n in root.iter('node'):
    if (n.get('text') or '').strip() != want: continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    cy = (y1 + y2) // 2
    if best is None or cy > best[1]: best = ((x1 + x2) // 2, cy)
if best: print(*best)
PYLAST
)
    [ -n "${xy:-}" ] || return 1
    set -- $xy; adb shell input tap "$1" "$2"; log "tap_last $want @ $1,$2"; return 0
  }
  # frame_verdict: بيطبع "مقصوص_من_فوق زرار_فوق_نص" كأصفار/آحاد من نفس الشجرة اللي الفريم هيتاخد منها.
  frame_verdict() {
    python3 - /tmp/ui.xml <<'PYVERDICT'
import re, sys, xml.etree.ElementTree as ET
TOP = 116
def b(n):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    return tuple(map(int, m.groups())) if m else None
try:
    nodes = list(ET.parse(sys.argv[1]).iter('node'))
except Exception:
    print('1 1'); raise SystemExit
sliced = 0
for n in nodes:
    if not (n.get('text') or '').strip(): continue
    nb = b(n)
    if nb is None: continue
    if nb[1] < TOP < nb[3]:
        sliced = 1; break
fab = None
for n in nodes:
    if 'اسأل رفيق' in (n.get('content-desc') or ''):
        fab = b(n); break
over = 0
if fab is not None:
    x1, y1, x2, y2 = fab
    for n in nodes:
        if not (n.get('text') or '').strip(): continue
        nb = b(n)
        if nb is None or nb == fab: continue
        if nb[0] < x2 and nb[2] > x1 and nb[1] < y2 and nb[3] > y1:
            over = 1; break
print('%d %d' % (sliced, over))
PYVERDICT
  }
  # shoot_ladder <name>: مبنختارش بالقراءة لوحدها — بنصوّر سلم من مواضع التمرير (٠/٦٠/١٢٠/١٨٠)
  # وبنسمّي كل واحدة بموضعها، وبعد الرن بنختار بالعين من الفريمات نفسها. القراءة بتقول لنا فين
  # نقصّ، والصورة هي اللي بتحكم.
  shoot_ladder() {
    local name="$1" off=0 i
    for i in 0 1 2 3; do
      dump
      read -r sl ov <<< "$(frame_verdict)"
      { echo "cand $name off=$off sliced=$sl fab_over_text=$ov"; } >> "$OUT/storeset541.txt" 2>&1
      clean_shot "$name-off$off"
      off=$((off + 60))
      swipe_up_by 60
    done
    return 0
  }

  # ---------- الرئيسية ----------
  navtab home >/dev/null 2>&1 || log "storeset541: تاب الرئيسية مش اتفتح"
  sleep 5; clear_overlays || true; dump; logtree "home"; shoot_ladder "store-home"

  # ---------- ورقك ----------
  navtab paper >/dev/null 2>&1 || log "storeset541: تاب ورقك مش اتفتح"
  sleep 4; clear_overlays || true; dump; logtree "papers"; shoot_ladder "store-papers"

  # ---------- المواصلات (فريم واحد للمواصلات) ----------
  navtab transit >/dev/null 2>&1 || log "storeset541: تاب مواصلات مش اتفتح"
  sleep 4; clear_overlays || true; dump; logtree "transit"; shoot_ladder "store-transit"

  # ---------- صلاتك: المواقيت والمصحف والأذكار ----------
  navtab prayer >/dev/null 2>&1 || log "storeset541: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true
  tap_last "المواقيت" >/dev/null 2>&1 || log "storeset541: تاب المواقيت مش اتلقى"
  sleep 4; clear_overlays || true; dump; logtree "prayer-times"; shoot_ladder "store-prayer-times"
  tap_last "المصحف" >/dev/null 2>&1 || log "storeset541: تاب المصحف مش اتلقى"
  sleep 5; clear_overlays || true; dump; logtree "mushaf"; shoot_ladder "store-mushaf"
  tap_last "الأذكار" >/dev/null 2>&1 || log "storeset541: تاب الأذكار مش اتلقى"
  sleep 4; clear_overlays || true; dump; logtree "adhkar"; shoot_ladder "store-adhkar"

  # ---------- خدمة واحدة بعمق ----------
  navtab paper >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  tapscroll "بطاقة الرقم القومي" >/dev/null 2>&1 || log "storeset541: بطاقة الرقم القومي مش اتلقت"
  sleep 4; clear_overlays || true; dump; logtree "national-id"; shoot_ladder "store-national-id"

  # ---------- المنتجات: كارت «رفيق Pro» على الرئيسية ----------
  navtab home >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  if tapscroll "رفيق Pro" >/dev/null 2>&1; then
    sleep 4; clear_overlays || true; dump; logtree "products"; shoot_ladder "store-products"
  else
    log "storeset541: كارت المنتجات مش اتلقى — مفيش فريم"
    { echo "== products: NOT-FOUND"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/storeset541.txt" 2>&1
  fi

  # ---------- المصروفات: مصروف حقيقي واحد، وبعدين الفريم من أول الشاشة ----------
  navtab home >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  if tapscroll "مصروفات" >/dev/null 2>&1; then
    sleep 5; clear_overlays || true; dump
    tap "فهمت" >/dev/null 2>&1 || true; sleep 1
    tap "صرفت كام" >/dev/null 2>&1 || tap "مثال: 150" >/dev/null 2>&1 || log "storeset541: خانة المبلغ مش اتلقت"
    sleep 2; adb shell input text "125" >/dev/null 2>&1; sleep 2
    chip_tap "تسوق" >/dev/null 2>&1 || log "storeset541: تصنيف تسوق مش اتلقى"
    sleep 2
    local s=0 hit=0
    while [ "$hit" = 0 ] && [ "$s" -lt 4 ]; do
      if tap_last "سجّل المصروف"; then hit=1; break; fi
      swipe_up_by 400; sleep 2; s=$((s + 1))
    done
    sleep 6; clear_overlays || true; dump
    # الحفظ بيتأكد من الشجرة: المبلغ لازم يظهر في صف في اللستة، مش في خانة الإدخال.
    if grep -q '125' /tmp/ui.xml 2>/dev/null; then
      { echo "== expenses: 125 ظاهر في الشجرة بعد الحفظ (hit=$hit)"; } >> "$OUT/storeset541.txt" 2>&1
    else
      { echo "== expenses: 125 مش ظاهر بعد الحفظ (hit=$hit)"; } >> "$OUT/storeset541.txt" 2>&1
    fi
    swipe_down_by 2400; sleep 2; dump; logtree "expenses"
    shoot_ladder "store-expenses"
  else
    log "storeset541: كارت المصروفات مش اتلقى"
  fi

  dump
  { echo "== فريمات المرحلة"; } >> "$OUT/storeset541.txt" 2>&1
  local f
  for f in "$OUT"/store-*.png; do
    [ -s "$f" ] && echo "frame $(basename "$f"): $(sha256sum "$f" | cut -c1-16)" >> "$OUT/storeset541.txt" 2>&1
  done
  log "storeset541: done"
}

# storetop (main، ٢٨ ديسمبر ١٢:١٥): المصحف والأذكار على ٥٤١ بيوصلوا الشاشة وهي متزحلقة ~٢٠dp، فصف
# التابات (المواقيت/المصحف/الأذكار/الاستماع/المسبحة) بيتقص من فوق في كل مواضع السلم. المرحلة دي
# بتزحلق لآخر فوق (swipe لتحت مرتين) قبل اللقطة، وبتاخد كمان موضع +٦٠، وبتسجّل الشجرة بعد كل لقطة
# عشان نتأكد إن تاب الأذكار اتفتح فعلًا مش المصحف تاني.
storetop_phase() {
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  measured_theme dark
  measured_sheet_clean
  adb shell wm size 1080x2167 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 3
  measured_theme dark
  measured_sheet_clean
  dump
  { echo "== storetop"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
  } > "$OUT/storetop.txt" 2>&1

  swipe_up_by() {
    local d=${1:-0}
    while [ "$d" -gt 0 ]; do
      local s=$d; [ "$s" -gt 900 ] && s=900
      adb shell input swipe 540 1750 540 $((1750 - s)) 500 >/dev/null 2>&1; sleep 1
      d=$((d - s))
    done
  }
  swipe_down_by() {
    local d=${1:-0}
    while [ "$d" -gt 0 ]; do
      local s=$d; [ "$s" -gt 900 ] && s=900
      adb shell input swipe 540 800 540 $((800 + s)) 500 >/dev/null 2>&1; sleep 1
      d=$((d - s))
    done
  }
  logtree() { { echo "== $1"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/storetop.txt" 2>&1; }
  top_shot() {
    local name="$1"
    dump; logtree "$name-top0"
    clean_shot "$name-top0"
    swipe_up_by 60; sleep 1
    dump; logtree "$name-top60"
    clean_shot "$name-top60"
  }

  navtab prayer >/dev/null 2>&1 || log "storetop: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true
  tap_control "المصحف" >/dev/null 2>&1 || log "storetop: تاب المصحف مش اتلقى"
  sleep 5; clear_overlays || true
  swipe_down_by 2400; sleep 2
  top_shot "store-mushaf"

  swipe_down_by 2400; sleep 1
  tap_control "الأذكار" >/dev/null 2>&1 || log "storetop: تاب الأذكار مش اتلقى"
  sleep 4; clear_overlays || true
  swipe_down_by 2400; sleep 2
  top_shot "store-adhkar"
  log "storetop: done"
}

# storelight (main، ٢٨ ديسمبر ١٢:٢٨): أحمد عايز الطقم فاتح. نفس الأربع شاشات في الوضع الفاتح،
# بنفس قاعدة الفريم السابق: زحلقة لآخر فوق الأول، ولقطتين لكل شاشة (top0 وtop60)، والشجرة بعد كل
# لقطة عشان نعرف الشاشة اللي في الفريم. وفريم واحد للمصحف لو الصفحة اتفتحت فعلًا.
storelight_phase() {
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  measured_theme light
  measured_sheet_clean
  adb shell wm size 1080x2340 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 3
  measured_theme light
  measured_sheet_clean
  dump
  { echo "== storelight"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "uimode: $(adb shell cmd uimode night 2>/dev/null | tr -d '\r')";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
  } > "$OUT/storelight.txt" 2>&1

  swipe_up_by() {
    local d=${1:-0}
    while [ "$d" -gt 0 ]; do
      local s=$d; [ "$s" -gt 900 ] && s=900
      adb shell input swipe 540 1750 540 $((1750 - s)) 500 >/dev/null 2>&1; sleep 1
      d=$((d - s))
    done
  }
  swipe_down_by() {
    local d=${1:-0}
    while [ "$d" -gt 0 ]; do
      local s=$d; [ "$s" -gt 900 ] && s=900
      adb shell input swipe 540 800 540 $((800 + s)) 500 >/dev/null 2>&1; sleep 1
      d=$((d - s))
    done
  }
  logtree() { { echo "== $1"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/storelight.txt" 2>&1; }
  top_shot() {
    local name="$1"
    dump; logtree "$name-top0"
    clean_shot "$name-top0"
    swipe_up_by 60; sleep 1
    dump; logtree "$name-top60"
    clean_shot "$name-top60"
  }

  # ---------- ورقك ----------
  navtab paper >/dev/null 2>&1 || log "storelight: تاب ورقك مش اتفتح"
  sleep 4; clear_overlays || true
  swipe_down_by 2400; sleep 2
  top_shot "storeL-papers"

  # ---------- المواصلات ----------
  navtab transit >/dev/null 2>&1 || log "storelight: تاب مواصلات مش اتفتح"
  sleep 4; clear_overlays || true
  swipe_down_by 2400; sleep 2
  top_shot "storeL-transit"

  # ---------- الرقم القومي ----------
  navtab paper >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  tapscroll "بطاقة الرقم القومي" >/dev/null 2>&1 || log "storelight: بطاقة الرقم القومي مش اتلقت"
  sleep 4; clear_overlays || true
  swipe_down_by 2400; sleep 2
  top_shot "storeL-national-id"

  # ---------- الأذكار ----------
  navtab prayer >/dev/null 2>&1 || log "storelight: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true
  tap_control "الأذكار" >/dev/null 2>&1 || log "storelight: تاب الأذكار مش اتلقى"
  sleep 4; clear_overlays || true
  swipe_down_by 2400; sleep 2
  top_shot "storeL-adhkar"

  # ---------- فريم غامق واحد للتباين (المواصلات: أنضف شاشة، الزرار على فراغ) ----------
  measured_theme dark
  navtab transit >/dev/null 2>&1 || log "storelight: تاب مواصلات مش اتفتح (غامق)"
  sleep 4; clear_overlays || true
  swipe_down_by 2400; sleep 2
  top_shot "storeD-transit"

  measured_theme light
  navtab prayer >/dev/null 2>&1 || log "storelight: تاب صلاتك مش اتفتح (تاني)"
  sleep 4; clear_overlays || true

  # ---------- المصحف: صفحة حقيقية لو التحميل خلّى صفحة تتفتح ----------
  tap_control "المصحف" >/dev/null 2>&1 || log "storelight: تاب المصحف مش اتلقى"
  sleep 6; clear_overlays || true; dump
  tap_control "كمّل من هنا" >/dev/null 2>&1 || log "storelight: كمّل من هنا مش اتلقى"
  sleep 25; clear_overlays || true; dump; logtree "storeL-mushaf-page"
  clean_shot "storeL-mushaf-page"
  swipe_up_by 300; sleep 2; dump; logtree "storeL-mushaf-page2"
  clean_shot "storeL-mushaf-page2"
  log "storelight: done"
}

# storegaps (main، ٢٨ ديسمبر ١٢:٤٧): ورقك والأذكار في الوضع الفاتح، بس المطلوب إن الزرار العائم
# يقف في الفراغ بين الكروت مش على نص. فبنصوّر سلم مواضع تمرير (٠ لـ٨٤٠ بخطوة ١٢٠) لكل شاشة،
# وكل فريم باسم موضعه، وبعد الرن نختار بالعين من منطقة الزرار نفسها.
storegaps_phase() {
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  measured_theme light
  measured_sheet_clean
  adb shell wm size 1080x2340 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 3
  measured_theme light
  measured_sheet_clean
  dump
  { echo "== storegaps"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "uimode: $(adb shell cmd uimode night 2>/dev/null | tr -d '\r')";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
  } > "$OUT/storegaps.txt" 2>&1

  swipe_up_by() {
    local d=${1:-0}
    while [ "$d" -gt 0 ]; do
      local s=$d; [ "$s" -gt 900 ] && s=900
      adb shell input swipe 540 1750 540 $((1750 - s)) 500 >/dev/null 2>&1; sleep 1
      d=$((d - s))
    done
  }
  swipe_down_by() {
    local d=${1:-0}
    while [ "$d" -gt 0 ]; do
      local s=$d; [ "$s" -gt 900 ] && s=900
      adb shell input swipe 540 800 540 $((800 + s)) 500 >/dev/null 2>&1; sleep 1
      d=$((d - s))
    done
  }
  logtree() { { echo "== $1"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/storegaps.txt" 2>&1; }
  ladder() { # ladder <name> — ٨ مواضع
    local name="$1" off=0 i
    for i in 1 2 3 4 5 6 7 8; do
      dump; logtree "$name-off$off"
      clean_shot "$name-off$off"
      off=$((off + 120))
      swipe_up_by 120
    done
  }

  navtab paper >/dev/null 2>&1 || log "storegaps: تاب ورقك مش اتفتح"
  sleep 4; clear_overlays || true
  swipe_down_by 2400; sleep 2
  ladder "storeG-papers"

  navtab prayer >/dev/null 2>&1 || log "storegaps: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true
  tap_control "الأذكار" >/dev/null 2>&1 || log "storegaps: تاب الأذكار مش اتلقى"
  sleep 4; clear_overlays || true
  swipe_down_by 2400; sleep 2
  ladder "storeG-adhkar"
  log "storegaps: done"
}

# storepage (main، ٢٨ ديسمبر ١٢:٤٨): فريم المصحف الغامق لازم صفحة مليانة نص، مش صفحة ١ (الفاتحة)
# اللي نصها فاضي. بنفتح القارئ، وبنقلب صفحات في الاتجاه اللي بيمشي فعلًا (بنعرف الاتجاه من سطر
# «صفحة … الجزء …» في الشجرة)، وبنصوّر أول ست صفحات بأرقامها عشان نختار بالعين.
storepage_phase() {
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  measured_theme light
  measured_sheet_clean
  adb shell wm size 1080x2340 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 3
  measured_theme light
  measured_sheet_clean
  dump
  { echo "== storepage"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
  } > "$OUT/storepage.txt" 2>&1
  logtree() { { echo "== $1"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/storepage.txt" 2>&1; }
  foot() { grep -o 'صفحة[^|"]*' /tmp/ui.xml 2>/dev/null | head -1; }
  turn() { adb shell input swipe "$1" 1200 "$2" 1200 400 >/dev/null 2>&1; sleep 3; }

  navtab prayer >/dev/null 2>&1 || log "storepage: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true
  tap_control "المصحف" >/dev/null 2>&1 || log "storepage: تاب المصحف مش اتلقى"
  sleep 6; clear_overlays || true
  tap_control "كمّل من هنا" >/dev/null 2>&1 || log "storepage: كمّل من هنا مش اتلقى"
  sleep 28; clear_overlays || true
  dump; logtree "storeP-open"; clean_shot "storeP-open"
  F0=$(foot)
  turn 800 250
  dump; F1=$(foot)
  if [ "$F1" = "$F0" ]; then DIR="lr"; turn 250 800; else DIR="rl"; fi
  { echo "dir=$DIR foot0=$F0 foot1=$F1"; } >> "$OUT/storepage.txt" 2>&1
  local i
  for i in 1 2 3 4 5 6; do
    if [ "$DIR" = "rl" ]; then turn 800 250; else turn 250 800; fi
    dump; logtree "storeP-turn$i"
    clean_shot "storeP-turn$i"
  done
  log "storepage: done dir=$DIR"
}

# storefine (main، ٢٨ ديسمبر ١:٠٨): ورقك والأذكار — الهيدر ثابت والليستة بتتزحلق تحته، فأي موضع
# تمرير بيقص عنصر عند حد الهيدر إلا لو وقع في الفراغ بين كروت. سلم بخطوة ٢٤px بدل ١٢٠ عشان
# نلاقي موضع حدّه الأعلى فراغ وحدّه الأسفل فراغ، والزرار العائم مش موجود أصلًا بعد أي تمرير.
storefine_phase() {
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  measured_theme light
  measured_sheet_clean
  adb shell wm size 1080x2340 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 3
  measured_theme light
  measured_sheet_clean
  dump
  { echo "== storefine"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "uimode: $(adb shell cmd uimode night 2>/dev/null | tr -d '\r')";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
  } > "$OUT/storefine.txt" 2>&1

  swipe_up_by() {
    local d=${1:-0}
    while [ "$d" -gt 0 ]; do
      local s=$d; [ "$s" -gt 900 ] && s=900
      adb shell input swipe 540 1750 540 $((1750 - s)) 500 >/dev/null 2>&1; sleep 1
      d=$((d - s))
    done
  }
  swipe_down_by() {
    local d=${1:-0}
    while [ "$d" -gt 0 ]; do
      local s=$d; [ "$s" -gt 900 ] && s=900
      adb shell input swipe 540 800 540 $((800 + s)) 500 >/dev/null 2>&1; sleep 1
      d=$((d - s))
    done
  }
  logtree() { { echo "== $1"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/storefine.txt" 2>&1; }
  fine() { # fine <name> <start> <count>
    local name="$1" off="$2" n="$3" i
    swipe_up_by "$off"; sleep 1
    for i in $(seq 1 "$n"); do
      dump; logtree "$name-off$off"
      clean_shot "$name-off$off"
      off=$((off + 24))
      swipe_up_by 24
    done
  }

  navtab paper >/dev/null 2>&1 || log "storefine: تاب ورقك مش اتفتح"
  sleep 4; clear_overlays || true
  swipe_down_by 2400; sleep 2
  fine "storeF-papers" 576 12

  navtab prayer >/dev/null 2>&1 || log "storefine: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true
  tap_control "الأذكار" >/dev/null 2>&1 || log "storefine: تاب الأذكار مش اتلقى"
  sleep 4; clear_overlays || true
  swipe_down_by 2400; sleep 2
  fine "storeF-adhkar" 792 16
  log "storefine: done"
}

# storeadh2 (main، ٢٨ ديسمبر ١:٢٦): الأذكار. الشاشة كارت نص طويل، فأي تمرير بيقص سطر عند حد الهيدر.
# من شجرة off792: الكارت الأول بيخلص عند y=956 والتاني بيبدأ 989، والهيدر بيخلص 247. يعني تمرير
# ٧١٠-٧٤٠ بكسك بيحط الفراغ بين الكارتين على حد الهيدر. سلم ضيق حوالين النقطة دي بخطوة ١٢px.
storeadh2_phase() {
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  measured_theme light
  measured_sheet_clean
  adb shell wm size 1080x2340 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 3
  measured_theme light
  measured_sheet_clean
  dump
  { echo "== storeadh2"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "uimode: $(adb shell cmd uimode night 2>/dev/null | tr -d '\r')";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
  } > "$OUT/storeadh2.txt" 2>&1
  swipe_up_by() {
    local d=${1:-0}
    while [ "$d" -gt 0 ]; do
      local s=$d; [ "$s" -gt 900 ] && s=900
      adb shell input swipe 540 1750 540 $((1750 - s)) 500 >/dev/null 2>&1; sleep 1
      d=$((d - s))
    done
  }
  swipe_down_by() {
    local d=${1:-0}
    while [ "$d" -gt 0 ]; do
      local s=$d; [ "$s" -gt 900 ] && s=900
      adb shell input swipe 540 800 540 $((800 + s)) 500 >/dev/null 2>&1; sleep 1
      d=$((d - s))
    done
  }
  logtree() { { echo "== $1"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/storeadh2.txt" 2>&1; }
  navtab prayer >/dev/null 2>&1 || log "storeadh2: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true
  tap_control "الأذكار" >/dev/null 2>&1 || log "storeadh2: تاب الأذكار مش اتلقى"
  sleep 4; clear_overlays || true
  swipe_down_by 2400; sleep 2
  swipe_up_by 1440; sleep 2
  local off=1440 i
  for i in $(seq 1 26); do
    dump; logtree "storeH-adhkar-off$off"
    clean_shot "storeH-adhkar-off$off"
    off=$((off + 12))
    swipe_up_by 12
  done
  log "storeadh2: done"
}

# storealign (main، ٢٨ ديسمبر ١:٤٣): الحل الصح للأذكار — حلقة مقفولة. مش بنفترض إن السحب بيساوي
# بكسل تمرير: بنقرا من الشجرة أول كارت ظاهر كامل، بنحسب الفرق بين حدّه الأعلى وحد الهيدر، وبنزحلق
# بالفرق ده بالظبط، وبنعيد القياس لحد ما الفرق يبقى في حدود ±٦ بكسل. ساعتها حد الكارت واقع على حد
# الهيدر بالظبط، فمفيش سطر مقصوص من فوق.
storealign_phase() {
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  measured_theme light
  measured_sheet_clean
  adb shell wm size 1080x2340 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 3
  measured_theme light
  measured_sheet_clean
  dump
  { echo "== storealign"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "uimode: $(adb shell cmd uimode night 2>/dev/null | tr -d '\r')";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
  } > "$OUT/storealign.txt" 2>&1
  swipe_up_by() {
    local d=${1:-0}
    while [ "$d" -gt 0 ]; do
      local s=$d; [ "$s" -gt 700 ] && s=700
      adb shell input swipe 540 1750 540 $((1750 - s)) 700 >/dev/null 2>&1; sleep 1
      d=$((d - s))
    done
  }
  swipe_down_by() {
    local d=${1:-0}
    while [ "$d" -gt 0 ]; do
      local s=$d; [ "$s" -gt 700 ] && s=700
      adb shell input swipe 540 800 540 $((800 + s)) 700 >/dev/null 2>&1; sleep 1
      d=$((d - s))
    done
  }
  logtree() { { echo "== $1"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/storealign.txt" 2>&1; }
  card_delta() {
    python3 - /tmp/ui.xml <<'PYA'
import re,sys,xml.etree.ElementTree as ET
HB=252
try: root=ET.parse(sys.argv[1]).getroot()
except Exception: print(''); raise SystemExit
tops=[]
for n in root.iter('node'):
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n.get('bounds') or '')
    if not m: continue
    x1,y1,x2,y2=map(int,m.groups())
    if 180<(y2-y1)<1000 and 900<(x2-x1)<1080 and not (n.get('text') or '').strip() and y1>=0:
        tops.append(y1)
if not tops: print(''); raise SystemExit
tops.sort()
print(tops[0]-HB)
PYA
  }
  align() {
    local i d
    for i in 1 2 3 4 5 6; do
      dump
      d=$(card_delta)
      { echo "align try$i delta=$d"; } >> "$OUT/storealign.txt" 2>&1
      [ -z "$d" ] && return 1
      if [ "$d" -ge -6 ] && [ "$d" -le 6 ]; then return 0; fi
      if [ "$d" -gt 0 ]; then swipe_up_by "$d"; else swipe_down_by $((0 - d)); fi
      sleep 2
    done
    return 1
  }

  navtab prayer >/dev/null 2>&1 || log "storealign: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true
  tap_control "الأذكار" >/dev/null 2>&1 || log "storealign: تاب الأذكار مش اتلقى"
  sleep 4; clear_overlays || true
  swipe_down_by 2400; sleep 2
  swipe_up_by 900; sleep 2
  if align; then
    dump; logtree "storeA-adhkar-aligned"; clean_shot "storeA-adhkar-aligned"
    log "storealign: aligned ok"
  else
    dump; logtree "storeA-adhkar-failed"; clean_shot "storeA-adhkar-failed"
    log "storealign: align failed"
  fi
  # محاولة تانية بعد ٤٠٠ بكسل زيادة، لو الأولى طلعت على كارت طويل
  swipe_up_by 400; sleep 2
  if align; then
    dump; logtree "storeA-adhkar-aligned2"; clean_shot "storeA-adhkar-aligned2"
    log "storealign: aligned2 ok"
  fi
  log "storealign: done"
}

# storealign2 (main، ٢٨ ديسمبر ١:٥٧): المحاولة الأولى وصلت لفرق ٢٧ بكسل وما قدرتش تقلّه — سحب ٢٧px
# في ٧٠٠ms بيتبلع كـfling. هنا السحب التصحيحي بطيء (٣٠٠٠ms) وبيتحرك ١:١ مع الصباع، والهدف بقى
# إن حد الكارت الأعلى يقع على حد الهيدر أو أعلى منه بشوية (‎-10..0‎) عشان مفيش ذيل كارت قبله يبان.
storealign2_phase() {
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  measured_theme light
  measured_sheet_clean
  adb shell wm size 1080x2340 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 3
  measured_theme light
  measured_sheet_clean
  dump
  { echo "== storealign2"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "uimode: $(adb shell cmd uimode night 2>/dev/null | tr -d '\r')";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
  } > "$OUT/storealign2.txt" 2>&1
  logtree() { { echo "== $1"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/storealign2.txt" 2>&1; }
  big() { # big <px> — تمرير سريع للتوصيل
    local d=$1
    while [ "$d" -gt 0 ]; do
      local s=$d; [ "$s" -gt 700 ] && s=700
      adb shell input swipe 540 1750 540 $((1750 - s)) 400 >/dev/null 2>&1; sleep 1
      d=$((d - s))
    done
  }
  slow() { # slow <px> — سحب بطيء ١:١ (موجب = لفوق)
    local d=$1
    if [ "$d" -gt 0 ]; then
      adb shell input swipe 540 1400 540 $((1400 - d)) 3000 >/dev/null 2>&1
    else
      adb shell input swipe 540 1000 540 $((1000 - d)) 3000 >/dev/null 2>&1
    fi
    sleep 2
  }
  card_delta() {
    python3 - /tmp/ui.xml <<'PYB'
import re,sys,xml.etree.ElementTree as ET
HB=252
try: root=ET.parse(sys.argv[1]).getroot()
except Exception: print(''); raise SystemExit
tops=[]
for n in root.iter('node'):
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n.get('bounds') or '')
    if not m: continue
    x1,y1,x2,y2=map(int,m.groups())
    if 180<(y2-y1)<1000 and 900<(x2-x1)<1080 and not (n.get('text') or '').strip() and y1>=0:
        tops.append(y1)
if not tops: print(''); raise SystemExit
tops.sort(); print(tops[0]-HB)
PYB
  }
  align2() {
    local i d prev=""
    for i in 1 2 3 4 5 6 7 8; do
      dump
      d=$(card_delta)
      { echo "align2 try$i delta=$d prev=$prev"; } >> "$OUT/storealign2.txt" 2>&1
      [ -z "$d" ] && return 1
      if [ "$d" -le 0 ] && [ "$d" -ge -10 ]; then return 0; fi
      local step=$d
      [ "$d" = "$prev" ] && step=$((d * 2))
      [ "$step" -gt 320 ] && step=320
      [ "$step" -lt -320 ] && step=-320
      slow "$step"
      prev=$d
    done
    return 1
  }

  navtab prayer >/dev/null 2>&1 || log "storealign2: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true
  tap_control "الأذكار" >/dev/null 2>&1 || log "storealign2: تاب الأذكار مش اتلقى"
  sleep 4; clear_overlays || true
  adb shell input swipe 540 500 540 2000 300 >/dev/null 2>&1; sleep 2
  big 1100; sleep 2
  if align2; then
    dump; logtree "storeB-adhkar-aligned"; clean_shot "storeB-adhkar-aligned"
    log "storealign2: aligned ok"
  else
    dump; logtree "storeB-adhkar-failed"; clean_shot "storeB-adhkar-failed"
    log "storealign2: align failed"
  fi
  log "storealign2: done"
}

# first_run_off (harness، ٢٨ ديسمبر ١١:٤٠): شيت الترحيب بيقف قصاد أي مرحلة على تثبيت جديد
# (uxa547 وuxb547 وقعوا فيه: التاب مش بيتفتح والشيت لسه مفتوح). بنقفله مرة واحدة في أول المرحلة.
first_run_off() {
  local i
  for i in 1 2 3; do
    dump
    grep -qF "تخطّي" /tmp/ui.xml 2>/dev/null || return 0
    tap "تخطّي" >/dev/null 2>&1 || true
    sleep 4
  done
  dump; grep -qF "تخطّي" /tmp/ui.xml 2>/dev/null && { log "first_run_off: شيت الترحيب لسه مفتوح"; return 1; }
  return 0
}

# fresh547b (main، ٢٨ ديسمبر ١١:٤٠): بيتك على حساب جديد — بنمسح، بنتخطّى، وبنلفّل الهوم
# خطوة خطوة مع شجرة كل خطوة، عشان «بيتك» والشرايط والكروت الأربعة يبانوا بالدليل.
fresh547b_phase() {
  set_lang light ar
  local notes="$OUT/fresh547b.txt"; : > "$notes"
  note() { { echo "== $1"; texts; } >> "$notes" 2>&1; }
  install_release_apk
  measured_theme light
  adb shell wm size 1080x2340 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 2
  { echo "== fresh547b"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)"; } > "$notes" 2>&1
  adb shell am force-stop "$PKG" >/dev/null 2>&1
  adb shell pm clear "$PKG" >/dev/null 2>&1
  adb shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$PKG/.MainActivity" >/dev/null 2>&1
  sleep 8
  first_run_off || true
  sleep 3; dump; raw_shot "fresh2-01-home"; note "home"
  local i
  for i in 1 2 3 4; do
    adb shell input swipe 540 1750 540 850 400 >/dev/null 2>&1; sleep 3
    dump; raw_shot "fresh2-0$((i+1))-home-scroll$i"; note "home-scroll$i"
  done
  log "fresh547b: home scrolled — $(texts | cut -c1-500)"
  tap "بيتك" >/dev/null 2>&1 || log "fresh547b: مدخل «بيتك» مش في الشجرة"
  sleep 5; dump; raw_shot "fresh2-06-baytak"; note "baytak"
  log "fresh547b: baytak — $(texts | cut -c1-600)"
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 3
  navtab prayer >/dev/null 2>&1 || log "fresh547b: تاب صلاتك مش اتفتح"
  sleep 5; dump
  tap "فهمت" >/dev/null 2>&1 || true; sleep 3
  dump; raw_shot "fresh2-07-prayer"; note "prayer"
  log "fresh547b: prayer — $(texts | cut -c1-500)"
  log "fresh547b: done"
}

# perm547 (main، ٢٨ ديسمبر ١١:٤٠): مسار الأذونات كامل — خطوة ١، حوارات النظام، خطوة ٢، والنهاية.
perm547_phase() {
  set_lang light ar
  local notes="$OUT/perm547.txt"; : > "$notes"
  note() { { echo "== $1"; texts; } >> "$notes" 2>&1; }
  install_release_apk
  measured_theme light
  adb shell wm size 1080x2340 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 2
  { echo "== perm547"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)"; } > "$notes" 2>&1
  adb shell am force-stop "$PKG" >/dev/null 2>&1
  adb shell pm clear "$PKG" >/dev/null 2>&1
  adb shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$PKG/.MainActivity" >/dev/null 2>&1
  sleep 8
  dump; raw_shot "perm-01-welcome"; note "welcome"
  tap "ظبط الأذونات" >/dev/null 2>&1 || log "perm547: «ظبط الأذونات» مش في الشجرة"
  sleep 5; dump; raw_shot "perm-02-step1"; note "step1"
  tap "اسمح بالموقع" >/dev/null 2>&1 || log "perm547: «اسمح بالموقع» مش في الشجرة"
  sleep 4; dump; raw_shot "perm-03-location-dialog"; note "location-dialog"
  log "perm547: location dialog — $(texts | cut -c1-400)"
  tap "WHILE USING THE APP" "أثناء استخدام التطبيق" "السماح" "Allow" >/dev/null 2>&1 || log "perm547: زرار السماح مش في الشجرة"
  sleep 4; dump; raw_shot "perm-04-after-location"; note "after-location"
  tap "التالي" >/dev/null 2>&1 || log "perm547: «التالي» مش في الشجرة"
  sleep 4; dump; raw_shot "perm-05-step2"; note "step2"
  log "perm547: step2 — $(texts | cut -c1-500)"
  tap "اسمح بالإشعارات" >/dev/null 2>&1 || log "perm547: «اسمح بالإشعارات» مش في الشجرة"
  sleep 4; dump; raw_shot "perm-06-notif-dialog"; note "notif-dialog"
  log "perm547: notif dialog — $(texts | cut -c1-400)"
  tap "Allow" "السماح" >/dev/null 2>&1 || true
  sleep 4; dump; raw_shot "perm-07-after-notif"; note "after-notif"
  tap "التالي" "تم" "خلاص" >/dev/null 2>&1 || true
  sleep 4; dump; raw_shot "perm-08-end"; note "end"
  log "perm547: end — $(texts | cut -c1-500)"
  log "perm547: done"
}

# uxa547 (main، ٢٨ ديسمبر ١١:٢٥): بنود الأفاتار والبرو والتصدير على ٥٤٧ — الفريمات هي الدليل.
# مفيش حكم من الكود: كل بند بيتصوّر، ولو مش ظاهر في الفريم بيتقال مش ظاهر.
uxa547_phase() {
  set_lang light ar
  local notes="$OUT/uxa547.txt"
  : > "$notes"
  note() { { echo "== $1"; texts; } >> "$notes" 2>&1; }
  install_release_apk
  measured_theme light
  adb shell wm size 1080x2340 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 2
  { echo "== uxa547"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)"; } > "$notes" 2>&1
  restart_home
  first_run_off || true
  navtab account >/dev/null 2>&1 || log "uxa547: تاب حسابي مش اتفتح"
  sleep 5; dump; raw_shot "ux-01-account"; note "account"
  log "uxa547: account — $(texts | cut -c1-400)"

  tap "الملف الشخصي" "تعديل الملف الشخصي" "تعديل البروفايل" >/dev/null 2>&1 || log "uxa547: «الملف الشخصي» مش في الشجرة"
  sleep 5; dump; raw_shot "ux-02-profile-top"; note "profile-top"
  sleep 2; dump; raw_shot "ux-03-profile-again"; note "profile-again"
  log "uxa547: profile — $(texts | cut -c1-500)"

  adb shell input swipe 540 1800 540 700 400 >/dev/null 2>&1; sleep 3
  dump; raw_shot "ux-04-profile-scroll1"; note "profile-scroll1"
  adb shell input swipe 540 1800 540 700 400 >/dev/null 2>&1; sleep 3
  dump; raw_shot "ux-05-profile-scroll2"; note "profile-scroll2"
  adb shell input swipe 540 1800 540 700 400 >/dev/null 2>&1; sleep 3
  dump; raw_shot "ux-06-profile-bottom"; note "profile-bottom"
  log "uxa547: profile bottom — $(texts | cut -c1-500)"

  tap "تصدير" "تصدير بيانات الأسرة" "تصدير البيانات" >/dev/null 2>&1 || log "uxa547: زرار التصدير مش في الشجرة"
  sleep 4; dump; raw_shot "ux-07-export-tap"; note "export-tap"
  log "uxa547: export tap — $(texts | cut -c1-400)"
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 3
  dump; raw_shot "ux-08-after-export-back"; note "after-export-back"
  log "uxa547: done"
}

# uxb547 (main، ٢٨ ديسمبر ١١:٢٥): «جهّز ورقك» والأسعار كأوبشنز — من تاب ورقك لشاشة الخدمة.
uxb547_phase() {
  set_lang light ar
  local notes="$OUT/uxb547.txt"
  : > "$notes"
  note() { { echo "== $1"; texts; } >> "$notes" 2>&1; }
  install_release_apk
  measured_theme light
  adb shell wm size 1080x2340 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 2
  { echo "== uxb547"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)"; } > "$notes" 2>&1
  restart_home
  first_run_off || true
  navtab paper >/dev/null 2>&1 || log "uxb547: تاب ورقك مش اتفتح"
  local _i
  for _i in 1 2 3; do dump; grep -qF "فهمت" /tmp/ui.xml 2>/dev/null && { tap "فهمت" >/dev/null 2>&1 || true; sleep 3; } || break; done
  sleep 3; dump; raw_shot "ux-10-papers"; note "papers"
  log "uxb547: papers — $(texts | cut -c1-500)"

  tap "بطاقة الرقم القومي" >/dev/null 2>&1 || log "uxb547: «بطاقة الرقم القومي» مش في الشجرة"
  sleep 5; dump; raw_shot "ux-11-service-top"; note "service-top"
  log "uxb547: service — $(texts | cut -c1-600)"
  adb shell input swipe 540 1800 540 900 400 >/dev/null 2>&1; sleep 3
  dump; raw_shot "ux-12-service-scroll1"; note "service-scroll1"
  adb shell input swipe 540 1800 540 900 400 >/dev/null 2>&1; sleep 3
  dump; raw_shot "ux-13-service-scroll2"; note "service-scroll2"
  log "uxb547: service scrolled — $(texts | cut -c1-600)"

  tap "بطاقة لأول مرة" "تجديد بطاقة" "بطاقة تالفة" >/dev/null 2>&1 || log "uxb547: مفيش شيب حالة في الشجرة"
  sleep 4; dump; raw_shot "ux-14-state-picked"; note "state-picked"
  log "uxb547: state picked — $(texts | cut -c1-600)"
  adb shell input swipe 540 1800 540 900 400 >/dev/null 2>&1; sleep 3
  dump; raw_shot "ux-15-state-steps"; note "state-steps"
  log "uxb547: state steps — $(texts | cut -c1-600)"
  navtab prayer >/dev/null 2>&1 || log "uxb547: تاب صلاتك مش اتفتح"
  for _i in 1 2 3; do dump; grep -qF "فهمت" /tmp/ui.xml 2>/dev/null && { tap "فهمت" >/dev/null 2>&1 || true; sleep 3; } || break; done
  sleep 4; dump; raw_shot "ux-16-prayer-fresh"; note "prayer-fresh"
  log "uxb547: prayer — $(texts | cut -c1-500)"
  navtab home >/dev/null 2>&1 || log "uxb547: تاب الرئيسية مش اتفتح"
  sleep 3; dump
  tap "رفيق" >/dev/null 2>&1 || log "uxb547: «رفيق» مش في الشجرة"
  sleep 5; dump; raw_shot "ux-17-rifq"; note "rifq"
  log "uxb547: rifq — $(texts | cut -c1-700)"
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 3
  dump
  tap "الخزنة" >/dev/null 2>&1 || log "uxb547: «الخزنة» مش في الشجرة"
  sleep 4; dump; raw_shot "ux-18-vault"; note "vault"
  log "uxb547: vault — $(texts | cut -c1-500)"
  log "uxb547: done"
}

# fresh547 (main، ٢٨ ديسمبر ١١:٢٠): أول تشغيل على حساب جديد فعليًا — مسح كامل للبيانات، من غير أي
# حقن تفضيلات ومن غير ما نكتب علم الأذونات. الهدف: الترحيب، الأذونات وإمتى، «تخطّي» وبعده إيه،
# بيتك فاضي على حساب جديد، وصلاتك بتعرف مكانه من أول لحظة ولا لأ.
fresh547_phase() {
  # (harness، ٢٨ ديسمبر ١٢:٠٠) الاسم ده هو المسجّل في screens.yml، فبقى بينادي النصّين الجداد:
  # بيتك على حساب جديد، وبعدها مسار الأذونات كامل.
  fresh547b_phase
  perm547_phase
}

# first_run_off (harness، ٢٨ ديسمبر ١١:٤٠): شيت الترحيب بيقف قصاد أي مرحلة على تثبيت جديد
# (uxa547 وuxb547 وقعوا فيه: التاب مش بيتفتح والشيت لسه مفتوح). بنقفله مرة واحدة في أول المرحلة.
first_run_off() {
  local i
  for i in 1 2 3; do
    dump
    grep -qF "تخطّي" /tmp/ui.xml 2>/dev/null || return 0
    tap "تخطّي" >/dev/null 2>&1 || true
    sleep 4
  done
  dump; grep -qF "تخطّي" /tmp/ui.xml 2>/dev/null && { log "first_run_off: شيت الترحيب لسه مفتوح"; return 1; }
  return 0
}

# fresh547b (main، ٢٨ ديسمبر ١١:٤٠): بيتك على حساب جديد — بنمسح، بنتخطّى، وبنلفّل الهوم
# خطوة خطوة مع شجرة كل خطوة، عشان «بيتك» والشرايط والكروت الأربعة يبانوا بالدليل.
fresh547b_phase() {
  set_lang light ar
  local notes="$OUT/fresh547b.txt"; : > "$notes"
  note() { { echo "== $1"; texts; } >> "$notes" 2>&1; }
  install_release_apk
  measured_theme light
  adb shell wm size 1080x2340 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 2
  { echo "== fresh547b"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)"; } > "$notes" 2>&1
  adb shell am force-stop "$PKG" >/dev/null 2>&1
  adb shell pm clear "$PKG" >/dev/null 2>&1
  adb shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$PKG/.MainActivity" >/dev/null 2>&1
  sleep 8
  first_run_off || true
  sleep 3; dump; raw_shot "fresh2-01-home"; note "home"
  local i
  for i in 1 2 3 4; do
    adb shell input swipe 540 1750 540 850 400 >/dev/null 2>&1; sleep 3
    dump; raw_shot "fresh2-0$((i+1))-home-scroll$i"; note "home-scroll$i"
  done
  log "fresh547b: home scrolled — $(texts | cut -c1-500)"
  tap "بيتك" >/dev/null 2>&1 || log "fresh547b: مدخل «بيتك» مش في الشجرة"
  sleep 5; dump; raw_shot "fresh2-06-baytak"; note "baytak"
  log "fresh547b: baytak — $(texts | cut -c1-600)"
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 3
  navtab prayer >/dev/null 2>&1 || log "fresh547b: تاب صلاتك مش اتفتح"
  sleep 5; dump
  tap "فهمت" >/dev/null 2>&1 || true; sleep 3
  dump; raw_shot "fresh2-07-prayer"; note "prayer"
  log "fresh547b: prayer — $(texts | cut -c1-500)"
  log "fresh547b: done"
}

# perm547 (main، ٢٨ ديسمبر ١١:٤٠): مسار الأذونات كامل — خطوة ١، حوارات النظام، خطوة ٢، والنهاية.
perm547_phase() {
  set_lang light ar
  local notes="$OUT/perm547.txt"; : > "$notes"
  note() { { echo "== $1"; texts; } >> "$notes" 2>&1; }
  install_release_apk
  measured_theme light
  adb shell wm size 1080x2340 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 2
  { echo "== perm547"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)"; } > "$notes" 2>&1
  adb shell am force-stop "$PKG" >/dev/null 2>&1
  adb shell pm clear "$PKG" >/dev/null 2>&1
  adb shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$PKG/.MainActivity" >/dev/null 2>&1
  sleep 8
  dump; raw_shot "perm-01-welcome"; note "welcome"
  tap "ظبط الأذونات" >/dev/null 2>&1 || log "perm547: «ظبط الأذونات» مش في الشجرة"
  sleep 5; dump; raw_shot "perm-02-step1"; note "step1"
  tap "اسمح بالموقع" >/dev/null 2>&1 || log "perm547: «اسمح بالموقع» مش في الشجرة"
  sleep 4; dump; raw_shot "perm-03-location-dialog"; note "location-dialog"
  log "perm547: location dialog — $(texts | cut -c1-400)"
  tap "أثناء استخدام التطبيق" "السماح" "While using the app" "Allow" >/dev/null 2>&1 || log "perm547: زرار السماح مش في الشجرة"
  sleep 4; dump; raw_shot "perm-04-after-location"; note "after-location"
  tap "التالي" >/dev/null 2>&1 || log "perm547: «التالي» مش في الشجرة"
  sleep 4; dump; raw_shot "perm-05-step2"; note "step2"
  log "perm547: step2 — $(texts | cut -c1-500)"
  tap "اسمح بالإشعارات" >/dev/null 2>&1 || log "perm547: «اسمح بالإشعارات» مش في الشجرة"
  sleep 4; dump; raw_shot "perm-06-notif-dialog"; note "notif-dialog"
  log "perm547: notif dialog — $(texts | cut -c1-400)"
  tap "السماح" "Allow" >/dev/null 2>&1 || true
  sleep 4; dump; raw_shot "perm-07-after-notif"; note "after-notif"
  tap "التالي" "تم" "خلاص" >/dev/null 2>&1 || true
  sleep 4; dump; raw_shot "perm-08-end"; note "end"
  log "perm547: end — $(texts | cut -c1-500)"
  log "perm547: done"
}

# uxa547 (main، ٢٨ ديسمبر ١١:٢٥): بنود الأفاتار والبرو والتصدير على ٥٤٧ — الفريمات هي الدليل.
# مفيش حكم من الكود: كل بند بيتصوّر، ولو مش ظاهر في الفريم بيتقال مش ظاهر.
uxa547_phase() {
  set_lang light ar
  local notes="$OUT/uxa547.txt"
  : > "$notes"
  note() { { echo "== $1"; texts; } >> "$notes" 2>&1; }
  install_release_apk
  measured_theme light
  adb shell wm size 1080x2340 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 2
  { echo "== uxa547"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)"; } > "$notes" 2>&1
  restart_home
  first_run_off || true
  navtab account >/dev/null 2>&1 || log "uxa547: تاب حسابي مش اتفتح"
  sleep 5; dump; raw_shot "ux-01-account"; note "account"
  log "uxa547: account — $(texts | cut -c1-400)"

  tap "الملف الشخصي" "تعديل الملف الشخصي" "تعديل البروفايل" >/dev/null 2>&1 || log "uxa547: «الملف الشخصي» مش في الشجرة"
  sleep 5; dump; raw_shot "ux-02-profile-top"; note "profile-top"
  sleep 2; dump; raw_shot "ux-03-profile-again"; note "profile-again"
  log "uxa547: profile — $(texts | cut -c1-500)"

  adb shell input swipe 540 1800 540 700 400 >/dev/null 2>&1; sleep 3
  dump; raw_shot "ux-04-profile-scroll1"; note "profile-scroll1"
  adb shell input swipe 540 1800 540 700 400 >/dev/null 2>&1; sleep 3
  dump; raw_shot "ux-05-profile-scroll2"; note "profile-scroll2"
  adb shell input swipe 540 1800 540 700 400 >/dev/null 2>&1; sleep 3
  dump; raw_shot "ux-06-profile-bottom"; note "profile-bottom"
  log "uxa547: profile bottom — $(texts | cut -c1-500)"

  tap "تصدير" "تصدير بيانات الأسرة" "تصدير البيانات" >/dev/null 2>&1 || log "uxa547: زرار التصدير مش في الشجرة"
  sleep 4; dump; raw_shot "ux-07-export-tap"; note "export-tap"
  log "uxa547: export tap — $(texts | cut -c1-400)"
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 3
  dump; raw_shot "ux-08-after-export-back"; note "after-export-back"
  log "uxa547: done"
}

# uxb547 (main، ٢٨ ديسمبر ١١:٢٥): «جهّز ورقك» والأسعار كأوبشنز — من تاب ورقك لشاشة الخدمة.
uxb547_phase() {
  set_lang light ar
  local notes="$OUT/uxb547.txt"
  : > "$notes"
  note() { { echo "== $1"; texts; } >> "$notes" 2>&1; }
  install_release_apk
  measured_theme light
  adb shell wm size 1080x2340 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 2
  { echo "== uxb547"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)"; } > "$notes" 2>&1
  restart_home
  first_run_off || true
  navtab paper >/dev/null 2>&1 || log "uxb547: تاب ورقك مش اتفتح"
  sleep 5; dump; raw_shot "ux-10-papers"; note "papers"
  log "uxb547: papers — $(texts | cut -c1-500)"

  tap "بطاقة الرقم القومي" >/dev/null 2>&1 || log "uxb547: «بطاقة الرقم القومي» مش في الشجرة"
  sleep 5; dump; raw_shot "ux-11-service-top"; note "service-top"
  log "uxb547: service — $(texts | cut -c1-600)"
  adb shell input swipe 540 1800 540 900 400 >/dev/null 2>&1; sleep 3
  dump; raw_shot "ux-12-service-scroll1"; note "service-scroll1"
  adb shell input swipe 540 1800 540 900 400 >/dev/null 2>&1; sleep 3
  dump; raw_shot "ux-13-service-scroll2"; note "service-scroll2"
  log "uxb547: service scrolled — $(texts | cut -c1-600)"

  tap "بطاقة لأول مرة" "تجديد بطاقة" "بطاقة تالفة" >/dev/null 2>&1 || log "uxb547: مفيش شيب حالة في الشجرة"
  sleep 4; dump; raw_shot "ux-14-state-picked"; note "state-picked"
  log "uxb547: state picked — $(texts | cut -c1-600)"
  adb shell input swipe 540 1800 540 900 400 >/dev/null 2>&1; sleep 3
  dump; raw_shot "ux-15-state-steps"; note "state-steps"
  log "uxb547: state steps — $(texts | cut -c1-600)"
  log "uxb547: done"
}

# fresh547 (main، ٢٨ ديسمبر ١١:٢٠): أول تشغيل على حساب جديد فعليًا — مسح كامل للبيانات، من غير أي
# حقن تفضيلات ومن غير ما نكتب علم الأذونات. الهدف: الترحيب، الأذونات وإمتى، «تخطّي» وبعده إيه،
# بيتك فاضي على حساب جديد، وصلاتك بتعرف مكانه من أول لحظة ولا لأ.
# storealign4 (main، ٢٨ ديسمبر ٤:٤٠): على ٥٤٧ الحلقة المقفولة وصلت ٢٧px ووقفت زي ٥٤١، والمرحلة مش بتصوّر
# غير لما تدخل التولّرانص، فمفيش فريم أشوفه. هنا بنصوّر عند أي عمق مهما كان الفرق، وبنطبع اللي واقف في
# الشريط اللي تحت الهيدر (٢٠٠..٣٣٠) بأبعاده، عشان الحكم يبقى على الصورة مش على رقم.
storealign4_phase() {
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  measured_theme light
  measured_sheet_clean
  adb shell wm size 1080x2340 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 3
  measured_theme light
  measured_sheet_clean
  dump
  { echo "== storealign4"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "uimode: $(adb shell cmd uimode night 2>/dev/null | tr -d '\r')";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
  } > "$OUT/storealign4.txt" 2>&1
  logtree() { { echo "== $1"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/storealign4.txt" 2>&1; }
  band() {
    python3 - /tmp/ui.xml >> "$OUT/storealign4.txt" 2>&1 <<'PYB'
import re,sys,xml.etree.ElementTree as ET
try: root=ET.parse(sys.argv[1]).getroot()
except Exception: raise SystemExit
for n in root.iter('node'):
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n.get('bounds') or '')
    if not m: continue
    x1,y1,x2,y2=map(int,m.groups())
    if y2>200 and y1<330:
        print('band', (n.get('class') or '').split('.')[-1], n.get('bounds'), repr((n.get('text') or '')[:30]), 'clk='+str(n.get('clickable')), 'id='+(n.get('resource-id') or '').split('/')[-1][:24])
PYB
  }
  big() {
    local d=$1
    while [ "$d" -gt 0 ]; do
      local s=$d; [ "$s" -gt 700 ] && s=700
      adb shell input swipe 540 1750 540 $((1750 - s)) 400 >/dev/null 2>&1; sleep 1
      d=$((d - s))
    done
  }
  slow() {
    local d=$1
    if [ "$d" -gt 0 ]; then
      adb shell input swipe 540 1400 540 $((1400 - d)) 3000 >/dev/null 2>&1
    else
      adb shell input swipe 540 1000 540 $((1000 - d)) 3000 >/dev/null 2>&1
    fi
    sleep 2
  }
  card_delta() {
    python3 - /tmp/ui.xml <<'PYC'
import re,sys,xml.etree.ElementTree as ET
HB=252
try: root=ET.parse(sys.argv[1]).getroot()
except Exception: print(''); raise SystemExit
tops=[]
for n in root.iter('node'):
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n.get('bounds') or '')
    if not m: continue
    x1,y1,x2,y2=map(int,m.groups())
    if 180<(y2-y1)<1000 and 900<(x2-x1)<1080 and not (n.get('text') or '').strip() and y1>=0:
        tops.append(y1)
if not tops: print(''); raise SystemExit
tops.sort(); print(tops[0]-HB)
PYC
  }
  align() {
    local i d prev=""
    for i in 1 2 3 4 5 6 7 8; do
      dump
      d=$(card_delta)
      { echo "align try$i delta=$d prev=$prev"; } >> "$OUT/storealign4.txt" 2>&1
      [ -z "$d" ] && return 1
      if [ "$d" -le 40 ] && [ "$d" -ge -10 ]; then return 0; fi
      local step=$d
      [ "$d" = "$prev" ] && step=$((d * 2))
      [ "$step" -gt 320 ] && step=320
      [ "$step" -lt -320 ] && step=-320
      slow "$step"
      prev=$d
    done
    return 1
  }
  reset_list() { adb shell input swipe 540 400 540 2100 200 >/dev/null 2>&1; sleep 2; adb shell input swipe 540 400 540 2100 200 >/dev/null 2>&1; sleep 2; }

  navtab prayer >/dev/null 2>&1 || log "storealign4: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true
  tap_control "الأذكار" >/dev/null 2>&1 || log "storealign4: تاب الأذكار مش اتلقى"
  sleep 4; clear_overlays || true
  local depth d
  for depth in 400 700 1000; do
    reset_list
    big "$depth"; sleep 2
    { echo "--- depth=$depth"; } >> "$OUT/storealign4.txt" 2>&1
    align || true
    dump
    d=$(card_delta)
    { echo "capture depth=$depth delta=$d"; } >> "$OUT/storealign4.txt" 2>&1
    band
    logtree "storeC-adhkar2-d$depth"
    clean_shot "storeC-adhkar2-d$depth"
    log "storealign4: captured depth=$depth delta=$d"
  done
  log "storealign4: done"
}

# storealign3 (main، ٢٨ ديسمبر ٢:١٥): الحلقة المقفولة اشتغلت صح بس على آخر الليستة، وهناك الليستة
# مبتتحركش خلاص فبقى فيه ذيل ٢٧ بكسل من الكارت اللي قبلها تحت الهيدر ومش بيتشال بالتمرير. هنا بنجرب
# ثلاث نقط بداية (٤٠٠/٧٠٠/١٠٠٠) — في النص الليستة لسه بتتحرك، فالحلقة تقدر توصل لحد الكارت على حد
# الهيدر بالظبط (‎-10..0‎) ومفيش ذيل يبان.
storealign3_phase() {
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  measured_theme light
  measured_sheet_clean
  adb shell wm size 1080x2340 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 3
  measured_theme light
  measured_sheet_clean
  dump
  { echo "== storealign3"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "uimode: $(adb shell cmd uimode night 2>/dev/null | tr -d '\r')";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
  } > "$OUT/storealign3.txt" 2>&1
  logtree() { { echo "== $1"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/storealign3.txt" 2>&1; }
  big() {
    local d=$1
    while [ "$d" -gt 0 ]; do
      local s=$d; [ "$s" -gt 700 ] && s=700
      adb shell input swipe 540 1750 540 $((1750 - s)) 400 >/dev/null 2>&1; sleep 1
      d=$((d - s))
    done
  }
  slow() {
    local d=$1
    if [ "$d" -gt 0 ]; then
      adb shell input swipe 540 1400 540 $((1400 - d)) 3000 >/dev/null 2>&1
    else
      adb shell input swipe 540 1000 540 $((1000 - d)) 3000 >/dev/null 2>&1
    fi
    sleep 2
  }
  card_delta() {
    python3 - /tmp/ui.xml <<'PYC'
import re,sys,xml.etree.ElementTree as ET
HB=252
try: root=ET.parse(sys.argv[1]).getroot()
except Exception: print(''); raise SystemExit
tops=[]
for n in root.iter('node'):
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',n.get('bounds') or '')
    if not m: continue
    x1,y1,x2,y2=map(int,m.groups())
    if 180<(y2-y1)<1000 and 900<(x2-x1)<1080 and not (n.get('text') or '').strip() and y1>=0:
        tops.append(y1)
if not tops: print(''); raise SystemExit
tops.sort(); print(tops[0]-HB)
PYC
  }
  align() {
    local i d prev=""
    for i in 1 2 3 4 5 6 7 8; do
      dump
      d=$(card_delta)
      { echo "align try$i delta=$d prev=$prev"; } >> "$OUT/storealign3.txt" 2>&1
      [ -z "$d" ] && return 1
      if [ "$d" -le 0 ] && [ "$d" -ge -10 ]; then return 0; fi
      local step=$d
      [ "$d" = "$prev" ] && step=$((d * 2))
      [ "$step" -gt 320 ] && step=320
      [ "$step" -lt -320 ] && step=-320
      slow "$step"
      prev=$d
    done
    return 1
  }
  reset_list() { adb shell input swipe 540 400 540 2100 200 >/dev/null 2>&1; sleep 2; adb shell input swipe 540 400 540 2100 200 >/dev/null 2>&1; sleep 2; }

  navtab prayer >/dev/null 2>&1 || log "storealign3: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true
  tap_control "الأذكار" >/dev/null 2>&1 || log "storealign3: تاب الأذكار مش اتلقى"
  sleep 4; clear_overlays || true
  local depth
  for depth in 400 700 1000; do
    reset_list
    big "$depth"; sleep 2
    { echo "--- depth=$depth"; } >> "$OUT/storealign3.txt" 2>&1
    if align; then
      dump; logtree "storeC-adhkar-d$depth"; clean_shot "storeC-adhkar-d$depth"
      log "storealign3: aligned at depth=$depth"
      break
    else
      log "storealign3: depth=$depth failed"
    fi
  done
  log "storealign3: done"
}

storeFinal_phase() {
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  # (main، ٨:٣٨) الكريش على ٥٣٩: IllegalStateException من intrinsic measurement على SubcomposeLayout،
  # وبيحصل لما المقاس بيتغير والتطبيق شغال (resize). فبنقفل شيت الترحيب على المقاس الافتراضي،
  # وبعدين بنغيّر المقاس وبنعمل launch جديد — إقلاع جديد على نفس المقاس عاش في crashprobe2.
  # لازم التطبيق يكون شغال على المقاس الافتراضي الأول عشان شيت الترحيب يتقفل هناك — إغلاق الشيت
  # على 1080x2167@440 هو اللي بيرمي IllegalStateException (intrinsic measurement) وبيموت العملية.
  measured_theme dark
  measured_sheet_clean
  adb shell wm size 1080x2167 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 3
  measured_theme dark
  measured_sheet_clean
  dump
  { echo "-- قبل navtab paper: pidof=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')";
    echo "== الشجرة قبل paper"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|' | cut -c1-300; } >> "$OUT/storeFinal.txt" 2>&1
  # (main، ٧:٥٤) بدل اللوب القديم: «ظبط الأذونات» بيفتح شاشة أذونات النظام والتطبيق بيغيب،
  # وnavtab بعدها بيلاقي pidof فاضي. measured_sheet_clean هو اللي اشتغل في w539 على نفس الهيد.
  measured_sheet_clean
  { echo "== storeFinal"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
    echo "insets-2167:"; adb shell dumpsys window 2>/dev/null | tr -d '\r' | grep -E 'InsetsSource id=.*type=(statusBars|navigationBars)' | head -2;
  } > "$OUT/storeFinal.txt" 2>&1

  # سحب لبرّه بمسافة معيّنة: موجب = المحتوى يطلع (اللي تحت يبان)، سالب = المحتوى ينزل.
  swipe_up_by() {
    local d=${1:-0}
    while [ "$d" -gt 0 ]; do
      local s=$d; [ "$s" -gt 900 ] && s=900
      adb shell input swipe 540 1750 540 $((1750 - s)) 500 >/dev/null 2>&1; sleep 1
      d=$((d - s))
    done
  }
  swipe_down_by() {
    local d=${1:-0}
    while [ "$d" -gt 0 ]; do
      local s=$d; [ "$s" -gt 900 ] && s=900
      adb shell input swipe 540 800 540 $((800 + s)) 500 >/dev/null 2>&1; sleep 1
      d=$((d - s))
    done
  }
  # align_card_top: أقرب حدّ كارت (صندوق بعرض الشاشة) يتحط عند 116 بالظبط.
  align_card_top() {
    local top=116 i=0 d
    for i in 1 2 3; do
      dump
      d=$(python3 - /tmp/ui.xml "$top" <<'PYCARD'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); top = int(sys.argv[2])
W = 1080
def boxes(clickable_only):
    out = []
    for n in root.iter('node'):
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
        if not m: continue
        x1, y1, x2, y2 = map(int, m.groups())
        if x2 - x1 < W - 140: continue
        h = y2 - y1
        if h < 220 or h > 2400: continue
        if clickable_only and n.get('clickable') != 'true' and n.get('scrollable') != 'true': continue
        out.append(y1)
    return sorted(set(out))
c = boxes(True) or boxes(False)
if not c:
    print(''); raise SystemExit
best = min(c, key=lambda y: abs(y - top))
print(best - top)
PYCARD
)
      [ -n "${d:-}" ] || { log "storeFinal: مفيش حدّ كارت في الشجرة"; return 1; }
      log "storeFinal: حدّ الكارت على بُعد $d من أعلى الفريم"
      if [ "$d" -gt 40 ]; then swipe_up_by "$d"
      elif [ "$d" -lt -40 ]; then swipe_down_by $((0 - d))
      else return 0; fi
    done
    return 0
  }
  logtree() { { echo "== $1"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/storeFinal.txt" 2>&1; }

  # ---------- ٠١ ورقك ----------
  navtab paper >/dev/null 2>&1 || log "storeFinal: تاب ورقك مش اتفتح"
  sleep 4; clear_overlays || true; dump; clean_shot "store-01-papers"

  # ---------- ٠٢ المواصلات ----------
  navtab transit >/dev/null 2>&1 || log "storeFinal: تاب مواصلات مش اتفتح"
  sleep 4; clear_overlays || true; dump; clean_shot "store-02-transit"

  # ---------- ٠٣ مسار المترو ----------
  if chip_tap 'المترو|Metro'; then
    sleep 3; adb shell input swipe 540 1600 540 1100 300 >/dev/null 2>&1; sleep 2
    chip_tap 'مسار الخطوط|Route' >/dev/null 2>&1 || log "storeFinal: شيب مسار الخطوط مش اتلقى"
    sleep 4; dump; logtree "٠٣ مسار الخطوط"
    clean_shot "store-03a-metro-route-top"
    if align_card_top; then
      sleep 2; dump; logtree "٠٣ بعد محاذاة الكارت"
      clean_shot "store-03b-metro-route"
      swipe_up_by 100; sleep 2; dump; clean_shot "store-03c-metro-route-up"
    else
      log "storeFinal: ٠٣ مفيش محاذاة — الفريم واحد بس"
    fi
  else
    clean_shot "store-03-metro-route-NOT-FOUND"
  fi

  # ---------- ٠٤ أذكار ----------
  navtab prayer >/dev/null 2>&1 || log "storeFinal: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true
  tapscroll "الأذكار" >/dev/null 2>&1 || log "storeFinal: قسم الأذكار مش اتلقى"
  sleep 4; clear_overlays || true; dump; clean_shot "store-04-adhkar"

  # ---------- ٠٥ المصروفات ----------
  add_one() {
    local amt="$1" cat="$2" tag="$3" s=0 hit=0
    navtab home >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
    tapscroll "مصروفات" >/dev/null 2>&1 || log "storeFinal: كارت المصروفات مش اتلقى ($tag)"
    sleep 5; clear_overlays || true; dump
    tap "صرفت كام" >/dev/null 2>&1 || tap "مثال: 150" >/dev/null 2>&1 || log "storeFinal: خانة المبلغ مش اتلقت ($tag)"
    sleep 2; adb shell input text "$amt" >/dev/null 2>&1; sleep 2
    chip_tap "$cat" >/dev/null 2>&1 || log "storeFinal: تصنيف $cat مش اتلقى ($tag)"
    sleep 2
    adb shell input swipe 540 1700 540 1100 400 >/dev/null 2>&1; sleep 2
    while [ "$hit" = 0 ] && [ $s -lt 4 ]; do
      if tap_last "سجّل المصروف"; then hit=1; break; fi
      adb shell input swipe 540 1700 540 1100 400 >/dev/null 2>&1; sleep 2
      s=$((s+1))
    done
    sleep 5; clear_overlays || true; dump
    { echo "== ٠٥ بعد الحفظ ($tag) hit=$hit"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/storeFinal.txt" 2>&1
    return 0
  }
  tap_last() {
    local want="$1" xy
    dump
    xy=$(python3 - /tmp/ui.xml "$want" <<'PYLAST'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); want = sys.argv[2]
best = None
for n in root.iter('node'):
    if (n.get('text') or '').strip() != want: continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    cy = (y1 + y2) // 2
    if best is None or cy > best[1]: best = ((x1 + x2) // 2, cy)
if best: print(*best)
PYLAST
)
    [ -n "${xy:-}" ] || return 1
    set -- $xy; adb shell input tap "$1" "$2"; log "tap_last $want @ $1,$2"; return 0
  }
  add_one 125 "تسوق" "أول"
  add_one 40 "مواصلات" "تاني"
  navtab home >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
  tapscroll "مصروفات" >/dev/null 2>&1 || log "storeFinal: الشاشة مش اتفتحت للقطة"
  sleep 5; clear_overlays || true; dump
  if grep -q 'لسه مفيش مصروفات' /tmp/ui.xml 2>/dev/null; then
    clean_shot "store-05-expenses-NOT-FOUND-EMPTY"
    log "storeFinal: المصروفات لسه فاضية — الفريم اترفض"
  else
    logtree "٠٥ من غير تمرير"
    clean_shot "store-05a-expenses-top"
    if align_card_top; then
      sleep 2; dump; logtree "٠٥ عند حد الكارت"
      clean_shot "store-05b-expenses"
      swipe_up_by 100; sleep 2; dump; clean_shot "store-05c-expenses-up"
    fi
  fi

  # ---------- ٠٦ الرقم القومي ----------
  navtab paper >/dev/null 2>&1 || true; sleep 4; clear_overlays || true
  local q=0 f6=0
  while [ $q -lt 6 ]; do
    dump
    if tapscroll "بطاقة الرقم القومي"; then f6=1; break; fi
    if tapscroll "الرقم القومي"; then f6=1; break; fi
    adb shell input swipe 540 1700 540 900 400 >/dev/null 2>&1; sleep 2
    q=$((q+1))
  done
  if [ "$f6" = 1 ]; then
    sleep 4; clear_overlays || true; dump; clean_shot "store-06-national-id"
  else
    clean_shot "store-06-national-id-NOT-FOUND"
  fi

  # ---------- ٠٧ خريطة المترو ----------
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  if chip_tap 'المترو|Metro'; then
    local m=0
    until chip_tap 'خريطة المترو|Metro map'; do
      m=$((m+1)); [ "$m" -lt 3 ] || break
      adb shell input swipe 540 1600 540 1100 300 >/dev/null 2>&1; sleep 2
    done
    sleep 4; dump; logtree "٠٧ من غير تمرير"
    clean_shot "store-07a-metro-map-top"
    if align_card_top; then
      sleep 2; dump; logtree "٠٧ عند حد الكارت"
      clean_shot "store-07b-metro-map"
      swipe_up_by 100; sleep 2; dump; clean_shot "store-07c-metro-map-up"
    fi
  else
    clean_shot "store-07-metro-map-NOT-FOUND"
  fi

  # ---------- عيوب الهيد الجديد عند ٣٢٠ ----------
  adb shell wm size 720x1560 >/dev/null 2>&1
  adb shell wm density 360 >/dev/null 2>&1
  sleep 3
  navtab prayer >/dev/null 2>&1 || log "storeFinal: تاب صلاتك مش اتفتح (٣٢٠)"
  sleep 5; clear_overlays || true; dump
  local s=0 found=0
  while [ $s -lt 16 ]; do
    dump
    if grep -q 'من 5 صلوات' /tmp/ui.xml 2>/dev/null; then found=1; break; fi
    adb shell input swipe 360 1100 360 800 250 >/dev/null 2>&1; sleep 2
    s=$((s+1))
  done
  log "storeFinal: كارت المتابعة ٣٢٠ found=$found بعد $s سحب"
  dump
  { echo "== ٣٢٠ متابعة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/storeFinal.txt" 2>&1
  raw_shot "final-tracker-320"

  navtab paper >/dev/null 2>&1 || true; sleep 4; clear_overlays || true
  q=0; f6=0
  while [ $q -lt 6 ]; do
    dump
    if tapscroll "جواز السفر"; then f6=1; break; fi
    adb shell input swipe 360 1200 360 700 400 >/dev/null 2>&1; sleep 2
    q=$((q+1))
  done
  sleep 2; dump
  { echo "== ٣٢٠ جواز السفر f=$f6"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/storeFinal.txt" 2>&1
  raw_shot "final-passport-320"

  adb shell wm size 1080x2167 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  sleep 3
  navtab prayer >/dev/null 2>&1 || true
  sleep 5; clear_overlays || true; dump
  s=0; found=0
  while [ $s -lt 16 ]; do
    dump
    if grep -q 'من 5 صلوات' /tmp/ui.xml 2>/dev/null; then found=1; break; fi
    adb shell input swipe 540 1600 540 1200 250 >/dev/null 2>&1; sleep 2
    s=$((s+1))
  done
  log "storeFinal: كارت المتابعة ٣٩٠ found=$found بعد $s سحب"
  dump
  { echo "== ٣٩٠ متابعة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/storeFinal.txt" 2>&1
  raw_shot "final-tracker-390"
  log "storeFinal: done"
}

# (main، ٢٧ ديسمبر ٣:٥٥) measured1/measured2: الست شاشات مقاسة ٣٦٠×٨٠٠dp (1080×2400px @480) —
# فاتح وغامق على خط ١٫٠، وبعدين خط ١٫٥ و٢٫٠. الفريم كامل بالبارات لأن القياس هو المطلوب مش صورة متجر.
measured_theme() { # measured_theme <light|dark> — التطبيق بيتبع النظام، وrun-as مش شغال على build الموقع
  # (stored= فاضي في رن 52123887465 فالفريم اللي اتسمّى dark طلع فاتح). الليل بيتقلب من النظام.
  case "$1" in
    dark) adb shell cmd uimode night yes >/dev/null 2>&1 ;;
    *)    adb shell cmd uimode night no  >/dev/null 2>&1 ;;
  esac
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 2
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 8
  clear_overlays || true
  echo "uimode=$(adb shell cmd uimode night 2>/dev/null | tr -d '\r') pidof=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')" >> "$OUT/theme-proof.txt"
  log "measured_theme $1: pidof=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')"
}

tap_control() { # tap_control <regex> — يدوس على أقرب أب clickable للعقدة، مش على النص نفسه
  local pat="$1" xy
  dump
  xy=$(python3 - /tmp/ui.xml "$pat" <<'PYCTL'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); pat = sys.argv[2]
parent = {c: p for p in root.iter() for c in p}
def box(n):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    return tuple(map(int, m.groups())) if m else None
target = None
for n in root.iter('node'):
    t = (n.get('text') or '') + ' ' + (n.get('content-desc') or '')
    if re.search(pat, t) and box(n):
        target = n; break
if target is None:
    print(''); raise SystemExit
node = target
for _ in range(6):
    if node.get('clickable') == 'true':
        b = box(node)
        if b:
            x1, y1, x2, y2 = b
            print((x1 + x2) // 2, (y1 + y2) // 2); raise SystemExit
    node = parent.get(node)
b = box(target)
print((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
PYCTL
)
  [ -n "${xy:-}" ] || return 1
  set -- $xy; adb shell input tap "$1" "$2"; log "tap_control $pat @ $1,$2"; return 0
}

measured_sheet_clean() {
  local i
  for i in 1 2 3 4; do
    dump
    log "sheet_clean $i: pidof=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r') sheet=$(grep -c 'تخطّي' /tmp/ui.xml 2>/dev/null)"
    if grep -q 'تخطّي' /tmp/ui.xml 2>/dev/null; then tap "تخطّي" >/dev/null 2>&1 || true; sleep 2
    elif grep -q 'Skip' /tmp/ui.xml 2>/dev/null; then tap "Skip" >/dev/null 2>&1 || true; sleep 2
    elif grep -q 'إغلاق' /tmp/ui.xml 2>/dev/null; then tap "إغلاق" >/dev/null 2>&1 || true; sleep 2
    elif grep -q 'Close' /tmp/ui.xml 2>/dev/null; then tap "Close" >/dev/null 2>&1 || true; sleep 2
    else break; fi
  done
}

measured_add_expense() { # عشان المصروفات تبان ببيانات مش فاضية
  local amt="$1" cat="$2" s=0 hit=0 tries=0
  navtab home >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
  # (main، ٥:٣٨) hit=0 في الرنّات اللي فاتت كان لأن كارت المصروفات ما فتحش أصلًا؛ بنتأكد من الشاشة
  # (خانة «صرفت كام») وبندوس على أقرب أب clickable للكارت، وبنجرّب تاني بدل ما نكمّل على شاشة غلط.
  while [ $tries -lt 3 ]; do
    dump
    grep -q 'صرفت كام' /tmp/ui.xml 2>/dev/null && break
    tapscroll "مصروفات" >/dev/null 2>&1 || tap_control "مصروفات" >/dev/null 2>&1 || true
    sleep 4; tries=$((tries+1))
  done
  dump
  # (main، ٧:٥٦) سبب فشل الإضافة طول الوقت: شيت تعليمي «سجّل مصروفك / فهمت» بيغطي الفورم أول مرة.
  # الفريم w539-expenses-added بيوري الشيت نفسه، فالمشكلة في الخطوة مش في التطبيق.
  local cm=0
  while [ $cm -lt 3 ]; do
    dump
    if tap "فهمت" >/dev/null 2>&1 || tap "تمام" >/dev/null 2>&1; then sleep 2; cm=$((cm+1)); else break; fi
  done
  dump
  if ! grep -q 'صرفت كام' /tmp/ui.xml 2>/dev/null; then
    log "measured: شاشة المصروفات ما اتفتحتش — مفيش إضافة مصروف (الهارنس)"
    return 1
  fi
  tap "صرفت كام" >/dev/null 2>&1 || tap "صرفت كام؟" >/dev/null 2>&1 || tap "مثال: 150" >/dev/null 2>&1 || tap "150" >/dev/null 2>&1 || log "measured: خانة المبلغ مش اتلقت"
  sleep 2; adb shell input text "$amt" >/dev/null 2>&1; sleep 2
  chip_tap "$cat" >/dev/null 2>&1 || log "measured: تصنيف $cat مش اتلقى"
  sleep 2
  adb shell input swipe 540 1900 540 1200 400 >/dev/null 2>&1; sleep 2
  while [ "$hit" = 0 ] && [ $s -lt 5 ]; do
    if tap_last "سجّل المصروف"; then hit=1; break; fi
    adb shell input swipe 540 1900 540 1200 400 >/dev/null 2>&1; sleep 2
    s=$((s+1))
  done
  log "measured: مصروف $amt/$cat hit=$hit"
  sleep 3; return 0
}

measured_shots() { # measured_shots <tag>
  # المسارات: الإعدادات = تاب «حسابي»، الأذان = شيت «تنبيهات الصلاة» جوّاه،
  # والقرآن/الإذاعة = «صلاتك» ← «الاستماع».
  local tag="$1" before after
  measured_sheet_clean
  navtab home >/dev/null 2>&1 || log "$tag: تاب الرئيسية مش اتفتح"
  sleep 4; clear_overlays || true; dump; clean_shot "$tag-home"
  navtab prayer >/dev/null 2>&1 || log "$tag: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true; dump; clean_shot "$tag-prayer"
  if tap "الاستماع" >/dev/null 2>&1 || tap "Listen" >/dev/null 2>&1; then
    sleep 5; clear_overlays || true; dump; clean_shot "$tag-listen"
  else clean_shot "$tag-listen-NOT-FOUND"; log "$tag: تاب الاستماع مش اتلقى"; fi
  navtab home >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
  if tapscroll "مصروفات" || tapscroll "Expenses"; then sleep 5; clear_overlays || true; dump; clean_shot "$tag-expenses"
  else clean_shot "$tag-expenses-NOT-FOUND"; log "$tag: المصروفات مش اتلقت"; fi
  navtab account >/dev/null 2>&1 || log "$tag: تاب حسابي مش اتفتح"
  sleep 4; clear_overlays || true; dump; clean_shot "$tag-account"
  before=$(grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | md5sum | cut -c1-8)
  if tap_control "تنبيهات الصلاة" >/dev/null 2>&1 || tap_control "Prayer alerts" >/dev/null 2>&1; then
    # clear_overlays بيدوس «إغلاق»، والشيت فيه «إغلاق» فكان بيقفل الشيت بعد ما فتحه (رن 52128669669).
    sleep 2; dump
    after=$(grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | md5sum | cut -c1-8)
    if [ "$before" = "$after" ]; then
      clean_shot "$tag-adhan-NOT-FOUND"; log "$tag: الشيت مفتحش — نفس شجرة حسابي"
    else clean_shot "$tag-adhan"; fi
  else clean_shot "$tag-adhan-NOT-FOUND"; log "$tag: شيت تنبيهات الصلاة مش اتلقى"; fi
  { echo "== $tag"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/$tag.txt" 2>&1
}

measured1_phase() {
  adb shell wm size 1080x2400 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  { echo "== measured1"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "density: $(adb shell wm density 2>/dev/null | tr -d '\r')";
    echo "font: $(adb shell settings get system font_scale 2>/dev/null | tr -d '\r')";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
  } > "$OUT/measured1.txt" 2>&1
  measured_theme light; measured_sheet_clean
  measured_add_expense 125 "تسوق"
  measured_theme light
  measured_shots "m1-light-1.0"
  measured_theme dark
  measured_shots "m1-dark-1.0"
  log "measured1: done"
}

measured2_phase() {
  adb shell wm size 1080x2400 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  { echo "== measured2"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "density: $(adb shell wm density 2>/dev/null | tr -d '\r')";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
  } > "$OUT/measured2.txt" 2>&1
  measured_theme light; measured_sheet_clean
  measured_add_expense 125 "تسوق"
  adb shell settings put system font_scale 1.5 >/dev/null 2>&1
  measured_theme dark
  echo "font=$(adb shell settings get system font_scale 2>/dev/null | tr -d '\r')" >> "$OUT/measured2.txt"
  measured_shots "m2-dark-1.5"
  adb shell settings put system font_scale 2.0 >/dev/null 2>&1
  measured_theme dark
  echo "font=$(adb shell settings get system font_scale 2>/dev/null | tr -d '\r')" >> "$OUT/measured2.txt"
  measured_shots "m2-dark-2.0"
  measured_theme light
  measured_shots "m2-light-2.0"
  log "measured2: done"
}

measured3_phase() {
  adb shell wm size 1080x2400 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  { echo "== measured3"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "density: $(adb shell wm density 2>/dev/null | tr -d '\r')";
    echo "font: $(adb shell settings get system font_scale 2>/dev/null | tr -d '\r')";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
  } > "$OUT/measured3.txt" 2>&1
  tap_last() {
    local want="$1" xy
    dump
    xy=$(python3 - /tmp/ui.xml "$want" <<'PYLAST'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot(); want = sys.argv[2]
best = None
for n in root.iter('node'):
    if (n.get('text') or '').strip() != want: continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1, y1, x2, y2 = map(int, m.groups())
    cy = (y1 + y2) // 2
    if best is None or cy > best[1]: best = ((x1 + x2) // 2, cy)
if best: print(*best)
PYLAST
)
    [ -n "${xy:-}" ] || return 1
    set -- $xy; adb shell input tap "$1" "$2"; log "tap_last $want @ $1,$2"; return 0
  }
  set_lang dark ar; sleep 2; clear_overlays || true
  local k
  for k in 1 2 3; do dump; tap "تخطّي" >/dev/null 2>&1 || true; sleep 1; tap "إغلاق" >/dev/null 2>&1 || true; sleep 1; done

  # ---------- فاضي: المصروفات قبل أي تسجيل ----------
  navtab home >/dev/null 2>&1 || log "measured3: تاب الرئيسية مش اتفتح"
  sleep 4; clear_overlays || true; dump
  if tapscroll "مصروفات"; then
    sleep 5; clear_overlays || true; dump; clean_shot "m3-empty-expenses"
    { echo "== فاضي"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/measured3.txt" 2>&1
  else
    clean_shot "m3-empty-expenses-NOT-FOUND"
  fi

  # ---------- نص طويل: مبلغ كبير ----------
  dump
  tap "صرفت كام" >/dev/null 2>&1 || tap "مثال: 150" >/dev/null 2>&1 || log "measured3: خانة المبلغ مش اتلقت"
  sleep 2; adb shell input text "1234567.89" >/dev/null 2>&1; sleep 2
  chip_tap "تسوق" >/dev/null 2>&1 || log "measured3: تصنيف تسوق مش اتلقى"
  sleep 2
  adb shell input swipe 540 1900 540 1200 400 >/dev/null 2>&1; sleep 2
  local s=0 hit=0
  while [ "$hit" = 0 ] && [ $s -lt 5 ]; do
    if tap_last "سجّل المصروف"; then hit=1; break; fi
    adb shell input swipe 540 1900 540 1200 400 >/dev/null 2>&1; sleep 2
    s=$((s+1))
  done
  sleep 5; clear_overlays || true; dump
  { echo "== مبلغ كبير hit=$hit"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/measured3.txt" 2>&1
  clean_shot "m3-long-amount-expenses"

  # ---------- تحميل/خطأ: النت مقفول والمواقيت بتتحمّل ----------
  adb shell svc wifi disable >/dev/null 2>&1 || true
  adb shell svc data disable >/dev/null 2>&1 || true
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 2
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1
  sleep 2; clear_overlays || true; dump; clean_shot "m3-net-off-2s"
  { echo "== نت مقفول ٢ث"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/measured3.txt" 2>&1
  navtab prayer >/dev/null 2>&1 || true
  sleep 3; clear_overlays || true; dump; clean_shot "m3-net-off-prayer-5s"
  sleep 12; dump; clean_shot "m3-net-off-prayer-17s"
  { echo "== نت مقفول صلاتك"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/measured3.txt" 2>&1
  adb shell svc wifi enable >/dev/null 2>&1 || true
  adb shell svc data enable >/dev/null 2>&1 || true
  sleep 8

  # ---------- إنجليزي ----------
  set_lang dark en; sleep 2; clear_overlays || true
  local j
  for j in 1 2 3 4; do
    dump
    if grep -qE 'تخطّي|Skip' /tmp/ui.xml 2>/dev/null; then tap "تخطّي" >/dev/null 2>&1 || tap "Skip" >/dev/null 2>&1 || true; sleep 2
    elif grep -qE 'إغلاق|Close' /tmp/ui.xml 2>/dev/null; then tap "إغلاق" >/dev/null 2>&1 || tap "Close" >/dev/null 2>&1 || true; sleep 2
    else break; fi
  done
  navtab home >/dev/null 2>&1 || log "measured3: تاب الرئيسية (إنجليزي) مش اتفتح"
  sleep 4; clear_overlays || true; dump; clean_shot "m3-en-home"
  navtab prayer >/dev/null 2>&1 || true
  sleep 4; clear_overlays || true; dump; clean_shot "m3-en-prayer"
  navtab home >/dev/null 2>&1 || true; sleep 3; dump
  if tapscroll "Expenses"; then sleep 5; clear_overlays || true; dump; clean_shot "m3-en-expenses"
  else clean_shot "m3-en-expenses-NOT-FOUND"; fi
  { echo "== إنجليزي"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/measured3.txt" 2>&1
  log "measured3: done"
}

# (main، ٢٧ ديسمبر ٤:٢٩) measured4: النسخة الإنجليزي لوحدها — set_lang بيرجّع شيت الترحيب، فالتنظيف هنا
# بعد كل ريستارت مش قبله (رن 52119112850 أخد الشيت بدل الشاشات).
measured4_phase() {
  adb shell wm size 1080x2400 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  { echo "== measured4"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "density: $(adb shell wm density 2>/dev/null | tr -d '\r')";
    echo "font: $(adb shell settings get system font_scale 2>/dev/null | tr -d '\r')";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
  } > "$OUT/measured4.txt" 2>&1
  measured_theme dark; measured_sheet_clean
  # اللغة من صف «اللغة» جوّه «حسابي» — الـpref (rfq_lang) مش بيغيّر لغة التطبيق (رن 52123280308).
  navtab account >/dev/null 2>&1 || log "measured4: تاب حسابي مش اتفتح"
  sleep 4; clear_overlays || true; dump
  if tap "اللغة"; then
    sleep 3; dump
    tap "English" >/dev/null 2>&1 || tap "الإنجليزية" >/dev/null 2>&1 || tap "إنجليزي" >/dev/null 2>&1 || log "measured4: خيار الإنجليزي مش اتلقى"
    sleep 5; clear_overlays || true
  else log "measured4: صف اللغة مش اتلقى"; fi
  { echo "== بعد تحويل اللغة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/measured4.txt" 2>&1
  { echo "== بعد تنظيف الشيت"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/measured4.txt" 2>&1
  navtab home >/dev/null 2>&1 || log "measured4: Home tab not opened"
  sleep 4; clear_overlays || true; dump; clean_shot "m4-en-home"
  navtab prayer >/dev/null 2>&1 || log "measured4: Prayer tab not opened"
  sleep 4; clear_overlays || true; dump; clean_shot "m4-en-prayer"
  navtab home >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
  if tapscroll "Expenses"; then sleep 5; clear_overlays || true; dump; clean_shot "m4-en-expenses"
  else clean_shot "m4-en-expenses-NOT-FOUND"; fi
  navtab account >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump; clean_shot "m4-en-account"
  { echo "== آخر شاشة"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/measured4.txt" 2>&1
  log "measured4: done"
}

# (main، ٥:١٤) adhan_only: شيت «تنبيهات الصلاة» لوحده، فاتح وغامق — الدوس على أقرب أب clickable،
# واستنى الشيت يطلع لفوق قبل اللقطة.
adhan_only_phase() {
  adb shell wm size 1080x2400 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  { echo "== adhan_only"; echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)"; } > "$OUT/adhan_only.txt" 2>&1
  local theme
  for theme in light dark; do
    measured_theme "$theme"; measured_sheet_clean
    navtab account >/dev/null 2>&1 || log "adhan_only: تاب حسابي مش اتفتح ($theme)"
    sleep 4; clear_overlays || true; dump
    if tap_control "تنبيهات الصلاة" || tap_control "Prayer alerts"; then
      sleep 2; dump
      clean_shot "m-adhan-$theme"
      { echo "== $theme"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo; } >> "$OUT/adhan_only.txt" 2>&1
    else
      clean_shot "m-adhan-$theme-NOT-FOUND"; log "adhan_only: الصف مش اتلقى ($theme)"
    fi
  done
  log "adhan_only: done"
}

# (main، ٥:٣٨) measured13: البند منصوص عليه «١٫٣ و١٫٥ و٢×» — ١٫٣ كان ناقص.
measured13_phase() {
  adb shell wm size 1080x2400 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  adb shell settings put system font_scale 1.3 >/dev/null 2>&1
  { echo "== measured13"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "font: $(adb shell settings get system font_scale 2>/dev/null | tr -d '\r')";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
  } > "$OUT/measured13.txt" 2>&1
  measured_theme dark; measured_sheet_clean
  measured_add_expense 125 "تسوق"
  adb shell settings put system font_scale 1.3 >/dev/null 2>&1
  measured_theme dark
  echo "font=$(adb shell settings get system font_scale 2>/dev/null | tr -d '\r')" >> "$OUT/measured13.txt"
  measured_shots "m13-dark-1.3"
  adb shell settings put system font_scale 1.3 >/dev/null 2>&1
  measured_theme light
  measured_shots "m13-light-1.3"
  log "measured13: done"
}

# (main، ٥:٤٣) adhan_deep: هل فيه محتوى تحت الطيّة في شيت تنبيهات الصلاة (أصوات/«اسمع»/مقرئ)؟
# بنسحب جوّه الشيت تلات مرات، وبنطبع الشجرة بعد كل سحبة، وبنعدّ العُقد اللي فيها الكلمات دي.
adhan_deep_phase() {
  adb shell wm size 1080x2400 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  { echo "== adhan_deep"; echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)"; } > "$OUT/adhan_deep.txt" 2>&1
  measured_theme dark; measured_sheet_clean
  navtab account >/dev/null 2>&1 || log "adhan_deep: تاب حسابي مش اتفتح"
  sleep 4; clear_overlays || true; dump
  tap_control "تنبيهات الصلاة" >/dev/null 2>&1 || tap_control "Prayer alerts" >/dev/null 2>&1 || log "adhan_deep: الصف مش اتلقى"
  sleep 3; dump
  local step
  for step in 0 1 2 3; do
    { echo "== سحبة $step";
      echo "اسمع: $(grep -o 'اسمع' /tmp/ui.xml 2>/dev/null | wc -l)";
      echo "صوت الأذان: $(grep -o 'صوت الأذان' /tmp/ui.xml 2>/dev/null | wc -l)";
      echo "مقرئ/قارئ: $(grep -oE 'مقرئ|قارئ|مؤذن' /tmp/ui.xml 2>/dev/null | wc -l)";
      echo "جرّب: $(grep -o 'جرّب' /tmp/ui.xml 2>/dev/null | wc -l)";
      grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g' | tr '\n' '|'; echo;
    } >> "$OUT/adhan_deep.txt" 2>&1
    clean_shot "m-adhan-scroll$step"
    adb shell input swipe 540 2000 540 1200 500 >/dev/null 2>&1; sleep 2
    dump
  done
  log "adhan_deep: done"
}

# (main، ٦:٥٠) crashprobe: ٥٣٧ بيموت بعد set_lang في رنّين متتاليين. بنجيب الـstack بدل التخمين:
# logcat -b crash، وقائمة العمليات، ومسار الحزمة، وفريم واحد.
crashprobe_phase() {
  # (main، ٨:١٣) نسخة مطابقة لمسار storeFinal بالظبط: 1080x2167 @440، install، measured_theme،
  # measured_sheet_clean، وبعدها navtab paper — مع logcat في كل خطوة عشان نعرف مين بيقتل العملية.
  adb shell wm size 1080x2167 >/dev/null 2>&1
  adb shell wm density 440 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  install_release_apk
  { echo "== crashprobe"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
    echo "density: $(adb shell wm density 2>/dev/null | tr -d '\r')";
    echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
    echo "-- قبل أي حاجة: pidof=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')";
  } > "$OUT/crashprobe.txt" 2>&1
  adb shell logcat -b crash -c >/dev/null 2>&1 || true
  adb shell logcat -c >/dev/null 2>&1 || true
  measured_theme dark
  echo "-- بعد measured_theme: pidof=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')" >> "$OUT/crashprobe.txt"
  measured_sheet_clean
  echo "-- بعد measured_sheet_clean: pidof=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')" >> "$OUT/crashprobe.txt"
  { echo "== logcat crash (بعد التنظيف)"; adb shell logcat -b crash -d 2>/dev/null | tr -d '\r' | tail -60; } >> "$OUT/crashprobe.txt" 2>&1
  { echo "== main log: آخر ٤٠ سطر فيها rafeeq/FATAL/ANR/kill"; adb shell logcat -d 2>/dev/null | tr -d '\r' | grep -iE 'rafeeq|FATAL|AndroidRuntime|ANR|lowmemory|Killing' | tail -40; } >> "$OUT/crashprobe.txt" 2>&1
  navtab paper >/dev/null 2>&1 || true
  echo "-- بعد navtab paper: pidof=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')" >> "$OUT/crashprobe.txt"
  { echo "== logcat crash (بعد navtab)"; adb shell logcat -b crash -d 2>/dev/null | tr -d '\r' | tail -80; } >> "$OUT/crashprobe.txt" 2>&1
  { echo "== dropbox"; adb shell dumpsys dropbox --print 2>/dev/null | tr -d '\r' | grep -iB2 -A 20 'rafeeq' | tail -60; } >> "$OUT/crashprobe.txt" 2>&1
  raw_shot "probe-store-path"
  log "crashprobe: done"
}

# (main، ٨:٢٥) crashprobe2: الـstack اللي طلع من crashprobe كان measure/layout في Compose، بس الـtail
# قطع رأس الاستثناء. هنا بنطبع أول ٤٠ سطر من -b crash، وبنكرر نفس المسار على مقاسين:
# 1080x2167@440 (مقاس صور المتجر) و1080x2400@480 — عشان نعرف الكريش متعلق بالمقاس ولا لأ.
crashprobe2_phase() {
  for id in $(adb shell ime list -s 2>/dev/null | tr -d '\r'); do adb shell ime disable "$id" >/dev/null 2>&1; done
  { echo "== crashprobe2"; echo "ver: $(adb shell dumpsys package "$PKG" 2>/dev/null | tr -d '\r' | grep -m1 versionName)";
    echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)"; } > "$OUT/crashprobe2.txt" 2>&1
  local size dens tag
  for combo in "1080x2167 440 store" "1080x2400 480 normal"; do
    set -- $combo; size=$1; dens=$2; tag=$3
    adb shell wm size "$size" >/dev/null 2>&1
    adb shell wm density "$dens" >/dev/null 2>&1
    adb shell settings put system font_scale 1.0 >/dev/null 2>&1
    sleep 2
    { echo "== $tag ($size @$dens)"; } >> "$OUT/crashprobe2.txt" 2>&1
    adb shell am force-stop "$PKG" >/dev/null 2>&1
    adb shell logcat -b crash -c >/dev/null 2>&1 || true
    adb shell logcat -c >/dev/null 2>&1 || true
    adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 9
    echo "-- بعد الإقلاع: pidof=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')" >> "$OUT/crashprobe2.txt"
    local step
    for step in 1 2 3; do
      dump
      if tap "تخطّي" >/dev/null 2>&1 || tap "Skip" >/dev/null 2>&1; then
        sleep 3
        echo "-- بعد دوس تخطّي $step: pidof=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')" >> "$OUT/crashprobe2.txt"
        if [ -z "$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')" ]; then
          { echo "== رأس الاستثناء ($tag بعد تخطّي $step)"; adb shell logcat -b crash -d 2>/dev/null | tr -d '\r' | head -40; } >> "$OUT/crashprobe2.txt" 2>&1
          break
        fi
      else break; fi
    done
    raw_shot "probe2-$tag"
    { echo "-- بعد الخطوات ($tag): pidof=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')";
      echo "== رأس -b crash ($tag)"; adb shell logcat -b crash -d 2>/dev/null | tr -d '\r' | head -40; } >> "$OUT/crashprobe2.txt" 2>&1
  done
  log "crashprobe2: done"
}

pinsys_phase() {
  install_release_apk
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 6; clear_overlays || true; dump
  tap "تخطّي" >/dev/null 2>&1 || true; sleep 2; dump
  {
    echo "== الحزمة المثبتة"
    adb shell dumpsys package "$PKG" 2>/dev/null | grep -E 'versionName|codePath|firstInstallTime|lastUpdateTime' | head -6
    echo "== بصمة الـAPK المثبَّت"
    sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null
    echo "== المسار على الجهاز"
    adb shell "pm path $PKG" 2>&1
    echo "== font_scale"
    adb shell settings get system font_scale 2>&1
  } > "$OUT/pinsys.txt" 2>&1
  # (main، ٢٦ ديسمبر ٦:٤٣) تلات محاولات هوم، كل واحدة بقراءة الـactivity اللي في المقدمة.
  local fg0 try
  for try in 1 2 3; do
    adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 4
    fg0=$(adb shell dumpsys activity activities 2>/dev/null | grep -iE 'topResumedActivity|mResumedActivity' | head -1 | tr -d '\r')
    case "$fg0" in *launcher*) log "pinsys: اللانشر في المقدمة (محاولة $try)"; break ;; esac
    log "pinsys: محاولة $try — اللي في المقدمة: ${fg0:-unknown}"
  done
  case "$fg0" in
    *launcher*) : ;;
    *)
      log "pinsys: وقفنا — بعد ٣ محاولات اللي في المقدمة: ${fg0:-unknown}"
      { echo "STOPPED: foreground is not the launcher after 3 HOME presses: ${fg0:-unknown}"; } >> "$OUT/pinsys.txt"
      return 0 ;;
  esac
  dump; raw_shot "sys-home-before"
  local w n=0
  # (main، ٢٦ ديسمبر ٨:٠٣) البحث بالعنوان: content-desc بتاع المعاينة فيه «<العنوان> widget» (رن
  # 51982610741 لقى «مواقيت الصلاة» كده). الوصف عقدة نصية صغيرة منفصلة، والبحث بيه فشل في 51984730612.
  # (main، ٢٦ ديسمبر ٨:٣٠) التلاوة مالهاش عنوان في شجرة المنتقي — الوصف هو اللي موجود
  # («تشغيل وإيقاف التلاوة»). الصلاة والمصروفات عناوينهم موجودة.
  # (main، ٢٦ ديسمبر ١٠:٣٢) العلامة لازم تكون نص الودجت نفسه مش عنوان المنتقي: «مواقيت الصلاة» عنوان
  # في المنتقي ومش موجود في الودجت، فكان كل تحقق بيفشل (رن 51999005237 و52002666430).
  for w in "مواقيت الصلاة|فاضل 44 يوم|الفجر" "التلاوة|اختار قارئ|إذاعة القرآن" "مصروفاتك|من ميزانية الشهر|مصروفات اليوم"; do
    n=$((n + 1))
    if pinsys_place "${w%%|*}" "${w##*|}"; then
      sleep 2; dump; cp /tmp/ui.xml "$OUT/sys-home-$n.xml" 2>/dev/null || true
      raw_shot "sys-home-$n"
      { echo "== بعد $n ($w)"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } >> "$OUT/pinsys.txt" 2>&1 || true
    else
      log "pinsys: «$w» ماتحطّش"
    fi
  done
  sleep 2; dump
  local hosts box1 fg1
  hosts=$(grep -c 'LauncherAppWidgetHostView' /tmp/ui.xml 2>/dev/null || echo 0)
  { echo "== عدد الودجتس على الهوم: $hosts"; } >> "$OUT/pinsys.txt"
  fg1=$(adb shell dumpsys activity activities 2>/dev/null | grep -iE 'topResumedActivity|mResumedActivity' | head -1 | tr -d '\r')
  case "$fg1" in *launcher*) : ;; *)
    log "pinsys: مش فريم هوم — اللي في المقدمة: ${fg1:-unknown}"
    { echo "NOT A HOME FRAME: foreground=${fg1:-unknown}"; } >> "$OUT/pinsys.txt"
    raw_shot "sys-home-placed-WRONG-SCREEN"
    return 0 ;;
  esac
  raw_shot "sys-home-placed"
  sleep 2; dump
  cp /tmp/ui.xml "$OUT/sys-home-placed.xml" 2>/dev/null || true
  # (main، ٢٦ ديسمبر ١٠:٠٤) لكل ودجت على الهوم: فريم بالخانة اللي اللانشر ديهاله، وبعدين محاولة تصغير
  # خطوة واحدة. الفريم مايتسماش «أصغر خانة» إلا لو صندوق الودجت اتغيّر فعلًا. رن 51999005237: الصندوق
  # طلع نفسه بالحرف قبل/بعد (155,1423→1015,2169) والإصبع مامسكش المقبض، والفريم كان بيبان نتيجة وهو مش كده.
  local i b0 b1
  local -a HB
  adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 4; dump
  mapfile -t HB < <(host_boxes)
  { echo "== عدد الودجتس على الهوم (host views): ${#HB[@]}"; } >> "$OUT/pinsys.txt"
  if [ "${#HB[@]}" -eq 0 ]; then
    { echo "NO HOME WIDGET: لا يوجد LauncherAppWidgetHostView على الشاشة — مفيش فريم ودجت"; } >> "$OUT/pinsys.txt"
    log "pinsys: مفيش ودجت على الهوم — مفيش فريم ودجت"
  fi
  for i in "${!HB[@]}"; do
    b0="${HB[$i]}"
    set -- ${HB[$i]}
    if ! on_launcher_home; then
      { echo "W$((i+1)) SKIPPED: launcher home not on screen"; } >> "$OUT/pinsys.txt"
      continue
    fi
    raw_shot "sys-home-w$((i+1))-big"
    cp /tmp/ui.xml "$OUT/sys-home-w$((i+1))-big.xml" 2>/dev/null || true
    { echo "== w$((i+1)) before: $b0"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } >> "$OUT/pinsys.txt" 2>&1 || true
    # (main، ٢٧ ديسمبر ٠٠:٠٨) الضغط الطويل + السحب بقى في آخر المرحلة: في رن 52010162345 الودجت اختفى
    # من الهوم بعد الحركة دي بالظبط، فباس الغامق وAMOLED مالاقوش ودجت (DARK PASS SKIPPED). الفريم الأول
    # بس هنا؛ التحجيم مابيتلمسش قبل الغامق.
    { echo "== w$((i+1)) big frame only: $b0"; } >> "$OUT/pinsys.txt"
  done
  # (main، ٢٦ ديسمبر ٨:٠٣) سطوع الكارت مالوش معنى من غير حالة ثيم الجهاز وقت التصوير.
  {
    echo "== حالة الثيم وقت التصوير (light pass)"
    echo "uimode: $(adb shell cmd uimode night 2>/dev/null | tr -d '\r')"
    echo "stored theme: $(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -o '<string name="theme">[a-z]*' | sed 's/.*>//' | head -1)"
  } >> "$OUT/pinsys.txt" 2>&1
  # (main، ٢٦ ديسمبر ٨:٣٤) مقاسات الخط: الودجتس بتتقاس بـsp، فتغيير font_scale بيورينا القص
  # اللي المستخدم بيشوفه لو كبّر خط الجهاز. ١٫٠ اتاخد فوق؛ بنضيف ١٫٣ و١٫٥ و٢٫٠.
  local fs
  for fs in 1.3 1.5 2.0; do
    adb shell settings put system font_scale $fs >/dev/null 2>&1
    sleep 8
    # (main، ٢٦ ديسمبر ١٠:٠٤) نفس شرط الغامق: الفريم لازم يكون من الهوم اللي فيه ودجت، مش من التطبيق.
    if ! on_launcher_home; then adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 4; fi
    if on_launcher_home; then
      { echo "== font_scale $fs"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } >> "$OUT/pinsys.txt" 2>&1 || true
      raw_shot "sys-home-font-$fs"
      log "pinsys: font_scale $fs — $(texts 2>/dev/null | head -c 140)"
    else
      { echo "FONT $fs SKIPPED: launcher home (widget host) not on screen"; } >> "$OUT/pinsys.txt"
      log "pinsys: font $fs اتخطّى — مش الهوم"
    fi
  done
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  sleep 6; dump
  # ونفس التلاتة في الغامق: بنقلب الثيم وبنسيب الودجتس تعيد الرسم.
  # (main، ٢٦ ديسمبر ٨:٣٠) set_lang بيرجّع التطبيق للمقدمة، فبعدها لازم هوم متحقّق منه، وإلا
  # «باس الغامق» بيصوّر شاشة التطبيق (رن 51988105123).
  # (main، ٢٧ ديسمبر ٠٠:٠٨) قبل الغامق: لو الهوم مافيهوش ودجت، بنحط واحد تاني بدل ما الباس يتخطى.
  adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 3; dump
  if [ -z "$(host_boxes | sed -n '1p')" ]; then
    log "pinsys: مفيش ودجت قبل الغامق — بنحط واحد تاني"
    { echo "== no widget before dark pass: re-placing"; } >> "$OUT/pinsys.txt"
    pinsys_place "مواقيت الصلاة|فاضل 44 يوم|الفجر" "الفجر" || true
  fi
  set_lang dark ar
  adb shell cmd uimode night yes >/dev/null 2>&1 || true
  # (main، ٢٦ ديسمبر ١٠:٣٥) الهوم مرتين + ١٠ ثواني قبل الحكم: ضغطة واحدة مابتفلّحش واللانشر بيعيد الرسم متأخر.
  sleep 10
  # (main، ٢٦ ديسمبر ١٠:٠٤) الحكم من الشجرة: لازم LauncherAppWidgetHostView ظاهر. رن 51999005237 كتب
  # «launcher» من dumpsys وصوّر شاشة التطبيق — الشرط القديم ماكانش بيمسك الحالة دي.
  local tryd ok=0
  for tryd in 1 2 3; do
    adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 2
    adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 10
    if on_launcher_home; then ok=1; break; fi
    log "pinsys: باس غامق — محاولة $tryd: الهوم مش على الشاشة"
  done
  {
    echo "== dark pass state"
    echo "cmd uimode night: $(adb shell cmd uimode night 2>/dev/null | tr -d '\r')"
    echo "system font_scale: $(adb shell settings get system font_scale 2>/dev/null | tr -d '\r')"
    echo "config uiMode: $(adb shell dumpsys activity top 2>/dev/null | grep -m1 -o 'uiMode=[^ ]*' | tr -d '\r')"
  } >> "$OUT/pinsys.txt" 2>&1 || true
  if [ "$ok" != 1 ]; then
    log "pinsys: باس غامق وقف — الهوم مش على الشاشة"
    { echo "DARK PASS SKIPPED: launcher home with a widget host is not on screen after 3 HOME presses"; } >> "$OUT/pinsys.txt"
    adb shell cmd uimode night no >/dev/null 2>&1 || true
    return 0
  fi
  dump
  {
    echo "== حالة الثيم وقت التصوير (dark pass)"
    echo "uimode: $(adb shell cmd uimode night 2>/dev/null | tr -d '\r')"
    echo "stored theme: $(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -o '<string name="theme">[a-z]*' | sed 's/.*>//' | head -1)"
  } >> "$OUT/pinsys.txt" 2>&1
  raw_shot "sys-home-dark"
  cp /tmp/ui.xml "$OUT/sys-home-dark.xml" 2>/dev/null || true
  { echo "DARK FRAME WRITTEN: judge it by comparing its mean brightness with sys-home-font-1.0/big at the same cell"; } >> "$OUT/pinsys.txt"
  # (main، ٢٦ ديسمبر ١١:١٥) AMOLED: ده ثيم التطبيق نفسه (theme=amoled)، مش وضع النظام.
  set_lang amoled ar
  adb shell cmd uimode night yes >/dev/null 2>&1 || true
  sleep 10
  ok=0
  for tryd in 1 2 3; do
    adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 2
    adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 10
    if on_launcher_home; then ok=1; break; fi
    log "pinsys: AMOLED — محاولة $tryd: الهوم مش على الشاشة"
  done
  {
    echo "== amoled pass state"
    echo "cmd uimode night: $(adb shell cmd uimode night 2>/dev/null | tr -d '\r')"
    echo "stored theme: $(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -o '<string name="theme">[a-z]*' | sed 's/.*>//' | head -1)"
  } >> "$OUT/pinsys.txt" 2>&1 || true
  if [ "$ok" = 1 ]; then
    raw_shot "sys-home-amoled"
    cp /tmp/ui.xml "$OUT/sys-home-amoled.xml" 2>/dev/null || true
    { echo "AMOLED FRAME WRITTEN: compare its mean brightness with the light and dark frames at the same cell"; } >> "$OUT/pinsys.txt"
    log "pinsys: AMOLED اتصوّر"
  else
    { echo "AMOLED PASS SKIPPED: launcher home with a widget host is not on screen after 3 HOME presses"; } >> "$OUT/pinsys.txt"
    log "pinsys: AMOLED اتخطّى — الهوم مش على الشاشة"
  fi
  { echo "== الهوم النهائي"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/sys-home-final.txt" 2>&1 || true
  { echo "== dumpsys appwidget"; adb shell dumpsys appwidget 2>/dev/null | grep -E 'eg.rafeeq|bound' | head -20; } >> "$OUT/pinsys.txt" 2>&1 || true
  adb shell cmd uimode night no >/dev/null 2>&1 || true
  # (main، ٢٧ ديسمبر ٠٠:٠٨) محاولة التحجيم الأخيرة، بعد كل الفريمات: الضغط الطويل بيسيب الهوم في حالة
  # بتخلي الودجت يختفي عند أول إعادة رسم، فمستنية لآخر لحظة.
  dump
  b1=$(host_boxes | sed -n '1p')
  if [ -n "${b1:-}" ]; then
    set -- $b1
    local cx2=$(( ($1 + $3) / 2 )) cy2=$(( ($2 + $4) / 2 ))
    adb shell input swipe "$cx2" "$cy2" "$cx2" "$cy2" 900; sleep 2; dump
    adb shell input swipe "$3" "$4" "$3" $(( $2 + 30 )) 1400; sleep 3
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
    adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 3
    dump
    local b2
    b2=$(host_boxes | sed -n '1p')
    { echo "== last resize attempt: ${b1} -> ${b2:-none}"; } >> "$OUT/pinsys.txt"
    if [ -n "${b2:-}" ] && [ "${b2:-}" != "$b1" ]; then
      raw_shot "sys-home-resized-small"
      log "pinsys: التحجيم الأخير $b1 → $b2"
    else
      { echo "RESIZE DID NOT HAPPEN: last attempt box ${b2:-none} = ${b1}"; } >> "$OUT/pinsys.txt"
      raw_shot "sys-home-resize-FAILED"
      log "pinsys: التحجيم الأخير ماحصلش"
    fi
  fi
  { echo "== manifest"; for f in "$OUT"/sys-*.png "$OUT"/qa-*.png; do
      [ -f "$f" ] || continue
      echo "$(basename "$f")  $(sha256sum "$f" | cut -d' ' -f1)  $(date -r "$f" +%H:%M:%S)"; done; } > "$OUT/shots-manifest.txt" 2>&1 || true
  log "pinsys: done — $hosts widget host(s)"
}
uatest_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  adb shell settings put global window_animation_scale 0 >/dev/null 2>&1 || true
  adb shell settings put global transition_animation_scale 0 >/dev/null 2>&1 || true
  adb shell settings put global animator_duration_scale 0 >/dev/null 2>&1 || true
  adb root >/dev/null 2>&1 || true; sleep 2
  {
    echo "mark=uatest-start $(date +%T)"
    echo "== instrumentation قبل التيست"; adb shell pm list instrumentation 2>&1 | head -5
  } >> "$OUT/progress.txt" 2>&1
  # التيست بيتبني ويتشغّل على الجهاز الجاهز؛ gradle موجود في الـjob.
  gradle :app:connectedDebugAndroidTest --stacktrace -PrequireGoogleServices=true > /tmp/uatest.log 2>&1
  local rc=$?
  { echo "mark=uatest-gradle-exit=$rc"; tail -60 /tmp/uatest.log; } >> "$OUT/progress.txt" 2>&1
  cp /tmp/uatest.log "$OUT/uatest-gradle.log" 2>/dev/null || true
  # نتايج التيست (XML) لو اتحفظت على الـrunner
  mkdir -p "$OUT/uatest-results"
  find app/build/outputs/androidTest-results -type f \( -name '*.xml' -o -name '*.txt' \) -exec cp {} "$OUT/uatest-results/" \; 2>/dev/null || true
  # كل صورة كتبها التيست على الجهاز
  local f
  for d in /sdcard/Android/data/$PKG/files /sdcard/Pictures /sdcard/Download /data/data/$PKG/files; do
    adb shell "ls $d" >/dev/null 2>&1 || continue
    adb pull "$d" "/tmp/uatest-pull/$(basename $d)" >/dev/null 2>&1 || true
  done
  find /tmp/uatest-pull -name '*.png' -o -name '*.jpg' 2>/dev/null | while read -r f; do
    cp "$f" "$OUT/uatest-$(basename "$f")" 2>/dev/null || true
  done
  {
    echo "== صور التيست على الجهاز"
    adb shell 'find /sdcard -name "*.png" -newermt "-30 minutes" 2>/dev/null' | tr -d '\r' | head -40
  } >> "$OUT/progress.txt" 2>&1
  adb shell 'find /sdcard -name "*.png" 2>/dev/null' | tr -d '\r' | while read -r f; do
    adb pull "$f" "$OUT/uatest-$(echo "$f" | tr '/' '_')" >/dev/null 2>&1 || true
  done
  { echo "== كراشات"; adb logcat -d 2>/dev/null | grep -iE 'FATAL|AndroidRuntime.*eg.rafeeq' | tail -30; } > "$OUT/uatest-crash.txt" 2>&1 || true
  log "uatest: gradle=$rc — $(ls "$OUT" | grep -c '^uatest-') ملف من التيست"
  log "uatest: done"
}
sweep495_phase() {
  install_release_apk
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 6; clear_overlays || true; dump
  # شاشة أول تشغيل: «تخطّي» مش في قايمة clear_overlays (بتدوّر على «تخطى دلوقتي»).
  tap "تخطّي" >/dev/null 2>&1 || tap "تخطى" >/dev/null 2>&1 || log "sweep: شاشة أول تشغيل مش ظاهرة"
  sleep 3; clear_overlays || true; dump
  raw_shot "sw1-home"
  log "sweep: الرئيسية — $(texts 2>/dev/null | head -30 | tr '\n' ' ')"
  # المصروفات من كارت الرئيسية
  if tap "مصروفاتك" || tap "مصروفات اليوم"; then
    sleep 4; clear_overlays || true; dump
    raw_shot "sw2-expenses"
    log "sweep: المصروفات — $(texts 2>/dev/null | head -26 | tr '\n' ' ')"
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
  else
    log "sweep: كارت المصروفات مش في الشجرة"
  fi
  # صلاتك → المصحف/التلاوة
  navtab prayer >/dev/null 2>&1 || log "sweep: تاب صلاتك مش اتفتح"
  sleep 3; clear_overlays || true; dump
  raw_shot "sw3-prayer"
  log "sweep: صلاتك — $(texts 2>/dev/null | head -26 | tr '\n' ' ')"
  if tap "المصحف" || tap "مصحف"; then
    sleep 6; clear_overlays || true; dump
    raw_shot "sw4-mushaf"
    log "sweep: المصحف — $(texts 2>/dev/null | head -26 | tr '\n' ' ')"
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
  else
    log "sweep: مدخل المصحف مش في الشجرة"
  fi
  # حسابي → أي إعدادات/ودجتس
  navtab account >/dev/null 2>&1 || log "sweep: تاب حسابي مش اتفتح"
  sleep 3; clear_overlays || true; dump
  raw_shot "sw5-account"
  log "sweep: حسابي — $(texts 2>/dev/null | head -30 | tr '\n' ' ')"
  if tap "الإعدادات" || tap "إعدادات" || tap "الودجتس" || tap "ودجتس"; then
    sleep 4; clear_overlays || true; dump
    raw_shot "sw6-settings"
    log "sweep: الإعدادات — $(texts 2>/dev/null | head -30 | tr '\n' ' ')"
  else
    log "sweep: مفيش مدخل إعدادات/ودجتس في الشجرة"
  fi
  # مواصلات (فيه ودجت الرحلات بيقرا منها)
  navtab transit >/dev/null 2>&1 || log "sweep: تاب مواصلات مش اتفتح"
  sleep 3; clear_overlays || true; dump
  raw_shot "sw7-transit"
  log "sweep: مواصلات — $(texts 2>/dev/null | head -26 | tr '\n' ' ')"
  # الرئيسية تاني: الودجتس بتقرا منها
  navtab home >/dev/null 2>&1 || log "sweep: تاب الرئيسية مش اتفتح"
  sleep 3; clear_overlays || true; dump
  raw_shot "sw8-home-again"
  log "sweep: الرئيسية تاني — $(texts 2>/dev/null | head -30 | tr '\n' ' ')"
  { echo "--- كراشات أثناء اللفّة ---"; adb logcat -d 2>/dev/null | grep -iE 'FATAL|AndroidRuntime.*eg.rafeeq' | tail -20; } > "$OUT/sweep-crash.txt" 2>&1 || true
  log "sweep: كراشات — $(wc -l < "$OUT/sweep-crash.txt" 2>/dev/null || echo 0) سطر"
  log "sweep: done"
}
home3_phase() {
  install_release_apk
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  local n=0 label c drop
  for label in "مواقيت الصلاة" "إذاعة القرآن" "مصروفاتك"; do
    n=$((n+1))
    open_widgets_picker
    c=$(widget_center "$label")
    if [ -z "$c" ]; then
      adb shell input swipe 585 1900 585 900 600 >/dev/null 2>&1; sleep 2; dump
      c=$(widget_center "$label")
    fi
    if [ -z "$c" ]; then log "home3: كارت «$label» مش في الشجرة"; raw_shot "home3-miss-$n"; continue; fi
    set -- $c
    case "$n" in 1) drop=700 ;; 2) drop=1450 ;; *) drop=2150 ;; esac
    log "home3: بنسحب «$label» من ($1,$2) لـ(585,$drop)"
    drag_hold "$1" "$2" 585 "$drop"
    sleep 5; clear_overlays || true; dump
    raw_shot "home3-after-$n"
    { echo "--- الهوم بعد $n ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/home3-after-$n.txt" 2>&1 || true
    log "home3: الهوم بعد $n — $(texts 2>/dev/null | head -30 | tr '\n' ' ')"
  done
  adb shell input keyevent 3 >/dev/null 2>&1; sleep 2; clear_overlays || true
  raw_shot "home3-all-1"
  sleep 1
  raw_shot "home3-all-2"
  dump
  { echo "--- الهوم التلاتة ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g'; } > "$OUT/home3-home.txt" 2>&1 || true
  log "home3: الهوم — $(texts 2>/dev/null | head -44 | tr '\n' ' ')"
  # مقاس ٤×١: ضغط مطوّل على ودجت الصلاة، وبعدين سحب المقبض السفلي لفوق.
  local wb
  wb=$(python3 - /tmp/ui.xml <<'PYW'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
best = None
for n in root.iter('node'):
    t = (n.get('text') or '') + ' ' + (n.get('content-desc') or '')
    if not any(k in t for k in ('مصروفات اليوم', 'من ميزانية', 'لسه مفيش مصروفات')):
        continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m:
        continue
    x1, y1, x2, y2 = map(int, m.groups())
    if best is None:
        best = [x1, y1, x2, y2]
    else:
        best = [min(best[0], x1), min(best[1], y1), max(best[2], x2), max(best[3], y2)]
if best:
    print((best[0] + best[2]) // 2, (best[1] + best[3]) // 2, best[3])
PYW
)
  if [ -n "$wb" ]; then
    set -- $wb
    log "home3: ودجت المصروفات عند ($1,$2) وقاعه $3 — بنضغط مطوّل للـresize"
    adb shell input swipe "$1" "$2" "$1" "$2" 1500 >/dev/null 2>&1
    sleep 3; clear_overlays || true; dump
    raw_shot "home3-resize-handles"
    { echo "--- مقابض التحجيم ---"; grep -o 'content-desc="[^"]*"[^>]*bounds="[^"]*"' /tmp/ui.xml | head -20; } > "$OUT/home3-resize-handles.txt" 2>&1 || true
    log "home3: بعد الضغط المطوّل — $(texts 2>/dev/null | head -20 | tr '\n' ' ')"
    local hy=$(( $3 - 8 ))
    drag_hold "$1" "$hy" "$1" $(( hy - 260 ))
    sleep 3; clear_overlays || true; dump
    raw_shot "home3-expenses-4x1"
    log "home3: بعد التحجيم — $(texts 2>/dev/null | head -30 | tr '\n' ' ')"
  else
    log "home3: مفيش ودجت مصروفات على الهوم للتحجيم"
  fi
  log "home3: done"
}
widget8_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  shoot_widget_previews dark
  shoot_widget_previews light
  log "widget8: done"
}
cities2_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  tap "القطارات" >/dev/null 2>&1 || log "cities2: تاب القطارات مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  local t opened=0
  for t in "محطة القيام" "القاهرة" "اختار محطة" "محطة النزول"; do
    if tap "$t" >/dev/null 2>&1; then opened=1; log "cities2: دوسنا «$t»"; break; fi
  done
  [ "$opened" = 0 ] && log "cities2: مفيش صف محطة في الشجرة"
  sleep 4; clear_overlays || true; dump
  raw_shot "cities2-list"
  cp /tmp/ui.xml "$OUT/cities2-list.xml" 2>/dev/null || true
  log "cities2: القايمة — $(texts 2>/dev/null | head -50 | tr '\n' ' ')"
  { echo "--- قايمة المحطات ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -120; } > "$OUT/cities2-list.txt" 2>&1 || true
  log "cities2: done"
}
dates_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  local lang
  for lang in ar en; do
    set_lang light $lang
    restart_home; sleep 5; clear_overlays || true
    navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
    tap "القطارات" >/dev/null 2>&1 || tap "Trains" >/dev/null 2>&1 || log "dates($lang): تاب القطارات مش في الشجرة"
    sleep 4; clear_overlays || true; dump
    log "dates($lang): تاب القطارات — $(texts 2>/dev/null | head -14 | tr '\n' ' ')"
    local d opened=0
    for d in "يوم السفر" "يوم السفر: النهارده" "النهارده" "التاريخ" "Travel date" "Today"; do
      if tap "$d" >/dev/null 2>&1; then opened=1; log "dates($lang): دوسنا «$d»"; break; fi
    done
    [ "$opened" = 0 ] && log "dates($lang): مفيش منتقي تاريخ في الشجرة"
    sleep 4; clear_overlays || true; dump
    raw_shot "dates-$lang"
    cp /tmp/ui.xml "$OUT/dates-$lang.xml" 2>/dev/null || true
    log "dates($lang): المنتقي — $(texts 2>/dev/null | head -40 | tr '\n' ' ')"
    { echo "--- منتقي $lang ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -90; } > "$OUT/dates-$lang.txt" 2>&1 || true
    local arrow
    arrow=$(python3 - /tmp/ui.xml <<'PYA'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
cands = []
for n in root.iter('node'):
    if (n.get('clickable') or '') != 'true':
        continue
    desc = (n.get('content-desc') or '') + ' ' + (n.get('text') or '')
    b = n.get('bounds') or ''
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', b)
    if not m:
        continue
    x1, y1, x2, y2 = map(int, m.groups())
    if y1 > 900 or (y2 - y1) > 260:
        continue
    cands.append((y1, x1, desc.strip(), (x1 + x2) // 2, (y1 + y2) // 2))
cands.sort()
for c in cands[:6]:
    print('|'.join(str(v) for v in c))
PYA
)
    echo "$arrow" > "$OUT/dates-$lang-arrows.txt" 2>&1 || true
    log "dates($lang): أزرار سطر العنوان — $(echo "$arrow" | tr '\n' ' ; ')"
    local first
    first=$(echo "$arrow" | head -1)
    if [ -n "$first" ]; then
      local cx cy
      cx=$(echo "$first" | cut -d'|' -f4); cy=$(echo "$first" | cut -d'|' -f5)
      log "dates($lang): بندوس على أول زرار في سطر العنوان ($cx,$cy) — «$(echo "$first" | cut -d'|' -f3)»"
      adb shell input tap "$cx" "$cy" >/dev/null 2>&1 || true
      sleep 3; clear_overlays || true; dump
      raw_shot "dates-$lang-next"
      cp /tmp/ui.xml "$OUT/dates-$lang-next.xml" 2>/dev/null || true
      log "dates($lang): بعد دوسة الشهر — $(texts 2>/dev/null | head -20 | tr '\n' ' ')"
      { echo "--- بعد دوسة السهم $lang ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -20; } > "$OUT/dates-$lang-next.txt" 2>&1 || true
    else
      log "dates($lang): مفيش زرار في سطر العنوان — مش هدوس"
    fi
    adb shell input keyevent 4 >/dev/null 2>&1; sleep 2
  done
  log "dates: done"
}
filter1_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  tap "القطارات" >/dev/null 2>&1 || log "filter1: تاب القطارات مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  log "filter1: تاب القطارات — $(texts 2>/dev/null | head -12 | tr '\n' ' ')"
  tap "اختار محطة" >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
  local c
  for c in "القاهرة" "الجيزة" "الإسكندرية" "طنطا"; do tap "$c" >/dev/null 2>&1 && break; done
  sleep 2; dump
  tap "اختار محطة" >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
  for c in "الإسكندرية" "الجيزة" "طنطا" "القاهرة"; do tap "$c" >/dev/null 2>&1 && break; done
  sleep 2; dump
  log "filter1: الفورم — $(texts 2>/dev/null | head -12 | tr '\n' ' ')"
  tap "اعرض القطارات" >/dev/null 2>&1 || tap "اعرض الرحلات" >/dev/null 2>&1 || tap "Show trains" >/dev/null 2>&1 || log "filter1: زرار اعرض الرحلات مش في الشجرة"
  local w=0
  while [ "$w" -lt 8 ]; do
    dump; grep -qE 'رحلة|رحلات|الأسعار|الترتيب|فلتر' /tmp/ui.xml 2>/dev/null && break; sleep 4; w=$((w + 1))
  done
  clear_overlays || true; dump
  log "filter1: النتايج — $(texts 2>/dev/null | head -18 | tr '\n' ' ')"
  local f
  for f in "فلتر" "الفلتر" "تصفية" "ترتيب" "الترتيب" "فرز" "الأقرب مغادرة" "القيام: أي وقت"; do
    if tap "$f" >/dev/null 2>&1; then log "filter1: دوسنا «$f»"; break; fi
  done
  sleep 4; clear_overlays || true; dump
  raw_shot "filter1-sheet"
  cp /tmp/ui.xml "$OUT/filter1-sheet.xml" 2>/dev/null || true
  log "filter1: الشيت — $(texts 2>/dev/null | head -34 | tr '\n' ' ')"
  { echo "--- شيت الفلترة ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -80; } > "$OUT/filter1-sheet.txt" 2>&1 || true
  log "filter1: done"
}
trans4_phase() {
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  log "trans4: المواصلات — $(texts 2>/dev/null | head -10 | tr '\n' ' ')"
  tap "القطارات" >/dev/null 2>&1 || log "trans4: تاب القطارات مش في الشجرة"
  sleep 4; clear_overlays || true; dump
  log "trans4: تاب القطارات — $(texts 2>/dev/null | head -14 | tr '\n' ' ')"
  # (٣) قايمة المحطات/المدن من خانة «من»
  if tap "اختار محطة" >/dev/null 2>&1; then
    sleep 4; clear_overlays || true; dump
    raw_shot "trans4-cities"
    cp /tmp/ui.xml "$OUT/trans4-cities.xml" 2>/dev/null || true
    log "trans4: قايمة المحطات — $(texts 2>/dev/null | head -40 | tr '\n' ' ')"
    { echo "--- قايمة المحطات ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -60; } > "$OUT/trans4-cities.txt" 2>&1 || true
  else
    log "trans4: خانة «اختار محطة» مش في الشجرة"
  fi
  # اختيار مدينة القيام
  local c picked=""
  for c in "القاهرة" "الجيزة" "الإسكندرية" "طنطا" "أسيوط" "المنصورة"; do
    if tap "$c" >/dev/null 2>&1; then picked="$c"; break; fi
  done
  log "trans4: القيام = «${picked:-مفيش}»"
  sleep 3; clear_overlays || true; dump
  # خانة «إلى»
  tap "اختار محطة" >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
  local c2 picked2=""
  for c2 in "الإسكندرية" "الجيزة" "طنطا" "أسيوط" "المنصورة" "القاهرة"; do
    if tap "$c2" >/dev/null 2>&1; then picked2="$c2"; break; fi
  done
  log "trans4: الوصول = «${picked2:-مفيش}»"
  sleep 3; clear_overlays || true; dump
  # (١) النتايج
  tap "اعرض القطارات" >/dev/null 2>&1 || tap "اعرض الرحلات" >/dev/null 2>&1 || tap "Show trains" >/dev/null 2>&1 || log "trans4: زرار اعرض الرحلات مش في الشجرة"
  local w=0
  while [ "$w" -lt 8 ]; do
    dump
    grep -qE 'رحلة|رحلات|الأسعار|الأسرع|الترتيب|فلتر' /tmp/ui.xml 2>/dev/null && break
    sleep 4; w=$((w + 1))
  done
  clear_overlays || true
  raw_shot "trans4-results"
  cp /tmp/ui.xml "$OUT/trans4-results.xml" 2>/dev/null || true
  log "trans4: النتايج — $(texts 2>/dev/null | head -22 | tr '\n' ' ')"
  # (٢) شيت الفلترة
  local f opened=0
  for f in "فلتر" "الفلتر" "تصفية" "ترتيب" "الترتيب" "فرز" "الأقرب مغادرة" "القيام: أي وقت"; do
    if tap "$f" >/dev/null 2>&1; then opened=1; log "trans4: دوسنا «$f»"; break; fi
  done
  [ "$opened" = 0 ] && log "trans4: مفيش عنصر فلتر/ترتيب في الشجرة"
  sleep 4; clear_overlays || true; dump
  raw_shot "trans4-filter"
  cp /tmp/ui.xml "$OUT/trans4-filter.xml" 2>/dev/null || true
  log "trans4: شيت الفلتر — $(texts 2>/dev/null | head -30 | tr '\n' ' ')"
  { echo "--- شيت الفلتر ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -60; } > "$OUT/trans4-filter.txt" 2>&1 || true
  # اقفل الشيت بالرجوع
  adb shell input keyevent 4 >/dev/null 2>&1; sleep 2; clear_overlays || true; dump
  # (٤) منتقي التاريخ
  local d opened_d=0
  for d in "يوم السفر" "يوم السفر: النهارده" "النهارده" "التاريخ"; do
    if tap "$d" >/dev/null 2>&1; then opened_d=1; log "trans4: دوسنا «$d»"; break; fi
  done
  [ "$opened_d" = 0 ] && log "trans4: مفيش منتقي تاريخ في الشجرة"
  sleep 4; clear_overlays || true; dump
  raw_shot "trans4-date"
  cp /tmp/ui.xml "$OUT/trans4-date.xml" 2>/dev/null || true
  log "trans4: منتقي التاريخ — $(texts 2>/dev/null | head -40 | tr '\n' ' ')"
  { echo "--- منتقي التاريخ ---"; grep -o 'text="[^"]*"' /tmp/ui.xml | sed 's/text=//;s/"//g' | head -80; } > "$OUT/trans4-date.txt" 2>&1 || true
  log "trans4: done"
}
ms1miss_phase() {
  set_lang light ar
  net_on
  printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string><string name="rafeeq_last_mushaf_page">1</string><string name="rfq_wird_last_read">1</string></map>' > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  restart_home; sleep 5; clear_overlays || true
  navtab prayer >/dev/null 2>&1 || tap "صلاتك" >/dev/null 2>&1 || true; sleep 4
  scroll_top >/dev/null 2>&1 || true; sleep 2; dump
  if ! grep -qE 'المصحف كامل|كمّل من هنا|صفحة محفوظة أوفلاين|استكمال القراءة|المصحف ناقص' /tmp/ui.xml 2>/dev/null; then
    tapx "المصحف" >/dev/null 2>&1 || true; sleep 6; dump
  fi
  tap "كمّل تحميل المصحف" >/dev/null 2>&1 || tap "كمّل من هنا" >/dev/null 2>&1 || true
  local i=0 n=0
  while [ "$i" -lt 36 ]; do
    n=$(pages_count); [ "${n:-0}" -ge 604 ] && [ "$(ayahinfo_bytes)" -gt 100000 ] && break
    sleep 5; i=$((i + 1))
  done
  log "ms1miss: التنزيل — $n صفحة · ayahinfo=$(ayahinfo_bytes)"
  net_off
  local d
  for d in $(seq 1 34); do
    adb shell run-as "$PKG" rm -f "files/mushaf/pages/$(printf '%03d' "$d").png" >/dev/null 2>&1 || true
  done
  log "ms1miss: بعد الحذف — $(pages_count) صفحة · $(netstate)"
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  restart_home; sleep 4; clear_overlays || true
  navtab prayer >/dev/null 2>&1 || true; sleep 4; scroll_top >/dev/null 2>&1 || true; sleep 2; dump
  if ! grep -qE 'المصحف كامل|كمّل من هنا|صفحة محفوظة أوفلاين|استكمال القراءة|المصحف ناقص' /tmp/ui.xml 2>/dev/null; then
    tapx "المصحف" >/dev/null 2>&1 || true; sleep 6; dump
  fi
  raw_shot "ms1miss-card"
  cp /tmp/ui.xml "$OUT/ms1miss-card.xml" 2>/dev/null || true
  log "ms1miss: الكارت — $(texts 2>/dev/null | head -14 | tr '\n' ' ')"
  apk_proof || { log "ms1miss: الرن مرفوض — APK proof failed"; LAST_EXPECT_OK=0; return 1; }
  assert_incomplete_card "ms1miss-card" || { log "ms1miss: الرن مرفوض — card assertion failed"; return 1; }
  local tapped=""
  if tapres "mushaf_continue" >/dev/null 2>&1; then tapped="tag:mushaf_continue"; fi
  if [ -z "$tapped" ]; then tap "كمّل من هنا" >/dev/null 2>&1 && tapped="نص"; fi
  log "ms1miss: دوسة واحدة على «${tapped:-مفيش}»"
  sleep 3; dump
  if grep -qF 'GOT IT' /tmp/ui.xml 2>/dev/null; then tapx "GOT IT" >/dev/null 2>&1 || true; sleep 2; dump; fi
  raw_shot "ms1miss-reader"
  cp /tmp/ui.xml "$OUT/ms1miss-reader.xml" 2>/dev/null || true
  log "ms1miss: بعد الضغطة — $(texts 2>/dev/null | head -20 | tr '\n' ' ')"
  { echo "--- ms1miss بعد الضغطة (صفحة ١ ناقصة) ---"
    for w in "المصحف ناقص" "نزّل باقي الصفحات" "باقي الصفحات" "تحقّق من الاتصال" "حاول تاني" "نزّل" "تحميل" "mushaf_reader" "صفحة [0-9]+ من المصحف"; do
      echo "$w = $(grep -cE "$w" /tmp/ui.xml 2>/dev/null || echo 0)"; done; } | tee "$OUT/ms1miss-verdict.txt" || true
  adb shell input swipe 585 1700 585 1100 300 >/dev/null 2>&1 || true; sleep 2; dump
  raw_shot "ms1miss-reader-2"
  cp /tmp/ui.xml "$OUT/ms1miss-reader-2.xml" 2>/dev/null || true
  log "ms1miss: بعد تمرير خفيف — $(texts 2>/dev/null | head -20 | tr '\n' ' ')"
  { echo "--- ms1miss بعد التمرير ---"
    for w in "المصحف ناقص" "نزّل باقي الصفحات" "حاول تاني" "mushaf_reader"; do
      echo "$w = $(grep -cE "$w" /tmp/ui.xml 2>/dev/null || echo 0)"; done; } | tee -a "$OUT/ms1miss-verdict.txt" || true
  log "ms1miss: done"
}
ms3taps_phase() {
  set_lang light ar
  net_on
  printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string><string name="rafeeq_last_mushaf_page">1</string><string name="rfq_wird_last_read">1</string></map>' > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  restart_home; sleep 5; clear_overlays || true
  navtab prayer >/dev/null 2>&1 || tap "صلاتك" >/dev/null 2>&1 || true; sleep 4
  scroll_top >/dev/null 2>&1 || true; sleep 2; dump
  if ! grep -qE 'المصحف كامل|كمّل من هنا|صفحة محفوظة أوفلاين|استكمال القراءة' /tmp/ui.xml 2>/dev/null; then
    tapx "المصحف" >/dev/null 2>&1 || true; sleep 6; dump
  fi
  tap "كمّل تحميل المصحف" >/dev/null 2>&1 || tap "كمّل من هنا" >/dev/null 2>&1 || true
  local i=0 n=0
  while [ "$i" -lt 36 ]; do
    n=$(pages_count); [ "${n:-0}" -ge 604 ] && [ "$(ayahinfo_bytes)" -gt 100000 ] && break
    sleep 5; i=$((i + 1))
  done
  log "ms3taps: التنزيل — $n صفحة · ayahinfo=$(ayahinfo_bytes)"
  net_off
  local d
  for d in $(seq 5 38); do
    adb shell run-as "$PKG" rm -f "files/mushaf/pages/$(printf '%03d' "$d").png" >/dev/null 2>&1 || true
  done
  log "ms3taps: بعد الحذف — $(pages_count) صفحة (المطلوب 570) · $(netstate)"
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  restart_home; sleep 4; clear_overlays || true
  navtab prayer >/dev/null 2>&1 || true; sleep 4; scroll_top >/dev/null 2>&1 || true; sleep 2; dump
  if ! grep -qE 'المصحف كامل|كمّل من هنا|صفحة محفوظة أوفلاين|استكمال القراءة' /tmp/ui.xml 2>/dev/null; then
    tapx "المصحف" >/dev/null 2>&1 || true; sleep 6; dump
  fi
  raw_shot "ms3taps-0-card"
  cp /tmp/ui.xml "$OUT/ms3taps-0-card.xml" 2>/dev/null || true
  apk_proof || { log "ms3taps: الرن مرفوض — APK proof failed"; LAST_EXPECT_OK=0; return 1; }
  assert_incomplete_card "ms3taps-card" || { log "ms3taps: الرن مرفوض — card assertion failed"; return 1; }
  log "ms3taps: (٠) الكارت — $(texts 2>/dev/null | head -14 | tr '\n' ' ')"
  # (١) «كمّل تحميل المصحف»
  tap "كمّل تحميل المصحف" >/dev/null 2>&1 && log "ms3taps: (١) دوسنا «كمّل تحميل المصحف»" || log "ms3taps: (١) الزرار مش في الشجرة"
  sleep 3; dump
  raw_shot "ms3taps-1-download"
  cp /tmp/ui.xml "$OUT/ms3taps-1-download.xml" 2>/dev/null || true
  log "ms3taps: (١) بعد الدوسة — $(texts 2>/dev/null | head -16 | tr '\n' ' ')"
  { echo "--- (١) كمّل تحميل المصحف ---"
    for w in "المصحف ناقص" "نزّل باقي الصفحات" "تحقّق من الاتصال" "تحقق من الاتصال" "Viewing full screen" "صفحة [0-9]+ من المصحف" "بيتحمّل" "جارٍ التحميل" "تحميل"; do
      echo "$w = $(grep -cE "$w" /tmp/ui.xml 2>/dev/null || echo 0)"; done; } | tee "$OUT/ms3taps-1-verdict.txt" || true
  # رجوع للكارت
  local b=0
  for b in 1 2; do dump; grep -qF 'كمّل من هنا' /tmp/ui.xml 2>/dev/null && break; adb shell input keyevent 4 >/dev/null 2>&1; sleep 2; done
  dump; log "ms3taps: رجعنا للكارت؟ — $(texts 2>/dev/null | head -6 | tr '\n' ' ')"
  # (١ب) «كمّل من هنا» — بالتاج الأول (mushaf_continue) وبعدين بالنص
  dump
  if tapres "mushaf_continue" >/dev/null 2>&1; then
    log "ms3taps: (١ب) دوسنا بالتاج mushaf_continue"
  elif tap "كمّل من هنا" >/dev/null 2>&1; then
    log "ms3taps: (١ب) دوسنا «كمّل من هنا» بالنص (التاج مش في الشجرة)"
  else
    log "ms3taps: (١ب) «كمّل من هنا» مش في الشجرة"
  fi
  sleep 3; dump
  if grep -qF 'GOT IT' /tmp/ui.xml 2>/dev/null; then tapx "GOT IT" >/dev/null 2>&1 || true; sleep 2; dump; fi
  raw_shot "ms3taps-1b-reader"
  cp /tmp/ui.xml "$OUT/ms3taps-1b-reader.xml" 2>/dev/null || true
  log "ms3taps: (١ب) بعد الضغطة — $(texts 2>/dev/null | head -18 | tr '\n' ' ')"
  { echo "--- (١ب) كمّل من هنا ---"
    for w in "mushaf_reader" "المصحف ناقص" "ناقص 34" "نزّل باقي الصفحات" "تحقّق من الاتصال" "Viewing full screen" "صفحة [0-9]+ من المصحف"; do
      echo "$w = $(grep -cE "$w" /tmp/ui.xml 2>/dev/null || echo 0)"; done; } | tee "$OUT/ms3taps-1b-verdict.txt" || true
  # (main، ٢٥ ديسمبر ٩:٣٢) خطوة «انتقال سريع» اتشالت: الدوسة على العنوان مش بتفتح القايمة،
  # والشجرة بقت الرئيسية والرجوع طلّعنا للانشر (رن 51835207308). مش عايزين ضجة من دوسة فاشلة.
  # (٣) «التفسير الميسر»
  if tap "التفسير الميسر" >/dev/null 2>&1; then log "ms3taps: (٣) دوسنا «التفسير الميسر»"; else log "ms3taps: (٣) «التفسير الميسر» مش في الشجرة"; fi
  sleep 4; dump
  raw_shot "ms3taps-3-tafsir"
  cp /tmp/ui.xml "$OUT/ms3taps-3-tafsir.xml" 2>/dev/null || true
  log "ms3taps: (٣) بعد الدوسة — $(texts 2>/dev/null | head -18 | tr '\n' ' ')"
  { echo "--- (٣) التفسير الميسر ---"
    for w in "المصحف ناقص" "نزّل باقي الصفحات" "تحقّق من الاتصال" "تحقق من الاتصال" "Viewing full screen" "صفحة [0-9]+ من المصحف" "تفسير"; do
      echo "$w = $(grep -cE "$w" /tmp/ui.xml 2>/dev/null || echo 0)"; done; } | tee "$OUT/ms3taps-3-verdict.txt" || true
  log "ms3taps: done"
}
mushaf_state_phase() { # mushaf_state_phase <a|b|c>
  local st=$1
  set_lang light ar
  net_on
  # (main، ٢٥ ديسمبر) رن 51821864570: القارئ ما فتحش في التجهيز أصلًا (ayahinfo=0 بعد ٦٠ ثانية، وصفر
  # صفحات)، فالدوسة اللي بعده وقعت على الرئيسية وما كانتش اختبار خالص. التجهيز بقى بيكتب صفحة الاستئناف
  # زي الفلو القديم اللي اشتغل (wproof-mushaf-first)، وبيدوس «كمّل تحميل المصحف» لو ظهر، وبعدين يستنى
  # القاعدة تنزل فعلًا قبل ما يقطع الشبكة.
  printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string><string name="rafeeq_last_mushaf_page">604</string></map>' > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  restart_home; sleep 5; clear_overlays || true
  log "ms-$st: بداية — $(netstate) ayahinfo=$(ayahinfo_bytes)"
  # (main، ٢٥ ديسمبر) «متدوسش كمّل من هنا غير وإنت متأكد إنك على شاشة المصحف». بنتأكد الأول إن
  # كارت «المصحف كامل» في الشجرة؛ لو إحنا على الرئيسية بنكتب wrong screen ونقف، والرن مايتحسبش.
  navtab prayer >/dev/null 2>&1 || tap "صلاتك" >/dev/null 2>&1 || true; sleep 4
  scroll_top >/dev/null 2>&1 || true; sleep 2; dump
  if ! grep -qF 'المصحف كامل' /tmp/ui.xml 2>/dev/null; then
    tapx "المصحف" >/dev/null 2>&1 || tap "المصحف" >/dev/null 2>&1 || true; sleep 6; dump
  fi
  if ! grep -qF 'المصحف كامل' /tmp/ui.xml 2>/dev/null; then
    log "ms-$st: wrong screen — كارت المصحف مش في الشجرة: $(texts 2>/dev/null | head -12 | tr '\n' ' ')"
    raw_shot "ms-$st-wrongscreen" || true
    LAST_EXPECT_OK=0
    return 1
  fi
  log "ms-$st: على شيب المصحف ✓"
  # (main، ٢٥ ديسمبر) التنزيل: ١٠ دقايق، مش ٣ — والقارئ يتفتح الأول وبعدين نستنى الصفحات والقاعدة.
  tap "كمّل تحميل المصحف" >/dev/null 2>&1 && log "ms-$st: دوسنا «كمّل تحميل المصحف»" || log "ms-$st: زرار التحميل مش في الشجرة"
  sleep 8; dump
  open_mushaf_reader || log "ms-$st: القارئ مش اتفتح بعد بدء التحميل (مش هنعدّه كاختبار)"
  ayahinfo_wait 120 5 || log "ms-$st: قاعدة الآيات ماوصلتش في ١٠ دقايق ($(ayahinfo_bytes))"
  { echo "--- ayahinfo bytes: $(ayahinfo_bytes) ---"; adb shell run-as "$PKG" ls -laR files cache databases shared_prefs 2>&1; } > "$OUT/ms-$st-datatree.txt" 2>&1 || true
  log "ms-$st: شجرة الداتا — $(wc -l < "$OUT/ms-$st-datatree.txt" 2>/dev/null || echo 0) سطر · ayahinfo=$(ayahinfo_bytes)"
  exit_full_screen || true
  case "$st" in
    a)
      net_off
      log "ms-a: قاعدة موجودة=$(ayahinfo_bytes) · $(netstate)"
      adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
      restart_home; sleep 4; clear_overlays || true
      open_mushaf_reader || log "ms-a: القارئ مش اتفتح بعد قطع الشبكة"
      press_and_shot ms-a
      ;;
    b)
      adb shell run-as "$PKG" rm -f files/mushaf/ayahinfo/ayahinfo_1280.db files/mushaf/ayahinfo/ayahinfo_1280.db.tmp >/dev/null 2>&1
      adb shell run-as "$PKG" chmod 500 files/mushaf/ayahinfo >/dev/null 2>&1 || true
      net_off
      log "ms-b: قاعدة=$(ayahinfo_bytes) · $(netstate)"
      adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
      restart_home; sleep 4; clear_overlays || true
      open_mushaf_reader || log "ms-b: القارئ مش اتفتح"
      press_and_shot ms-b
      ;;
    c)
      adb shell run-as "$PKG" rm -f files/mushaf/ayahinfo/ayahinfo_1280.db files/mushaf/ayahinfo/ayahinfo_1280.db.tmp >/dev/null 2>&1
      net_on
      log "ms-c: قاعدة=$(ayahinfo_bytes) · $(netstate)"
      adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
      restart_home; sleep 4; clear_overlays || true
      open_mushaf_reader || log "ms-c: القارئ مش اتفتح"
      press_and_shot ms-c
      ;;
  esac
  log "ms-$st: done"
}
# (main، ٢٥ ديسمبر) مقارنة فلتر المواصلات قبل/بعد على الفلتر الموحّد: نفس الحالة بالظبط في
# الرنّين (فاتح · ٣٩٠dp · بحث واحد · نفس التمرير · نفس الانتظار). مفيش كتابة عربي: `input text` ASCII بس،
# فالدوس بالاسم: خانة المكان (لو فتحت قايمة) أو شرائح المحافظة، ولو الاتنين ما اشتغلوش الفاز بيسجّل
# الشجرة وبس — ومش بيصوّر لقطة مضلّلة.
filtercmp_phase() { # filtercmp_phase <before|after>
  local tag=${1:-before}
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  log "filter-$tag: شاشة المواصلات — $(texts 2>/dev/null | head -8 | tr '\n' ' ')"
  if tap "من مكان لمكان" >/dev/null 2>&1 || tap "اقترح خط مواصلات" >/dev/null 2>&1; then
    sleep 4; clear_overlays || true; dump
    log "filter-$tag: بعد فتح البحث — $(texts 2>/dev/null | head -10 | tr '\n' ' ')"
  else
    log "filter-$tag: زرار البحث مش موجود — الشاشة: $(texts 2>/dev/null | head -10 | tr '\n' ' ')"
  fi
  # (١) دوس على خانة المكان من غير كتابة، وشوف لو فتحت قايمة أماكن
  tapclass EditText >/dev/null 2>&1 || true; sleep 4; dump
  log "filter-$tag: بعد دوسة الخانة — $(texts 2>/dev/null | head -14 | tr '\n' ' ')"
  local picked=0 c
  for c in "القاهرة" "الجيزة" "الإسكندرية" "القاهره"; do
    if tap "$c" >/dev/null 2>&1; then log "filter-$tag: اتختار «$c»"; picked=1; sleep 4; break; fi
  done
  [ "$picked" = 0 ] && log "filter-$tag: مفيش قايمة أماكن ولا شرائح محافظة في الشجرة — مفيش دوس"
  sleep 3; clear_overlays || true; dump
  # (٢) نتايج؟ استنى لحد ٣٠ ثانية
  local w=0
  while [ "$w" -lt 6 ]; do
    dump
    grep -qE 'رحلة|رحلات|خطوط|نتائج|الأسرع|الأرخص|الترتيب' /tmp/ui.xml 2>/dev/null && break
    sleep 5; w=$((w + 1))
  done
  log "filter-$tag: بعد البحث — $(texts 2>/dev/null | head -14 | tr '\n' ' ')"
  raw_shot "filter-$tag"
  # (٣) افتح قائمة الترتيب/الفلتر بالاسم
  local f
  for f in "الترتيب" "ترتيب" "فلتر" "الفلتر" "فرز" "الأسرع" "الأرخص"; do
    if tap "$f" >/dev/null 2>&1; then log "filter-$tag: «$f» اتضغط — بنصوّر القائمة"; sleep 3; raw_shot "filter-$tag-open"; return 0; fi
  done
  log "filter-$tag: مفيش عنصر ترتيب/فلتر في الشجرة — الشاشة: $(texts 2>/dev/null | head -16 | tr '\n' ' ')"
  return 0
}
# (main، ٢٥ ديسمبر) مقارنة كتالوج الأتوبيس قبل/بعد — كله دوس بالاسم، مفيش كتابة عربي.
# المطلوب إثباته: سقف الـ٨ اتشال. بنصوّر أول الكتالوج وآخره (بعد تمرير) على نفس المحافظة،
# ونسجّل نص الشجرة في كل خطوة عشان الفشل يقول سببه بدل لقطة مضلّلة.
buscmp_phase() { # buscmp_phase <before|after>
  local tag=${1:-before}
  adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  navtab transit >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  log "bus-$tag: المواصلات — $(texts 2>/dev/null | head -10 | tr '\n' ' ')"
  # الكتالوج جوّه تاب «سوبر جيت» (TransitCatalogScreens.kt) — أو «النقل العام» على لوحة المقاعد
  tap "سوبر جيت" >/dev/null 2>&1 || tap "النقل العام" >/dev/null 2>&1 || tap "الأتوبيس" >/dev/null 2>&1 || true
  sleep 6; clear_overlays || true; dump
  log "bus-$tag: بعد تاب الأتوبيس — $(texts 2>/dev/null | head -14 | tr '\n' ' ')"
  # شرائح المحافظات: «كل المحافظات» الأول، وبعدها القاهرة
  tap "كل المحافظات" >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
  log "bus-$tag: بعد «كل المحافظات» — $(texts 2>/dev/null | head -16 | tr '\n' ' ')"
  tap "القاهرة" >/dev/null 2>&1 || true; sleep 5; clear_overlays || true; dump
  log "bus-$tag: بعد «القاهرة» — $(texts 2>/dev/null | head -16 | tr '\n' ' ')"
  # (main، ٢٥ ديسمبر) رن 51823543948: الكتالوج طلع **مطوي** — «أسعار أتوبيسات جو باص وسوبر جيت ليوم
  # 26/12/2026 (عينة)» وبس، فالـ٨-cap ما اتقاسش خالص. بنفتح الأكورديون بالاسم، وبعدها نعدّ الشركات
  # من الشجرة نفسها ونسجّل نصها في ملف جانب اللقطة.
  tap_scrolling "أسعار أتوبيسات" >/dev/null 2>&1 || tap "أسعار أتوبيسات" >/dev/null 2>&1 || true
  sleep 4; clear_overlays || true; dump
  log "bus-$tag: بعد فتح الكتالوج — $(texts 2>/dev/null | head -30 | tr '\n' ' ')"
  { echo "--- كتالوج $tag — نص الشجرة ---"; grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/"//g'; } > "$OUT/bus-$tag-catalog.txt" 2>&1 || true
  raw_shot "bus-$tag-catalog"
  raw_shot "bus-$tag-top"
  # آخر القايمة: تمرير لحد ما الشجرة تثبت (٨ مرات)
  local i
  for i in 1 2 3 4 5 6 7 8; do
    adb shell input swipe 585 1900 585 700 300 >/dev/null 2>&1 || true; sleep 2; dump
  done
  clear_overlays || true
  log "bus-$tag: آخر القايمة — $(texts 2>/dev/null | tail -12 | tr '\n' ' ')"
  raw_shot "bus-$tag-end"
  log "bus-$tag: done"
}
mushafpress_phase() {
  set_lang light ar
  # Run 51390510477 proved the first draft wrong: in airplane mode the reader cannot open at all (the page image is
  # fetched on first use), so 170 photographed the worship tab behind a first-run sheet, 171 came out WRONG-SCREEN and
  # 172 was the qibla card. The two states have to be built, not waited for:
  #   1. with network, open the reader once so the page is cached and the coordinate DB lands;
  #   2. delete ONLY databases/ayahinfo_1280.db (MushafConfig.AYAHINFO_ARCHIVE_ENTRY) - the page stays;
  #   3. airplane mode, reopen: the page draws from cache, the hit test has no DB, and the long press must say so;
  #   4. network back, press again: the fetch the press started lands and the actions row opens.
  adb shell svc wifi enable >/dev/null 2>&1; adb shell svc data enable >/dev/null 2>&1
  restart_home; sleep 5; clear_overlays || true
  # (main, 24 Dec) enter_mushaf starts from the prayer tab: it tries the resume card then the mushaf chip,
  # and neither exists on home. mushaf_phase taps the prayer tab and the chip before the loop; without the
  # same two taps the loop spins on home and reports that the reader never opened (run 51624648637).
  tap "صلاتك" >/dev/null 2>&1 || true; sleep 3; dump
  tapx "المصحف" >/dev/null 2>&1 || tap "المصحف" >/dev/null 2>&1 || true; sleep 6
  enter_mushaf || log "mushafpress: القارئ مش اتفتح (مع الشبكة، التجهيز)"
  sleep 8
  if ! grep -qE 'صفحة [0-9٠-٩]+ من المصحف' /tmp/ui.xml 2>/dev/null; then dump; fi
  # (main، ٢٥ ديسمبر) «databases/ayahinfo_1280.db» اسم الدخلة جوه الأرشيف (MushafConfig.AYAHINFO_ARCHIVE_ENTRY)،
  # مش مسار على الجهاز: الملف الحقيقي files/mushaf/ayahinfo/ayahinfo_1280.db — نفس اللي db_size بيقراه.
  # الحذف القديم كان بيمسح مسار مش موجود، فحالة «بدون قاعدة» (١٧٠) مكانت بتتحقق أصلًا.
  log "mushafpress: ayahinfo bytes before=$(ayahinfo_bytes)"
  ayahinfo_wait 12 5 || log "mushafpress: القاعدة ماوصلتش قبل (أ) — الحجم $(ayahinfo_bytes)"
  adb shell run-as "$PKG" ls files/mushaf/ayahinfo 2>/dev/null | tee "$OUT/mushafpress-ayahinfo-before.txt" || true
  adb shell run-as "$PKG" rm -f files/mushaf/ayahinfo/ayahinfo_1280.db files/mushaf/ayahinfo/ayahinfo_1280.db.tmp >/dev/null 2>&1
  # قفل المجلد للكتابة: التنزيل التلقائي بيفشل والملف يفضل غايب حتى لو الشبكة رجعت بالغلط
  adb shell run-as "$PKG" chmod 500 files/mushaf/ayahinfo >/dev/null 2>&1 || true
  adb shell run-as "$PKG" ls files/mushaf/ayahinfo 2>/dev/null | tee "$OUT/mushafpress-ayahinfo-after.txt" || true
  log "mushafpress: ayahinfo bytes after delete=$(ayahinfo_bytes)"
  # (أ) page cached, coordinate DB gone, no network at all.
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  adb shell svc wifi disable >/dev/null 2>&1; adb shell svc data disable >/dev/null 2>&1
  sleep 2
  restart_home; sleep 4; clear_overlays || true
  tap "صلاتك" >/dev/null 2>&1 || true; sleep 3; dump
  tapx "المصحف" >/dev/null 2>&1 || tap "المصحف" >/dev/null 2>&1 || true; sleep 6
  enter_mushaf || {
    # (main، ٢٥ ديسمبر) الهيد الجديد بيرسم «كمّل تحميل المصحف» لما القاعدة ناقصة، والقارئ ما بيفتحش.
    # لازم اللوج يقول الشاشة اللي وقف عليها بدل «مش اتفتح» وخلاص.
    log "mushafpress: القارئ مش اتفتح (بدون شبكة، بعد حذف القاعدة) — الشاشة: $(grep -o 'text=\"[^\"]*\"' /tmp/ui.xml 2>/dev/null | sed 's/text=//;s/\"//g' | head -10 | tr '\n' ' ')"
    tap "كمّل من هنا" >/dev/null 2>&1 || true; sleep 6; dump
    grep -qE 'صفحة [0-9٠-٩]+ من المصحف' /tmp/ui.xml 2>/dev/null || log "mushafpress: «كمّل من هنا» ما فتحش القارئ كمان"
  }
  sleep 5; clear_overlays || true
  dump
  if grep -qE 'صفحة [0-9٠-٩]+ من المصحف' /tmp/ui.xml 2>/dev/null; then LAST_EXPECT_OK=1; else LAST_EXPECT_OK=0; fi
  # A long press is a swipe that does not move: same point, 900ms.
  # (main, 24 Dec) وملء الشاشة لازم يتقفل الأول: في الوضع ده الشجرة فيها canvas بس، والضغطة بتقع على
  # صفحة من غير طبقة الآيات، فما بتفتحش صف الإجراءات (رن 51630122865: 171 طلع مطابق لـ170).
  exit_full_screen || log "mushafpress: ملء الشاشة ما خرجش — الضغطة الطويلة على canvas"
  adb shell input swipe 585 1250 585 1250 900 >/dev/null 2>&1
  sleep 1
  raw_shot "170-mushaf-longpress-nodb"
  dump; cp /tmp/ui.xml "$OUT/170-mushaf-longpress-nodb.xml" 2>/dev/null || true
  log "mushafpress: (أ) القاعدة محذوفة — الصورة والـXML محفوظين"
  # (ب) network back: the press starts the fetch, and the row opens once it lands.
  adb shell svc wifi enable >/dev/null 2>&1; adb shell svc data enable >/dev/null 2>&1
  sleep 3
  exit_full_screen || log "mushafpress: ملء الشاشة ما خرجش (ب) — الضغطة الطويلة على canvas"
  adb shell run-as "$PKG" chmod 700 files/mushaf/ayahinfo >/dev/null 2>&1 || true
  adb shell input swipe 585 1250 585 1250 900 >/dev/null 2>&1
  ayahinfo_wait 12 5 || log "mushafpress: (ب) التنزيل ماوصلش — الحجم $(ayahinfo_bytes)"
  log "mushafpress: (ب) ayahinfo bytes after press=$(ayahinfo_bytes)"
  dump
  if grep -q 'استمع من هنا' /tmp/ui.xml 2>/dev/null; then LAST_EXPECT_OK=1; else LAST_EXPECT_OK=0; fi
  a1_shot "171-mushaf-longpress-menu"
  cp /tmp/ui.xml "$OUT/171-mushaf-longpress-menu.xml" 2>/dev/null || true
  tap "استمع من هنا" >/dev/null 2>&1 || log "mushafpress: استمع من هنا مش اتلقى"
  sleep 6
  raw_shot "172-mushaf-listen-from-here"
  dump; cp /tmp/ui.xml "$OUT/172-mushaf-listen-from-here.xml" 2>/dev/null || true
  log "mushafpress: done"
}

# adhkar1 (main, 23 Dec): the two screens the sweep never reached and that need no account.
#   الأذكار is section 3 of the worship screen (WorshipScreen.kt:81 «adhkar»), not a screen of its own, so the phase
#   opens the worship tab and taps the section by its name.
#   «الدعم» is not a screen: HomeRoute.kt:288 wires onSupport to onOpen("community"), so the support entry lands on the
#   community, and the message surface is the inbox behind the app-bar bell. The phase captures both, and the log says
#   which name went where, so nobody later mistakes the community for a support page that does not exist.
adhkar1_phase() {
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  expect_title "home" 'الرئيسية|اسأل رفيق|فاضل'
  navtab worship || log "adhkar1: تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true
  tapscroll "الأذكار" >/dev/null 2>&1 || log "adhkar1: قسم الأذكار مش اتلقى"
  sleep 4; clear_overlays || true
  expect_title "adhkar" 'الأذكار|ابحث في الأذكار|ذكر'
  a1_shot "180-adhkar-section"
  dump; cp /tmp/ui.xml "$OUT/180-adhkar-section.xml" 2>/dev/null || true
  restart_home; sleep 4; clear_overlays || true
  tap "الإشعارات" >/dev/null 2>&1 || tapx "الإشعارات" >/dev/null 2>&1 || log "adhkar1: زرار الإشعارات مش اتلقى"
  sleep 5; clear_overlays || true
  a1_shot "181-inbox"
  dump; cp /tmp/ui.xml "$OUT/181-inbox.xml" 2>/dev/null || true
  log "adhkar1: done (الدعم بيودّي على المجتمع — HomeRoute.kt:288، مفيش شاشة دعم منفصلة)"
}

# ============ dark4 (main, 24 Dec): أربع شاشات في مظهر واحد ============
# الطلب: الرئيسية والمواصلات والصلاة والخزنة، غامق، ومن هاش واحد. قبل كده الرئيسية والمواصلات
# كانوا بيتصوّروا فاتح في مرحلة، والصلاة والخزنة غامق في مرحلة تانية — فأي حكم على تناسق اللون
# بينهم كان بيقارن مظهرين. هنا المظهر بيتقفل على «غامق» قبل أول فريم، وبيتقرأ من التفضيلات بعد
# كل فريم، فالصورة نفسها هي اللي بتقول إنها غامق.
dark4_phase() {
  d4_theme() { # d4_theme <light|dark> — نفس set_theme في night_phase، على نطاق المرحلة دي
    adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
    printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><string name=\"rfq_perms_done\">1</string><string name=\"theme\">$1</string></map>" > /tmp/rafeeq_local.xml
    adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
    adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
    adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
    clear_overlays || true
    local stored
    stored=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -o '<string name="theme">[a-z]*' | sed 's/.*>//' | head -1)
    echo "theme=$1 stored=$stored" >> "$OUT/theme-proof.txt"
    log "dark4 theme=$1 stored=$stored"
  }
  d4_theme dark
  # The home probe asked for «الخزنة», which at 320dp sits below the fold — uiautomator only dumps what is on
  # screen, so the probe timed out and the frame was never taken (run 51519079493: 80 and 83 both missing and the
  # job red on a narrow width while 390 was green). The condition is now the home header's own word, which is on
  # screen at every width, and the card is scrolled to before it is tapped.
  probe 80-dark4-home 'الخزنة|رفيق' 20 || true
  fabcheck 80-dark4-home || true
  # The reserve can only be judged at the END of the list (main, 24 Dec): mid-scroll it does not apply, so a frame
  # taken there shows the pill over a card and proves nothing about clearance. Scrolled to the end the last card
  # rests against the reserve, and the two questions - does the card clear the circle, and does the gap above the
  # bar read as space rather than as a card that stopped early - are both answerable from the picture.
  scroll_to_end 6 >/dev/null 2>&1 || true
  sleep 2; clear_overlays || true
  # Taken, not probed (24 Dec): at 2.0 the probe's text condition did not match on home and the frame was lost,
  # which is the one thing this shot must never be - it is the only picture of the reserve at rest. The end of the
  # list is a known position, so the frame is captured there and the fabcheck says what sits under the pill.
  dump; shot 84-dark4-home-end; keep 84-dark4-home-end
  fabcheck 84-dark4-home-end || true
  navtab transit; sleep 5; clear_overlays || true
  probe 81-dark4-transit 'مواصلات|المواصلات|القطارات' 20 || true
  navtab prayer; sleep 5; clear_overlays || true
  probe 82-dark4-prayer 'مواقيت الصلاة|المواقيت' 20 || true
  navtab home; sleep 4; clear_overlays || true
  # الرئيسية بتفضل على آخر سكرول من 84، و`navtab home` بيرجّع للتاب مش لأول القايمة، و`scroll_until` بيسحب في
  # اتجاه واحد بس (لتحت) — فالكارت فوقنا وإحنا بنسحب لتحت ١٢ مرة، وده سبب غياب 83 (main، ٢٤ ديسمبر). سطر واحد
  # بيرجّع القايمة لأولها قبل ما ندور على الكارت.
  scroll_top || true
  # الخزنة من كارت الرئيسية، زي 72 في night_phase.
  # Scroll to the card before tapping it: on a narrow width it is not in the first viewport, and a blind tap on
  # nothing is how 83 disappeared without the log saying so.
  # الكارت تحت الطية عند 2.0، فالتلات خطوات بالترتيب: يبان، وبعدين دوس من مسار goto، وبعدين صوّر. الدوس على
  # الفراغ هو اللي ضيّع اللقطة قبل كده، والـprobe بعديه بيدوّر على شاشة الخزنة وهو لسه على الرئيسية.
  if scroll_until "الخزنة" 12; then
    # الدوسة من نفس الشجرة اللي الـscroll وقف عندها (main، ٢٤ ديسمبر). `goto` بيعمل dump جديد، وبين السكرول
    # والدَمب القايمة بتتحرك، فالنص اللي لسه كان في الشجرة بيختفي والضغطة بترجع فاضية — وده بالظبط اللي حصل
    # لـ«اسأل مجرب» في رن 51562681084: «بان في الشجرة ومااتداسش».
    tap_scrolled "الخزنة" 3 || true
  else
    log "dark4: «الخزنة» مش ظهر بعد 12 سكرة — الشجرة اللي شافها الـprobe محفوظة في /tmp/ui.xml"
  fi
  sleep 4; clear_overlays || true
  probe 83-dark4-vault 'الرقم السري|إضافة مستند|مستند' 20 || true
  # 94 (main, 24 Dec): آخر الخزنة. الخلوص السفلي بيتقاس في آخر السكرول مش في أوله — فريم 83 بيوري الطية، والطية
  # بتقطع المحتوى في أي شاشة، فمش دليل على خلوص ناقص. نفس منطق 84 في الرئيسية: نسحب لآخر القايمة، ونقيس آخر سطر
  # بالنسبة للشريط والزر. لو آخر سطر مش بيعدّي، الخلوص ناقص فعلًا ويتصلح؛ لو بيعدّي، العيب الحقيقي هو الزر فوق النص
  # في نص السكرول، وده بيحصل في الرئيسية كمان.
  if ! have_shot 94-dark4-vault-end; then
    scroll_to_end 6 >/dev/null 2>&1 || true
    sleep 2; clear_overlays || true
    dump; shot 94-dark4-vault-end; keep 94-dark4-vault-end
    fabcheck 94-dark4-vault-end || true
  fi
  # «اسأل مجرب»: التلاتة اللي أحمد بلّغ عنهم (أنكور 233905125 و233923647) في نفس الرن (main، ٢٤ ديسمبر).
  # كل واحدة بتتحاول، وكل واحدة بتقول في اللوج وصلت ولا لأ — الناقص بلا كلام هو اللي بنحاول نمنعه.
  restart_home; sleep 4; clear_overlays || true
  if scroll_until "اسأل مجرب" 8; then
    tap_scrolled "اسأل مجرب" 3 || true
  else
    log "dark4: كارت «اسأل مجرب» مش ظهر على الرئيسية"
  fi
  sleep 5; clear_overlays || true
  # 85: الكومبوزر والكيبورد مفتوح — الفراغ الأبيض اللي كان فوق الكيبورد (CommunityFeedScreen.kt:441 بيفتح PostComposer)
  tap "اسأل أو شارك تجربتك..." >/dev/null 2>&1 || tap "اسأل أو شارك" >/dev/null 2>&1 || log "dark4: مدخل الكومبوزر مش اتلقى"
  sleep 3; clear_overlays || true
  tap "اكتب المشاركة" >/dev/null 2>&1 || tapx "EditText" >/dev/null 2>&1 || true
  sleep 3; clear_overlays || true
  dump
  if grep -q 'EditText' /tmp/ui.xml; then
    shot 85-dark4-community-composer; keep 85-dark4-community-composer
    log "dark4: 85 اتصوّرت — الكيبورد مفتوح والخانة في الشجرة"
  else
    # الفشل بيسيب دليله (main، ٢٤ ديسمبر): الشجرة واللقطة والتسميات اللي على الشاشة. من غيرهم السؤال «الدوسة غلط
    # ولا الكومبوزر بيفتح ويقفل» مالوش جواب إلا بالتخمين، والرن الجاي يجاوب من غير ما نعيد نفس النقاش.
    # (main, 24 Dec) «اسأل مجرب» is account-only: with no session the screen behind the card is the guest gate
    # (CommunityFeedScreen.kt:397-420 — `if (!canRead) CommunityGuest(...)`, and CommunityGate.canRead is a
    # signed-in account with an email), so there is no composer to photograph. The frame is kept and named for
    # what it is, the way 118 is - the picture is the evidence of why the frame is missing, not a log line.
    keep 85-dark4-community-composer-WRONG-SCREEN
    adb exec-out screencap -p > "$OUT/85-dark4-community-composer-WRONG-SCREEN.png" 2>/dev/null || true
    log "dark4: 85 مش اتصوّرت — مفيش خانة كتابة في الشجرة | اللي على الشاشة: $(grep -o 'text="[^"]\{2,24\}"' /tmp/ui.xml 2>/dev/null | head -12 | tr '\n' ' ')"
  fi
  # 87 مستقل عن 85 (main، ٢٤ ديسمبر): بند جوه فرع نجاح بند تاني معناه إن فشل واحد بيخفي اتنين، وده اللي حصل في
  # الرن 51558202123 — الكومبوزر ما اتفتحش، ف٨٧ ما اتقاستش خالص. الدخول لأدوات الإدارة هو مفتاح «النشر كحساب رفيق
  # الرسمي» اللي بيظهر للمشرف بس (PostComposer.kt:46)، فوجوده في الشجرة هو الدليل على إن المسار موجود للحساب ده.
  dump
  if grep -q 'النشر كحساب' /tmp/ui.xml; then
    log "dark4: 87 أدوات الإدارة ظاهرة (مفتاح النشر الرسمي في الكومبوزر) — الحساب مشرف"
  else
    # The switch is drawn only for CommunityAdmin.isAdmin: a provider-verified address on its one-item list
    # (CommunityAdmin.kt:22-32). No session at all means no switch, and the frame says so by name.
    adb exec-out screencap -p > "$OUT/87-dark4-community-admin-path-WRONG-SCREEN.png" 2>/dev/null || true
    keep 87-dark4-community-admin-path-WRONG-SCREEN
    log "dark4: 87 أدوات الإدارة مش ظاهرة — الحساب اللي في الإيميوليتر مش المشرف المتحقق (CommunityAdmin.isAdmin)، ومفيش هوية محقونة في بناء الهارنس | اللي على الشاشة: $(grep -o 'text="[^"]\{2,24\}"' /tmp/ui.xml 2>/dev/null | head -12 | tr '\n' ' ')"
  fi
  # 86: بوست بشارة المشرف — الشارة «✓» جنب الاسم (CommunityFeedScreen.kt:558)، مش كلمة نقدر ندوّر عليها.
  tap "إلغاء" >/dev/null 2>&1 || adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1 || true
  sleep 3; clear_overlays || true
  dump
  if grep -q '✓' /tmp/ui.xml; then
    shot 86-dark4-community-badge; keep 86-dark4-community-badge
    log "dark4: 86 اتصوّرت — فيه بوست بشارة موثّق/مشرف في الشجرة"
  else
    # The badge is drawn from the post's own data (CommunityFeedScreen.kt:558-559: `official || authorVerified`),
    # so any viewer would see it on the admin's post - but the feed itself is behind the same sign-in gate.
    adb exec-out screencap -p > "$OUT/86-dark4-community-badge-WRONG-SCREEN.png" 2>/dev/null || true
    keep 86-dark4-community-badge-WRONG-SCREEN
    log "dark4: 86 مش اتصوّرت — مفيش «✓» في الشجرة، يعني مفيش بوست موثّق أو مشرف ظاهر | اللي على الشاشة: $(grep -o 'text="[^"]\{2,24\}"' /tmp/ui.xml 2>/dev/null | head -12 | tr '\n' ' ')"
  fi
  # 93 (main, 24 Dec): خانة البحث في المواصلات بنص مكتوب. «النص بيتداخل مع سهم الرجوع» حكم على صورة، مش على
  # كود — فالفريم ده هو الدليل. البانر بيفتح البحث الموحّد، والخانة بتاخد ASCII بس (`input text` مش بيكتب عربي)،
  # واللقطة بتتاخد بعد ما النص يبان في الشجرة، مش بعد الكتابة وبس.
  # 93 goes LAST (24 Dec): opening the unified search pushes a screen inside the tab, and when it ran before the
  # prayer probe the tab never opened - run 51577165022 lost 82-dark4-prayer that way, its own dump showing «Shobra»
  # and «رجوع» instead of prayer times. A frame may not cost another frame.
  if ! have_shot 93-dark4-transit-search; then
    # 93 is last, so it cannot assume the app is still on transit: the community steps before it leave the feed up,
    # and run 51579138329 lost the frame exactly there («النص مش في الشجرة») because the banner was not on screen.
    navtab transit; sleep 5; clear_overlays || true
    tap "من مكان لمكان" >/dev/null 2>&1 || log "dark4: بانر البحث الموحّد مش اتلقى"
    sleep 4; clear_overlays || true
    tapx "EditText" >/dev/null 2>&1 || tap "اسم المدينة|اسم المحطة" >/dev/null 2>&1 || log "dark4: خانة البحث مش اتلقّت"
    sleep 2
    type_text "Shobra" 3 >/dev/null 2>&1 || log "dark4: الكتابة في الخانة ما وصلتش"
    sleep 3; clear_overlays || true
    dump
    if grep -q 'Shobra' /tmp/ui.xml; then
      shot 93-dark4-transit-search; keep 93-dark4-transit-search
      log "dark4: 93 اتصوّرت — خانة البحث فيها نص مكتوب"
    else
      log "dark4: 93 مش اتصوّرت — النص مش في الشجرة"
    fi
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1 || true
    sleep 2; clear_overlays || true
  fi
  log "dark4: done"
}


# azanproof (main, 24 Dec): the adhan notification itself, photographed. Nothing in this harness ever proved it: the
# two sentences live in PrayerScheduler.kt:46 (title «حان الآن موعد الصلاة», or «حان الآن موعد أذان {label}» with a
# prayer name) and :147 (body «حافظ على صلاتك في وقتها — رفيق معاك في كل خطوة.»), and no screenshot of the app can
# show a notification. So: «حسابي» -> «الإشعارات» (ProfileScreen.kt:155) -> the test button
# «جرّب تنبيه الصلاة بعد 5 ثواني» (NotifSheet.kt:458) -> open the shade -> screencap. dumpsys notification is kept
# beside the frame as the machine-readable proof, because a shade screenshot alone does not say which app posted it.
azanproof_phase() {
  set_lang dark ar
  restart_home; sleep 5; clear_overlays || true
  navtab account; sleep 5; clear_overlays || true
  tap "الإشعارات" >/dev/null 2>&1 || log "azanproof: صف «الإشعارات» مش اتلقى في «حسابي»"
  sleep 4; clear_overlays || true
  local i
  for i in 1 2 3 4 5 6; do
    dump
    grep -q 'جرّب تنبيه الصلاة' /tmp/ui.xml && break
    adb shell input swipe 585 1800 585 900 300 >/dev/null 2>&1
    sleep 2
  done
  dump
  if grep -q 'جرّب تنبيه الصلاة' /tmp/ui.xml; then
    tap "جرّب تنبيه الصلاة" >/dev/null 2>&1 || log "azanproof: زرار التنبيه التجريبي مش اتضغط"
    sleep 9
    adb shell cmd statusbar expand-notifications >/dev/null 2>&1 || true
    sleep 4
    raw_shot "95-dark4-azan-notification"
    keep 95-dark4-azan-notification
    adb shell dumpsys notification --noredact > "$OUT/95-dark4-azan-notification-dumpsys.txt" 2>/dev/null \
      || adb shell dumpsys notification > "$OUT/95-dark4-azan-notification-dumpsys.txt" 2>/dev/null || true
    dump
    if grep -q 'حان الآن' /tmp/ui.xml 2>/dev/null || grep -q 'حان الآن' "$OUT/95-dark4-azan-notification-dumpsys.txt" 2>/dev/null; then
      log "azanproof: 95 اتصوّرت — نص الأذان موجود في الشيد أو في dumpsys"
    else
      log "azanproof: 95 اتصوّرت بس «حان الآن» مش في الشجرة ولا في dumpsys — الشيد غالبًا مقفول، والدليل في dumpsys"
    fi
    adb shell cmd statusbar collapse >/dev/null 2>&1 || true
  else
    raw_shot "95-dark4-azan-notification-missing"
    log "azanproof: زرار «جرّب تنبيه الصلاة» مش في الشجرة | اللي على الشاشة: $(grep -o 'text="[^"]\{2,24\}"' /tmp/ui.xml 2>/dev/null | head -12 | tr '\n' ' ')"
  fi
  log "azanproof: done"
}

# wardproof (main, 24 Dec): «الورد اليومي» has a sentence in the code (WorshipScreen.kt:782; the three dictionary
# forms at WorshipChrome.kt:406-408) and no frame in any phase. The line sits inside the khatma plan on the worship
# screen, so the phase opens the prayer tab, scrolls until the sentence is in the tree, and photographs that screen.
wardproof_phase() {
  set_lang dark ar
  restart_home; sleep 5; clear_overlays || true
  navtab prayer; sleep 5; clear_overlays || true
  local i
  for i in 1 2 3 4 5 6 7 8; do
    dump
    grep -q 'الورد اليومي' /tmp/ui.xml && break
    adb shell input swipe 585 1800 585 900 300 >/dev/null 2>&1
    sleep 2
  done
  dump
  if grep -q 'الورد اليومي' /tmp/ui.xml; then
    shot 96-dark4-daily-ward; keep 96-dark4-daily-ward
    log "wardproof: 96 اتصوّرت — سطر الورد اليومي في الشجرة"
  else
    raw_shot 96-dark4-daily-ward-missing
    log "wardproof: 96 مش اتصوّرت — «الورد اليومي» مش في الشجرة | اللي على الشاشة: $(grep -o 'text="[^"]\{2,24\}"' /tmp/ui.xml 2>/dev/null | head -12 | tr '\n' ' ')"
  fi
  log "wardproof: done"
}

# mushafend (main, 24 Dec): scripts/mushaf-bottom.sh was written for the cut under the last page's button strip and
# then never wired to a phase, so the fix it exists to prove was never photographed. The phase runs it with the
# sweep's own OUT and keeps its four frames: the last page (604), 604 after «التالي», the out-of-range page (605)
# and the long Baqara page (14).
mushafend_phase() {
  set_lang dark ar
  restart_home; sleep 5; clear_overlays || true
  OUT="$OUT" bash scripts/mushaf-bottom.sh || log "mushafend: mushaf-bottom.sh رجع بمشكلة"
  log "mushafend: done"
}

# mushafmargins (main، ٢٤ ديسمبر): القارئ بقى بيقصّ الهوامش البيضا (بحد أقصى ٤٥٪) وعرضه مسقوف عند ٩٠٪.
# الفريمات دي بتجاوب سؤال واحد: هل صفحة ٢ (قصيرة) وصفحة عادية (٣/٤) بيطلعوا بعرض نص مختلف بشكل باين؟
mushafmargins_phase() {
  set_lang dark ar
  restart_home; sleep 5; clear_overlays || true
  OUT="$OUT" bash scripts/mushaf-margins.sh || log "mushafmargins: mushaf-margins.sh رجع بمشكلة"
  local f
  for f in "$OUT"/21[0-2]-mushaf-margins-page*.png; do
    [ -s "$f" ] && stamp "$f"
  done
  log "mushafmargins: done"
}

# mushafpaper (main، ٢٥ ديسمبر): ورق القارئ. القارئ عنده ورق خاص بيه (day/sepia/night) ومش بيتبع ثيم
# التطبيق — ده تصميم صح لقرآن، مش عيب. اللي بيتصوّر هنا: ورق النهار على صفحتين كاملتين في الوضع
# الفاتح، وورق ليلي على نفس الصفحة في الوضع الغامق للمقارنة. العرض بييجي من WP_WIDTH_DP فالفريمات
# دي بتتصوّر على ٣٢٠ و٣٩٠ في رنين منفصلين.
mushafpaper_phase() {
  set_lang light ar
  restart_home; sleep 5; clear_overlays || true
  OUT="$OUT" WP_WIDTH_DP="${WP_WIDTH_DP:-390}" bash scripts/mushaf-paper.sh || log "mushafpaper: mushaf-paper.sh رجع بمشكلة"
  local f
  for f in "$OUT"/22[0-2]-mushaf-paper-*.png; do
    [ -s "$f" ] && stamp "$f"
  done
  log "mushafpaper: done"
}

# designitems (main، ٢٤ ديسمبر): بنود جيميناي اللي محتاجة فريم «قبل» — على ٣٢٠ والعرض العادي، والهيد جوّه الصورة.
# كل فريم اسمه بيقول البند الأساسي + الشاشة + المقاس + الثيم؛ والبنود اللي بتتقاسم شاشة بتتغطى بفريم واحد
designitems_phase() { # designitems_phase <light|dark>
  local th=${1:-light} w
  for w in 320 390; do
    if [ "$w" = "320" ]; then adb shell wm size 960x2400 >/dev/null 2>&1; else adb shell wm size 1170x2532 >/dev/null 2>&1; fi
    adb shell wm density 480 >/dev/null 2>&1
    adb shell settings put system font_scale 1.0 >/dev/null 2>&1
    set_lang "$th" ar
    restart_home; sleep 5; clear_overlays || true
    navtab home >/dev/null 2>&1 || true; sleep 3; scroll_top || true; sleep 2; clear_overlays || true
    raw_shot "D4-07-home-top-$w-$th"
    scroll_until "الخزنة" 3 >/dev/null 2>&1 || true; sleep 2; clear_overlays || true
    raw_shot "D4-05-home-mid-$w-$th"
    scroll_to_end 6 >/dev/null 2>&1 || true; sleep 2; clear_overlays || true
    raw_shot "D5-08-home-end-$w-$th"
    navtab account >/dev/null 2>&1 || true; sleep 3; clear_overlays || true
    raw_shot "D4-11-account-$w-$th"
    navtab prayer >/dev/null 2>&1 || true; sleep 3; clear_overlays || true
    raw_shot "D6-06-prayer-$w-$th"
    dump
    if grep -q 'مواقيت الصلاة' /tmp/ui.xml; then
      raw_shot "D7-05-prayer-times-$w-$th"
    else
      log "designitems: شاشة المواقيت ما اتطابقتش ($w/$th)"
    fi
    dump
    if tapx "المصحف" >/dev/null 2>&1; then
      local mi
      for mi in 1 2 3 4 5 6 7 8; do sleep 2; dump; grep -qE 'كمّل من هنا|صفحة 1-604|الفاتحة · صفحة' /tmp/ui.xml && break; done
      if grep -qE 'كمّل من هنا|صفحة 1-604|الفاتحة · صفحة' /tmp/ui.xml; then
        raw_shot "D7-06-mushaf-entry-$w-$th"
      else
        log "designitems: مدخل المصحف ما اتطابقش ($w/$th)"
      fi
    else
      log "designitems: شيب المصحف مش موجود ($w/$th)"
    fi
    restart_home; sleep 4; clear_overlays || true
    navtab transit >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
    if grep -q 'القطارات' /tmp/ui.xml; then
      raw_shot "D5-10-transit-$w-$th"
    else
      log "designitems: المواصلات ما اتفتحتش ($w/$th)"
    fi
    if tap "من مكان لمكان" >/dev/null 2>&1; then sleep 4; clear_overlays || true; dump
      if grep -q 'EditText' /tmp/ui.xml; then
        raw_shot "D6-05-transit-search-$w-$th"
        if tapclass EditText >/dev/null 2>&1; then
          sleep 2; type_text "Shobra" 3 >/dev/null 2>&1 || log "designitems: الكتابة في بحث المواصلات ما وصلتش"
          sleep 3; dump
          if field_text 2>/dev/null | grep -qi 'shobra'; then
            raw_shot "D6-02-transit-keyboard-$w-$th"
          else
            log "designitems: الكيبورد ما اتطابقش ($w/$th)"
          fi
        else
          log "designitems: خانة البحث مش موجودة ($w/$th)"
        fi
      else
        log "designitems: بحث المواصلات ما اتفتحش ($w/$th)"
      fi
      adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
    fi
    restart_home; sleep 4; clear_overlays || true
    navtab transit >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
    if tap "القطارات" >/dev/null 2>&1; then
      local ti
      for ti in 1 2 3 4 5 6 7 8 9 10; do sleep 2; dump; grep -q 'محطة القيام' /tmp/ui.xml && break; done
      if grep -q 'محطة القيام' /tmp/ui.xml; then
        raw_shot "D5-05-trains-$w-$th"
      else
        log "designitems: شاشة القطارات ما اتطابقتش ($w/$th)"
      fi
    else
      log "designitems: بلاطة القطارات مش موجودة ($w/$th)"
    fi
    restart_home; sleep 4; clear_overlays || true
    navtab paper >/dev/null 2>&1 || true; sleep 3; clear_overlays || true; dump
    if grep -q 'دليل الخدمات' /tmp/ui.xml; then
      raw_shot "D5-11-services-$w-$th"
    else
      log "designitems: دليل الخدمات ما اتفتحش ($w/$th)"
    fi
  done
  adb shell wm size reset >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  log "designitems: done ($th)"
}

bottoms_phase() { # bottoms_phase <light|dark> — آخر كل شاشة (main، ٢٥ ديسمبر): آخر كارت مقطوع تحت الشريط/الـFAB؟
  local th=${1:-light} w=${WP_WIDTH_DP:-390}
  adb shell wm size $((w * 3))x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang "$th" ar
  restart_home; sleep 5; clear_overlays || true
  # (١) الرئيسية: سحب ثابت بنص الشاشة — «الخزنة» باينة من أول شاشة، فـscroll_until كان بيسيب الصفحة زي ما هي
  navtab home >/dev/null 2>&1 || true; sleep 3; scroll_top || true; sleep 2; clear_overlays || true
  raw_shot "D4-07-home-top-$w-$th"
  adb shell input swipe $((w*3/2)) $((w*487/100)) $((w*3/2)) $((w*205/100)) 400; sleep 3; clear_overlays || true
  raw_shot "D4-05-home-mid-$w-$th"
  scroll_to_end 8 >/dev/null 2>&1 || true; sleep 2; clear_overlays || true
  raw_shot "B-home-end-$w-$th"
  # (٢) خلّص ورقك
  navtab paper >/dev/null 2>&1 || true; sleep 3; clear_overlays || true
  scroll_to_end 8 >/dev/null 2>&1 || true; sleep 2; clear_overlays || true
  raw_shot "B-papers-end-$w-$th"
  # (٣) حسابي
  navtab account >/dev/null 2>&1 || true; sleep 3; clear_overlays || true
  scroll_to_end 8 >/dev/null 2>&1 || true; sleep 2; clear_overlays || true
  raw_shot "B-account-end-$w-$th"
  # (3b) transit end (main, 25 Dec): floating R over the route card?
  navtab transit >/dev/null 2>&1 || true; sleep 3; clear_overlays || true
  scroll_to_end 8 >/dev/null 2>&1 || true; sleep 2; clear_overlays || true
  raw_shot "B-transit-end-$w-$th"
  # (٤) المواقيت جوه صلاتك
  navtab prayer >/dev/null 2>&1 || true; sleep 3; clear_overlays || true
  scroll_to_end 8 >/dev/null 2>&1 || true; sleep 2; clear_overlays || true
  raw_shot "B-prayer-end-$w-$th"
  # (٥) المصحف — الشيب فوق، فلازم رجوع لأول الشاشة قبل الدوسة (رن 51677398895 ساب الفريم ناقص بسبب ده)
  scroll_top >/dev/null 2>&1 || true; sleep 2; clear_overlays || true
  dump
  if tapx "المصحف" >/dev/null 2>&1; then
    local mi
    for mi in 1 2 3 4 5 6 7 8; do sleep 2; dump; grep -qE 'كمّل من هنا|صفحة 1-604|الفاتحة · صفحة' /tmp/ui.xml && break; done
    scroll_to_end 8 >/dev/null 2>&1 || true; sleep 2; clear_overlays || true
    raw_shot "B-mushaf-end-$w-$th"
  else
    log "bottoms: شيب المصحف مش موجود ($th)"
  fi
  adb shell wm size reset >/dev/null 2>&1
  log "bottoms: done ($th)"
}

mbottom_phase() { # mbottom_phase <light|dark> — آخر شاشة المصحف بس
  local th=${1:-light} w=390
  adb shell wm size 1170x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang "$th" ar
  restart_home; sleep 5; clear_overlays || true
  navtab prayer >/dev/null 2>&1 || true; sleep 3; scroll_top || true; sleep 2; clear_overlays || true
  dump
  if tapx "المصحف" >/dev/null 2>&1; then
    local mi
    for mi in 1 2 3 4 5 6 7 8; do sleep 2; dump; grep -qE 'كمّل من هنا|صفحة 1-604|الفاتحة · صفحة' /tmp/ui.xml && break; done
    scroll_to_end 8 >/dev/null 2>&1 || true; sleep 2; clear_overlays || true
    raw_shot "B-mushaf-end-$w-$th"
  else
    log "mbottom: شيب المصحف مش موجود ($th)"
  fi
  adb shell wm size reset >/dev/null 2>&1
  log "mbottom: done ($th)"
}

papersdiag_phase() { # papersdiag_phase — «خلّص ورقك»: آخر الشاشة، وبعدها ٣ سوايب جوه الليستة (main، ٢٥ ديسمبر)
  local th w i
  adb shell wm size 1170x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  w=390
  for th in dark light; do
    set_lang "$th" ar
    restart_home; sleep 5; clear_overlays || true
    navtab paper >/dev/null 2>&1 || true; sleep 3; clear_overlays || true
    scroll_to_end 8 >/dev/null 2>&1 || true; sleep 2; clear_overlays || true
    dump; raw_shot "D-papers-end0-$w-$th"
    for i in 1 2 3; do adb shell input swipe 585 1800 585 900 500; sleep 2; done
    sleep 1; clear_overlays || true; dump
    raw_shot "D-papers-deep3-$w-$th"
  done
  adb shell wm size reset >/dev/null 2>&1
  log "papersdiag: done"
}

cardonly_phase() { # cardonly_phase <light|dark> — كارت الصلاة في الرئيسية بس (D4-07-home-top-390)
  local th=${1:-light} w=390
  adb shell wm size 1170x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  set_lang "$th" ar
  restart_home; sleep 5; clear_overlays || true
  navtab home >/dev/null 2>&1 || true; sleep 3; scroll_top || true; sleep 2; clear_overlays || true
  dump
  if grep -q 'الفجر' /tmp/ui.xml; then
    raw_shot "D4-07-home-top-$w-$th"
  else
    log "cardonly: الرئيسية ما اتطابقتش ($th)"
  fi
  adb shell wm size reset >/dev/null 2>&1
  log "cardonly: done ($th)"
}


# ============================================================================
# album (main، ٢٥ ديسمبر): الألبوم كله في رن واحد — هيد واحد وأرتيفاكت واحد.
# مش منطق جديد: بتسلسل مراحل موجودة ومجرّبة، وتضيف الحاجتين اللي ماكانوش موجودين:
# مقاسات الخط على ٣٢٠، والمصحف في التلات ثيمات.
# سقف الخطوة في الوركفلو مرفوع لـ١٠٠ دقيقة في نفس الدفعة، وإلا الرن بيتلغى في ١٥.
# مفيش scripts/expected-album.txt عن قصد: قايمة فاضية = كل الأسماء مسموحة،
# والبوابة ماتطالبش بلقطات مرحلة تانية.
# ============================================================================
album_set_theme() { # album_set_theme <light|dark|amoled> [<day|sepia|night>] — الوسيط التاني بيضبط وضع القارئ صراحةً
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  local rm="" tail
  if [ -n "${2:-}" ]; then rm="<string name=\"rafeeq_mushaf_mode\">$2</string>"; fi
  tail="<string name=\"theme\">$1</string><string name=\"rfq_lang\">ar</string>${rm}"
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><string name=\"rfq_perms_done\">1</string>${tail}</map>" > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" mkdir -p shared_prefs >/dev/null 2>&1 || true
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true
  # (main، ٢٥ ديسمبر) السطر ده كان بيطبع rfq بدل الوضع: الأنماط كانت جوه echo بعلامات تنصيص مزدوجة،
  # فـ"theme" نفسها قفلت النص وgrep شاف حاجة تانية. القيم بتتقرا في متغيّرات الأول وبعدين تتطبع.
  local st sm
  st=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -o 'name="theme">[a-z]*' | sed 's/.*>//' | head -1)
  sm=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -o 'name="rafeeq_mushaf_mode">[a-z]*' | sed 's/.*>//' | head -1)
  echo "album theme=$1 reader_mode=${2:-unset} stored_theme=$st stored_mode=$sm" >> "$OUT/theme-proof.txt"
}

album_fontscale_phase() { # ١٫٣ و١٫٥ و٢٫٠ على ٣٢٠dp، فاتح وغامق: الرئيسية + حسابي
  local fs th
  for fs in 1.3 1.5 2.0; do
    for th in light dark; do
      adb shell wm size 960x2400 >/dev/null 2>&1
      adb shell wm density 480 >/dev/null 2>&1
      adb shell settings put system font_scale "$fs" >/dev/null 2>&1
      set_lang "$th" ar
      restart_home; sleep 5; clear_overlays || true
      # (main، ٢٥ ديسمبر) على ١٫٥ و٢٫٠ تاب «الرئيسية» بيتكبّر فـselected ما بيتقراش، وnavtab كان بيحرق
      # ٣ محاولات ويكتب «التاب مش بيفتح» والرئيسية فاتحة أصلاً بعد restart_home. بنسأل عن نص الشاشة
      # الأول، والتاب بيتدوس بس لو إحنا مش عليها.
      dump
      if ! grep -qE "$(tab_marker home)" /tmp/ui.xml 2>/dev/null; then navtab home >/dev/null 2>&1 || true; fi
      sleep 1; scroll_top || true; sleep 2; clear_overlays || true
      raw_shot "FS-$fs-home-top-320-$th"
      # (main، ٢٥ ديسمبر) شريط الجو لازم يبان كامل على ٢× — عند ١٫٠ بيتقطع سعر الدولار، واللقطة اللي
      # بتثبت الإصلاح لازم تكون على نفس المقاس. بننزل لحد ما «الدولار» يبان وبعدين نصوّر.
      scroll_until "الدولار" 4 >/dev/null 2>&1 || true; sleep 2; clear_overlays || true
      raw_shot "FS-$fs-weather-320-$th"
      log "album: font $fs $th done"
    done
  done
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  adb shell wm size reset >/dev/null 2>&1
  log "album: font scales done"
}

album_enter_reader() { # يدخل القارئ من شاشة المصحف، بحد أقصى ٦ محاولات
  local i=0
  while [ "$i" -lt 6 ]; do
    dump
    grep -qE 'صفحة [0-9٠-٩]+ من المصحف' /tmp/ui.xml && return 0
    if grep -qF 'كمّل من هنا' /tmp/ui.xml; then
      tap_after_scroll 'كمّل من هنا' >/dev/null 2>&1 || tap 'كمّل من هنا' >/dev/null 2>&1 || true
      sleep 6; i=$((i + 1)); continue
    fi
    tap "فهمت" >/dev/null 2>&1 || true
    chip_tap '^المصحف$' >/dev/null 2>&1 || true
    sleep 3; i=$((i + 1))
  done
  return 1
}

album_mushaf_theme_phase() { # المصحف في فاتح/غامق/أسود — ٣٩٠dp
  local mode
  adb shell wm size 1170x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  # (main، ٢٥ ديسمبر) وضع القارئ مفتاح تاني خالص (rafeeq_mushaf_mode: day|sepia|night) ومش مربوط بثيم
  # التطبيق — التلات لقطات اللي طلعت متطابقة في رن 51727093582 كانت كلها على الوضع الافتراضي (night).
  # بنضبط المفتاح صراحةً ونقراه تاني من الجهاز قبل التصوير، والدليل بيتكتب في theme-proof.txt.
  for mode in day sepia night; do
    case "$mode" in
      day) album_set_theme light "$mode" ;;
      sepia) album_set_theme light "$mode" ;;
      night) album_set_theme dark "$mode" ;;
    esac
    ensure_app || log "album mushaf-$mode: التطبيق ما فتحش"
    dump; tap "صلاتك" >/dev/null 2>&1 || true; sleep 3; dump
    tapx "المصحف" >/dev/null 2>&1 || tap "المصحف" >/dev/null 2>&1 || true; sleep 6
    album_enter_reader || log "album mushaf-$mode: ماعرفتش أوصل للقارئ"
    # (main، ٢٥ ديسمبر) شاشة النظام «Viewing full screen / GOT IT» كانت ماسحة نص الفريمات التلاتة في
    # رن 51772176991 — دي أوفرلاي النظام مش التطبيق، وبتتستنضف قبل التصوير.
    clear_overlays || true; sleep 1
    raw_shot "M-mushaf-$mode-390"
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
  done
  adb shell wm size reset >/dev/null 2>&1
  log "album: mushaf themes done"
}

# ============================================================================
# mushaf-highlight (main، ٢٥ ديسمبر): هل طبقة تظليل الآية بترسم على الآية نفسها؟
# الزوم هو اللي بيكشف لو الطبقة منفصلة عن الصورة — لأن الصورة بتتكبّر والطبقة لو مش
# متحوّلة معاها بتزيح. عشان كده ٣ لقطات: ١×، بعد تكبير، وبعد تمرير بسيط.
# ملاحظات من كود القارئ على 3eb2c194 لازم تتطبّق هنا:
#  • الضغطة العادية بتقلّب الشريط بس؛ التحديد بيحصل بالضغطة المطولة (onLongPress).
#  • التحديد بيظهر كصف إجراءات فيه «نسخ» و«تفسير» — ده اللي بنتحقق بيه.
#  • doubleTap بيمسح التحديد، فممنوع أي دبل تاتش بعد التحديد.
#  • تحت الزوم (zoom > 1.01) الضغط مابيحدّدش آية، فالتحديد لازم يحصل قبل التكبير.
# ============================================================================
mushaf_highlight_facts() { # بيكتب حقائق اللقطة في الأرتيفاكت
  printf '%s\n' "$1" >> "$OUT/mushaf-highlight.txt"
}

mushaf_pinch_out() { # mushaf_pinch_out <cx> <cy> <span0> <span1> — تكبير بإصبعين عبر sendevent
  local cx=$1 cy=$2 s0=$3 s1=$4 d dev="" xmax ymax sw sh i x y half
  for d in $(adb shell ls /dev/input 2>/dev/null | tr -d '\r'); do
    case "$d" in event*) ;; *) continue ;; esac
    if adb shell getevent -pl "/dev/input/$d" 2>/dev/null | grep -q ABS_MT_POSITION_X; then dev=$d; break; fi
  done
  [ -z "$dev" ] && { log "pinch: مفيش جهاز لمس متعدد على الجهاز"; return 1; }
  xmax=$(adb shell getevent -pl "/dev/input/$dev" 2>/dev/null | grep -A2 'ABS_MT_POSITION_X' | grep -o 'max [0-9]*' | head -1 | awk '{print $2}')
  ymax=$(adb shell getevent -pl "/dev/input/$dev" 2>/dev/null | grep -A2 'ABS_MT_POSITION_Y' | grep -o 'max [0-9]*' | head -1 | awk '{print $2}')
  xmax=${xmax:-32767}; ymax=${ymax:-32767}
  sh=$(adb shell wm size 2>/dev/null | tr -d '\r' | grep -o '[0-9]*x[0-9]*' | tail -1)
  sw=${sh%x*}; sh=${sh#*x}
  sw=${sw:-1170}; sh=${sh:-2532}
  log "pinch: dev=$dev xmax=$xmax ymax=$ymax screen=${sw}x${sh}"
  local X Y
  X=$(( cx * xmax / sw )); Y=$(( cy * ymax / sh ))
  local cmd=""
  local lx rx
  lx=$(( X - (s0 * xmax / sw) / 2 )); rx=$(( X + (s0 * xmax / sw) / 2 ))
  [ "$lx" -lt 0 ] && lx=0
  [ "$rx" -gt "$xmax" ] && rx=$xmax
  cmd="$cmd sendevent /dev/input/$dev 3 47 0; sendevent /dev/input/$dev 3 57 1; sendevent /dev/input/$dev 3 53 $lx; sendevent /dev/input/$dev 3 54 $Y;"
  cmd="$cmd sendevent /dev/input/$dev 3 47 1; sendevent /dev/input/$dev 3 57 2; sendevent /dev/input/$dev 3 53 $rx; sendevent /dev/input/$dev 3 54 $Y;"
  cmd="$cmd sendevent /dev/input/$dev 0 0 0;"
  for i in 1 2 3 4 5 6 7 8; do
    half=$(( (s0 + (s1 - s0) * i / 8) * xmax / sw / 2 ))
    lx=$(( X - half )); rx=$(( X + half ))
    [ "$lx" -lt 0 ] && lx=0
    [ "$rx" -gt "$xmax" ] && rx=$xmax
    cmd="$cmd sendevent /dev/input/$dev 3 47 0; sendevent /dev/input/$dev 3 53 $lx; sendevent /dev/input/$dev 3 47 1; sendevent /dev/input/$dev 3 53 $rx; sendevent /dev/input/$dev 0 0 0;"
    sleep 0.15
  done
  cmd="$cmd sendevent /dev/input/$dev 3 47 0; sendevent /dev/input/$dev 3 57 -1; sendevent /dev/input/$dev 3 47 1; sendevent /dev/input/$dev 3 57 -1; sendevent /dev/input/$dev 0 0 0;"
  adb shell "$cmd" >/dev/null 2>&1
  return 0
}

mushaf_highlight_phase() { # ٣ لقطات للتظليل: ١×، بعد تكبير، بعد تمرير
  # صفحة ٣ مش ٢ (main، ٢٥ ديسمبر): صفحة ٢ هي أول البقرة و٥ آيات بس، والتظليل محتاج صفحة مليانة آيات.
  local w=390 page=3 cx cy
  adb shell wm size 1170x2532 >/dev/null 2>&1
  adb shell wm density 480 >/dev/null 2>&1
  adb shell settings put system font_scale 1.0 >/dev/null 2>&1
  # صفحة معروفة + وضع نهاري: التظليل على خلفية فاتحة بيبان أكتر، والصفحة ثابتة كل رن
  album_set_theme light day
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><string name=\"rfq_perms_done\">1</string><string name=\"theme\">light</string><string name=\"rfq_lang\">ar</string><string name=\"rafeeq_mushaf_mode\">day</string><string name=\"rafeeq_last_mushaf_page\">$page</string></map>" > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true
  ensure_app || log "mushaf-highlight: التطبيق ما فتحش"
  dump; tap "صلاتك" >/dev/null 2>&1 || true; sleep 3; dump
  tapx "المصحف" >/dev/null 2>&1 || tap "المصحف" >/dev/null 2>&1 || true; sleep 6
  album_enter_reader || log "mushaf-highlight: ماعرفتش أوصل للقارئ"
  dump
  local pagenow="?"
  pagenow=$(grep -o "صفحة [0-9]* من المصحف" /tmp/ui.xml 2>/dev/null | head -1)
  log "mushaf-highlight: $pagenow"
  if ! grep -qE 'الرئيسية|حسابي' /tmp/ui.xml 2>/dev/null; then
    log "mushaf-highlight: القارئ مفتوح (ملء الشاشة)"
  fi
  # (main، ٢٥ ديسمبر) دليل وصول اللمس، بالاسم: ضغطة واحدة على نص الصفحة بتقلّب الكروم (onTap في القارئ).
  # لو الكروم ماظهرش بعدها يبقى اللمس مش واصل للتطبيق (حقن الهارنس)، ولو ظهر والضغطة المطوّلة ماعملتش
  # حاجة يبقى العيب في التطبيق. من غير السطر ده الفريم المتطابق مالوش تفسير واحد.
  local _SW0 _SH0 tapreached="no"
  read -r _SW0 _SH0 < <(adb shell wm size 2>/dev/null | sed -E 's/.*: ([0-9]+)x([0-9]+).*/\1 \2/')
  _SW0=${_SW0:-1170}; _SH0=${_SH0:-2532}
  adb shell input tap $(( _SW0 / 2 )) $(( _SH0 / 3 )) >/dev/null 2>&1; sleep 3
  dump
  if grep -qE 'صفحة [0-9٠-٩]+ من المصحف|بيانات الآيات' /tmp/ui.xml 2>/dev/null; then tapreached="yes"; fi
  log "mushaf-highlight: tap_chrome=$tapreached (الشجرة بعد ضغطة واحدة على نص الصفحة)"
  mushaf_highlight_facts "tap_chrome=$tapreached"
  if [ "$tapreached" = "yes" ]; then adb shell input tap $(( _SW0 / 2 )) $(( _SH0 / 3 )) >/dev/null 2>&1; sleep 2; fi
  # قاعدة بيانات الآيات (main، ٢٥ ديسمبر): ayahAt بترجع null من غيرها، فالضغطة المطولة بتعمل
  # توست بس («تحديد الآية محتاج بيانات الآيات») وده اللي حصل في رن 51762438267. بنستنى التنزيل
  # ونشغّله من الشاشة نفسها، وبنسجّل حجم الملف على الجهاز قبل ما نلمس حاجة.
  adb logcat -c >/dev/null 2>&1 || true
  local dbsz _SW _SH
  dbsz=$(ayahinfo_bytes 2>/dev/null)
  case "$dbsz" in ''|*[!0-9]*) dbsz=0 ;; esac
  log "mushaf-highlight: ayahinfo bytes before=${dbsz}"
  if [ "$dbsz" -le 100000 ]; then
    # الشريط اللي فيه «نزّلها» بيترسم تحت الكروم بس (MushafReaderScreen: effectiveChromeVisible)،
    # والكروم بيبدأ مقفول في ملء الشاشة فالشجرة فيها canvas لوحده — عشان كده الطريقة القديمة (تدوّر
    # على «نزّلها» والقارئ في ملء الشاشة) عمرها ما لقت الزرار، والقاعدة فضلت صفر في رن 51762438267.
    # (main، ٢٥ ديسمبر) الترتيب: ضغطة تفتح الكروم ← «نزّلها» ← استنى الملف ← اقفل الكروم ← ضغطة مطوّلة.
    read -r _SW _SH < <(adb shell wm size 2>/dev/null | sed -E 's/.*: ([0-9]+)x([0-9]+).*/\1 \2/')
    _SW=${_SW:-1170}; _SH=${_SH:-2532}
    adb shell input tap $(( _SW / 2 )) $(( _SH / 3 )) >/dev/null 2>&1; sleep 3
    dump
    if grep -qF 'بيانات الآيات' /tmp/ui.xml 2>/dev/null; then
      log "mushaf-highlight: شريط بيانات الآيات ظاهر (الكروم مفتوح)"
      if tapx "نزّلها" >/dev/null 2>&1 || tap "نزّلها" >/dev/null 2>&1; then
        log "mushaf-highlight: «نزّلها» اتضغطت"
      else
        log "mushaf-highlight: «نزّلها» مش في الشجرة"
      fi
    else
      log "mushaf-highlight: مفيش شريط بعد فتح الكروم — نص الشجرة: $(tr -d '\n' < /tmp/ui.xml 2>/dev/null | sed 's/<[^>]*>/ /g' | tr -s ' ' | cut -c1-140)"
    fi
    ayahinfo_wait 18 5 || true
    dbsz=$AYAHINFO_BYTES
    if [ "$dbsz" -le 100000 ]; then
      # الضغطة المطوّلة نفسها بتبدأ التنزيل لما القاعدة غايبة (onLongPress ← onRetryAyahinfo)،
      # فبنعملها مرة هنا كمان قبل ما نحكم إن التنزيل مش شغال.
      log "mushaf-highlight: القاعدة لسه غايبة — ضغطة مطوّلة عشان التنزيل يبدأ"
      adb shell input swipe $(( _SW / 2 )) 1000 $(( _SW / 2 )) 1000 900 >/dev/null 2>&1
      ayahinfo_wait 12 5 || true
      dbsz=$AYAHINFO_BYTES
    fi
    # الكروم بيتقفل تاني قبل الفريمات: ملء الشاشة هو الوضع اللي بنقيس عليه.
    dump
    if grep -qE 'صفحة [0-9٠-٩]+ من المصحف' /tmp/ui.xml 2>/dev/null; then
      adb shell input tap $(( _SW / 2 )) $(( _SH / 3 )) >/dev/null 2>&1; sleep 2
    fi
  fi
  log "mushaf-highlight: ayahinfo bytes=${dbsz:-0}"
mushaf_highlight_facts "ayahinfo_bytes=${dbsz:-0}"

  # لقطة مرجعية على /sdcard (مش في الأرتيفاكت): التظليل بيتقاس بفرق البكسلات قبل/بعد الضغطة
  adb shell screencap -p /sdcard/pre.png >/dev/null 2>&1
  adb pull /sdcard/pre.png /tmp/hl_pre.png >/dev/null 2>&1

  cx=$(( 1170 / 2 ))
  # الضغطة العادية بتقلّب الشريط بس — التحديد بالضغطة المطولة (swipe بنفس النقطة و٩٠٠ms).
  # (main، ٢٥ ديسمبر) نقطة واحدة ماضمناش: رن 51760120361 ضغط على ٤٦٪ من الشاشة ومفيش صف إجراءات.
  # بندوّر على ٣ نقاط على طول الصفحة، وبنوقف عند أول واحدة يظهر عندها الصف.
  local sel="no" ypct cy_used=0
  for ypct in 38 48 58; do
    cy=$(( 2532 * ypct / 100 ))
    adb shell input swipe "$cx" "$cy" "$cx" "$cy" 900 >/dev/null 2>&1; sleep 4; clear_overlays || true
    dump
    if grep -qE 'نسخ|تفسير|استمع من هنا|مشاركة' /tmp/ui.xml 2>/dev/null; then sel="yes"; cy_used=$cy; break; fi
    log "mushaf-highlight: مفيش صف إجراءات عند ${cx},${cy} (${ypct}%)"
  done
  # (main، ٢٥ ديسمبر) cy_used=0 معناها «مفيش صف إجراءات»، و${cy_used:-...} بتاخد الصفر لأنه مش فاضي —
  # فالضغطة كانت بتقع على y=0 (برّه الصفحة) والتكبير كمان مركزه 0. ده سبب «مفيش تظليل» في رن 51775174250:
  # السطر نفسه كان بيقول point=585,0 وأنا ماشوفتهاش.
  if [ "${cy_used:-0}" -gt 0 ]; then cy=$cy_used; else cy=$(( 2532 * 46 / 100 )); fi
  if [ "$sel" = "no" ]; then
    log "mushaf-highlight: التحديد ماحصلش — نص الشاشة: $(tr -d '\n' < /tmp/ui.xml 2>/dev/null | sed 's/<[^>]*>/ /g' | tr -s ' ' | cut -c1-160)"
  fi
  # الفرق بالبكسل هو الدليل الحقيقي: الشجرة فاضية في ملء الشاشة، فصف الإجراءات مش دايماً ظاهر فيها
  adb shell screencap -p /sdcard/post.png >/dev/null 2>&1
  adb pull /sdcard/post.png /tmp/hl_post.png >/dev/null 2>&1
  local changed="no"
  if [ -s /tmp/hl_pre.png ] && [ -s /tmp/hl_post.png ] && [ "$(sha256sum /tmp/hl_pre.png | cut -d' ' -f1)" != "$(sha256sum /tmp/hl_post.png | cut -d' ' -f1)" ]; then changed="yes"; fi
  log "mushaf-highlight: selected=$sel screen_changed_after_press=$changed at ${cx},${cy}"
  mushaf_highlight_facts "press_screen_changed=$changed"
  if [ "$changed" = "no" ]; then
    log "mushaf-highlight: FAIL — الضغطة على ${cx},${cy} ماغيّرتش ولا بكسل، فمفيش دليل على تحديد"
    mushaf_highlight_facts "press_changed_nothing=yes point=${cx},${cy}"
  fi
  # (main، ٢٥ ديسمبر) التوست بيختفي بعد ~٣.٥ ثانية والتظليل بيفضل، فصورة تانية بعد ٥ ثواني بتفرّق
  # الاتنين: pre ≠ late يبقى فيه تغيير دايم على الصفحة، ولو الاتنين اتساووا يبقى اللي شفناه كان توست.
  sleep 5
  adb shell screencap -p /sdcard/late.png >/dev/null 2>&1
  adb pull /sdcard/late.png /tmp/hl_late.png >/dev/null 2>&1
  local persist="no"
  if [ -s /tmp/hl_pre.png ] && [ -s /tmp/hl_late.png ] && [ "$(sha256sum /tmp/hl_pre.png | cut -d' ' -f1)" != "$(sha256sum /tmp/hl_late.png | cut -d' ' -f1)" ]; then persist="yes"; fi
  log "mushaf-highlight: highlight_persistent=$persist (بعد ٥ ثواني من الضغطة)"
  mushaf_highlight_facts "highlight_persistent=$persist"
  mushaf_highlight_facts "page=$pagenow selected=$sel point=${cx},${cy} zoom=1x frame=H1-mushaf-highlight-1x-$w"
  raw_shot "H1-mushaf-highlight-1x-$w"
  local before="$OUT/H1-mushaf-highlight-1x-$w.png"
  if mushaf_pinch_out "$cx" "$cy" 300 900; then
    sleep 3; clear_overlays || true
    raw_shot "H2-mushaf-highlight-zoom-$w"
    if [ -s "$before" ] && [ -s "$OUT/H2-mushaf-highlight-zoom-$w.png" ] && [ "$(sha256sum "$before" | cut -d' ' -f1)" = "$(sha256sum "$OUT/H2-mushaf-highlight-zoom-$w.png" | cut -d' ' -f1)" ]; then
      log "mushaf-highlight: pinch ماغيّرش حاجة — الفريمين متطابقين، التكبير مش مثبت"
      mushaf_highlight_facts "zoom=pinch-APPLIED-BUT-FRAME-IDENTICAL frame=H2-mushaf-highlight-zoom-$w"
    else
      mushaf_highlight_facts "zoom=pinched(2x-target) frame=H2-mushaf-highlight-zoom-$w"
    fi
    # تمرير بسيط جوه الصورة المكبّرة (سحب بإصبع واحد — مسموح لأن الزوم شغال)
    adb shell input swipe "$cx" "$(( cy + 200 ))" "$cx" "$(( cy - 120 ))" 500 >/dev/null 2>&1
    sleep 2; clear_overlays || true
    raw_shot "H3-mushaf-highlight-pan-$w"
    mushaf_highlight_facts "zoom=pinched+pan frame=H3-mushaf-highlight-pan-$w"
  else
    log "mushaf-highlight: التكبير مش متاح على الجهاز ده — مفيش لقطات زوم، ومش هبعت لقطة مكانها"
  fi
  adb shell wm size reset >/dev/null 2>&1
  # (main، ٢٥ ديسمبر) سبب فشل تنزيل قاعدة الآيات بالاسم: الكود بيبلع الاستثناء، فالسطر ده هو الدليل.
  local la
  la=$(adb logcat -d -s MushafArchive MushafWiring 2>/dev/null | grep -i ayahinfo | tail -6 | cut -c1-200 | tr '\n' '~')
  la=$(printf '%s' "$la" | sed 's/~$//;s/~/ | /g')
  [ -z "$la" ] && la="(empty)"
  mushaf_highlight_facts "logcat_ayahinfo=$la"
  if [ "$la" = "(empty)" ]; then
    la=$(adb logcat -d 2>/dev/null | grep -i 'ayahinfo' | tail -4 | cut -c1-200 | tr '\n' '~')
    la=$(printf '%s' "$la" | sed 's/~$//;s/~/ | /g')
    [ -z "$la" ] && la="(no ayahinfo line in any tag)"
    mushaf_highlight_facts "logcat_ayahinfo_any=$la"
  fi
  log "mushaf-highlight: done"
}

fontscale_phase() { # مقاسات الخط لوحدها (main، ٢٥ ديسمبر): ١٢ لقطة على ٣٢٠ — الرئيسية + شريط الجو
# نفس اللقطات اللي جوه الألبوم بالحرف، بس من غير الـ٨٧ التانية: عيب القص في كارت الصلاة بيتقاس
# على ١٢ فريم في ١٢ دقيقة، مش على ألبوم ٨٤ دقيقة على هيد هيتغيّر.
  album_fontscale_phase
}

album_phase() { # الألبوم كله، بالترتيب
  log "album: start"
  designitems_phase light
  designitems_phase dark
  # bottoms_phase بتاخد عرض واحد من WP_WIDTH_DP، والألبوم عايز الاتنين — فبتتنادى مرتين.
  WP_WIDTH_DP=320 bottoms_phase light
  WP_WIDTH_DP=320 bottoms_phase dark
  WP_WIDTH_DP=390 bottoms_phase light
  WP_WIDTH_DP=390 bottoms_phase dark
  album_fontscale_phase
  album_mushaf_theme_phase
  # (main، ٢٥ ديسمبر) تلات شاشات كانت بتغيب عن الألبوم ويرجع «أخضر» وهي ما اتشافتش:
  # الإنجليزي (91..96-en)، المصحف في مصفوفتي الأوضاع (94-mushaf-light/dark)، وقائمة الضغطة
  # المطولة (170/171/172). كلها مراحل موجودة، فبتتنادى هنا بدل ما تتشغّل في رن تاني.
  english_phase
  mat_phase light light
  mat_phase dark dark
  mushafpress_phase
  log "album: done"
}

case "${PHASE:-all}" in
  day) day_phase ;;
  tabbar) tabbar_phase ;;
  bottom1) bottom_phase ;;
  deep1) deep1_phase ;;
  svcpage) svcpage_phase ;;
  final1) final1_phase ;;
  small1) small1_phase ;;
  theme1) theme1_phase ;;
  trains1) trains1_phase ;;
  audit1) audit1_phase light "" ;;
  audit1light) audit1_phase light "L-" ;;
  audit1dark) audit1_phase dark "" ;;
  v478) v478_phase ;;
  transit48) transit48_phase ;;
  home48) home48_phase ;;
  p1fix) p1fix_phase ;;
  reach48) reach48_phase ;;
  mushafpress) mushafpress_phase ;;
  buscmp) buscmp_phase before ;;
  buscmp2) buscmp_phase after ;;
  filtercmp) filtercmp_phase before ;;
  filtercmp2) filtercmp_phase after ;;
  ms-a) mushaf_state_phase a ;;
  mstrace) mstrace_phase ;;
  ms570) ms570_phase ;;
  ms570b) ms570b_phase ;;
  ms3taps) ms3taps_phase ;;
  ms1miss) ms1miss_phase ;;
  trans4) trans4_phase ;;
  filter1) filter1_phase ;;
  dates) dates_phase ;;
  dates2) dates2_phase ;;
  cities2) cities2_phase ;;
  cities3) cities3_phase ;;
  cities4) cities4_phase ;;
  cities5) cities5_phase ;;
  filter2) filter2_phase ;;
  bus1) bus1_phase ;;
  bus2) bus2_phase ;;
  bus3) bus3_phase ;;
  bus4) bus4_phase ;;
  bus5) bus5_phase ;;
  bus6) bus6_phase ;;
  bus7) bus7_phase ;;
  bus8) bus8_phase ;;
  widget1) widget1_phase ;;
  widget2) widget2_phase ;;
  widget3) widget3_phase ;;
  widget4) widget4_phase ;;
  widget5) widget5_phase ;;
  widget6) widget6_phase ;;
  widget7) widget7_phase ;;
  widget8) widget8_phase ;;
  home3) home3_phase ;;
  sweep495) sweep495_phase ;;
  uatest) uatest_phase ;;
  pinwidgets) pinwidgets_phase ;;
  pinsys) pinsys_phase ;;
  qamatrix15) QA_FONT=1.5 qamatrix_phase ;;
  storemushaf) storemushaf_phase ;;
  storemushafdebug) STORE_DEBUG=1 storemushaf_phase ;;
  storemushafp2) STORE_DEBUG=1 STORE_PAGE=2 storemushaf_phase ;;
  passport) passport_phase ;;
  review531) review531_phase ;;
  store7) store7_phase ;;
  store7b) store7b_phase ;;
  review533) review533_phase ;;
  store7c) store7c_phase ;;
  defects533) defects533_phase ;;
  vault533) vault533_phase ;;
  store7clean) store7clean_phase ;;
  store7final) store7final_phase ;;
  defects533b) defects533b_phase ;;
  store7x) store7x_phase ;;
  review533c) review533c_phase ;;
  store7y) store7y_phase ;;
  final533d) final533d_phase ;;
  store7z) store7z_phase ;;
  final535) final535_phase ;;
  tracker535) tracker535_phase ;;
  storeFinal) storeFinal_phase ;;
  storeset541) storeset541_phase ;;
  expensesave) expensesave_phase ;;
  storetop) storetop_phase ;;
  storelight) storelight_phase ;;
  storegaps) storegaps_phase ;;
  storepage) storepage_phase ;;
  storefine) storefine_phase ;;
  storeadh2) storeadh2_phase ;;
  storealign) storealign_phase ;;
  storealign2) storealign2_phase ;;
  storealign3) storealign3_phase ;;
  storealign4) storealign4_phase ;;
  fresh547) fresh547_phase ;;
  uxa547) uxa547_phase ;;
  uxb547) uxb547_phase ;;
  fresh547b) fresh547b_phase ;;
  perm547) perm547_phase ;;
  measured1) measured1_phase ;;
  measured2) measured2_phase ;;
  measured3) measured3_phase ;;
  measured4) measured4_phase ;;
  adhan_only) adhan_only_phase ;;
  measured13) measured13_phase ;;
  adhan_deep) adhan_deep_phase ;;
  crashprobe) crashprobe_phase ;;
  w539) w539_phase ;;
  crashprobe2) crashprobe2_phase ;;
  qamatrix) qamatrix_phase ;;
  boxread) boxread_phase ;;
  playshots) playshots_phase ;;
  hostshot) hostshot_phase ;;
  relexclude) relexclude_phase ;;
  arr1) arr1_phase ;;
  dates3) dates3_phase ;;
  adbkb) adbkb_phase ;;
  ms-b) mushaf_state_phase b ;;
  ms-c) mushaf_state_phase c ;;
  azanproof) azanproof_phase ;;
  wardproof) wardproof_phase ;;
  mushafend) mushafend_phase ;;
  mushafmargins) mushafmargins_phase ;;
  mushafpaper) mushafpaper_phase ;;
  designitems-light) designitems_phase light ;;
  designitems-dark) designitems_phase dark ;;
  cardonly-light) cardonly_phase light ;;
  album) album_phase ;;
  fontscale) fontscale_phase ;;
  mushaf-highlight) mushaf_highlight_phase ;;
  scanvault) scanvault_phase ;;
  svcdetail) svcdetail_phase ;;
  cardonly-dark) cardonly_phase dark ;;
  bottoms-light) bottoms_phase light ;;
  bottoms-dark) bottoms_phase dark ;;
  mbottom-light) mbottom_phase light ;;
  mbottom-dark) mbottom_phase dark ;;
  papersdiag) papersdiag_phase ;;
  adhkar1) adhkar1_phase ;;
  v475) v475_phase ;;
  picker) picker_phase ;;
  acct) acct_phase ;;
  voice) voice_phase ;;
  mat-light) mat_phase light light ;;
  mat-dark) mat_phase dark dark ;;
  mat-black) mat_phase amoled black ;;
  mat-auto) mat_phase system auto ;;
  design) design_phase ;;
  mushafaudio) mushafaudio_phase ;;
  mushaf) mushaf_phase ;;
  night) night_phase ;;
  dark4) dark4_phase ;;
  english) english_phase ;;
  sheets) sheets_phase ;;
  delta) delta_phase ;;
  enlight) enlight_phase ;;
  smoke) smoke_phase ;;
  diag) diag_sources_phase ;;
  diag2) diag2_phase ;;
  checklist) checklist_phase ;;
  caseflows) caseflows_phase ;;
  prices) prices_phase ;;
  terminals) terminals_phase ;;
  papers) papers_phase ;;
  idcard) idcard_phase ;;
  proof) proof_phase ;;
  proof2) proof2_phase ;;
  proof3) proof3_phase ;;
  proof4) proof4_phase ;;
  before1) before1_phase ;;
  avatar) avatar_phase ;;
  # Split phases that reuse an existing phase function with a four-shot list (main, 20 Dec): a phase of nine
  # shots did not finish inside the 15-minute cap.
  d1a|d1b|d1c) day_phase ;;
  # day1/day2/night1/night2/mushaf1/mushaf2/sheets1/sheets2 are the split phases the workflow's own input list
  # offers, and they were never wired here: they fell through to the *) branch, ran the entire sweep, and the
  # 15-minute step cap killed them mid-way (run 50915432179 night1 photographed none of its nine, run
  # 50915428613 day1 lost five of sixteen). Each one now runs only the phase it is named after; the expected-*.txt
  # list still decides which shots are taken.
  day1|day2) day_phase ;;
  night1|night2) night_phase ;;
  mushaf1|mushaf2) mushaf_phase ;;
  sheets1|sheets2) sheets_phase ;;
  svc) svc_phase ;;
  e1) english_phase ;;
  n1a) night_phase ;;
  m1) mushaf_phase ;;
  m2) metro_phase ;;
  e2) e2_phase ;;
  x36) x36_phase ;;
  pickhub) pickhub_phase ;;
  navaccount) navaccount_phase ;;
  seat3) seat3_phase ;;
  audio1) audio1_phase ;;
  srcsheet) srcsheet_phase ;;
  pstates) pstates_phase ;;
  pstates2) pstates2_phase ;;
  t32) t32_phase ;;
  *) day_phase; mushaf_phase; night_phase; english_phase; sheets_phase ;;
esac
# الكراش قبل أي تفسير: لو التطبيق بيموت، اللوج هو الدليل مش التخمين. بعد كل مرحلة، مهما كانت.
adb logcat -d -b crash 2>&1 | tail -120 > "$OUT/logcat-crash.txt" || true
adb logcat -d 2>/dev/null | grep -iE "rafeeq|AndroidRuntime|FATAL|am_proc|ActivityManager" | tail -200 > "$OUT/logcat-app.txt" || true
adb shell dumpsys activity activities 2>/dev/null | grep -iE 'mResumedActivity|topResumedActivity|mFocusedApp' | head -5 > "$OUT/resumed.txt" || true
# أي لقطة من غير ختم (00-first-run بتيجي من الوركفلو قبل السكربت، وwproof-card-before بتتصوّر في نقطة
# مش بتنادي الختم) بتتختم هنا، عشان كل صورة في الطقم تبقى دليل قايم بذاته (قرار الوالد، ١٨ ديسمبر).
stamp_missing() {
  local f b
  for f in "$OUT"/*.png; do
    [ -s "$f" ] || continue
    b=${f%.png}
    [ -s "$b.hash.txt" ] || { stamp "$f"; log "stamp_missing: $(basename "$f")"; }
  done
}
# صورتين بنفس البكسلات = إثبات واحد بإسمين، مهما اختلفت البايتات (ميتاداتا الـPNG بتخلي الـsha مختلف).
# المقارنة على البكسلات نفسها عن طريق ImageMagick، والنتيجة بتتحفظ في duplicates.txt جوه الأرتيفاكت.
dupe_report() {
  local f h
  : > "$OUT/duplicates.txt"
  for f in "$OUT"/*.png; do
    [ -s "$f" ] || continue
    h=$(convert "$f" -depth 8 rgb:- 2>/dev/null | sha256sum | cut -d' ' -f1)
    printf '%s %s\n' "$h" "$(basename "$f")"
  done | sort > /tmp/pixhash.txt
  awk '{ if ($1==prev) { if (!shown) { print "DUPLICATE " prevname; shown=1 } print "DUPLICATE " $2 } else shown=0; prev=$1; prevname=$2 }' /tmp/pixhash.txt > "$OUT/duplicates.txt"
  log "distinct images: $(cut -d' ' -f1 /tmp/pixhash.txt | sort -u | wc -l) of $(ls "$OUT"/*.png 2>/dev/null | wc -l) files"
  log "duplicate pairs reported: $(grep -c DUPLICATE "$OUT/duplicates.txt" 2>/dev/null || echo 0)"
}
stamp_missing
dupe_report
report_remaining "scripts/expected-${PHASE:-day}.txt"


