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
shot() { adb shell screencap -p /sdcard/s.png && adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null; }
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
capture() {
  local name=$1; shift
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

adb wait-for-device
adb shell cmd uimode night yes >/dev/null 2>&1
log "uimode: $(adb shell cmd uimode night 2>&1 | tr -d '\r')"
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1
sleep 8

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

capture 01-home "الأقسام الرئيسية" "بطاقة اليوم" || { sleep 3; dismiss_perms || true; capture 01-home "الأقسام الرئيسية" "بطاقة اليوم" || true; }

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

adb logcat -d -b crash 2>&1 | tail -100 > "$OUT/logcat-crash.txt" || true
log "done"
exit 0
