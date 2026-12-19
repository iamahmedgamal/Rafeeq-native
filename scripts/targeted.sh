#!/usr/bin/env bash
# الجولة المستهدفة: الشاشات الأربع اللي ميوز طلبت إثباتها، عربي وإنجليزي، على هاش واحد.
# بتاخد كل الدوال من widgets-proof.sh زي ما هي، وبعدين بتنفّذ اللي مطلوب بس.
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"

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

# ٤٣ سوبر جيت: صف الشرايح ثم الشريحة ثم عنوان اللوحة.
shot_superjet() { # shot_superjet <name> <title-regex>
  restart_home; transit_home || true
  if chip_tap 'سوبر جيت|SuperJet'; then
    sleep 5
    probe "$1" "$2" 20 'مواصلات|Transit' || true
  else
    log "PROBE FAILED $1: شريحة سوبر جيت مش ظاهرة"
  fi
}

# ٤٤ و٤٤ب: شيت المحطة وبحثها.
shot_station() { # shot_station <sheet-name> <search-name> <sheet-regex> <result-regex>
  restart_home; transit_home || true
  chip_tap 'القطارات|Railways|Trains' || true; sleep 4; dump
  for _i in 1 2 3; do
    dump
    grep -qE "$3" /tmp/ui.xml && break
    tapx "القاهرة" >/dev/null 2>&1 || tapfirst '^القاهرة$|^Cairo$' >/dev/null 2>&1 || true
    sleep 3
  done
  probe "$1" "$3" 15 || true
  # رن 50170814569: الخانة فضلت فاضية (الـplaceholder لسه ظاهر) رغم إن type_text قال "typed" —
  # لأنه بيدوّر على النص في الشجرة، والنص كان في مكان تاني. الشرط بقى إن الـplaceholder يختفي.
  local typed=0
  for _t in 1 2 3; do
    dump
    tapclass EditText >/dev/null 2>&1 || true; sleep 1
    # «القاهرة» مش «بنها»: بعد شريط المحافظات (19 Dec) قايمة المحطات بقت تفتح على محافظات، و«بنها» ما ظهرتش
    # في آخر رن فالسطر ده بقى أحمر. القاهرة أول المحطات الـ٣٩ وبتحقق نفس الحاجة: لاتيني يطلّع عربي.
    adb shell input text "cairo" >/dev/null 2>&1 || true
    sleep 2; dump
    if ! grep -qE 'اكتب اسم المحطة|Type the station name|Type a station name' /tmp/ui.xml; then typed=1; break; fi
    log "$2: الخانة لسه فاضية بعد المحاولة $_t"
    for _i in 1 2 3 4 5 6 7 8; do adb shell input keyevent KEYCODE_DEL >/dev/null 2>&1 || true; done
    sleep 1
  done
  [ "$typed" = 1 ] && log "$2: الخانة استلمت cairo" || log "$2: الكتابة ما ثبتتش"
  sleep 3; dump
  if ! tapfirst 'القاهرة|Cairo|QAHIRA' 0; then
    for _i in 1 2 3 4 5 6; do adb shell input keyevent KEYCODE_DEL >/dev/null 2>&1 || true; done
    sleep 2; dump
    for _i in 1 2 3 4; do if tapfirst 'القاهرة|Cairo|QAHIRA' 0; then break; fi; adb shell input swipe 585 1700 585 1000 300 >/dev/null 2>&1; sleep 2; dump; done
  fi
  sleep 4
  probe "$2" "$4" 15 || true
}

# ٧٠ فورم المصروفات: زرار «أضف» بتاع التصنيف المخصص (عيب «أضف» المقطوع، ١٩ ديسمبر).
shot_expenses_form() {
  restart_home
  # The expenses card is half the width inside the two-card row now, and its label is «مصروفات» (19 Dec): the tap
  # goes to the card by its accessibility label, and the free-text fallback covers the English build.
  tapdesc 'المصروفات|Expenses' >/dev/null 2>&1 || tapx 'المصروفات|Expenses' >/dev/null 2>&1 || tapfirst '^مصروفات$|^Expenses$' >/dev/null 2>&1 || true
  sleep 4; dump
  for _i in 1 2 3 4 5 6 7 8; do
    grep -qE 'إضافة تصنيف مخصص|Add a custom category' /tmp/ui.xml && break
    adb shell input swipe 585 1700 585 900 300 >/dev/null 2>&1; sleep 2; dump
  done
  probe 70-expenses-form 'إضافة تصنيف مخصص|Add a custom category' 15 || true
}

# ٧١ منتقي التاريخ: نصه بقى عربي بلغة التطبيق (قرار ١٩ ديسمبر).
shot_date_picker() {
  restart_home; transit_home || true
  if chip_tap 'سوبر جيت|SuperJet'; then
    sleep 5
    # The chip's own text is the label, and after 19 Dec that label reads «النهارده» when the day is today. Both are
    # tried, plus the chip's container, because the tap on the label alone did not open the dialog.
    tapx 'يوم السفر|Travel date|النهارده|Today' >/dev/null 2>&1 || tapfirst 'يوم السفر|Travel date|النهارده|Today' >/dev/null 2>&1 || true
    sleep 3
    dump
    if ! grep -qE 'اختر|تاريخ|Select date|December|ديسمبر' /tmp/ui.xml; then
      log "71-date-picker: الديالوج مافتحش من أول ضغطة — بنجرب على سطر الشريحة كلها"
      tapfirst 'يوم السفر|Travel date|النهارده|Today' 900 >/dev/null 2>&1 || true
      sleep 3
    fi
    probe 71-date-picker 'تاريخ|ديسمبر|Select date|December' 15 || true
  else
    log "PROBE FAILED 71-date-picker: شريحة سوبر جيت مش ظاهرة"
  fi
}

log "targeted run: $(date -u +%H:%M:%SZ)"

# الرئيسية: عربي وإنجليزي (المصروفات + سطر الجو + ممر الفاب).
set_lang dark ar
restart_home; sleep 2
probe 60-home 'الخزنة' 20 'الرئيسية|Home' || true
fabcheck 60-home
set_lang dark en
restart_home; sleep 2
probe 60b-home-en 'Main sections' 20 'Home' || true
fabcheck 60b-home-en

# المواصلات: سوبر جيت وشيت المحطة، بالعربي.
set_lang dark ar
shot_superjet 43-superjet 'سوبر جيت والشركات'
shot_station 44-station-sheet 44b-station-search 'اكتب اسم المحطة' 'القاهرة|Cairo'
# 44e: نفس الشيت بعد سحبة صغيرة لتحت. الصورة الساكنة بتوريك صف أول مقطوع عند حافة الشاشة، ومش باين
# منها إذا كان القطع من حافة العرض ولا الصف نفسه. السحبة بتفرّق بينهم: لو الصف كامل بعد السحبة،
# المشكلة في المسافة اللي تحت آخر صف مش في الصف.
adb shell input swipe 585 1750 585 1250 300 >/dev/null 2>&1; sleep 2; dump
probe 44e-station-sheet-scrolled 'ابو تشت|ABU TISHT|محطة' 10 || true

# ونفس الاتنين بالإنجليزي.
set_lang dark en
shot_superjet 43b-superjet-en 'SuperJet and companies'
shot_station 44c-station-sheet-en 44d-station-search-en 'Type the station name' 'Cairo|القاهرة'

# المصروفات ومنتقي التاريخ — بنود دفعة ١.
set_lang dark ar
shot_expenses_form
shot_date_picker

log "targeted done: $(date -u +%H:%M:%SZ)"
