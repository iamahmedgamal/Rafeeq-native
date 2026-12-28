#!/usr/bin/env bash
# هوامش صفحة المصحف (main، ٢٤ ديسمبر): القارئ بقى بيقصّ الهوامش البيضا من فوق وتحت (بحد أقصى ٤٥٪ من
# الصفحة) وعرضه مسقوف عند ٩٠٪. صفحة ٢ حبرها بيخلص عند ٤٧٪ من الصفحة، فقصّها بيقف عند الحد الأقصى؛
# صفحة عادية (٣ و٤) بتوصل للسقف ٩٠٪. الفريمات دي هي اللي بتحكم: هل الفرق باين للعين ولا لأ.
#
# الطريقة نفس طريقة mushaf-bottom.sh: الصفحة بتتحدد من مفتاح التفضيلات اللي التطبيق نفسه بيقراه
# (rafeeq_last_mushaf_page)، وبعدين شيب «المصحف» و«كمّل من هنا». القارئ بيرسم على canvas، فالصورة
# هي الدليل — والحدود اللي في الشجرة (content-desc «صفحة N من المصحف») بتقول مستطيل الصفحة نفسه.
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app
mkdir -p "$OUT"
log() { echo "[mushaf-margins] $*"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
shot() { adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; }
tap() { local xy; xy=$(python3 scripts/tap-label.py /tmp/ui.xml "$@" 2>/dev/null || true); [ -n "${xy:-}" ] || return 1; set -- $xy; adb shell input tap "$1" "$2"; }
page() { grep -o "صفحة [0-9]* من المصحف" /tmp/ui.xml | head -1; }
tap_frac() { local x y; x=$(awk -v f="$1" 'BEGIN{printf "%d", 1170*f}'); y=$(awk -v f="$2" 'BEGIN{printf "%d", 2532*f}'); adb shell input tap "$x" "$y"; }
clear_overlays() { local i; for i in 1 2 3; do dump; if tap "GOT IT" || tap "فهمت" || tap "إغلاق"; then sleep 2; else return 1; fi; done; }
# ملء الشاشة بيخفي مستطيل الصفحة من الشجرة، فلازم يتقفل الأول (نفس exit_full_screen في الهارنس).
leave_full_screen() {
  local i=0
  while [ "$i" -lt 3 ]; do
    dump
    [ -n "$(page)" ] && return 0
    tap "GOT IT" || true; sleep 1
    adb shell input swipe 585 40 585 1300 400 >/dev/null 2>&1
    sleep 3; i=$((i+1))
  done
  dump
  [ -n "$(page)" ]
}
# مستطيل صورة الصفحة من الشجرة: [x1,y1][x2,y2] → العرض والارتفاع.
page_rect() {
  python3 - /tmp/ui.xml <<'PY'
import sys, re, xml.etree.ElementTree as ET
try: t = ET.parse(sys.argv[1])
except Exception: print("page_rect: unreadable"); raise SystemExit
for n in t.iter('node'):
    d = (n.get('content-desc') or '')
    if d.startswith('صفحة ') and 'من المصحف' in d:
        b = n.get('bounds') or ''
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', b)
        if m:
            x1,y1,x2,y2 = map(int, m.groups())
            print(f"{d} | bounds={b} | w={x2-x1} h={y2-y1} | wfrac={(x2-x1)/1170:.4f} hfrac={(y2-y1)/2532:.4f}")
            raise SystemExit
print("page_rect: no page node in the tree")
PY
}
open_page() {
  local pg=$1
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string><string name="rafeeq_last_mushaf_page">'"$pg"'</string></map>' > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" mkdir -p shared_prefs
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 9
  clear_overlays || true
  tap_frac 0.30 0.905; sleep 3
  clear_overlays || true
  if tap "المصحف"; then sleep 4; else log "NOT FOUND: المصحف chip"; fi
  clear_overlays || true
  if tap "كمّل من هنا"; then sleep 5; clear_overlays || true; else log "NOT FOUND: كمّل من هنا"; fi
  sleep 2
  leave_full_screen || log "page $pg: ملء الشاشة ما خرجش — الفريم هيتصوّر زي ما هو"
}
capture_page() {
  local tag=$1
  dump
  log "$tag opens at: $(page)"
  shot "$tag"
  cp /tmp/ui.xml "$OUT/$tag.xml" 2>/dev/null || true
  page_rect | tee -a "$OUT/$tag-rect.txt"
}

adb wait-for-device
adb shell wm size 1170x2532 >/dev/null 2>&1
adb shell wm density 480 >/dev/null 2>&1

# ٢: الصفحة القصيرة (حبرها بيخلص عند ٤٧٪ من الصفحة).
open_page 2
capture_page 210-mushaf-margins-page2
# ٣ و٤: صفحات عادية، المفروض توصل السقف.
open_page 3
capture_page 211-mushaf-margins-page3
open_page 4
capture_page 212-mushaf-margins-page4

log "done"
