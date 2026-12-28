#!/usr/bin/env bash
# Exact-dp widget frames for the three Rafeeq widgets: provider x theme x size x font scale.
#
# What this is: the debug WidgetGalleryActivity hosted in-process at an exact dp footprint with zero
# host inset (qa_width_dp / qa_height_dp), so every frame is the RemoteViews content at the size the
# matrix names, not a launcher cell that happens to be nearby. It is NOT a launcher proof: a launcher
# cell is measured, not requested. Use widgets-proof.sh for the real-launcher frames.
#
# Debug build only: the gallery lives in src/debug, and the theme/lang prefs are written through
# `run-as`, which a release build refuses.
#
# Knobs (defaults = the full matrix, 72 frames):
#   WMAT_PROVIDERS="prayer radio expenses"
#   WMAT_THEMES="light dark amoled"
#   WMAT_SIZES="286x249 250x110 250x144 250x40"
#   WMAT_FONTS="1.0 2.0"
# A run that has to fit a shorter cap can take one theme at a time, e.g.
#   WMAT_THEMES=dark bash scripts/widgets-matrix.sh
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app; ACT=$PKG/.debug.WidgetGalleryActivity
mkdir -p "$OUT"
PROVIDERS=${WMAT_PROVIDERS:-prayer radio expenses}
THEMES=${WMAT_THEMES:-light dark amoled}
SIZES=${WMAT_SIZES:-286x249 250x110 250x144 250x40}
# The prayer card has two more shapes of its own (4x3 and 2x2); the other two widgets never take them.
PRAYER_SIZES=${WMAT_PRAYER_SIZES:-250x250 110x110 250x110 250x40}
FONTS=${WMAT_FONTS:-1.0 2.0}

log() { echo "[wmat] $*"; printf '%s\n' "[wmat] $*" >> "$OUT/run.log" 2>/dev/null; true; }
hard_fail() { echo "::error::$1: $2" >&2; log "HARD FAIL $1: $2"; exit 1; }

# The host needs the bind permission on a fresh emulator; both spellings exist across API levels.
adb shell appwidget grantbind --package "$PKG" >/dev/null 2>&1 \
  || adb shell cmd appwidget grantbind --package "$PKG" >/dev/null 2>&1 \
  || log "grantbind: neither form ran (already granted, or the emulator refused)"

write_prefs() { # write_prefs <light|dark|amoled>
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><boolean name=\"rfq_welcome_seen\" value=\"true\" /><string name=\"rfq_perms_done\">1</string><string name=\"theme\">$1</string><string name=\"rfq_lang\">ar</string></map>" > /tmp/rafeeq_local.xml
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  local stored
  stored=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -o 'name="theme">[a-z]*' | sed 's/.*>//' | head -1)
  echo "theme=$1 stored=$stored" >> "$OUT/theme-proof.txt"
  [ "$stored" = "$1" ] || hard_fail theme "stored='$stored' wanted='$1' — run-as needs the debug build"
  log "theme=$1 stored=$stored"
}

set_font() { adb shell settings put system font_scale "$1" >/dev/null 2>&1; sleep 1; }

shoot() { # shoot <provider> <theme> <widthDp> <heightDp> <fontScale>
  local p=$1 t=$2 w=$3 h=$4 f=$5 name="wmat-$1-$2-${3}x${4}-f$5"
  adb logcat -c >/dev/null 2>&1 || true
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  adb shell am start -W -n "$ACT" --ei qa_width_dp "$w" --ei qa_height_dp "$h" --es qa_provider "$p" >/dev/null 2>&1
  local i line=""
  for i in $(seq 1 20); do
    sleep 1
    line=$(adb logcat -d -s RafeeqWidgetQA:I '*:S' 2>/dev/null | tr -d '\r' | grep "expected=${w}x${h}dp" | tail -1)
    [ -n "$line" ] && break
  done
  adb logcat -d -s RafeeqWidgetQA:I '*:S' 2>/dev/null | tr -d '\r' > "$OUT/$name.log" || true
  # Every shot keeps the whole logcat, not only the ones that fail (main, 27 Dec 2026): a run of screenshots with
  # no full log is blind, and the tag filter above would hide a crash in the QA path entirely.
  adb logcat -d 2>/dev/null | tr -d '\r' | tail -600 > "$OUT/$name.logcat" || true
  if [ -z "$line" ]; then
    # A filtered logcat is what the shot needs; an unfiltered one is what a FAILURE needs. 27 Dec 2026: every wmat
    # shot failed with "the gallery did not render" and the log kept only the RafeeqWidgetQA tag, so a crash in the
    # QA path would have been invisible. Keep both.
    { echo "--- RafeeqWidgetQA ---"; cat "$OUT/$name.log" 2>/dev/null; echo "--- full logcat (tail) ---";
      adb logcat -d 2>/dev/null | tr -d '\r' | tail -400; } > "$OUT/$name.log.failure" 2>/dev/null || true
    hard_fail "$name" "no geometry line for ${w}x${h} — the gallery did not render (log kept in $OUT/$name.log, full logcat in $OUT/$name.log.failure)"
  fi
  sleep 1
  adb shell screencap -p /sdcard/wmat.png >/dev/null 2>&1 && adb pull /sdcard/wmat.png "$OUT/$name.png" >/dev/null 2>&1
  adb shell uiautomator dump /sdcard/wmat.xml >/dev/null 2>&1; adb pull /sdcard/wmat.xml "$OUT/$name.xml" >/dev/null 2>&1
  local bytes; bytes=$(stat -c%s "$OUT/$name.png" 2>/dev/null || echo 0)
  [ "$bytes" -gt 2000 ] || hard_fail "$name" "screenshot empty (${bytes}B)"
  log "$name ok: $line"
}

for t in $THEMES; do
  write_prefs "$t" || exit 1
  for f in $FONTS; do
    set_font "$f"
    for p in $PROVIDERS; do
      for s in $SIZES; do
        shoot "$p" "$t" "${s%x*}" "${s#*x}" "$f"
      done
      if [ "$p" = "prayer" ]; then
        for s in $PRAYER_SIZES; do
          shoot "$p" "$t" "${s%x*}" "${s#*x}" "$f"
        done
      fi
    done
  done
done
set_font 1.0
adb shell am force-stop "$PKG" >/dev/null 2>&1 || true
log "done: $(ls "$OUT"/wmat-*.png 2>/dev/null | wc -l) frames"
