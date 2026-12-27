#!/usr/bin/env bash
# إثبات حفظ المصروف (main، ٢٨ ديسمبر ٢٠٢٦): الزرار اللي على كارت «لسه مفيش مصروفات» بقى بيعمل نفس اللي بيعمله زرار
# الفورم، فالإثبات مش صورة زرار — الإثبات إن الصف اتكتب: ١٢٥ + «تسوق» + «سجّل المصروف» → رقم في الكارت وصف في اللوج.
# المرحلة بتفشل (exit 1) لو الكارت فضل بيقول «لسه مفيش مصروفات» أو لو الرقم مش ظاهر، عشان الحفظ الصامت ما يعدّيش.
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app
mkdir -p "$OUT"
log() { echo "[expenses-save] $*"; printf '%s\n' "[expenses-save] $*" >> "$OUT/run.log" 2>/dev/null; true; }
shot() { adb shell screencap -p /sdcard/es.png >/dev/null 2>&1 && adb pull /sdcard/es.png "$OUT/$1.png" >/dev/null 2>&1 && log "shot $1"; }
dump() { adb shell uiautomator dump /sdcard/es.xml >/dev/null 2>&1; adb pull /sdcard/es.xml /tmp/es.xml >/dev/null 2>&1; }
# center <kind> <needle>: kind = text | desc. بيطبع "x y" لأول عقدة فيها النص، أو ولا حاجة.
center() {
  python3 - /tmp/es.xml "$1" "$2" <<'PY' 2>/dev/null || true
import re,sys
try: s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
except Exception: sys.exit(0)
kind,needle=sys.argv[2],sys.argv[3]
attr='text' if kind=='text' else 'content-desc'
for m in re.finditer(r'<%s="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % attr, s):
    if needle in m.group(1):
        x1,y1,x2,y2=map(int,m.groups()[1:]); print((x1+x2)//2,(y1+y2)//2); sys.exit(0)
PY
}
tapkind() { local xy; xy=$(center "$1" "$2"); if [ -n "${xy:-}" ]; then log "tap $1 «$2» at $xy"; adb shell input tap $xy; return 0; fi; return 1; }

adb logcat -b crash -c >/dev/null 2>&1 || true
DP=${WP_WIDTH_DP:-390}
PX=$(python3 -c "print(round($DP*2.75))")
adb shell wm size "${PX}x2167" 2>&1 | tee "$OUT/expenses-size.txt"
adb shell wm density 440 2>&1 | tee -a "$OUT/expenses-size.txt"
adb shell am force-stop "$PKG" >/dev/null 2>&1
adb shell pm clear "$PKG" >/dev/null 2>&1
sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1
sleep 7
# شيت الترحيب: «تخطّي» لو ظهر، وإلا BACK.
dump
tapkind text 'تخطّي' >/dev/null 2>&1 || tapkind text 'تخطى' >/dev/null 2>&1 || adb shell input keyevent 4
sleep 5
# كارت المصروفات على الرئيسية بيتفتح بالـcontent-desc بتاعه (HomeScreen:321).
dump
if ! tapkind desc 'المصروفات'; then
  tapkind text 'مصروفات' >/dev/null 2>&1 || true
fi
sleep 5
dump
grep -qF 'صرفت الشهر ده' /tmp/es.xml || { log "مش لاقي شاشة المصروفات — بمرّر لفوق وأحاول تاني"; adb shell input swipe 540 900 540 1800 300 >/dev/null 2>&1; sleep 2; dump; tapkind desc 'المصروفات' >/dev/null 2>&1 || true; sleep 4; dump; }
shot expenses-01-empty
# خانة المبلغ: أول EditText في الشجرة.
field=$(python3 - /tmp/es.xml <<'PY' 2>/dev/null || true
import re,sys
s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'class="android\.widget\.EditText"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s):
    x1,y1,x2,y2=map(int,m.groups()); print((x1+x2)//2,(y1+y2)//2); break
PY
)
if [ -n "${field:-}" ]; then
  log "tap المبلغ at $field"
  adb shell input tap $field
  sleep 1
  adb shell input text "125"
  sleep 2
else
  log "مفيش خانة مبلغ في الشجرة — بندوّر عليها بسكرول"
fi
# «تسوق» = تصنيف المشتريات.
tapkind text 'تسوق' >/dev/null 2>&1 || log "مفيش «تسوق» في الشجرة"
sleep 2
shot expenses-02-typed
# «سجّل المصروف» — بنضغط أول واحدة في الشجرة، وده زرار الكارت نفسه. ده بالظبط اللي كان بيضيّع ١٢٥.
dump
savexy=$(center text 'سجّل المصروف')
log "save button at ${savexy:-none} (first match in the tree)"
if [ -n "${savexy:-}" ]; then adb shell input tap $savexy; else log "FAIL: مفيش زرار «سجّل المصروف» في الشجرة"; fi
sleep 3
dump
shot expenses-03-saved
adb shell input swipe 540 1700 540 900 300 >/dev/null 2>&1; sleep 2; dump
shot expenses-04-log
adb logcat -d -b crash > "$OUT/expenses-crash.txt" 2>&1 || true
pid=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')
log "pid=${pid:-none}"
if [ -z "${pid:-}" ]; then log "PROCESS DEAD after the save"; fi
# الفشل الصامت هو اللي بنمنعه: لو الكارت فضل بيقول مفيش مصروفات، أو الرقم مش في الشجرة، المرحلة تفشل.
if grep -qF 'لسه مفيش مصروفات الشهر ده' /tmp/es.xml; then log "FAIL: الكارت لسه بيقول «لسه مفيش مصروفات الشهر ده» بعد الضغط"; exit 1; fi
if ! grep -qF '125' /tmp/es.xml; then log "FAIL: مفيش 125 في شجرة الشاشة بعد الحفظ"; exit 1; fi
if grep -qF 'مقدرتش أحفظ على الجهاز' /tmp/es.xml; then log "FAIL: رسالة فشل الحفظ ظاهرة"; exit 1; fi
log "SAVED: الرقم والصف ظهروا بعد الضغط على زرار الكارت"
exit 0
