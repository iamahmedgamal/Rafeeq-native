#!/usr/bin/env bash
# Nine screens at a fixed width, each reached the way a person reaches it and each captured only after
# the screen proves it is the one asked for. The first-run sheet is not tapped: the flag the app reads
# is written before it starts (see the workflow), so the first frame is the real home screen.
#
# Every tap is a fraction of the display, never a pixel from an earlier layout, and the tab row is
# tapped well clear of the system navigation bar.
set -uo pipefail

OUT=${OUT:-shots}
PKG=${PKG:-eg.rafeeq.app}
mkdir -p "$OUT"
REPORT="$OUT/report.txt"
: > "$REPORT"
log() { echo "[screens] $*" | tee -a "$REPORT"; }

W=$(adb shell wm size | tr -d '\r' | sed -n 's/.*Override size: \([0-9]*\)x.*/\1/p')
H=$(adb shell wm size | tr -d '\r' | sed -n 's/.*Override size: [0-9]*x\([0-9]*\).*/\1/p')
[ -z "${W:-}" ] && W=1080
[ -z "${H:-}" ] && H=2400
log "display ${W}x${H}"

dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
# shot — deletes the device file first and retries an empty capture, so a failed screencap can never pull the
# frame the previous shot left behind and file an old screen under a new name (run 50553571182: five shots shared
# one SHA). The hash is logged per shot so a repeat shows up in the log.
shot() {
  local f="$OUT/$1.png" i
  adb shell rm -f /sdcard/s.png >/dev/null 2>&1
  for i in 1 2 3; do
    adb shell screencap -p /sdcard/s.png >/dev/null 2>&1
    adb pull /sdcard/s.png "$f" >/dev/null 2>&1
    [ -s "$f" ] && break
    log "shot $1: capture came back empty (attempt $i)"
    sleep 1
  done
  [ -s "$f" ] || { log "shot $1: FAILED — no frame captured"; return 1; }
  log "shot $1: $(sha256sum "$f" | cut -c1-12)"
}
settle() { sleep 1.2; }

# tap_frac X Y — a tap at a fraction of the display, kept out of the system navigation bar.
tap_frac() {
  local x y
  x=$(awk -v w="$W" -v f="$1" 'BEGIN{printf "%d", w*f}')
  y=$(awk -v h="$H" -v f="$2" 'BEGIN{printf "%d", h*f}')
  adb shell input tap "$x" "$y"
  settle
}

# tap_label LABEL... — tap the first label found in the current hierarchy.
tap_label() {
  dump
  local xy
  xy=$(python3 scripts/tap-label.py /tmp/ui.xml "$@" || true)
  [ -z "${xy:-}" ] && return 1
  set -- $xy
  adb shell input tap "$1" "$2"
  settle
  return 0
}

# dismiss_intro — every lane opens behind its own one-line intro sheet («فهمت»). The sheet is not the
# screen: it is dismissed here, and a frame that still has it is never taken.
dismiss_intro() {
  local xy
  dump
  if grep -qF "فهمت" /tmp/ui.xml 2>/dev/null; then
    xy=$(python3 scripts/tap-label.py /tmp/ui.xml "فهمت" || true)
    if [ -n "${xy:-}" ]; then
      set -- $xy
      adb shell input tap "$1" "$2"
      sleep 1.5
      dump
    fi
  fi
}

# capture NAME EXPECT... — capture only if the hierarchy holds one of the expected strings.
# The phase's own name list, when the run asked for a phase: a phase run photographs its phase and nothing
# else. Before this, PHASE only decided which names the job's check demanded - the script still walked the
# whole sweep, so a phase run spent its 15 minutes on the same shots as every other phase and got cut at the
# cap (run 50553571182 stopped at 15:00).
PHASE_LIST=""
case "${PHASE:-all}" in
  all|"") PHASE_LIST="" ;;
  *) PHASE_LIST="scripts/expected-${PHASE}.txt" ;;
esac
PHASE_NAMES=""
if [ -n "$PHASE_LIST" ] && [ -f "$PHASE_LIST" ]; then
  PHASE_NAMES=" $(tr '\n' ' ' < "$PHASE_LIST") "
  log "phase $PHASE: $(grep -c . "$PHASE_LIST") لقطة متوقعة"
fi
phase_allows() { # phase_allows <name> — is this shot part of the phase the run asked for
  [ -z "$PHASE_NAMES" ] && return 0
  case "$PHASE_NAMES" in *" $1 "*) return 0 ;; esac
  return 1
}

# have_shot <name> — already captured on this hash (HAVE, space separated). A phase run that has the shot
# skips it instead of spending an emulator minute on a frame it already owns; the workflow's expected-name
# check drops the same names, so a skipped shot is not reported missing.
have_shot() {
  [ -n "${HAVE:-}" ] || return 1
  case " ${HAVE} " in *" $1 "*) return 0 ;; esac
  return 1
}
capture() {
  local name=$1; shift
  if ! phase_allows "$name"; then log "SKIPPED $name (مش في مرحلة ${PHASE:-all})"; return 0; fi
  if have_shot "$name"; then log "SKIPPED $name (موجودة على الهاش)"; return 0; fi
  dismiss_intro
  dump
  if grep -qF "فهمت" /tmp/ui.xml 2>/dev/null; then
    cp /tmp/ui.xml "$OUT/$name-unverified.xml" 2>/dev/null || true
    log "SKIPPED $name (its intro sheet would not close)"
    return 1
  fi
  local hit=""
  for want in "$@"; do
    if grep -qF -- "$want" /tmp/ui.xml 2>/dev/null; then hit=$want; break; fi
  done
  if [ -z "$hit" ]; then
    cp /tmp/ui.xml "$OUT/$name-unverified.xml" 2>/dev/null || true
    log "SKIPPED $name (none of: $* )"
    return 1
  fi
  sleep 0.8
  shot "$name"
  log "captured $name (saw «$hit»)"
  return 0
}


# capture_any NAME — for screens that may render as an image (the mushaf page): take the frame anyway and
# record how many text nodes the hierarchy held, so the report says what was actually on screen.
capture_any() {
  local name=$1
  if ! phase_allows "$name"; then log "SKIPPED $name (مش في مرحلة ${PHASE:-all})"; return 0; fi
  if have_shot "$name"; then log "SKIPPED $name (موجودة على الهاش)"; return 0; fi
  dismiss_intro
  dump
  local n
  n=$(grep -o "<node" /tmp/ui.xml 2>/dev/null | wc -l)
  sleep 0.8
  shot "$name"
  cp /tmp/ui.xml "$OUT/$name-hierarchy.xml" 2>/dev/null || true
  log "captured $name (no text requirement; $n nodes)"
}

adb wait-for-device
adb logcat -c >/dev/null 2>&1 || true
adb shell cmd uimode night yes >/dev/null 2>&1
log "uimode: $(adb shell cmd uimode night 2>&1 | tr -d '\r')"
# A cold start on a fresh install can still be drawing when the first dump runs, and the first home frame was
# skipped twice for that reason. Start from a known state and give it the time to settle.
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1
sleep 12

# The permissions sheet is not the home screen: if the prefs trick did not keep it away,
# dismiss it and look again. (Run 2 of 2026-12-15 landed on the sheet and skipped home.)
dismiss_perms() {
  dump
  for want in "تخطى دلوقتي" "يلا نبدأ"; do
    if grep -qF "$want" /tmp/ui.xml 2>/dev/null; then
      local xy
      xy=$(python3 scripts/tap-label.py /tmp/ui.xml "$want" || true)
      if [ -n "${xy:-}" ]; then
        set -- $xy
        adb shell input tap "$1" "$2"
        log "dismissed the permissions sheet with «$want»"
        sleep 2
        return 0
      fi
    fi
  done
  return 1
}
dismiss_perms || true

capture 01-home "الأقسام الرئيسية" "بطاقة اليوم" || {
  sleep 3; dismiss_perms || true
  adb shell input swipe 585 1700 585 1000 300; sleep 1.5
  capture 01-home "الأقسام الرئيسية" "بطاقة اليوم" || {
    log "01-home STILL SKIPPED — screen text: $(python3 -c "import re,sys,xml.etree.ElementTree as ET;t=ET.parse('/tmp/ui.xml');print(' | '.join((n.get('text') or n.get('content-desc') or '').strip() for n in t.iter('node') if (n.get('text') or n.get('content-desc') or '').strip())[:400])" 2>/dev/null)"
  }
}
# عنوان «الأقسام الرئيسية» لازم يبان كامل مش تحت زرار R العائم (طلب 2026-12-15).
adb shell input swipe 585 1500 585 1100 300; sleep 1.5
capture 34-home-sections "الأقسام الرئيسية" "اضغط مطولًا للترتيب"
adb shell input swipe 585 1100 585 1500 300; sleep 1.5

# المجتمع بوضع الزائر: الجهاز مش مسجل دخول، فالمفروض تظهر شاشة تسجيل الدخول بدل الفيد.
# أضيفت في جولة 2026-12-15 (طلب صاحب العمل: المجتمع بوضع الزائر).
if tap_label "اسأل مجرب"; then
  # حالتان ممكنتان: شاشة تسجيل الدخول (الزائر على نسخة فيها Firebase)، أو حالة «المجتمع غير متاح حاليًا»
  # (نسخة البناء دي مش فيها google-services.json). الاتنين بيتصوروا زي ما هما، والـreport بيقول شاف إيه.
  capture 11-community-guest "سجّل دخولك" "المجتمع غير متاح حاليًا"
else
  log "SKIPPED 11-community-guest (no اسأل مجرب card on home)"
fi
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; settle

# Tabs, right to left: الرئيسية، ورقك، مواصلات، صلاتك، حسابي
tap_frac 0.70 0.905; capture 02-waraq "خلص ورقك" "دليل الخدمات" "دوّر على خدمة"
tap_frac 0.50 0.905; capture 03-transit "أروح إزاي" "مترو" "المواصلات"
# The metro schematic (Muse, 20 Dec): the transit tab opens on its sub-route chips, then the metro panel's
# «خريطة المترو» chip, then «رسم تخطيطي». Each step is a labelled tap so a missing control is logged as a skip
# instead of photographing whatever happened to be on screen.
if tap_label "المترو" || tap_label "مترو"; then
  sleep 2
  if tap_label "خريطة المترو"; then
    sleep 2
    if tap_label "رسم تخطيطي"; then
      sleep 2
      capture 43-metro-schematic "رسم تخطيطي" "الصورة" || true
      adb shell input swipe 585 1400 585 900 300; sleep 1
      capture 43b-metro-schematic-scrolled "رسم تخطيطي" || true
    else
      log "SKIPPED 43-metro-schematic (no رسم تخطيطي control in the map panel)"
    fi
  else
    log "SKIPPED 43-metro-schematic (no خريطة المترو chip)"
  fi
else
  log "SKIPPED 43-metro-schematic (no المترو chip on the transit tab)"
fi
tap_frac 0.30 0.905; capture 04-worship "صلاتك" "المصحف" "مواقيت"
tap_frac 0.10 0.905; capture 05-account "حسابي" "الحساب" "الإعدادات"

# القبلة والاستماع من داخل صلاتك
tap_frac 0.30 0.905
if tap_label "القبلة"; then capture 08-qibla "القبلة" "اتجاه"; else log "SKIPPED 08-qibla (no القبلة control inside صلاتك)"; fi
tap_frac 0.30 0.905
if tap_label "الاستماع"; then capture 09-listen "الاستماع" "استمع" "راديو"; else log "SKIPPED 09-listen (no الاستماع control inside صلاتك)"; fi

# الباقات من حسابي
tap_frac 0.10 0.905
if tap_label "الباقات" "شوف الباقات" "اشتراك"; then capture 10-plans "الباقات" "اشتراك" "برو" "Pro"; else log "SKIPPED 10-plans (no plans control inside حسابي)"; fi

# الخزنة والمصروفات: كروت في الرئيسية
tap_frac 0.90 0.905
if tap_label "الخزنة"; then capture 06-vault "الخزنة" "قفل" "مستندات"; else log "SKIPPED 06-vault (no الخزنة tile on home)"; fi
tap_frac 0.90 0.905
if tap_label "المصروفات"; then capture 07-expenses "مصروف" "النهارده"; else log "SKIPPED 07-expenses (no المصروفات tile on home)"; fi

# القبلة في الوضع الفاتح (طلب 2026-12-15): نفس الشاشة بعد ما النظام يتحول للايت، عشان نتأكد إن
# التصميم الجديد شغال في الوضعين مش في الدارك بس.
adb shell cmd uimode night no >/dev/null 2>&1
log "uimode: $(adb shell cmd uimode night 2>&1 | tr -d '\r')"
sleep 2
tap_frac 0.30 0.905
if tap_label "القبلة"; then capture 08b-qibla-light "القبلة" "اتجاه"; else log "SKIPPED 08b-qibla-light (no القبلة control inside صلاتك)"; fi
adb shell cmd uimode night yes >/dev/null 2>&1

# ==== إثباتات 2026-12-15 (المصحف، الراديو، الباركود، المقاعد الحية) ====
adb shell cmd uimode night yes >/dev/null 2>&1
sleep 1

# المصحف: صلاتك → المصحف، صفحة، ثم صفحة تانية، ثم محاولة علامة بضغط مطوّل.
tap_frac 0.30 0.905
if tap_label "المصحف"; then
  sleep 2
  capture 20-mushaf "المصحف" "سورة" "صفحة" "آية" "تحميل"
  if tap_label "التالية" "الصفحة التالية" "التالي"; then :; else adb shell input swipe 200 1500 1000 1500 250; fi
  sleep 2
  capture 20b-mushaf-next "المصحف" "سورة" "صفحة" "آية"
  adb shell input swipe 585 1400 585 1400 900
  sleep 1.5
  capture 20c-mushaf-bookmark "علامة" "حفظ" "العلامة" "صفحة" "المصحف"
  dump; cp /tmp/ui.xml "$OUT/20c-hierarchy.xml" 2>/dev/null || true
else
  log "SKIPPED 20-mushaf (no المصحف chip inside صلاتك)"
fi

# الراديو: صلاتك → الاستماع → «تشغيل البث المباشر»، والدليل من النظام نفسه.
tap_frac 0.30 0.905
if tap_label "الاستماع"; then
  sleep 1.5
  if tap_label "تشغيل البث المباشر"; then
    sleep 8
    capture 21-radio "إيقاف مؤقت" "بيتشغّل دلوقتي" "جاري التشغيل" "حاول تاني"
    dump; cp /tmp/ui.xml "$OUT/21-radio-hierarchy.xml" 2>/dev/null || true
    adb shell dumpsys media_session > "$OUT/radio-media-session.txt" 2>&1 || true
    adb shell dumpsys audio > "$OUT/radio-audio.txt" 2>&1 || true
    adb logcat -d 2>/dev/null | grep -iE "exoplayer|audiotrack|media3|AudioFlinger" | tail -80 > "$OUT/radio-logcat.txt" || true
  else
    log "SKIPPED 21-radio (no تشغيل البث المباشر button)"
  fi
else
  log "SKIPPED 21-radio (no الاستماع chip)"
fi

# الباركود: الرئيسية → «بدّل منتجك» → «امسح الباركود بالكاميرا».
tap_frac 0.90 0.905
sleep 1
if ! tap_label "بدّل منتجك" "منتجك"; then
  adb shell input swipe 585 1700 585 900 300; sleep 1.5
  dump
fi
if tap_label "بدّل منتجك" "منتجك"; then
  sleep 2
  # شاشة المنتجات نفسها (الشرائح والأرقام): مطلوبة في الجولة لإثبات إن الأرقام بتجمع.
  capture 36-products "مقاطعة" "الكل" "منتج"
  dump; cp /tmp/ui.xml "$OUT/36-products-hierarchy.xml" 2>/dev/null || true
  if tap_label "امسح الباركود بالكاميرا" "امسح"; then
    sleep 3
    capture 22-barcode "الكاميرا" "الباركود" "اكتب" "مسح"
    dump; cp /tmp/ui.xml "$OUT/22-barcode-hierarchy.xml" 2>/dev/null || true
  else
    log "SKIPPED 22-barcode (no scan chip on the products screen)"
  fi
else
  log "SKIPPED 22-barcode (no بدّل منتجك tile on home)"
fi

# المقاعد الحية: مواصلات → القطارات، ولو ظهر قسم مقاعد نصوره.
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 6
tap_frac 0.50 0.905
if tap_label "القطارات"; then
  sleep 3
  capture 23-trains "قطار" "رحلة" "المقاعد" "محطة"
  dump; cp /tmp/ui.xml "$OUT/23-trains-hierarchy.xml" 2>/dev/null || true
  if tap_label "المقاعد الحية" "المقاعد"; then
    sleep 3
    capture 23b-live-seats "مقعد" "المقاعد" "متاح" "الرحلات"
  else
    log "SKIPPED 23b-live-seats (no seats control on the trains tab)"
  fi
else
  log "SKIPPED 23-trains (no القطارات chip)"
fi

# ==== جولة ٢ (2026-12-15): صفحة المصحف، شاشة المسح، رحلات القطارات ====
adb shell cmd uimode night yes >/dev/null 2>&1
sleep 1

tap_frac 0.30 0.905
if tap_label "المصحف"; then
  sleep 2
  if tap_label "كمّل من هنا"; then
    sleep 4
    if tap_label "GOT IT"; then sleep 1; log "dismissed the full-screen overlay"; fi
    capture_any 30-mushaf-page
    if tap_label "التالية" "الصفحة التالية" "التالي"; then :; else adb shell input swipe 200 1500 1000 1500 250; fi
    sleep 2
    capture_any 30b-mushaf-next
    # صفحة عميقة (مش من صفحات البداية القصيرة): نقارن حجم النص وامتلاء الصفحة
    # بين صفحة ١/٢ وصفحة من نص المصحف، عشان نعرف الفراغ ده شكل الصفحة الأصلي
    # ولا عيب في الرسم.
    for _ in 1 2 3 4 5 6 7 8 9 10 11 12; do tap_label "التالي" "التالية" >/dev/null 2>&1; sleep 0.6; done
    sleep 2
    capture_any 30f-mushaf-deep
    dump; cp /tmp/ui.xml "$OUT/30f-mushaf-deep-hierarchy.xml" 2>/dev/null || true
    # العلامة: الزر في الشريط العلوي (contentDescription «علامة مرجعية») — مش ضغط مطوّل.
    # بنصوّره قبل وبعد، وبعدها نرجع للرئيسية نشوف صف العلامات اتغير ولا لأ.
    capture_any 30c-mushaf-star-before
    if tap_label "علامة" "معلّمة"; then
      sleep 1.5
      capture_any 30c2-mushaf-star-after
      dump; cp /tmp/ui.xml "$OUT/30c2-star-hierarchy.xml" 2>/dev/null || true
      # هل العلامة اتكتبت فعلاً على القرص؟ بنقرا ملفات التفضيلات بعد الضغط مباشرة.
      for f in $(adb shell run-as eg.rafeeq.app ls shared_prefs 2>/dev/null | tr -d '\r'); do
        echo "--- $f"
        adb shell run-as eg.rafeeq.app cat "shared_prefs/$f" 2>/dev/null | tr -d '\r'
      done > "$OUT/prefs-after-bookmark.txt" 2>&1 || true
    else
      log "SKIPPED 30c2-mushaf-star-after (no علامة مرجعية control in the chrome)"
    fi
    if tap_label "تفسير" "التفسير"; then sleep 3; capture_any 30d-tafsir; else log "SKIPPED 30d-tafsir"; fi
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
    capture 30e-mushaf-bookmarks "صفحة ٢" "صفحة" "العلامات"
  else
    log "SKIPPED 30-mushaf-page (no كمّل من هنا)"
  fi
else
  log "SKIPPED 30-mushaf-page (no المصحف chip)"
fi

adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 6
tap_frac 0.90 0.905
adb shell input swipe 585 1700 585 900 300; sleep 1.5
if ! tap_label "بدّل منتجك" "منتجك"; then
  adb shell input swipe 585 1700 585 700 300; sleep 1.5
fi
if tap_label "بدّل منتجك" "منتجك"; then
  sleep 2
  # شاشة المنتجات نفسها (الشرائح + سطر الأرقام): مطلوبة لإثبات إن الأرقام بتجمع.
  capture 36-products "مقاطعة" "الكل" "منتج"
  dump; cp /tmp/ui.xml "$OUT/36-products-hierarchy.xml" 2>/dev/null || true
  if tap_label "امسح الباركود بالكاميرا" "امسح"; then
    sleep 3
    capture 31-barcode "الكاميرا" "الباركود" "اكتب"
    dump; cp /tmp/ui.xml "$OUT/31-barcode-hierarchy.xml" 2>/dev/null || true
    # الباركود اليدوي: الإميوليتر من غير كاميرا، فالمسار الوحيد هو خانة «أو اكتب أرقام الباركود».
    barcode_try() {
      local code=$1 name=$2
      if tap_label "أو اكتب أرقام الباركود" "اكتب أرقام الباركود"; then
        sleep 1
        # نظّف الخانة الأول (لو فيها رقم قديم) وبعدين اكتب الرقم الجديد.
        for _ in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15; do adb shell input keyevent KEYCODE_DEL >/dev/null 2>&1; done
        adb shell input text "$code"
        sleep 1
        adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1
        sleep 1
        if tap_label "ابحث بالباركود"; then
          sleep 8
          capture_any "$name"
          dump; cp /tmp/ui.xml "$OUT/$name-hierarchy.xml" 2>/dev/null || true
        else
          log "SKIPPED $name (no ابحث بالباركود button)"
        fi
      else
        log "SKIPPED $name (no manual barcode field)"
      fi
    }
    barcode_try 6223000350065 35-barcode-juhayna
    # الخانة اليدوية بتختفي بعد أول نتيجة، فبنعيد فتح الشاشة من الأول للرقم التاني.
    adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
    adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 6
    tap_frac 0.90 0.905
    adb shell input swipe 585 1700 585 900 300; sleep 1.5
    if ! tap_label "بدّل منتجك" "منتجك"; then
      adb shell input swipe 585 1700 585 700 300; sleep 1.5
    fi
    if tap_label "بدّل منتجك" "منتجك"; then
      sleep 2
      barcode_try 6223000758571 35b-barcode-domty
    else
      log "SKIPPED 35b-barcode-domty (products tile not reachable after relaunch)"
    fi
  else
    log "SKIPPED 31-barcode (no scan chip)"
  fi
else
  log "SKIPPED 31-barcode (no بدّل منتجك tile after the scroll)"
fi

tap_frac 0.50 0.905
if tap_label "القطارات"; then
  sleep 3
  dump; cp /tmp/ui.xml "$OUT/32-trains-top.xml" 2>/dev/null || true
  capture 32-trains "القطارات" "محطة القيام" "محطة النزول"
  adb shell input swipe 585 1700 585 800 300; sleep 2
  if tap_label "اعرض" "ابحث" "دوّر" "شوف"; then
    sleep 5
    capture 32b-trains-trips "قطار" "رحلة" "مقاعد" "القيام"
  else
    log "SKIPPED 32b-trains-trips (no search button)"
  fi
  adb shell input swipe 585 1700 585 600 300; sleep 2
  capture 32c-live-seats "المقاعد" "مقعد" "متاح"
  dump; cp /tmp/ui.xml "$OUT/32c-hierarchy.xml" 2>/dev/null || true
else
  log "SKIPPED 32-trains (no القطارات chip)"
fi

# ==== سوبر جيت (باصات): لوحة المقاعد الحية ====
# اللوحة الحية (BusBoardScreen) مركّبة جوه نفس تبويب «سوبر جيت»، تحت كارت الفلاتر
# (TransitCatalogScreens.IntercityTab → BusBoardHost)، فالمطلوب سكرول لحد زر «اعرض الرحلات».
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 6
tap_frac 0.50 0.905
if tap_label "سوبر جيت"; then
  sleep 3
  capture 33-bus-board "سوبر جيت" "من" "إلى"
    dump; cp /tmp/ui.xml "$OUT/33-bus-board-hierarchy.xml" 2>/dev/null || true
  # اللوحة الحية ما بتبعتش طلب غير لما يكون فيه محطة قيام ومحطة وصول مختلفين.
  found=""
  for i in 1 2 3; do
    if grep -qF "اعرض الرحلات" /tmp/ui.xml 2>/dev/null; then found=yes; break; fi
    adb shell input swipe 585 1700 585 1000 300; sleep 2; dump
  done
  if [ -n "$found" ]; then
    # الحقل بيتمدّد في مكانه (BusPlacePickerRow): خانة بحث + أول ٨ محطات. فبنكتب اسم المدينة
    # بالإنجليزي (الفلتر بيطابق nameEn كمان) عشان المحطة تبقى في النتايج، وبعدها نضغط الاسم العربي.
    pick_place() {
      local ascii=$1 arabic=$2 tag=$3
      if tap_label "اختار محطة" "اختيار محطة"; then
        sleep 1
        if tap_label "اكتب اسم المحطة أو المدينة"; then
          sleep 0.5
          adb shell input text "$ascii"
          sleep 2.5
          adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1
          sleep 1
          dump
        fi
        if tap_label "$arabic"; then sleep 2; log "bus $tag = $arabic"; else log "no $arabic in the $tag picker"; fi
      else
        log "SKIPPED bus $tag (no اختار محطة field in view)"
      fi
    }
    # اللوحة بقت أول التبويب، فأول «اختار محطة» هو «من» والتاني «إلى» — بنختار بالترتيب ده.
    pick_place cairo القاهرة from
    pick_place alex الإسكندرية to
    adb shell input swipe 585 1700 585 900 300; sleep 1.5; dump
    if tap_label "اعرض الرحلات"; then
      sleep 14
      capture_any 33b-bus-trips
      adb shell input swipe 585 1700 585 800 300; sleep 2
      capture_any 33c-bus-seats
      dump; cp /tmp/ui.xml "$OUT/33c-bus-seats-hierarchy.xml" 2>/dev/null || true
      if tap_label "خريطة المقاعد"; then
        sleep 3
        capture_any 33d-bus-seatmap
        dump; cp /tmp/ui.xml "$OUT/33d-bus-seatmap-hierarchy.xml" 2>/dev/null || true
      else
        log "SKIPPED 33d-bus-seatmap (no خريطة المقاعد button)"
      fi
    else
      log "SKIPPED 33b-bus-trips (اعرض الرحلات still disabled)"
    fi
  else
    log "SKIPPED 33b-bus-trips (اعرض الرحلات never came into view after 4 scrolls)"
  fi
else
  log "SKIPPED 33-bus-board (no سوبر جيت chip)"
fi

# صفحة المصحف تحت شريط الأزرار (2026-12-16): 604 و605 و14، بنفس شجرة الـUI اللي بنقيس منها.
bash scripts/mushaf-bottom.sh

# كل نداء مقاعد حية بيكتب سطره: المشغّل + كود الاستجابة + حجم الرد (tag: RafeeqLive)
adb logcat -d -s RafeeqLive:* > "$OUT/live-seats-log.txt" 2>&1 || true

adb logcat -d -b crash 2>&1 | tail -100 > "$OUT/logcat-crash.txt" || true
log "done"
exit 0
