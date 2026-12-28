#!/usr/bin/env bash
# إثبات حفظ المصروف (main، ٢٨ ديسمبر ٢٠٢٦): الزرار اللي على كارت «لسه مفيش مصروفات» بقى بيعمل نفس اللي بيعمله زرار
# الفورم، فالإثبات مش صورة زرار — الإثبات إن الصف اتكتب: ١٢٥ + «تسوق» + «سجّل المصروف» → رقم في الكارت وصف في اللوج.
# المرحلة بتفشل (exit 1) لو الكارت فضل بيقول «لسه مفيش مصروفات» أو لو الرقم مش ظاهر، عشان الحفظ الصامت ما يعدّيش.
# الرن الأول (52181680322) وصل الشاشة والابلكيشن مش في المقدمة: شيت الترحيب ما اتقفلش، والـBACK اللي كان بديل
# للضغط قفل التطبيق ورجّع اللانشر، فكل الـdumps بعدها كانت على اللانشر. الإعدادات بقت تتكتب في الـprefs قبل التشغيل
# (زي set_theme في widgets-proof.sh)، ومفيش BACK بديل: بنعيد التشغيل بدل ما نقفل التطبيق.
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app
mkdir -p "$OUT"
log() { echo "[expenses-save] $*"; printf '%s\n' "[expenses-save] $*" >> "$OUT/run.log" 2>/dev/null; true; }
shot() { adb shell screencap -p /sdcard/es.png >/dev/null 2>&1 && adb pull /sdcard/es.png "$OUT/$1.png" >/dev/null 2>&1 && log "shot $1"; }
dump() { adb shell uiautomator dump /sdcard/es.xml >/dev/null 2>&1; adb pull /sdcard/es.xml /tmp/es.xml >/dev/null 2>&1; }
has() { grep -qF "$1" /tmp/es.xml 2>/dev/null; }
# center <kind> <needle>: kind = text | desc. بيطبع "x y" لأول عقدة فيها النص، أو ولا حاجة.
center() {
  python3 - /tmp/es.xml "$1" "$2" <<'PY' 2>/dev/null || true
import re,sys
try: s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
except Exception: sys.exit(0)
kind,needle=sys.argv[2],sys.argv[3]
attr='text' if kind=='text' else 'content-desc'
for m in re.finditer(r'%s="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % attr, s):
    if needle in m.group(1):
        x1,y1,x2,y2=map(int,m.groups()[1:]); print((x1+x2)//2,(y1+y2)//2); sys.exit(0)
PY
}
tapkind() { local xy; xy=$(center "$1" "$2"); if [ -n "${xy:-}" ]; then log "tap $1 «$2» at $xy"; adb shell input tap $xy; return 0; fi; return 1; }
# dump_until <needle> <tries>: بياخد dump لحد ما النص يبان (الـdump بيفشل والتطبيق بيتحرك).
dump_until() { local i; for i in $(seq 1 "${2:-5}"); do dump; has "$1" && return 0; sleep 2; done; return 1; }
# أي حوار نظام (إشعارات/موقع) بيتقفل: الرن 52183395574 طلع الرئيسية وحوار «Allow رفيق to send you notifications?»
# فوقها، فالـdump ماكانش فيه الكارت ولا أي نص — والإطار اللي طلع بيوري الحوار مش الرئيسية.
clear_dialog() {
  local i
  for i in 1 2 3; do
    dump
    tapkind text 'ALLOW' >/dev/null 2>&1 && { sleep 1; continue; }
    tapkind text "DON'T ALLOW" >/dev/null 2>&1 && { sleep 1; continue; }
    tapkind text 'أثناء استخدام التطبيق' >/dev/null 2>&1 && { sleep 1; continue; }
    tapkind text 'السماح' >/dev/null 2>&1 && { sleep 1; continue; }
    break
  done
}
launch_home() {
  adb shell am force-stop "$PKG" >/dev/null 2>&1
  printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><boolean name="rfq_welcome_seen" value="true" /><string name="rfq_perms_done">1</string><string name="theme">light</string></map>' > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" mkdir -p shared_prefs >/dev/null 2>&1 || true
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1 || true
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1
  sleep 8
}

adb logcat -b crash -c >/dev/null 2>&1 || true
DP=${WP_WIDTH_DP:-390}
PX=$(python3 -c "print(round($DP*2.75))")
adb shell wm size "${PX}x2167" 2>&1 | tee "$OUT/expenses-size.txt"
adb shell wm density 440 2>&1 | tee -a "$OUT/expenses-size.txt"
adb shell pm clear "$PKG" >/dev/null 2>&1
sleep 1
# pm clear بيرجّع الصلاحيات، فبنمنحها تاني قبل التشغيل عشان حوار الإشعارات مايظهرش أصلاً.
for perm in android.permission.POST_NOTIFICATIONS android.permission.ACCESS_FINE_LOCATION android.permission.ACCESS_COARSE_LOCATION; do
  adb shell pm grant "$PKG" "$perm" >/dev/null 2>&1 || true
done
launch_home
clear_dialog
# الرئيسية الأول: لو التطبيق مش في المقدمة، الـdump هتلاقي اللانشر — بنعيد التشغيل مرة واحدة بدل BACK.
if ! dump_until 'رفيق' 5 && ! dump_until 'الرئيسية' 3; then
  log "التطبيق مش في المقدمة بعد التشغيل — بعيد التشغيل"
  launch_home
  dump_until 'الرئيسية' 5 || log "لسه مش لاقي الرئيسية"
fi
clear_dialog
shot expenses-00-home
# كارت المصروفات على الرئيسية بيتفتح بالـcontent-desc بتاعه (HomeScreen:321).
if ! tapkind desc 'المصروفات'; then
  log "مفيش كارت «المصروفات» — بمرّر لفوق وأحاول"
  adb shell input swipe 540 900 540 1800 300 >/dev/null 2>&1; sleep 2
  tapkind desc 'المصروفات' >/dev/null 2>&1 || tapkind text 'مصروفات' >/dev/null 2>&1 || log "FAIL: مش لاقي كارت المصروفات"
fi
sleep 5
# الشاشة بتفتح ومعاها كوتش-مارك «سجّل مصروفك» فيه «فهمت» بيغطي الفورم: الرن 52184661003 وقف عليه، والإطار
# expenses-01-empty بيوريه فوق الشاشة. بنقفله قبل أي بحث.
dump
tapkind text 'فهمت' >/dev/null 2>&1 || true
sleep 2
dump_until 'صرفت الشهر ده' 4 || log "مش لاقي شاشة المصروفات"
shot expenses-01-empty
# الفورم تحت الطية: بنمرّر لحد ما خانة المبلغ تبان.
field=""
for i in 1 2 3 4 5; do
  dump
  field=$(python3 - /tmp/es.xml <<'PY' 2>/dev/null || true
import re,sys
s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'class="android\.widget\.EditText"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s):
    x1,y1,x2,y2=map(int,m.groups()); print((x1+x2)//2,(y1+y2)//2); break
PY
)
  [ -n "${field:-}" ] && break
  adb shell input swipe 540 1800 540 1000 350 >/dev/null 2>&1; sleep 2
done
if [ -n "${field:-}" ]; then
  log "tap المبلغ at $field"
  adb shell input tap $field; sleep 1
  adb shell input text "125"; sleep 2
else
  log "FAIL: مفيش خانة مبلغ في الشجرة"
fi
# «تسوق» = تصنيف المشتريات.
for i in 1 2 3; do tapkind text 'تسوق' >/dev/null 2>&1 && break; adb shell input swipe 540 1800 540 1200 350 >/dev/null 2>&1; sleep 2; done
sleep 1
shot expenses-02-typed
# «سجّل المصروف» — أول واحدة في الشجرة = زرار الكارت. ده بالظبط اللي كان بيضيّع ١٢٥.
dump
savexy=$(center text 'سجّل المصروف')
log "save button at ${savexy:-none} (first match in the tree)"
if [ -n "${savexy:-}" ]; then adb shell input tap $savexy; else log "FAIL: مفيش زرار «سجّل المصروف» في الشجرة"; fi
sleep 3
dump
shot expenses-03-saved
# الكارت فوق: بنرجع لأول الشاشة عشان الرقم يبان في الصورة.
adb shell input swipe 540 1000 540 1900 300 >/dev/null 2>&1; sleep 2
adb shell input swipe 540 1000 540 1900 300 >/dev/null 2>&1; sleep 2
dump
cp /tmp/es.xml /tmp/es-total.xml 2>/dev/null || true
shot expenses-04-total
adb shell input swipe 540 1800 540 1100 300 >/dev/null 2>&1; sleep 2
dump
shot expenses-05-log
adb logcat -d -b crash > "$OUT/expenses-crash.txt" 2>&1 || true
pid=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')
log "pid=${pid:-none}"
[ -z "${pid:-}" ] && log "PROCESS DEAD after the save"
if grep -qF 'لسه مفيش مصروفات الشهر ده' /tmp/es-total.xml 2>/dev/null; then log "FAIL: الكارت لسه بيقول «لسه مفيش مصروفات الشهر ده» بعد الضغط"; exit 1; fi
if ! grep -qF '125' /tmp/es-total.xml 2>/dev/null; then log "FAIL: مفيش 125 في شجرة الشاشة بعد الحفظ"; exit 1; fi
if grep -qF 'مقدرتش أحفظ على الجهاز' /tmp/es-total.xml 2>/dev/null; then log "FAIL: رسالة فشل الحفظ ظاهرة"; exit 1; fi
log "SAVED: الرقم والصف ظهروا بعد الضغط على زرار الكارت"
exit 0
