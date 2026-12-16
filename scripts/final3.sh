#!/usr/bin/env bash
# The two that are still open: the mushaf's last page, and the trains result walked to its bottom.
#
# Both failed before for reasons in the script, not in the app: the page was walked with taps the reader could not
# keep up with (it bounced between 241 and 276), and the trains block ran while the full-screen reader was still
# in front, so the tab-bar tap went into the reader. Here the reader opens ON page 604 because the app's own saved
# position key is written before launch, and the trains block force-stops the app first, so it starts at home.
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app
NEW_APK=$(ls app/build/outputs/apk/website/debug/*.apk | head -1)
mkdir -p "$OUT"
log() { echo "[final3] $*"; }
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
rows() { python3 - /tmp/ui.xml <<'PY'
import re, sys, xml.etree.ElementTree as ET
try: t = ET.parse(sys.argv[1])
except Exception: print("0 train rows"); raise SystemExit
r = []
for n in t.iter('node'):
    lab = (n.get('text') or n.get('content-desc') or '').strip()
    if re.match(r'^قطار \d+$', lab): r.append(lab)
print(f"{len(r)} train rows {r[:8]}")
PY
}
page() { grep -o "صفحة [0-9]* من المصحف" /tmp/ui.xml | head -1; }

adb wait-for-device
adb shell wm size 1170x2532 >/dev/null 2>&1
adb shell wm density 480 >/dev/null 2>&1
adb uninstall $PKG >/dev/null 2>&1 || true
adb install -r "$NEW_APK" 2>&1 | tail -1
for perm in android.permission.POST_NOTIFICATIONS android.permission.ACCESS_FINE_LOCATION android.permission.ACCESS_COARSE_LOCATION; do adb shell pm grant $PKG "$perm" >/dev/null 2>&1 || true; done
# The two keys the app reads before it draws: the permissions sheet stays away, and the reader opens on 604.
printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string><string name="rafeeq_last_mushaf_page">604</string></map>' > /tmp/rafeeq_local.xml
adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
adb shell run-as $PKG mkdir -p shared_prefs
adb shell run-as $PKG cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml
adb shell run-as $PKG cat shared_prefs/rafeeq_local.xml | tee "$OUT/final3-0-prefs.txt"

# ---------------------------------------------------------------- 1. the mushaf, at its last page
adb shell am start -n $PKG/.MainActivity >/dev/null 2>&1; sleep 9
dump; texts > "$OUT/final3-1-home-text.txt"; log "home: $(cut -c1-120 "$OUT/final3-1-home-text.txt")"
adb shell input tap 351 2291; sleep 3; dump
if tap "فهمت" || tap "إغلاق"; then sleep 2; dump; fi
if tap "المصحف"; then
  sleep 5; dump
  if tap "فهمت" || tap "GOT IT"; then sleep 2; dump; fi
  if tap "كمّل من هنا"; then sleep 5; dump; fi
  shot final3-2-mushaf; cp /tmp/ui.xml "$OUT/final3-2-mushaf.xml" 2>/dev/null || true
  texts > "$OUT/final3-2-mushaf-text.txt"
  log "mushaf opens at: $(page)"
  # «التالي» once, then read the page back: the last page must not move forward.
  xy=$(python3 scripts/tap-label.py /tmp/ui.xml "التالي" 2>/dev/null || true)
  if [ -n "${xy:-}" ]; then set -- $xy; adb shell input tap "$1" "$2"; sleep 2; dump; log "after one «التالي»: $(page)"; fi
  shot final3-3-mushaf-after; cp /tmp/ui.xml "$OUT/final3-3-mushaf-after.xml" 2>/dev/null || true
  texts > "$OUT/final3-3-mushaf-after-text.txt"
else
  log "NOT FOUND: المصحف"
fi

# ---------------------------------------------------------------- 2. the trains result, to its bottom
adb shell am force-stop $PKG >/dev/null 2>&1; sleep 2
adb shell am start -n $PKG/.MainActivity >/dev/null 2>&1; sleep 8
adb shell input tap 585 2291; sleep 3; dump
if tap "فهمت" || tap "إغلاق"; then sleep 2; dump; fi
if tap "القطارات"; then sleep 4; dump; else log "NOT FOUND: القطارات"; fi
adb shell input swipe 585 1700 585 800 300; sleep 2; dump
if tap "اعرض" "ابحث" "دوّر" "شوف"; then sleep 9; dump; else log "NOT FOUND: the search button"; fi
shot final3-4-trains-top; cp /tmp/ui.xml "$OUT/final3-4-trains-top.xml" 2>/dev/null || true
log "trains top: $(rows) | header: $(grep -o 'في الجدول بس[^<|]*' /tmp/ui.xml | head -1)"
for i in 1 2 3 4 5 6 7 8; do
  dump; cp /tmp/ui.xml "$OUT/final3-5-trains-$i.xml" 2>/dev/null || true; shot "final3-5-trains-$i"
  log "trains step $i: $(rows)"
  adb shell input swipe 585 1800 585 700 300; sleep 2
done
log "done"
