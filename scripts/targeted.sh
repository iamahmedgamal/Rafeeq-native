#!/usr/bin/env bash
# ٢٨ ديسمبر ١٣:٣٣ — نسخة بتصوّر بـscreencap مباشرة (phase_allows كان بيرفض اللقطات) وبتتأكد من
# الشاشة بعد كل خطوة قبل ما تدوس، عشان ما تدوسش على هب المواصلات أو الرئيسية.
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
OUT=${OUT:-shots}; mkdir -p "$OUT"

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
cap() {
  adb shell screencap -p /sdcard/s.png >/dev/null 2>&1
  adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1
  { echo "== $1"; texts; } >> "$OUT/store-trains.txt" 2>&1
  if [ -s "$OUT/$1.png" ]; then log "cap $1 OK $(stat -c %s "$OUT/$1.png")"; else log "cap $1 FAILED"; fi
}
on_results() { dump; grep -qF "فلترة" /tmp/ui.xml 2>/dev/null; }
enter_results() {
  local i
  for i in $(seq 1 ${1:-3}); do
    on_results && return 0
    restart_home; sleep 2; sheet_off || true
    navtab transit >/dev/null 2>&1 || true
    sleep 8; clear_overlays || true; dump
    tap "القطارات" >/dev/null 2>&1 || true
    sleep 6; clear_overlays || true; dump
    tap "اعرض القطارات" "اعرض" >/dev/null 2>&1 || true
    sleep 14; clear_overlays || true
    on_results && return 0
    log "enter_results: محاولة $i — مش على شاشة النتائج"
  done
  return 1
}
theme_set() { adb shell cmd uimode night "$( [ "$1" = dark ] && echo yes || echo no )" >/dev/null 2>&1; }

adb shell settings put system font_scale 1.0 >/dev/null 2>&1
{ echo "== store trains $(date -u +%H:%M:%SZ)"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)";
  echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"; } > "$OUT/store-trains.txt" 2>&1

theme_set dark
restart_home; sleep 2; sheet_off || true
if enter_results 3; then
  cap "70-trains-design-results"
  dump
  tapx "القاهرة" >/dev/null 2>&1 || tapfirst '^القاهرة$' >/dev/null 2>&1 || log "store: مفيش اسم محطة في الشجرة"
  sleep 6; dump
  if grep -qF "اكتب اسم المحطة" /tmp/ui.xml 2>/dev/null; then cap "72-trains-design-station"; else log "store: شيت المحطة مافتحش"; fi
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 4
  enter_results 2 || true
  dump
  tap "فلترة" >/dev/null 2>&1 || log "store: مفيش شيب فلترة"
  sleep 6; dump
  if grep -qE "المتاح بس|اعرض الرحلات" /tmp/ui.xml 2>/dev/null; then cap "73-trains-design-filter"; else log "store: شيت الفلترة مافتحش"; fi
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 4
  enter_results 2 || true
  dump; tap "بكرة" >/dev/null 2>&1 || log "store: مفيش شيب بكرة"
  sleep 18; clear_overlays || true
  cap "74-trains-design-sale"
  theme_set light; sleep 5
  if enter_results 3; then cap "75-trains-design-light"; else log "store: الفاتح مش على النتائج"; fi
  theme_set dark
else
  log "store: مش قادر أوصل شاشة نتائج القطار — مفيش فريمات"
fi
log "store trains done: $(date -u +%H:%M:%SZ)"
