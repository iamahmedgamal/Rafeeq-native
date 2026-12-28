#!/usr/bin/env bash
# مجس 2026-12-16: (١) صفحة المصحف 604 بعد شيل فراغ الـ78dp — ليلاً ونهاراً + لمسة على آية،
# (٢) شيت مقدمة المنتجات: هل بيتقفل بأي طريقة؟ (٣) زرار المقاعد الحية في القطارات، (٤) زرار «ابحث بالباركود».
# كل خطوة بتسيب شجرة الـUI جنب اللقطة، والأرقام بتتقرا من الشجرة مش بالتقدير.
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app
mkdir -p "$OUT"
log() { echo "[probe] $*"; }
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
tap_frac() { local x y; x=$(awk -v f="$1" 'BEGIN{printf "%d", 1170*f}'); y=$(awk -v f="$2" 'BEGIN{printf "%d", 2532*f}'); adb shell input tap "$x" "$y"; }
page() { grep -o "صفحة [0-9]* من المصحف" /tmp/ui.xml | head -1; }
clear_overlays() { local i; for i in 1 2 3; do dump; if tap "GOT IT" || tap "فهمت" || tap "إغلاق"; then sleep 2; else return 1; fi; done; }
frame() {  # اطبع حدود صورة الصفحة وأول صف أزرار + نقطة لمس جوّه الصفحة تحت
  python3 - /tmp/ui.xml <<'PY'
import sys, re, xml.etree.ElementTree as ET
t = ET.parse(sys.argv[1]); img=None; labels=[]
for n in t.iter('node'):
    d=(n.get('content-desc') or ''); tx=(n.get('text') or '').strip()
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    b=tuple(map(int,m.groups()))
    if img is None and d.startswith('صفحة ') and 'من المصحف' in d: img=b
    if tx in ('السابق','التالي','استماع','تفسير'): labels.append((tx,b))
print("image", img)
print("row1", min(l[1][1] for l in labels) if labels else None)
if img:
    cx=(img[0]+img[2])//2; y=img[3]-80
    print("tap_point", cx, y)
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
  tap "المصحف" >/dev/null 2>&1 || true; sleep 4
  clear_overlays || true
  tap "كمّل من هنا" >/dev/null 2>&1 || true; sleep 5
  clear_overlays || true
  sleep 2
}
capture_page() {
  dump; log "$1 at: $(page)"; shot "$1"; keep "$1"; texts > "$OUT/$1-text.txt"; frame | tee "$OUT/$1-frame.txt"
}

adb wait-for-device
adb shell wm size 1170x2532 >/dev/null 2>&1
adb shell wm density 480 >/dev/null 2>&1
if ! adb shell pm list packages | grep -q "package:$PKG"; then
  NEW_APK=$(ls app/build/outputs/apk/website/debug/*.apk | head -1)
  adb install -r "$NEW_APK" 2>&1 | tail -1
fi

# ============ ١) المصحف 604: غامق، لمسة على آية، فاتح ============
adb shell cmd uimode night yes >/dev/null 2>&1; sleep 1
open_page 604
capture_page probe-mushaf-604-night
PT=$(python3 - /tmp/ui.xml <<'PY'
import sys, re, xml.etree.ElementTree as ET
t=ET.parse(sys.argv[1])
for n in t.iter('node'):
    d=(n.get('content-desc') or '')
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if d.startswith('صفحة ') and 'من المصحف' in d and m:
        x1,y1,x2,y2=map(int,m.groups()); print((x1+x2)//2, y2-80); break
PY
)
if [ -n "${PT:-}" ]; then
  set -- $PT; log "tap ayah at $1,$2"; adb shell input tap "$1" "$2"; sleep 2
  dump; shot probe-mushaf-604-tap; keep probe-mushaf-604-tap; texts > "$OUT/probe-mushaf-604-tap-text.txt"
  if grep -q "استمع من هنا" /tmp/ui.xml; then
    log "selection row appeared after the tap"
    if tap "تفسير"; then sleep 3; dump; shot probe-mushaf-604-tafsir; keep probe-mushaf-604-tafsir
      texts > "$OUT/probe-mushaf-604-tafsir-text.txt"; log "tafsir sheet title: $(grep -o 'تفسير آيات صفحة [0-9]* ([^)]*)' /tmp/ui.xml | head -1)"
      adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
    fi
  else
    log "NO selection row after tapping the page"
  fi
fi
# الوضع الفاتح: شريحة «ليلي» بتلف لـ«نهاري»
dump
if tap "ليلي"; then
  sleep 3; clear_overlays || true
  adb shell cmd uimode night no >/dev/null 2>&1; sleep 2
  capture_page probe-mushaf-604-day
else
  log "NOT FOUND: ليلي chip"
fi

# ============ ٢) شيت مقدمة المنتجات: بيتقفل بأي طريقة؟ ============
adb shell cmd uimode night yes >/dev/null 2>&1; sleep 1
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell pm clear "$PKG" >/dev/null 2>&1; sleep 1
printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string></map>' > /tmp/rafeeq_local.xml
adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
adb shell run-as "$PKG" mkdir -p shared_prefs
adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 9
clear_overlays || true
tap_frac 0.90 0.905; sleep 2
if ! tap "بدّل منتجك" "منتجك"; then adb shell input swipe 585 1700 585 900 300; sleep 2; tap "بدّل منتجك" "منتجك" || true; fi
sleep 3
dump
if grep -qF "فهمت" /tmp/ui.xml; then
  shot probe-guide-open; keep probe-guide-open; texts > "$OUT/probe-guide-open-text.txt"
  log "guide open; «فهمت» bounds: $(grep -o 'text="فهمت"[^>]*bounds="[^"]*"' /tmp/ui.xml | head -1)"
  # (١) «فهمت»
  if tap "فهمت"; then sleep 2; dump; if ! grep -qF "فهمت" /tmp/ui.xml; then log "CLOSED-BY: فهمت"; else log "NOT-CLOSED-BY: فهمت"; fi; fi
  # (٢) «إغلاق» ×
  if grep -qF "فهمت" /tmp/ui.xml; then
    if tap "إغلاق"; then sleep 2; dump; if ! grep -qF "فهمت" /tmp/ui.xml; then log "CLOSED-BY: إغلاق"; else log "NOT-CLOSED-BY: إغلاق"; fi; fi
  fi
  # (٣) ضغطة برّه الشيت (فوق)
  if grep -qF "فهمت" /tmp/ui.xml; then
    adb shell input tap 585 400; sleep 2; dump; if ! grep -qF "فهمت" /tmp/ui.xml; then log "CLOSED-BY: backdrop tap"; else log "NOT-CLOSED-BY: backdrop tap"; fi
  fi
  # (٤) زرار الرجوع
  if grep -qF "فهمت" /tmp/ui.xml; then
    adb shell input keyevent KEYCODE_BACK; sleep 2; dump; if ! grep -qF "فهمت" /tmp/ui.xml; then log "CLOSED-BY: BACK"; else log "NOT-CLOSED-BY: BACK"; fi
  fi
  # (٥) سحب لتحت
  if grep -qF "فهمت" /tmp/ui.xml; then
    adb shell input swipe 585 1900 585 2500 300; sleep 2; dump; if ! grep -qF "فهمت" /tmp/ui.xml; then log "CLOSED-BY: swipe down"; else log "NOT-CLOSED-BY: swipe down"; fi
  fi
  dump; shot probe-guide-after; keep probe-guide-after; texts > "$OUT/probe-guide-after-text.txt"
else
  log "guide did not open (nothing to test)"
  shot probe-guide-none; keep probe-guide-none
fi

# ============ ٣) القطارات: فين «المقاعد الحية»؟ ============
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 8
clear_overlays || true
tap_frac 0.50 0.905; sleep 3
if tap "القطارات"; then
  sleep 3; dump; shot probe-trains-top; keep probe-trains-top; texts > "$OUT/probe-trains-top-text.txt"
  log "trains top has seats control: $(grep -c 'المقاعد الحية' /tmp/ui.xml)"
  adb shell input swipe 585 1700 585 800 300; sleep 2; dump; keep probe-trains-scrolled; texts > "$OUT/probe-trains-scrolled-text.txt"
  log "after scroll has seats control: $(grep -c 'المقاعد الحية' /tmp/ui.xml)"
  if tap "اعرض" "ابحث" "دوّر"; then
    sleep 8; dump; shot probe-trains-trips; keep probe-trains-trips; texts > "$OUT/probe-trains-trips-text.txt"
    log "after search has seats control: $(grep -c 'المقاعد الحية' /tmp/ui.xml)"
  else
    log "no search button on the trains tab"
  fi
else
  log "NOT FOUND: القطارات chip"
fi

# ============ ٤) الباركود: «ابحث بالباركود» قبل وبعد الكيبورد ============
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 8
clear_overlays || true
tap_frac 0.90 0.905; sleep 2
if ! tap "بدّل منتجك" "منتجك"; then adb shell input swipe 585 1700 585 900 300; sleep 2; tap "بدّل منتجك" "منتجك" || true; fi
sleep 3
if tap "امسح الباركود بالكاميرا" "امسح"; then
  sleep 3; dump; shot probe-barcode-scan; keep probe-barcode-scan; texts > "$OUT/probe-barcode-scan-text.txt"
  log "scan screen has «ابحث بالباركود»: $(grep -c 'ابحث بالباركود' /tmp/ui.xml)"
  if tap "أو اكتب أرقام الباركود" "اكتب أرقام الباركود"; then
    sleep 1
    for _ in 1 2 3 4 5 6 7 8 9 10; do adb shell input keyevent KEYCODE_DEL >/dev/null 2>&1; done
    adb shell input text "6223000350065"; sleep 2
    dump; shot probe-barcode-typed; keep probe-barcode-typed; texts > "$OUT/probe-barcode-typed-text.txt"
    log "after typing (keyboard up) has «ابحث بالباركود»: $(grep -c 'ابحث بالباركود' /tmp/ui.xml)"
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
    dump; shot probe-barcode-after-back; keep probe-barcode-after-back; texts > "$OUT/probe-barcode-after-back-text.txt"
    log "after BACK has «ابحث بالباركود»: $(grep -c 'ابحث بالباركود' /tmp/ui.xml)"
    if tap "ابحث بالباركود"; then
      sleep 8; dump; shot probe-barcode-result; keep probe-barcode-result; texts > "$OUT/probe-barcode-result-text.txt"
      log "search ran; result screen text: $(head -c 300 "$OUT/probe-barcode-result-text.txt")"
    else
      log "could not tap «ابحث بالباركود»"
    fi
  else
    log "NOT FOUND: أو اكتب أرقام الباركود"
  fi
else
  log "NOT FOUND: امسح الباركود بالكاميرا"
fi

adb logcat -d -b crash 2>&1 | tail -60 > "$OUT/logcat-crash.txt" || true
log "done"
