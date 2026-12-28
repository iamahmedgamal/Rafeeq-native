#!/usr/bin/env bash
# أول تشغيل على المقاس اللي بيكسر: 1080x2167 @ 440 = 393x788dp، شيت الترحيب بيتقفل، والرئيسية بتترسم.
# الغرض: إثبات كراش الـintrinsics قبل الإصلاح، وإثبات إنه راح بعده — بنفس الخطوات بالظبط.
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app
mkdir -p "$OUT"
log() { echo "[firstrun] $*"; printf '%s\n' "[firstrun] $*" >> "$OUT/run.log" 2>/dev/null; true; }
shot() { adb shell screencap -p /sdcard/fr.png >/dev/null 2>&1 && adb pull /sdcard/fr.png "$OUT/$1.png" >/dev/null 2>&1 && log "shot $1"; }

adb logcat -b crash -c >/dev/null 2>&1 || true
# العرض من مدخل المرحلة: 1080px @ 440 = 393dp افتراضيًا، و320dp بنفس الكثافة للتحقق من إن الرقم
# لسه بيدخل في الكارت الأضيق (FittedAmount).
DP=${WP_WIDTH_DP:-390}
PX=$(python3 -c "print(round($DP*2.75))")
adb shell wm size "${PX}x2167" 2>&1 | tee "$OUT/firstrun-size.txt"
adb shell wm density 440 2>&1 | tee -a "$OUT/firstrun-size.txt"
adb shell am force-stop "$PKG" >/dev/null 2>&1
adb shell pm clear "$PKG" >/dev/null 2>&1
sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1
sleep 6
shot firstrun-01-sheet
# «تخطّي» من شيت الترحيب: بنلاقي النص في الـdump ونضغط مركزه؛ لو مش موجود نجرب زرار الرجوع.
adb shell uiautomator dump /sdcard/fr.xml >/dev/null 2>&1; adb pull /sdcard/fr.xml "$OUT/firstrun-ui.xml" >/dev/null 2>&1
bounds=$(python3 - "$OUT/firstrun-ui.xml" <<'PY' 2>/dev/null || true
import re,sys
try:
    s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
except Exception: sys.exit(0)
for label in ('تخطّي','تخطى','Skip','skip'):
    for m in re.finditer(r'text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s):
        if label in m.group(1):
            x1,y1,x2,y2=map(int,m.groups()[1:])
            print((x1+x2)//2,(y1+y2)//2); sys.exit(0)
PY
)
if [ -n "${bounds:-}" ]; then
  log "tap تخطّي at $bounds"
  adb shell input tap $bounds
else
  log "no «تخطّي» in the dump — pressing BACK"
  adb shell input keyevent 4
fi
sleep 6
shot firstrun-02-home
# الرئيسية أطول من الشاشة، وشبكة الأقسام تحت الطية: بنمرّر لتحت وبنصوّرها عشان لافتة «بدّل منتجك» تبان بالعين.
for _i in 1 2; do adb shell input swipe 540 1800 540 900 300 >/dev/null 2>&1; sleep 2; done
shot firstrun-03-home-grid
adb shell uiautomator dump /sdcard/frg.xml >/dev/null 2>&1; adb pull /sdcard/frg.xml "$OUT/firstrun-home-ui.xml" >/dev/null 2>&1
if grep -qF 'بدّل منتجك' "$OUT/firstrun-home-ui.xml" 2>/dev/null; then log "products tile «بدّل منتجك» in the home dump"; else log "products tile NOT in the home dump"; fi
adb logcat -d -b crash > "$OUT/firstrun-crash.txt" 2>&1 || true
pid=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')
log "pid=${pid:-none}"
if [ -z "${pid:-}" ]; then log "PROCESS DEAD after the sheet"; else log "process alive"; fi
grep -m1 -A3 'FATAL EXCEPTION' "$OUT/firstrun-crash.txt" 2>/dev/null | tr -d '\r' | while read -r l; do log "crash: $l"; done
exit 0
