#!/usr/bin/env bash
# Two questions on one install of this build:
#   1. At rest, at the top of the home, does the floating R button still cover «الأقسام الرئيسية» and
#      «اضغط مطولًا للترتيب»? (the lane was written as `end`, which is the left side in this RTL app)
#   2. Does the arrange hint appear once per install instead of once per launch?
# Frames:
#   40-home-top-fab        rest, top of home, FAB on screen   -> heading and hint clear of the button
#   41-home-hint-full      one small scroll, FAB hidden       -> the hint line whole, clean frame
#   42-hint-second-launch  force-stop, cold start, untouched  -> hint still on screen (by design: the
#                          flag is written when edit mode opens, not when the hint is drawn)
#   43-edit-open           long press on «الأقسام الرئيسية»   -> edit mode, hint gone, flag written
#   44-hint-gone           force-stop, cold start             -> hint absent (the proof)
set -uo pipefail

OUT=${OUT:-shots}
PKG=${PKG:-eg.rafeeq.app}
mkdir -p "$OUT"
REPORT="$OUT/report.txt"
: > "$REPORT"
log() { echo "[hint] $*" | tee -a "$REPORT"; }

W=$(adb shell wm size | tr -d '\r' | sed -n 's/.*Override size: \([0-9]*\)x.*/\1/p')
H=$(adb shell wm size | tr -d '\r' | sed -n 's/.*Override size: [0-9]*x\([0-9]*\).*/\1/p')
[ -z "${W:-}" ] && W=1080
[ -z "${H:-}" ] && H=2400
log "display ${W}x${H}"

HINT="اضغط مطولًا للترتيب"
HEAD="الأقسام الرئيسية"

dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
shot() { adb shell screencap -p /sdcard/s.png && adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null; }
has() { grep -qF -- "$1" /tmp/ui.xml 2>/dev/null; }
count() { grep -o -F -- "$1" /tmp/ui.xml 2>/dev/null | wc -l | tr -d ' '; }
prefs() {
  local f
  for f in $(adb shell run-as "$PKG" ls shared_prefs 2>/dev/null | tr -d '\r'); do
    echo "--- $f"
    adb shell run-as "$PKG" cat "shared_prefs/$f" 2>/dev/null | tr -d '\r'
  done
}
prefs_line() { grep -o "rfq_home_order_hint_seen[^>]*" "$1" 2>/dev/null | head -3; }

cold_start() {
  adb shell am force-stop "$PKG" >/dev/null 2>&1
  sleep 1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1
  sleep 9
}

dismiss_perms() {
  dump
  local want xy
  for want in "تخطى دلوقتي" "يلا نبدأ"; do
    if has "$want"; then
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

adb wait-for-device
adb logcat -c >/dev/null 2>&1 || true
adb shell cmd uimode night yes >/dev/null 2>&1
log "uimode: $(adb shell cmd uimode night 2>&1 | tr -d '\r')"

# ---- 1. rest position, FAB on screen: heading and hint must clear the button ----
cold_start
dismiss_perms || true
dump
log "40-home-top-fab: heading occurrences = $(count "$HEAD"), hint occurrences = $(count "$HINT")"
shot 40-home-top-fab
cp /tmp/ui.xml "$OUT/40-home-top-fab.xml" 2>/dev/null || true
prefs > "$OUT/prefs-1-first-launch.txt" 2>&1
log "prefs before any touch: $(prefs_line "$OUT/prefs-1-first-launch.txt" || echo 'rfq_home_order_hint_seen absent')"

# ---- 2. one small scroll: the FAB hides, the hint line is whole ----
adb shell input swipe 585 $((H * 6 / 10)) 585 $((H * 45 / 100)) 300
sleep 2
dump
log "41-home-hint-full: hint occurrences = $(count "$HINT")"
shot 41-home-hint-full
cp /tmp/ui.xml "$OUT/41-home-hint-full.xml" 2>/dev/null || true

# ---- 3. second cold start, nothing touched ----
cold_start
dismiss_perms || true
dump
log "42-hint-second-launch: hint occurrences = $(count "$HINT")"
shot 42-hint-second-launch
cp /tmp/ui.xml "$OUT/42-hint-second-launch.xml" 2>/dev/null || true

# ---- 4. the long press that opens edit mode ----
xy=$(python3 scripts/tap-label.py /tmp/ui.xml "$HEAD" || true)
if [ -n "${xy:-}" ]; then
  set -- $xy
  log "long press on «$HEAD» at $1,$2"
  adb shell input swipe "$1" "$2" "$1" "$2" 900
  sleep 2
else
  log "SKIPPED 43-edit-open (no «$HEAD» node in the hierarchy)"
fi
dump
if has "رجّع الترتيب الأصلي" || has "تم"; then
  log "43-edit-open: edit mode is open"
else
  log "43-edit-open: edit mode did NOT open"
fi
log "43-edit-open: hint occurrences in edit mode = $(count "$HINT")"
shot 43-edit-open
cp /tmp/ui.xml "$OUT/43-edit-open.xml" 2>/dev/null || true
prefs > "$OUT/prefs-2-after-long-press.txt" 2>&1
log "prefs after the long press: $(prefs_line "$OUT/prefs-2-after-long-press.txt" || echo 'rfq_home_order_hint_seen absent')"

# ---- 5. leave edit mode, cold start again: the hint must not come back ----
xy=$(python3 scripts/tap-label.py /tmp/ui.xml "تم" || true)
if [ -n "${xy:-}" ]; then
  set -- $xy
  adb shell input tap "$1" "$2"
  sleep 2
  log "closed edit mode with «تم»"
else
  log "no «تم» button found; leaving edit mode with BACK"
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1
  sleep 2
fi

cold_start
dismiss_perms || true
dump
n=$(count "$HINT")
log "44-hint-gone: hint occurrences after the relaunch = $n"
if [ "$n" -eq 0 ]; then
  log "PROOF 44-hint-gone: the hint is absent after a cold start on the same install"
else
  log "FAIL 44-hint-gone: the hint came back after the relaunch"
fi
shot 44-hint-gone
cp /tmp/ui.xml "$OUT/44-hint-gone.xml" 2>/dev/null || true
prefs > "$OUT/prefs-3-end.txt" 2>&1
log "prefs at the end: $(prefs_line "$OUT/prefs-3-end.txt" || echo 'rfq_home_order_hint_seen absent')"

log "done"
exit 0
