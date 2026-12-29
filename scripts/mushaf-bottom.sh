#!/usr/bin/env bash
# صفحة المصحف تحت شريط الأزرار (2026-12-16): العيب إن آخر سطر في الصفحة («مِنَ ٱلْجِنَّةِ وَٱلنَّاسِ»،
# الآية ٦ من الناس) كان بيتقطع تحت صف الأزرار الأول، وجانب الصفحة السفلي كله كان مستخبي ورا الشريط.
#
# السكربت بيفتح القارئ على صفحة محددة عن طريق مفتاح التفضيلات اللي التطبيق نفسه بيقراه
# (rafeeq_last_mushaf_page)، وبيسيب الصفحة على راحتها (من غير أي سكرول — القارئ مفيهوش سكرول أصلاً)،
# وبيصوّر الفريم وبياخد شجرة الـUI في نفس اللحظة. الشجرة هي اللي فيها حدود صورة الصفحة وحدود
# أزرار الشريط، فالمسافة بتتحسب من الاتنين مع بعض: آخر صف حبر في الصورة، وأول صف في الشريط.
#
# الصفحات:
#   604 — آخر صفحة في المصحف (فيها الإخلاص والفلق والناس). وبعدها ضغطة «التالي»: لازم تفضل 604.
#   605 — صفحة مش موجودة (TOTAL_PAGES = 604): لازم القارئ يرجّع لصفحة صالحة، مش يعرض صفحة مكسورة.
#   14  — صفحة البقرة الطويلة (نص من فوق لتحت) عشان نثبت إن الإصلاح مش خاص بالصفحات القصيرة.
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app
mkdir -p "$OUT"
log() { echo "[mushaf-bottom] $*"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
shot() { adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; }
texts() { python3 - /tmp/ui.xml <<'PY'
import sys, xml.etree.ElementTree as ET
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
tap_frac() { local x y; x=$(awk -v f="$1" 'BEGIN{printf "%d", 1170*f}'); y=$(awk -v f="$2" 'BEGIN{printf "%d", 2532*f}'); adb shell input tap "$x" "$y"; }
clear_overlays() { local i; for i in 1 2 3; do dump; if tap "GOT IT" || tap "فهمت" || tap "إغلاق"; then sleep 2; else return 1; fi; done; }

# الصورة والحدود: بنسجّل حدود صورة الصفحة وحدود أزرار الشريط من نفس الشجرة اللي بنصوّر معاها.
bounds() { python3 - /tmp/ui.xml <<'PY'
import sys, re, xml.etree.ElementTree as ET
try: t = ET.parse(sys.argv[1])
except Exception: print("bounds: hierarchy unreadable"); raise SystemExit
img = None; first_btn = None
for n in t.iter('node'):
    d = (n.get('content-desc') or '')
    tx = (n.get('text') or '').strip()
    b = n.get('bounds') or ''
    if img is None and d.startswith('صفحة ') and 'من المصحف' in d:
        img = (d, b)
    if first_btn is None and tx in ('السابق', 'التالي', 'استماع', 'تفسير'):
        first_btn = (tx, b)
print("image:", img)
print("strip row1 first label:", first_btn)
PY
}

open_page() {
  local pg=$1
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string><string name="rafeeq_last_mushaf_page">'"$pg"'</string></map>' > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" mkdir -p shared_prefs
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml
  adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml | tee "$OUT/mushaf-bottom-p$pg-prefs.txt"
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 9
  clear_overlays || true
  tap_frac 0.30 0.905; sleep 3
  clear_overlays || true
  if tap "المصحف"; then sleep 4; else log "NOT FOUND: المصحف chip"; fi
  clear_overlays || true
  if tap "كمّل من هنا"; then sleep 5; clear_overlays || true; else log "NOT FOUND: كمّل من هنا"; fi
  sleep 2
}

capture_page() {
  local tag=$1
  dump
  log "$tag opens at: $(page)"
  shot "$tag"
  cp /tmp/ui.xml "$OUT/$tag.xml" 2>/dev/null || true
  texts > "$OUT/$tag-text.txt"
  bounds | tee -a "$OUT/$tag-bounds.txt"
}

adb wait-for-device
adb shell wm size 1170x2532 >/dev/null 2>&1
adb shell wm density 480 >/dev/null 2>&1
if ! adb shell pm list packages | grep -q "package:$PKG"; then
  NEW_APK=$(ls app/build/outputs/apk/website/debug/*.apk | head -1)
  adb install -r "$NEW_APK" 2>&1 | tail -1
fi

# 604: آخر صفحة، وبعدها «التالي» لازم ما يحركهاش.
open_page 604
capture_page mushaf-bottom-604
if tap "التالي"; then
  sleep 2; clear_overlays || true
  capture_page mushaf-bottom-604-after-next
else
  log "NOT FOUND: التالي"
fi

# 605: صفحة مش موجودة — القارئ لازم يرجّع لصفحة صالحة.
open_page 605
capture_page mushaf-bottom-605

# 14: صفحة البقرة الطويلة.
open_page 14
capture_page mushaf-bottom-14

log "done"
