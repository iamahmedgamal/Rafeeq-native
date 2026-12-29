#!/usr/bin/env bash
# ٢٨ ديسمبر ١٩:٠٥ — dawn v6 على بناء ٥٤٩ (d576ba2a، release run 52338831879).
# الشاشة مش متصدَّرة (exported=false) فمفيش am start: بنشغّل المنبه من كارت «منبه الفجر» في تاب صلاتك،
# وبعدين بنقدّم ساعة المحاكي لدقيقة قبل أذان الفجر عشان الـAlarmManager يفتحها زي ما بيفتحها للمستخدم.
# الفريمات: العدّاد قبل أي محاولة (غامق) · ٥ محاولات + الفريم اللي بعدهم والكاميرا شغالة تحت (غامق) ·
# نفس الشاشة في الفاتح (بعد ما النظام يقلب الثيم والـActivity تتعاد) · رقم التوقيت الخام من logcat (RafeeqDawn judge Nms).
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
OUT=${OUT:-shots}; mkdir -p "$OUT"
J="$OUT/dawn.txt"
sheet_off() { local i; for i in 1 2 3 4; do dump; grep -qE "تخطّي|Skip" /tmp/ui.xml 2>/dev/null || return 0; tap "تخطّي" "Skip" >/dev/null 2>&1 || true; sleep 4; done; return 0; }
cap() { adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; cp /tmp/ui.xml "$OUT/$1.xml" 2>/dev/null || true; texts > "$OUT/$1-text.txt" 2>&1; log "cap $1 $(stat -c %s "$OUT/$1.png" 2>/dev/null || echo 0)"; }
judge_lines() { adb logcat -d 2>/dev/null | grep -i 'RafeeqDawn' > "$OUT/dawn-judge-$1.txt" 2>&1 || true; echo "--- [$1] RafeeqDawn: $(wc -l < "$OUT/dawn-judge-$1.txt" 2>/dev/null || echo 0) سطر" >> "$J"; cat "$OUT/dawn-judge-$1.txt" >> "$J" 2>/dev/null; }
allow_dialogs() { local i; for i in 1 2 3; do dump
    tapx "^السماح$" "^Allow$" "^اسمح$" "WHILE USING THE APP" "أثناء استخدام التطبيق" "السماح" "Allow" >/dev/null 2>&1 || true
    sleep 2
  done; }
perm_dialog() { dump; grep -qE 'take pictures|WHILE USING THE APP|أثناء استخدام التطبيق|الكاميرا' /tmp/ui.xml 2>/dev/null; }
on_dawn() { dump; grep -qE 'محاولة [0-9]+ من|صوّر سجادة|خمس محاولات|ولّع النور|قرّب الموبايل' /tmp/ui.xml 2>/dev/null; }

counter() { python3 - /tmp/ui.xml <<'PYC'
import re, sys
t = open(sys.argv[1], encoding='utf-8', errors='replace').read()
m = re.search(r'محاولة\s*([0-9]+)\s*من\s*([0-9]+)', t)
print(m.group(0).replace(' ', '') if m else 'none')
PYC
}
judgecount() { adb logcat -d 2>/dev/null | grep -c 'RafeeqDawn: judge' | tr -d '\r'; }
attempt() { # attempt <n> — دوسة واحدة، وبعدين استنى لحد ما العدّاد أو الـjudge يتغيّر، وسجّل الزمنين
  local n=$1 t0 tc tj before after j0 j1 i
  before=$(counter); j0=$(judgecount)
  t0=$(date +%s%3N)
  if ! { tapx "^صوّر$" "صوّر" >/dev/null 2>&1 || tap "صوّر" >/dev/null 2>&1; }; then
    echo "--- [TAP $n] مفيش زرار «صوّر» في الشجرة" >> "$J"; return 1
  fi
  tc=""; tj=""; i=0
  while [ "$i" -lt 30 ]; do
    sleep 2; dump
    after=$(counter); j1=$(judgecount)
    if [ -z "$tc" ] && [ "$after" != "$before" ]; then tc=$(( $(date +%s%3N) - t0 )); fi
    if [ -z "$tj" ] && [ "$j1" -gt "$j0" ]; then tj=$(( $(date +%s%3N) - t0 )); fi
    if [ -n "$tc" ] && [ -n "$tj" ]; then break; fi
    i=$((i+1))
  done
  echo "--- [TAP $n] قبل=$before بعد=$after · العدّاد بعد ${tc:-ماحصلش}ms · judge بعد ${tj:-ماحصلش}ms" >> "$J"
  return 0
}

adb shell settings put system font_scale 1.0 >/dev/null 2>&1
{ echo "== dawn v6 $(date -u +%H:%M:%SZ)"
  echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)"
  echo "apk: $(basename "${RELAPK_PATH:-?}")"
  echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"
  echo "device time: $(adb shell date 2>/dev/null | tr -d '\r')"
  echo "installed: $(adb shell dumpsys package eg.rafeeq.app 2>/dev/null | grep -m1 versionName | tr -d '\r')"
  echo "camera: $(adb shell dumpsys media.camera 2>/dev/null | grep -c 'Camera ID' || echo 0) كاميرا"; } > "$J" 2>&1

adb shell appops set eg.rafeeq.app SCHEDULE_EXACT_ALARM allow >/dev/null 2>&1 || true
adb shell pm grant eg.rafeeq.app android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
adb shell appops set eg.rafeeq.app USE_EXACT_ALARM allow >/dev/null 2>&1 || true
adb shell pm grant eg.rafeeq.app android.permission.CAMERA >/dev/null 2>&1 || true
adb shell appops set eg.rafeeq.app android:manage_external_storage allow >/dev/null 2>&1 || true
adb logcat -c >/dev/null 2>&1 || true
adb shell cmd uimode night yes >/dev/null 2>&1
restart_home; sleep 5; sheet_off || true

# ===== ١) كارت «منبه الفجر» في تاب صلاتك =====
navtab prayer >/dev/null 2>&1 || log "dawn: تاب صلاتك مش اتفتح"
sleep 6; clear_overlays || true; allow_dialogs; dump
{ echo "--- [D0] تاب صلاتك: $(texts | tr '\n' ' | ' | cut -c1-700)"; } >> "$J" 2>&1
cap "D0-prayer-tab"
# الكارت ممكن يكون تحت — نمرّر لحد ما يبان
i=0; while [ "$i" -lt 6 ]; do dump; grep -qF 'منبه الفجر' /tmp/ui.xml 2>/dev/null && break
  adb shell input swipe 585 1900 585 1200 300 >/dev/null 2>&1; sleep 2; i=$((i+1)); done
if grep -qF 'منبه الفجر' /tmp/ui.xml 2>/dev/null; then
  echo "--- [D0] كارت «منبه الفجر» ظاهر بعد $i تمريرة" >> "$J"
else
  echo "--- [D0] كارت «منبه الفجر» مش في الشجرة بعد $i تمريرة — الشاشة: $(texts | tr '\n' ' | ' | cut -c1-400)" >> "$J"
fi
cap "D1-card"

# ===== ٢) نشغّل المنبه وندّي الأذونات =====
if tapx "^شغّال$" >/dev/null 2>&1 || tap "شغّال" >/dev/null 2>&1; then log "dawn: دوسنا «شغّال»"; else log "dawn: مفيش زرار «شغّال»"; fi
sleep 4; allow_dialogs; dump
{ echo "--- [D2] بعد التشغيل: $(texts | tr '\n' ' | ' | cut -c1-500)"; } >> "$J" 2>&1
if grep -qF 'اسمح' /tmp/ui.xml 2>/dev/null; then
  tapx "^اسمح$" >/dev/null 2>&1 || tap "اسمح" >/dev/null 2>&1 || true
  sleep 5; dump
  { echo "--- [D2] شاشة المنبهات الدقيقة: $(texts | tr '\n' ' | ' | cut -c1-400)"; } >> "$J" 2>&1
  cap "D2-exact-alarm-screen"
  # شاشة النظام: مفتاح «السماح بالمنبهات والإشعارات» أو «Allow alarms & reminders»
  tapx "السماح بالمنبهات والإشعارات" "Allow alarms" "السماح" "Allow" >/dev/null 2>&1 || true
  sleep 3
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 3
  dump; { echo "--- [D2] بعد الرجوع: $(texts | tr '\n' ' | ' | cut -c1-300)" >> "$J"; } 2>/dev/null
fi
cap "D3-armed"

# ===== ٣) نقدّم ساعة المحاكي لدقيقة قبل الفجر =====
{ echo "--- [ARMED] AlarmManager قبل التقديم: $(adb shell dumpsys alarm 2>/dev/null | grep -i rafeeq | head -5 | tr '\n' ' ' | cut -c1-500)"; } >> "$J" 2>&1
adb root >/dev/null 2>&1; sleep 4
{ echo "--- [CLOCK] adb root: $(adb shell id 2>/dev/null | tr -d '\r')"; } >> "$J" 2>&1
adb shell settings put global auto_time 0 >/dev/null 2>&1
adb shell settings put global auto_time_zone 0 >/dev/null 2>&1
# الوقت بيتحسب من المنبه نفسه، والتحويل بيحصل على الـrunner بإزاحة الجهاز نفسه (main، ٢٩ ديسمبر).
# محاولتين قبل كده فشلوا: حساب UTC+2 بإيدي طلّع ٠٥:١٨:٣٠، و`date -d @epoch` على toybox رجّع فاضي
# فالسكربت وقع على +٩٠٠ ثانية وطلّع ٠٥:١٩ والمنبه كان على ٠٥:٣٠.
WHEN_MS=$(adb shell dumpsys alarm 2>/dev/null | grep -i 'rafeeq' | grep -o 'origWhen [0-9]*' | head -1 | awk '{print $2}')
OFF=$(adb shell date +%z 2>/dev/null | tr -d '\r')
TARGET=""
if [ -n "${WHEN_MS:-}" ] && [ -n "${OFF:-}" ]; then
  TARGET=$(python3 -c "
import datetime
off='$OFF'; sign=1 if off[0]=='+' else -1
tz=datetime.timezone(datetime.timedelta(hours=sign*int(off[1:3]), minutes=sign*int(off[3:5])))
print(datetime.datetime.fromtimestamp($WHEN_MS/1000 + 120, tz).strftime('%m%d%H%M%Y.%S'))
" 2>/dev/null)
fi
if [ -z "${TARGET:-}" ]; then
  TARGET="122905152026.00"
fi
{ echo "--- [CLOCK] المنبه على ${WHEN_MS:-?} · إزاحة الجهاز ${OFF:-?} → بنقدّم الساعة لـ ${TARGET}"; } >> "$J" 2>&1
adb shell date "$TARGET" >/dev/null 2>&1
{ echo "--- [CLOCK] بعد التقديم: $(adb shell date 2>/dev/null | tr -d '\r')"; } >> "$J" 2>&1
sleep 5

# ===== ٤) نستنى شاشة المنبه =====
fired=0; i=0
while [ "$i" -lt 60 ]; do
  if on_dawn; then fired=1; echo "--- [FIRE] الشاشة ظهرت بعد $((i*6)) ثانية" >> "$J"; break; fi
  sleep 6; i=$((i+1))
done
if [ "$fired" = 0 ]; then
  dump
  { echo "--- [FIRE] المنبه مافتحش في ٦ دقايق. اللي على الشاشة: $(texts | tr '\n' ' | ' | cut -c1-500)"
    echo "--- [FIRE] AlarmManager: $(adb shell dumpsys alarm 2>/dev/null | grep -i 'rafeeq' | head -6 | tr '\n' ' ' | cut -c1-600)"; } >> "$J" 2>&1
  cap "D4-no-alarm"
  judge_lines nofire
  adb logcat -d -v threadtime 2>/dev/null | grep -iE 'RafeeqDawn|DawnAlarm|FATAL|AndroidRuntime' > "$OUT/dawn-logcat.txt" 2>&1 || true
  log "dawn v6 done (no fire): $(date -u +%H:%M:%SZ)"
  exit 0
fi

# ===== ٥) غامق: العدّاد قبل أي محاولة =====
sleep 4; dump
if perm_dialog; then
  echo "--- [PERM] نافذة إذن الكاميرا ظاهرة — بندوس السماح" >> "$J"
  cap "DAWN-permission-dialog"
  tapx "WHILE USING THE APP" "أثناء استخدام التطبيق" "السماح" "Allow" >/dev/null 2>&1 || true
  sleep 4
fi
clear_overlays || true; dump
{ echo "--- [C1] العدّاد قبل أي محاولة (غامق): $(texts | tr '\n' ' | ' | cut -c1-400)"; } >> "$J" 2>&1
cap "DAWN-dark-counter"
judge_lines before

# ===== ٦) خمس محاولات =====
for n in 1 2 3 4 5; do
  attempt "$n"
  clear_overlays || true; dump
  { echo "--- [A$n] بعد المحاولة $n: $(texts | tr '\n' ' | ' | cut -c1-400)"; } >> "$J" 2>&1
  cap "DAWN-dark-attempt$n"
  judge_lines "p$n"
  sleep 2
done
sleep 3; dump
{ echo "--- [C5] بعد خمس محاولات: $(texts | tr '\n' ' | ' | cut -c1-500)"; } >> "$J" 2>&1
cap "DAWN-dark-after5"
judge_lines after5

# ===== ٧) الفاتح: نقلب ثيم النظام والـActivity تتعاد =====
adb shell cmd uimode night no >/dev/null 2>&1
sleep 8; clear_overlays || true; dump
if on_dawn; then
  { echo "--- [C6] الشاشة في الفاتح: $(texts | tr '\n' ' | ' | cut -c1-400)"; } >> "$J" 2>&1
  cap "DAWN-light"
else
  { echo "--- [C6] بعد قلب الثيم الشاشة اتقفلت أو اتغيرت: $(texts | tr '\n' ' | ' | cut -c1-400)"; } >> "$J" 2>&1
  cap "DAWN-light-gone"
fi
judge_lines light

adb logcat -d -v threadtime 2>/dev/null | grep -iE 'RafeeqDawn|DawnAlarm|FATAL|AndroidRuntime' > "$OUT/dawn-logcat.txt" 2>&1 || true
log "dawn v6 done: $(date -u +%H:%M:%SZ)"
