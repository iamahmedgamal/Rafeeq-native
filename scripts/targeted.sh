#!/usr/bin/env bash
# ٢٨ ديسمبر ١٥:٠٥ — المصحف في التلات ثيمات: ملء شاشة (البارين مخفيين)، لمسة تظهر الزراير ولمسة تخفيها،
# وسحب بنقلة واحدة والسكرين شوت واصلة والصبع لسه على الشاشة (motionevent) عشان يبان إن الصفحة بتتبع الصبع.
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
OUT=${OUT:-shots}; mkdir -p "$OUT"
J="$OUT/mushaf549.txt"
sheet_off() { local i; for i in 1 2 3 4; do dump; grep -qF "تخطّي" /tmp/ui.xml 2>/dev/null || return 0; tap "تخطّي" >/dev/null 2>&1 || true; sleep 4; done; return 0; }
cap() { adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; cp /tmp/ui.xml "$OUT/$1.xml" 2>/dev/null || true; texts > "$OUT/$1-text.txt" 2>&1; if [ -s "$OUT/$1.png" ]; then log "cap $1 OK $(stat -c %s "$OUT/$1.png")"; else log "cap $1 FAILED"; fi; }
chrome_state() { if grep -qE 'نسخ|تفسير|استمع من هنا|صفحة [0-9٠-٩]+ من المصحف' /tmp/ui.xml 2>/dev/null; then echo "ظاهر"; else echo "مخفي"; fi; }
tabbar_state() { if grep -qE 'الرئيسية|حسابي|صلاتك' /tmp/ui.xml 2>/dev/null; then echo "شريط-التابات-ظاهر"; else echo "مفيش-شريط-تابات"; fi; }
center_tap() { adb shell input tap 585 1164 >/dev/null 2>&1; }
set_theme_ui() { # set_theme_ui <فاتح|غامق|أسود>
  local lbl=$1 i
  for i in 1 2 3; do
    navtab account >/dev/null 2>&1 || true
    sleep 4; clear_overlays || true; dump
    grep -qF "المظهر" /tmp/ui.xml 2>/dev/null || { adb shell input swipe 585 1800 585 1100 300 >/dev/null 2>&1; sleep 2; dump; }
    tapx "^$lbl$" >/dev/null 2>&1 || tap "$lbl" >/dev/null 2>&1 || true
    sleep 4; dump
    if grep -qF "المظهر" /tmp/ui.xml 2>/dev/null; then log "theme UI: دوسنا «$lbl» (محاولة $i)"; return 0; fi
    log "theme UI: «$lbl» مش ظاهرة (محاولة $i)"
  done
  return 1
}

adb shell settings put system font_scale 1.0 >/dev/null 2>&1
{ echo "== mushaf 549 $(date -u +%H:%M:%SZ)"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"; } > "$J" 2>&1

for pair in "light:فاتح" "dark:غامق" "amoled:أسود"; do
  TH=${pair%%:*}; LBL=${pair##*:}
  echo "===== الثيم $TH ($LBL)" >> "$J"
  set_theme_ui "$LBL" || log "mushaf: ثيم $TH مش اتغيّر من الواجهة"
  navtab prayer >/dev/null 2>&1 || true
  sleep 4; clear_overlays || true
  if ! enter_mushaf; then log "mushaf: القارئ مافتحش ($TH)"; echo "--- $TH: القارئ مافتحش" >> "$J"; continue; fi
  sleep 4; dump
  echo "--- [$TH] أول دخول: chrome=$(chrome_state) tabs=$(tabbar_state)" >> "$J"
  # ١) ملء الشاشة: لو الزراير ظاهرة نقفلها بلمسة وسط
  if [ "$(chrome_state)" = "ظاهر" ]; then center_tap; sleep 4; dump; fi
  echo "--- [$TH] M1 chrome=$(chrome_state) tabs=$(tabbar_state)" >> "$J"
  cap "M1-$TH-fullscreen"
  # ٢) لمسة تظهر الزراير
  center_tap; sleep 4; dump
  echo "--- [$TH] M2 chrome=$(chrome_state) tabs=$(tabbar_state)" >> "$J"
  cap "M2-$TH-chrome-visible"
  # ٣) لمسة تخفيها تاني
  center_tap; sleep 4; dump
  echo "--- [$TH] M3 chrome=$(chrome_state) tabs=$(tabbar_state)" >> "$J"
  cap "M3-$TH-chrome-hidden-again"
  # ٤) سحب والصبع لسه على الشاشة: DOWN ثم MOVE مع لقطة بين كل خطوة
  adb shell input motionevent DOWN 950 1300 >/dev/null 2>&1; sleep 1
  cap "M4-$TH-swipe-1"
  adb shell input motionevent MOVE 640 1300 >/dev/null 2>&1; sleep 1
  cap "M4b-$TH-swipe-2"
  adb shell input motionevent MOVE 330 1300 >/dev/null 2>&1; sleep 1
  cap "M4c-$TH-swipe-3"
  adb shell input motionevent UP 330 1300 >/dev/null 2>&1; sleep 3; dump
  echo "--- [$TH] بعد السحب: chrome=$(chrome_state)" >> "$J"
  cap "M5-$TH-after-swipe"
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 3
done
log "mushaf done: $(date -u +%H:%M:%SZ)"
