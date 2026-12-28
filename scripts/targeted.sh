#!/usr/bin/env bash
# صور المتجر (٢٨ ديسمبر ١:٠٥): ست شاشات قطار من التطبيق نفسه، ١١٧٠×٢٥٣٢، من غير ختم الهارنس.
# شيت الترحيب بيتقفل الأول. البروب بقى بيدوّر على الحاجة اللي بتتلمس (اسم المحطة في كارت المسار،
# شيب «فلترة») مش على عنوان الشيت اللي جواه — ده اللي كان بيمنع ٧٢ و٧٣ من ٢٥ ديسمبر.
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
# بعد الـeval: هو اللي بيحدد PHASE_NAMES من قايمة اللقطات المتوقعة، فأي تصفير قبلها بيتلغي.
PHASE_NAMES=""

sheet_off() {
  local i
  for i in 1 2 3 4; do
    dump
    grep -qF "تخطّي" /tmp/ui.xml 2>/dev/null || return 0
    tap "تخطّي" >/dev/null 2>&1 || true
    sleep 4
  done
  return 0
}
cap() { dump; clean_shot "$1"; { echo "== $1"; texts; } >> "$OUT/store-trains.txt" 2>&1; log "cap $1"; }
theme_set() { adb shell cmd uimode night "$( [ "$1" = dark ] && echo yes || echo no )" >/dev/null 2>&1; }

adb shell settings put system font_scale 1.0 >/dev/null 2>&1
{ echo "== store trains $(date -u +%H:%M:%SZ)"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
  echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')";
  echo "font: $(adb shell settings get system font_scale 2>/dev/null | tr -d '\r')"; } > "$OUT/store-trains.txt" 2>&1

theme_set dark
restart_home; sleep 2; sheet_off || true
navtab transit >/dev/null 2>&1 || log "store: تاب مواصلات مش اتفتح"
sleep 25; clear_overlays || true; dump
tap "القطارات" >/dev/null 2>&1 || log "store: مفيش شيب القطارات"
sleep 8; clear_overlays || true; dump
tap "اعرض القطارات" "اعرض" >/dev/null 2>&1 || log "store: مفيش زرار اعرض القطارات"
sleep 14; clear_overlays || true
cap "70-trains-design-results"
fabcheck 70-trains-design-results || true
# تايم لاين المحطات
tap "عرض المحطات" >/dev/null 2>&1 || log "store: مفيش «عرض المحطات»"
sleep 15; clear_overlays || true
cap "71-trains-design-stops"
tap "رجوع" >/dev/null 2>&1 || true; sleep 6; dump
# شيت المحطة: من اسم المحطة في كارت المسار
tapx "القاهرة" >/dev/null 2>&1 || tapfirst '^القاهرة$' >/dev/null 2>&1 || tap "القاهرة" >/dev/null 2>&1 || log "store: مفيش اسم المحطة في كارت المسار"
sleep 8; dump
log "store: بعد ضغط اسم المحطة — $(texts | cut -c1-260)"
cap "72-trains-design-station"
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 5; dump
# شيت الفلترة: شيب «فلترة»
tap "فلترة" >/dev/null 2>&1 || log "store: مفيش شيب «فلترة»"
sleep 8; dump
log "store: بعد شيب فلترة — $(texts | cut -c1-260)"
cap "73-trains-design-filter"
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 5; dump
# يوم لسه بيتباع
tap "بكرة" >/dev/null 2>&1 || log "store: مفيش شيب «بكرة»"
sleep 16; clear_overlays || true
cap "74-trains-design-sale"
# الفاتح
theme_set light
sleep 6; clear_overlays || true
restart_home; sleep 2; sheet_off || true
navtab transit >/dev/null 2>&1 || true
sleep 25; clear_overlays || true; dump
tap "القطارات" >/dev/null 2>&1 || true; sleep 8; dump
tap "اعرض القطارات" "اعرض" >/dev/null 2>&1 || true
sleep 14; clear_overlays || true
cap "75-trains-design-light"
log "store trains done: $(date -u +%H:%M:%SZ)"
