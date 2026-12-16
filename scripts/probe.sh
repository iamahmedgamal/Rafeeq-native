#!/usr/bin/env bash
# مجس ٢ (2026-12-16): صفحة المصحف بعد شيل فراغ الـ78dp (لمس آية بضغطة مطوّلة + الوضع الفاتح)،
# وشيت مقدمة المنتجات (بيتقفل بأي طريقة؟)، وزرار المقاعد الحية في القطارات بعد اختيار محطتين،
# وزرار «ابحث بالباركود» قبل وبعد الكيبورد.
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app
mkdir -p "$OUT"
log() { echo "[probe2] $*"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
shot() { adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; }
keep() { cp /tmp/ui.xml "$OUT/$1.xml" 2>/dev/null || true; }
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
longpress() { local xy; xy=$(python3 scripts/tap-label.py /tmp/ui.xml "$@" 2>/dev/null || true); [ -n "${xy:-}" ] || return 1; set -- $xy; adb shell input swipe "$1" "$2" "$1" "$2" 900; }
tap_frac() { local x y; x=$(awk -v f="$1" 'BEGIN{printf "%d", 1170*f}'); y=$(awk -v f="$2" 'BEGIN{printf "%d", 2532*f}'); adb shell input tap "$x" "$y"; }
page() { grep -o "صفحة [0-9]* من المصحف" /tmp/ui.xml | head -1; }
clear_overlays() { local i; for i in 1 2 3; do dump; if tap "GOT IT" || tap "فهمت" || tap "إغلاق"; then sleep 2; else return 1; fi; done; }
pagepoint() { python3 - /tmp/ui.xml <<'PY'
import sys, re, xml.etree.ElementTree as ET
t=ET.parse(sys.argv[1])
for n in t.iter('node'):
    d=(n.get('content-desc') or '')
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if d.startswith('صفحة ') and 'من المصحف' in d and m:
        x1,y1,x2,y2=map(int,m.groups()); print((x1+x2)//2, y2-80); break
PY
}
frame() { python3 - /tmp/ui.xml <<'PY'
import sys, re, xml.etree.ElementTree as ET
t=ET.parse(sys.argv[1]); img=None; labels=[]
for n in t.iter('node'):
    d=(n.get('content-desc') or ''); tx=(n.get('text') or '').strip()
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    b=tuple(map(int,m.groups()))
    if img is None and d.startswith('صفحة ') and 'من المصحف' in d: img=b
    if tx in ('السابق','التالي','استماع','تفسير'): labels.append((tx,b))
print("image", img); print("row1", min(l[1][1] for l in labels) if labels else None)
PY
}
open_page() {
  local pg=$1
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string><string name="rafeeq_last_mushaf_page">'"$pg"'</string></map>' > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" mkdir -p shared_prefs
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true
  tap_frac 0.30 0.905; sleep 3
  clear_overlays || true
  tap "المصحف" >/dev/null 2>&1 || true; sleep 4
  clear_overlays || true
  tap "كمّل من هنا" >/dev/null 2>&1 || true; sleep 6
  clear_overlays || true
  sleep 2
}
capture_page() { dump; log "$1 at: $(page)"; shot "$1"; keep "$1"; texts > "$OUT/$1-text.txt"; frame | tee "$OUT/$1-frame.txt"; }

adb wait-for-device
adb shell wm size 1170x2532 >/dev/null 2>&1
adb shell wm density 480 >/dev/null 2>&1
if ! adb shell pm list packages | grep -q "package:$PKG"; then
  NEW_APK=$(ls app/build/outputs/apk/website/debug/*.apk | head -1)
  adb install -r "$NEW_APK" 2>&1 | tail -1
fi

# ============ ١) المصحف 604: غامق + لمس آية (ضغطة مطوّلة) + فاتح ============
adb shell cmd uimode night yes >/dev/null 2>&1; sleep 1
open_page 604
capture_page probe2-mushaf-604-night
# قائمة الآيات: بتثبت إن بيانات الآيات موجودة على الجهاز قبل ما نحكم على اللمس.
if tap "آيات"; then
  sleep 2; dump; keep probe2-mushaf-ayah-list; texts > "$OUT/probe2-mushaf-ayah-list-text.txt"
  log "ayah list nodes with text: $(grep -c 'آية ' /tmp/ui.xml)"
  if tap "إخفاء"; then sleep 2; fi
else
  log "NOT FOUND: آيات chip"
fi
dump
PT=$(pagepoint)
if [ -n "${PT:-}" ]; then
  set -- $PT; log "long-press ayah at $1,$2"; adb shell input swipe "$1" "$2" "$1" "$2" 900; sleep 2
  if ! grep -q "استمع من هنا" /tmp/ui.xml; then
    log "retry long-press at the page centre"
    adb shell input swipe 585 1240 585 1240 900; sleep 2
  fi
  dump; shot probe2-mushaf-604-select; keep probe2-mushaf-604-select; texts > "$OUT/probe2-mushaf-604-select-text.txt"
  if grep -q "استمع من هنا" /tmp/ui.xml; then
    log "selection row appeared (hit-test landed)"
    if tap "تفسير"; then
      sleep 3; dump; shot probe2-mushaf-604-tafsir; keep probe2-mushaf-604-tafsir
      texts > "$OUT/probe2-mushaf-604-tafsir-text.txt"
      log "tafsir title: $(grep -o 'تفسير آيات صفحة [0-9]* ([^)]*)' /tmp/ui.xml | head -1)"
      adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
    fi
  else
    log "NO selection row after the long press"
  fi
fi
# رجّع الشريط لو اتخفي، وبعدين الوضع الفاتح (شريحة «ليلي» بتلف لـ«نهاري»)
dump
if ! grep -qF "ليلي" /tmp/ui.xml; then adb shell input tap 585 1200; sleep 2; dump; fi
if tap "ليلي"; then
  sleep 3
  capture_page probe2-mushaf-604-day
else
  log "NOT FOUND: ليلي chip"
fi

# ============ ٢) شيت مقدمة المنتجات ============
adb shell cmd uimode night yes >/dev/null 2>&1; sleep 1
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell pm clear "$PKG" >/dev/null 2>&1; sleep 1
printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string></map>' > /tmp/rafeeq_local.xml
adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
adb shell run-as "$PKG" mkdir -p shared_prefs
adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 14
clear_overlays || true
tap_frac 0.90 0.905; sleep 3
clear_overlays || true
dump; log "home texts: $(texts | head -c 160)"
reach_products() {
  local i
  for i in 1 2 3 4; do
    dump
    if tap "بدّل منتجك" "منتجك"; then sleep 3; clear_overlays || true; dump; return 0; fi
    adb shell input swipe 585 1700 585 900 300; sleep 2
  done
  return 1
}
reach_products || log "products tile not reachable"
dump
if grep -qF "فهمت" /tmp/ui.xml; then
  shot probe2-guide-open; keep probe2-guide-open; texts > "$OUT/probe2-guide-open-text.txt"
  log "guide open; فهمت bounds: $(grep -o 'text="فهمت"[^/]*bounds="[^"]*"' /tmp/ui.xml | head -1)"
  if tap "فهمت"; then sleep 2; dump; if grep -qF "فهمت" /tmp/ui.xml; then log "NOT-CLOSED-BY: فهمت"; else log "CLOSED-BY: فهمت"; fi; fi
  if grep -qF "فهمت" /tmp/ui.xml; then
    if tap "إغلاق"; then sleep 2; dump; if grep -qF "فهمت" /tmp/ui.xml; then log "NOT-CLOSED-BY: إغلاق"; else log "CLOSED-BY: إغلاق"; fi; fi
  fi
  if grep -qF "فهمت" /tmp/ui.xml; then
    adb shell input tap 585 400; sleep 2; dump; if grep -qF "فهمت" /tmp/ui.xml; then log "NOT-CLOSED-BY: backdrop"; else log "CLOSED-BY: backdrop"; fi
  fi
  if grep -qF "فهمت" /tmp/ui.xml; then
    adb shell input keyevent KEYCODE_BACK; sleep 2; dump; if grep -qF "فهمت" /tmp/ui.xml; then log "NOT-CLOSED-BY: BACK"; else log "CLOSED-BY: BACK"; fi
  fi
  if grep -qF "فهمت" /tmp/ui.xml; then
    adb shell input swipe 585 1900 585 2500 300; sleep 2; dump; if grep -qF "فهمت" /tmp/ui.xml; then log "NOT-CLOSED-BY: swipe"; else log "CLOSED-BY: swipe"; fi
  fi
  dump; shot probe2-guide-after; keep probe2-guide-after; texts > "$OUT/probe2-guide-after-text.txt"
else
  log "guide did not open"; shot probe2-guide-none; keep probe2-guide-none; texts > "$OUT/probe2-guide-none-text.txt"
fi

# ============ ٣) الباركود: «ابحث بالباركود» قبل وبعد الكيبورد ============
if tap "امسح الباركود بالكاميرا" "امسح"; then
  sleep 3; dump; shot probe2-barcode-scan; keep probe2-barcode-scan; texts > "$OUT/probe2-barcode-scan-text.txt"
  log "scan screen has ابحث بالباركود: $(grep -c 'ابحث بالباركود' /tmp/ui.xml)"
  if tap "أو اكتب أرقام الباركود" "اكتب أرقام الباركود"; then
    sleep 1
    for _ in 1 2 3 4 5 6 7 8 9 10; do adb shell input keyevent KEYCODE_DEL >/dev/null 2>&1; done
    adb shell input text "6223000350065"; sleep 2
    dump; shot probe2-barcode-typed; keep probe2-barcode-typed; texts > "$OUT/probe2-barcode-typed-text.txt"
    log "keyboard up: ابحث بالباركود=$(grep -c 'ابحث بالباركود' /tmp/ui.xml) bounds=$(grep -o 'text="ابحث بالباركود"[^/]*bounds="[^"]*"' /tmp/ui.xml | head -1)"
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
    dump; shot probe2-barcode-after-back; keep probe2-barcode-after-back; texts > "$OUT/probe2-barcode-after-back-text.txt"
    log "after BACK: screen=$(grep -o 'ابحث بالباركود\|بدّل منتجك\|الرئيسية' /tmp/ui.xml | head -3 | tr '\n' ',')"
    if tap "ابحث بالباركود"; then
      sleep 8; dump; shot probe2-barcode-result; keep probe2-barcode-result; texts > "$OUT/probe2-barcode-result-text.txt"
      log "result: $(head -c 250 "$OUT/probe2-barcode-result-text.txt")"
    else
      log "could not tap ابحث بالباركود"
    fi
  else
    log "NOT FOUND: أو اكتب أرقام الباركود"
  fi
else
  log "NOT FOUND: امسح الباركود بالكاميرا"
fi

# ============ ٤) القطارات: المقاعد الحية بعد اختيار محطتين ============
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
clear_overlays || true
tap_frac 0.50 0.905; sleep 3
clear_overlays || true
dump
if tap "القطارات"; then
  sleep 3; dump; keep probe2-trains-top; shot probe2-trains-top; texts > "$OUT/probe2-trains-top-text.txt"
  log "before picking stations: المقاعد الحية=$(grep -c 'المقاعد الحية' /tmp/ui.xml)"
  pick() { # pick FIELD_LABEL
    local xy; xy=$(python3 scripts/tap-label.py /tmp/ui.xml "$1" 2>/dev/null || true)
    [ -n "${xy:-}" ] || { log "no field $1"; return 1; }
    set -- $xy; adb shell input tap "$1" "$2"; sleep 2; dump
    # اختار أول محطة في القايمة (مش «الكل»)
    local pt; pt=$(python3 - /tmp/ui.xml <<'PY'
import sys, re, xml.etree.ElementTree as ET
t=ET.parse(sys.argv[1]); best=None
for n in t.iter('node'):
    tx=(n.get('text') or '').strip()
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m or not tx: continue
    x1,y1,x2,y2=map(int,m.groups())
    if tx.startswith('من:') or tx.startswith('إلى:') or tx=='الكل' or y1<600: continue
    if y2-y1<20 or x2-x1<40: continue
    best=((x1+x2)//2,(y1+y2)//2,tx); break
print(best[0],best[1],best[2]) if best else print("")
PY
)
    [ -n "${pt:-}" ] || { log "no station option in the list"; return 1; }
    set -- $pt; log "picked station $3"; adb shell input tap "$1" "$2"; sleep 2; dump
  }
  pick "من:" || true
  pick "إلى:" || true
  sleep 3; dump; keep probe2-trains-after-pick; shot probe2-trains-after-pick; texts > "$OUT/probe2-trains-after-pick-text.txt"
  log "after picking stations: المقاعد الحية=$(grep -c 'المقاعد الحية' /tmp/ui.xml)"
  adb shell input swipe 585 1700 585 900 300; sleep 2; dump; shot probe2-trains-seats; keep probe2-trains-seats; texts > "$OUT/probe2-trains-seats-text.txt"
  log "after scroll: المقاعد الحية=$(grep -c 'المقاعد الحية' /tmp/ui.xml)"
else
  log "NOT FOUND: القطارات chip"
fi

adb logcat -d -b crash 2>&1 | tail -60 > "$OUT/logcat-crash.txt" || true
log "done"
