#!/usr/bin/env bash
# ٢٨ ديسمبر ١٧:٤٥ — منبه الفجر على بناء 1458b1ab (APK من build-check #1320، debug، مش ٥٤٩).
# بنفتح شاشة المنبه، نصوّر العدّاد، وبعدين نحاول صورة، ونعدّ المحاولات لحد المسألة، ونسجّل logcat.
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
OUT=${OUT:-shots}; mkdir -p "$OUT"
J="$OUT/dawn.txt"
sheet_off() { local i; for i in 1 2 3 4; do dump; grep -qE "تخطّي|Skip" /tmp/ui.xml 2>/dev/null || return 0; tap "تخطّي" "Skip" >/dev/null 2>&1 || true; sleep 4; done; return 0; }
cap() { adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; cp /tmp/ui.xml "$OUT/$1.xml" 2>/dev/null || true; texts > "$OUT/$1-text.txt" 2>&1; log "cap $1 $(stat -c %s "$OUT/$1.png" 2>/dev/null || echo 0)"; }
judge_lines() { adb logcat -d 2>/dev/null | grep -i 'RafeeqDawn' > "$OUT/dawn-judge-$1.txt" 2>&1 || true; echo "--- [$1] RafeeqDawn: $(wc -l < "$OUT/dawn-judge-$1.txt" 2>/dev/null || echo 0) سطر" >> "$J"; cat "$OUT/dawn-judge-$1.txt" >> "$J" 2>/dev/null; }
open_dawn() { # يدوّر على شاشة المنبه في التطبيق
  local i
  for i in 1 2 3 4 5; do
    dump
    grep -qE 'منبه|المنبه|الفجر|صوّر|التقط|دوس مستمر|محاولة' /tmp/ui.xml 2>/dev/null && return 0
    if grep -qE 'المواقيت|المصحف|الأذكار' /tmp/ui.xml 2>/dev/null; then
      tapx "^المواقيت$" >/dev/null 2>&1 || tap "المواقيت" >/dev/null 2>&1 || true; sleep 5; continue
    fi
    navtab prayer >/dev/null 2>&1 || true; sleep 4; clear_overlays || true
    tapx "^الفجر$" >/dev/null 2>&1 || tap "الفجر" >/dev/null 2>&1 || true; sleep 5
  done
  return 1
}

adb shell settings put system font_scale 1.0 >/dev/null 2>&1
{ echo "== dawn $(date -u +%H:%M:%SZ)"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)"; echo "apk: $(basename "${RELAPK_PATH:-?}")"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"; } > "$J" 2>&1
adb logcat -c >/dev/null 2>&1 || true
restart_home; sleep 5; sheet_off || true
navtab prayer >/dev/null 2>&1 || log "dawn: تاب صلاتك مش اتفتح"
sleep 5; clear_overlays || true; dump
{ echo "--- [D0] تاب صلاتك: $(texts | tr '\n' ' | ' | cut -c1-600)"; } >> "$J" 2>&1
cap "D0-prayer-tab"
if open_dawn; then
  dump; { echo "--- [D1] شاشة المنبه: $(texts | tr '\n' ' | ' | cut -c1-600)"; } >> "$J" 2>&1
  cap "D1-dawn-screen"
  judge_lines before
  # ٥ محاولات تصوير
  for n in 1 2 3 4 5; do
    dump
    if tapx "صوّر" >/dev/null 2>&1 || tap "صوّر" "التقط" "تصوير" "دوس مستمر" >/dev/null 2>&1; then
      log "dawn: دوس تصوير (محاولة $n)"
    else
      log "dawn: مفيش زرار تصوير في الشجرة (محاولة $n)"; break
    fi
    sleep 6; clear_overlays || true; dump
    { echo "--- [P$n] بعد المحاولة $n: $(texts | tr '\n' ' | ' | cut -c1-400)"; } >> "$J" 2>&1
    cap "P$n-after-shot"
    judge_lines "p$n"
  done
  dump; cap "D3-after-five"
  judge_lines after5
else
  log "dawn: مش لاقي شاشة المنبه — مفيش فريمات"
  { echo "--- [D0] مش لاقي شاشة المنبه. النص اللي في الشجرة: $(texts | tr '\n' ' | ' | cut -c1-800)"; } >> "$J" 2>&1
fi
adb logcat -d -v threadtime 2>/dev/null | grep -iE 'RafeeqDawn|dawn|FATAL|AndroidRuntime' > "$OUT/dawn-logcat.txt" 2>&1 || true
log "dawn done: $(date -u +%H:%M:%SZ)"
