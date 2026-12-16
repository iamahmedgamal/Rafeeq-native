#!/usr/bin/env bash
# The leftovers, in one emulator session, each with a png AND a hierarchy so nothing rests on a claim:
#
#   1. the adhan upgrade, with the v6 channels' OWN lines kept (deleted channels stay in dumpsys as tombstones,
#      so a count says nothing — the mDeleted flag does);
#   2. the community card, after dismissing the lane's intro sheet (the first attempt photographed the sheet);
#   3. the vault;
#   4. the mushaf walked to its last page, with the page indicator read back;
#   5. the trains result walked to its bottom, counting the train rows at every step.
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app
NEW_APK=$(ls app/build/outputs/apk/website/debug/*.apk | head -1)
OLD_APK=${OLD_APK:-/tmp/old.apk}
mkdir -p "$OUT"
log() { echo "[final] $*"; }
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
dismiss() { # the one-line intro sheet every lane opens behind, plus the permissions sheet
  local i
  for i in 1 2 3; do
    dump
    if tap "فهمت" || tap "إغلاق" || tap "تخطى دلوقتي" || tap "يلا نبدأ" || tap "GOT IT"; then sleep 2; log "dismissed an overlay"; else return 1; fi
  done
}
rows() { python3 - /tmp/ui.xml <<'PY'
import re, sys, xml.etree.ElementTree as ET
try: t = ET.parse(sys.argv[1])
except Exception: print("0 train rows"); raise SystemExit
rows = []
for n in t.iter('node'):
    lab = (n.get('text') or n.get('content-desc') or '').strip()
    if re.match(r'^قطار \d+$', lab): rows.append(lab)
print(f"{len(rows)} train rows {rows[:8]}")
PY
}

adb wait-for-device
adb shell wm size 1170x2532 >/dev/null 2>&1
adb shell wm density 480 >/dev/null 2>&1

# ---------------------------------------------------------------- 1. the upgrade, with the v6 lines kept
if [ -f "$OLD_APK" ]; then
  log "old apk $(sha256sum "$OLD_APK" | cut -c1-12), new apk $(sha256sum "$NEW_APK" | cut -c1-12)"
  adb uninstall $PKG >/dev/null 2>&1 || true
  adb install -r "$OLD_APK" 2>&1 | tail -1
  for perm in android.permission.POST_NOTIFICATIONS android.permission.ACCESS_FINE_LOCATION android.permission.ACCESS_COARSE_LOCATION; do adb shell pm grant $PKG "$perm" >/dev/null 2>&1 || true; done
  adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || true
  sleep 12
  { echo "before the upgrade:"; adb shell dumpsys notification --noredact 2>/dev/null | grep "mId='rafeeq_prayer_voice" | sed 's/^ *//'; } > "$OUT/final-1-before-v6-lines.txt"
  log "before: $(grep -c "mId='rafeeq_prayer_voice_.*_v6'" "$OUT/final-1-before-v6-lines.txt") v6 lines"
  adb install -r "$NEW_APK" 2>&1 | tail -1
  adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || true
  sleep 14
  { echo "after the upgrade:"; adb shell dumpsys notification --noredact 2>/dev/null | grep "mId='rafeeq_prayer_voice" | sed 's/^ *//'; } > "$OUT/final-2-after-lines.txt"
  log "after: v6 $(grep -c "mId='rafeeq_prayer_voice_.*_v6'" "$OUT/final-2-after-lines.txt") lines, of which deleted $(grep "mId='rafeeq_prayer_voice_.*_v6'" "$OUT/final-2-after-lines.txt" | grep -c 'mDeleted=true'), v7 $(grep -c "_v7'" "$OUT/final-2-after-lines.txt") lines"
  grep "_v7'" "$OUT/final-2-after-lines.txt" | sed 's/, mLights.*//' | sed 's/^ *//' > "$OUT/final-2-v7-sounds.txt"
else
  log "no old apk, skipping the upgrade half"
fi

# ---------------------------------------------------------------- 2. home, community, vault
# The permissions sheet is not the home screen. The sweep keeps it away by writing the flag the app reads before it
# starts; this script had replaced that step, which is why the first attempt photographed the sheet and every tap
# after it went nowhere.
printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string></map>' > /tmp/rafeeq_local.xml
adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
adb shell run-as $PKG mkdir -p shared_prefs
adb shell run-as $PKG cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml
adb shell run-as $PKG cat shared_prefs/rafeeq_local.xml > "$OUT/final-2b-prefs.txt"
adb shell am force-stop $PKG >/dev/null 2>&1; sleep 1
adb shell am start -n $PKG/.MainActivity >/dev/null 2>&1; sleep 8
dismiss || true
dump; cp /tmp/ui.xml "$OUT/final-3-home.xml" 2>/dev/null || true; shot final-3-home; texts > "$OUT/final-3-home-text.txt"
log "home: $(cut -c1-160 "$OUT/final-3-home-text.txt")"

if tap "اسأل مجرب"; then
  sleep 4; dismiss || true
  dump; cp /tmp/ui.xml "$OUT/final-4-community.xml" 2>/dev/null || true; shot final-4-community; texts > "$OUT/final-4-community-text.txt"
  log "community: $(cut -c1-200 "$OUT/final-4-community-text.txt")"
  adb shell input keyevent 4; sleep 2; dismiss || true
else
  log "NOT FOUND: اسأل مجرب"
fi

dump
if tap "الخزنة"; then
  sleep 4; dismiss || true
  dump; cp /tmp/ui.xml "$OUT/final-5-vault.xml" 2>/dev/null || true; shot final-5-vault; texts > "$OUT/final-5-vault-text.txt"
  log "vault: $(cut -c1-200 "$OUT/final-5-vault-text.txt")"
  adb shell input keyevent 4; sleep 2; dismiss || true
else
  log "NOT FOUND: الخزنة"
fi

# ---------------------------------------------------------------- 3. the mushaf, to its last page
adb shell am start -n $PKG/.MainActivity >/dev/null 2>&1; sleep 6
adb shell input tap 351 2291; sleep 3; dismiss || true; dump
if tap "المصحف"; then
  sleep 4; dismiss || true; dump
  if tap "كمّل من هنا"; then sleep 4; dismiss || true; dump; fi
  texts > "$OUT/final-6-mushaf-start-text.txt"
  log "mushaf start: $(grep -o 'صفحة [0-9]* من المصحف' /tmp/ui.xml | head -1)"
  NEXT_X=726; NEXT_Y=2070
  xy=$(python3 scripts/tap-label.py /tmp/ui.xml "التالي" 2>/dev/null || true)
  if [ -n "${xy:-}" ]; then set -- $xy; NEXT_X=$1; NEXT_Y=$2; fi
  page=""
  for i in $(seq 1 40); do
    for j in $(seq 1 20); do adb shell input tap $NEXT_X $NEXT_Y; sleep 0.08; done
    sleep 0.8; dump
    page=$(grep -o "صفحة [0-9]* من المصحف" /tmp/ui.xml | head -1)
    log "after $((i * 20)) taps: ${page:-no page indicator}"
    case "$page" in *"صفحة 604"*) break;; esac
  done
  shot final-7-mushaf-last; cp /tmp/ui.xml "$OUT/final-7-mushaf-last.xml" 2>/dev/null || true
  texts > "$OUT/final-7-mushaf-last-text.txt"
  log "mushaf last: ${page:-no page indicator}"
else
  log "NOT FOUND: المصحف"
fi

# ---------------------------------------------------------------- 4. the trains result, to its bottom
adb shell am start -n $PKG/.MainActivity >/dev/null 2>&1; sleep 6
adb shell input tap 585 2291; sleep 3; dismiss || true; dump
if tap "القطارات"; then sleep 4; dismiss || true; else log "NOT FOUND: القطارات"; fi
dump
adb shell input swipe 585 1700 585 800 300; sleep 2; dump
if tap "اعرض" "ابحث" "دوّر" "شوف"; then sleep 8; dismiss || true; else log "NOT FOUND: the search button"; fi
for i in 1 2 3 4 5 6 7 8; do
  dump; cp /tmp/ui.xml "$OUT/final-8-trains-$i.xml" 2>/dev/null || true; shot "final-8-trains-$i"
  log "trains step $i: $(rows)"
  adb shell input swipe 585 1800 585 700 300; sleep 2
done
log "done"
