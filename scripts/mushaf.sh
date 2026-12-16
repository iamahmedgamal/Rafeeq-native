#!/usr/bin/env bash
# The mushaf's last page, on its own: the reader is opened ON page 604 through the app's own saved-position key, the
# system's «Viewing full screen / GOT IT» hint is dismissed (last run photographed the hint instead of the page), the
# page indicator is read back, and «التالي» is pressed once to show the last page does not move.
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app
NEW_APK=$(ls app/build/outputs/apk/website/debug/*.apk | head -1)
mkdir -p "$OUT"
log() { echo "[mushaf] $*"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
shot() { adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; }
texts() { python3 - /tmp/ui.xml <<'PY'
import re, sys, xml.etree.ElementTree as ET
try: t = ET.parse(sys.argv[1])
except Exception: print(""); raise SystemExit
seen = []
for n in t.iter('node'):
    for k in ('text', 'content-desc'):
        v = (n.get(k) or '').strip()
        if v and v not in seen: seen.append(v)
print(" | ".join(seen))
PY
}
tap() { local xy; xy=$(python3 scripts/tap-label.py /tmp/ui.xml "$@" 2>/dev/null || true); [ -n "${xy:-}" ] || return 1; set -- $xy; adb shell input tap "$1" "$2"; }
page() { grep -o "صفحة [0-9]* من المصحف" /tmp/ui.xml | head -1; }
clear_overlays() { local i; for i in 1 2 3; do dump; if tap "GOT IT" || tap "فهمت" || tap "إغلاق"; then sleep 2; else return 1; fi; done; }

adb wait-for-device
adb shell wm size 1170x2532 >/dev/null 2>&1
adb shell wm density 480 >/dev/null 2>&1
adb uninstall $PKG >/dev/null 2>&1 || true
adb install -r "$NEW_APK" 2>&1 | tail -1
printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string><string name="rafeeq_last_mushaf_page">604</string></map>' > /tmp/rafeeq_local.xml
adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
adb shell run-as $PKG mkdir -p shared_prefs
adb shell run-as $PKG cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml
adb shell run-as $PKG cat shared_prefs/rafeeq_local.xml | tee "$OUT/mushaf-0-prefs.txt"

adb shell am start -n $PKG/.MainActivity >/dev/null 2>&1; sleep 9
clear_overlays || true
adb shell input tap 351 2291; sleep 3
clear_overlays || true
if tap "المصحف"; then sleep 5; else log "NOT FOUND: المصحف"; fi
clear_overlays || true
if tap "كمّل من هنا"; then sleep 5; clear_overlays || true; fi
dump
log "reader opens at: $(page)"
shot mushaf-1-open; cp /tmp/ui.xml "$OUT/mushaf-1-open.xml" 2>/dev/null || true
texts > "$OUT/mushaf-1-open-text.txt"

xy=$(python3 scripts/tap-label.py /tmp/ui.xml "التالي" 2>/dev/null || true)
if [ -n "${xy:-}" ]; then
  set -- $xy; log "التالي at $1,$2"; adb shell input tap "$1" "$2"; sleep 2
  clear_overlays || true
  dump; log "after one «التالي»: $(page)"
  shot mushaf-2-after; cp /tmp/ui.xml "$OUT/mushaf-2-after.xml" 2>/dev/null || true
  texts > "$OUT/mushaf-2-after-text.txt"
else
  log "NOT FOUND: التالي"
fi
log "done"
