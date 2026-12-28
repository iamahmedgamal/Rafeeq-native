#!/usr/bin/env bash
# الجولة المستهدفة (٢٨ ديسمبر ١٢:٥٧): خمس شاشات القطر على البناء المنشور، فاتح وغامق، خط ١٫٠.
# شيت الترحيب بيتقفل الأول — على الـAPK الموقّع الـrun-as مش بيكتب التفضيلات، فالشيت بيقعد قصاد كل بروب.
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"

set_lang() { adb shell cmd uimode night "$( [ "$1" = dark ] && echo yes || echo no )" >/dev/null 2>&1; adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1; adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 8; log "theme=$1"; }
sheet_off() {
  local i
  for i in 1 2 3 4; do
    dump
    grep -qF "تخطّي" /tmp/ui.xml 2>/dev/null || return 0
    tap "تخطّي" >/dev/null 2>&1 || true
    sleep 4
  done
  dump; grep -qF "تخطّي" /tmp/ui.xml 2>/dev/null && log "sheet_off: الشيت لسه مفتوح" && return 1
  return 0
}
cap() { dump; raw_shot "$1"; { echo "== $1"; texts; } >> "$OUT/trains.txt" 2>&1; log "cap $1"; }

adb shell settings put system font_scale 1.0 >/dev/null 2>&1
{ echo "== trains $(date -u +%H:%M:%SZ)"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
  echo "font: $(adb shell settings get system font_scale 2>/dev/null | tr -d '\r')"; } > "$OUT/trains.txt" 2>&1

for th in light dark; do
  set_lang "$th"
  sheet_off || true
  sleep 2
  restart_home; sleep 2; sheet_off || true
  navtab transit >/dev/null 2>&1 || log "trains-$th: تاب مواصلات مش اتفتح"
  sleep 6; clear_overlays || true; dump
  tap "القطارات" >/dev/null 2>&1 || log "trains-$th: شيب القطارات مش في الشجرة"
  sleep 8; clear_overlays || true
  cap "41-trains-top-$th"
  adb shell input swipe 585 1700 585 700 400 >/dev/null 2>&1; sleep 3; dump
  tap "اعرض القطارات" "اعرض" >/dev/null 2>&1 || log "trains-$th: زرار اعرض القطارات مش في الشجرة"
  sleep 15; clear_overlays || true
  cap "42-trains-result-$th"
  restart_home; sleep 2; sheet_off || true
  navtab transit >/dev/null 2>&1 || true; sleep 5; clear_overlays || true; dump
  tap "القطارات" >/dev/null 2>&1 || true; sleep 6; dump
  tapx "القاهرة" >/dev/null 2>&1 || tapfirst '^القاهرة$' >/dev/null 2>&1 || log "trains-$th: القاهرة مش في الشجرة"
  sleep 5; cap "44-station-sheet-$th"
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
  restart_home; sleep 2; sheet_off || true
  navtab transit >/dev/null 2>&1 || true; sleep 5; clear_overlays || true
  scroll_top; dump
  tapfirst '^قطار العاصمة$' >/dev/null 2>&1 || tap "قطار العاصمة" >/dev/null 2>&1 || log "trains-$th: قطار العاصمة مش في الشجرة"
  sleep 6; cap "45-lrt-tab-$th"
  tap "عدلي منصور" >/dev/null 2>&1 || true; sleep 4; dump
  tap "مدينة الفنون والثقافة" >/dev/null 2>&1 || true; sleep 5; dump
  if grep -qE 'ابحث|اكتب اسم المحطة|اختر محطة' /tmp/ui.xml 2>/dev/null; then
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 3
  fi
  cap "45-lrt-route-$th"
  restart_home; sleep 2; sheet_off || true
  navtab transit >/dev/null 2>&1 || true; sleep 5; clear_overlays || true
  scroll_top; dump
  if chip_tap '^سوبر جيت$'; then
    sleep 6; clear_overlays || true
    cap "43-superjet-$th"
  else
    log "trains-$th: شريحة سوبر جيت مش في صف الشرايح — مفيش فريم"
    { echo "== 43-superjet-$th NOT-REACHED"; texts; } >> "$OUT/trains.txt" 2>&1
  fi
done
log "trains done: $(date -u +%H:%M:%SZ)"
