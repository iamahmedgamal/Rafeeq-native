#!/usr/bin/env bash
# One question only: does the arrange hint («اضغط مطولًا للترتيب») appear once per install instead of
# once per launch? Four frames on one install, with the shared prefs read at each step so the frames
# have a cause behind them:
#   40-hint-first-launch   fresh install, first cold start                -> hint on screen, full width
#   41-hint-second-launch  force-stop, cold start, nothing touched        -> hint still on screen
#                          (by design: the flag is written when the person opens edit mode, not when
#                          the hint is drawn)
#   42-edit-open           long press on «الأقسام الرئيسية»               -> edit mode open, hint gone,
#                          rfq_home_order_hint_seen written to shared prefs
#   43-hint-gone           force-stop, cold start                         -> hint absent (the proof)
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
  sleep 7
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

# The sections band sits below the prayer card; scroll up to it only when it is not already in view.
reach_hint() {
  local i
  for i in 1 2 3 4; do
    dump
    if has "$HINT" || has "$HEAD"; then return 0; fi
    adb shell input swipe 585 $((H * 7 / 10)) 585 $((H * 4 / 10)) 300
    sleep 1.5
  done
  return 1
}

adb wait-for-device
adb logcat -c >/dev/null 2>&1 || true
adb shell cmd uimode night yes >/dev/null 2>&1
log "uimode: $(adb shell cmd uimode night 2>&1 | tr -d '\r')"

# ---- 1. first cold start on the fresh install ----
cold_start
dismiss_perms || true
prefs > "$OUT/prefs-1-first-launch.txt" 2>&1
log "prefs before any touch: $(prefs_line "$OUT/prefs-1-first-launch.txt" || echo 'rfq_home_order_hint_seen absent')"

if reach_hint; then
  log "40-hint-first-launch: hint occurrences = $(count "$HINT")"
  sleep 1
  shot 40-hint-first-launch
  cp /tmp/ui.xml "$OUT/40-hint-first-launch.xml" 2>/dev/null || true
else
  log "SKIPPED 40-hint-first-launch (never reached the sections band)"
fi

# ---- 2. second cold start, nothing touched ----
cold_start
dismiss_perms || true
if reach_hint; then
  log "41-hint-second-launch: hint occurrences = $(count "$HINT")"
  sleep 1
  shot 41-hint-second-launch
  cp /tmp/ui.xml "$OUT/41-hint-second-launch.xml" 2>/dev/null || true
else
  log "SKIPPED 41-hint-second-launch (never reached the sections band)"
fi

# ---- 3. the long press that opens edit mode ----
if reach_hint; then
  xy=$(python3 scripts/tap-label.py /tmp/ui.xml "$HEAD" || true)
  if [ -n "${xy:-}" ]; then
    set -- $xy
    log "long press on «$HEAD» at $1,$2"
    adb shell input swipe "$1" "$2" "$1" "$2" 900
    sleep 2
  else
    log "SKIPPED 42-edit-open (no «$HEAD» node in the hierarchy)"
  fi
fi
dump
if has "رجّع الترتيب الأصلي" || has "تم"; then
  log "42-edit-open: edit mode is open"
else
  log "42-edit-open: edit mode did NOT open"
fi
log "42-edit-open: hint occurrences in edit mode = $(count "$HINT")"
sleep 1
shot 42-edit-open
cp /tmp/ui.xml "$OUT/42-edit-open.xml" 2>/dev/null || true
prefs > "$OUT/prefs-2-after-long-press.txt" 2>&1
log "prefs after the long press: $(prefs_line "$OUT/prefs-2-after-long-press.txt" || echo 'rfq_home_order_hint_seen absent')"

# ---- 4. leave edit mode, cold start again: the hint must not come back ----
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
if reach_hint; then
  n=$(count "$HINT")
  log "43-hint-gone: hint occurrences after the relaunch = $n"
  if [ "$n" -eq 0 ]; then
    log "PROOF 43-hint-gone: the hint is absent after a cold start on the same install"
  else
    log "FAIL 43-hint-gone: the hint came back after the relaunch"
  fi
  sleep 1
  shot 43-hint-gone
  cp /tmp/ui.xml "$OUT/43-hint-gone.xml" 2>/dev/null || true
else
  log "SKIPPED 43-hint-gone (never reached the sections band)"
fi
prefs > "$OUT/prefs-3-end.txt" 2>&1
log "prefs at the end: $(prefs_line "$OUT/prefs-3-end.txt" || echo 'rfq_home_order_hint_seen absent')"

log "done"
exit 0
