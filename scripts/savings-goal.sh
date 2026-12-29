#!/usr/bin/env bash
# كارت هدف الادخار جوه شاشة المصروفات (main، ٢٨ ديسمبر ٢٠٢٦): المبلغ المستهدف والمدخّر والتحويش الشهري،
# والنسبة وشريط التقدم والموعد المتوقع — في فاتح وغامق و AMOLED.
#
# الحرّاس في اللوج، واحد واحد بالسطر اللي بدوّر عليه:
#   «هدفك الادخاري» · «تم تحقيق 4% (500 من 12,000 ج.م)» · «فاضل 11,500 ج.م · هتوصل خلال 12 شهر»
#   وبعد الحفظ: «مسح» + «اتحفظ هدفك على حسابك.»
# لو الكارت مش في الشجرة، اللوج بيقول السطر الناقص والفريم بيوري الشاشة اللي وصلناها — مش بنقول «مش لاقيه» وخلاص.
# الأرقام لازم لاتينية 0-9: أي رقم عربي-هندي (٠-٩) في الشجرة بيتسجّل كعيب في اللوج.
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app
mkdir -p "$OUT"; J="$OUT/savings.txt"
log() { echo "[savings] $*"; printf '%s\n' "[savings] $*" >> "$J" 2>/dev/null; true; }
dump() { adb shell uiautomator dump /sdcard/sv.xml >/dev/null 2>&1; adb pull /sdcard/sv.xml /tmp/sv.xml >/dev/null 2>&1; }
has() { grep -qF "$1" /tmp/sv.xml 2>/dev/null; }
texts() { python3 - /tmp/sv.xml <<'PY' 2>/dev/null || true
import re,sys
try: s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
except Exception: sys.exit(0)
out=[]
for m in re.finditer(r'text="([^"]+)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s):
    t=m.group(1).strip()
    if t: out.append("y%s-%s %s" % (m.group(3), m.group(5), t[:40]))
print(" | ".join(out[:16]))
PY
}
cap() { adb shell screencap -p /sdcard/sv.png >/dev/null 2>&1; adb pull /sdcard/sv.png "$OUT/$1.png" >/dev/null 2>&1
  cp /tmp/sv.xml "$OUT/$1.xml" 2>/dev/null || true; texts > "$OUT/$1-text.txt" 2>&1
  if [ -s "$OUT/$1.png" ]; then log "cap $1 OK $(stat -c %s "$OUT/$1.png")"; else log "cap $1 FAILED"; fi; }
center() { # center <text|desc> <needle>
  python3 - /tmp/sv.xml "$1" "$2" <<'PY' 2>/dev/null || true
import re,sys
try: s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
except Exception: sys.exit(0)
attr='text' if sys.argv[2]=='text' else 'content-desc'
for m in re.finditer(r'%s="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % attr, s):
    if sys.argv[3] in m.group(1):
        x1,y1,x2,y2=map(int,m.groups()[1:]); print((x1+x2)//2,(y1+y2)//2); sys.exit(0)
PY
}
field_xy() { # field_xy <label> — مركز الـEditText بتاع اللافتة (جواها أو تحتها)
  python3 - /tmp/sv.xml "$1" <<'PY' 2>/dev/null || true
import re,sys
try: s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
except Exception: sys.exit(0)
needle=sys.argv[2]
lab=None
for m in re.finditer(r'text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s):
    if needle in m.group(1):
        lab=tuple(map(int,m.groups()[1:])); break
if lab is None: sys.exit(0)
lx=(lab[0]+lab[2])//2
eds=[]
for m in re.finditer(r'class="android\.widget\.EditText"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s):
    eds.append(tuple(map(int,m.groups())))
for (x1,y1,x2,y2) in eds:
    if x1-10<=lab[0] and lab[2]<=x2+10 and y1-10<=lab[1] and lab[3]<=y2+10:
        print((x1+x2)//2,(y1+y2)//2); sys.exit(0)
# خانة اتكتب فيها قبل كده مبتتاخدش تاني: رن ٥٢٤٠٤٢٦٤٥٢٣ حط 500 و1000 في نفس الصندوق لأن
# اللافتتين التنتين لقوا نفس الـEditText (main، ٢٩ ديسمبر).
used=set()
try:
    for line in open('/tmp/sv_used'):
        a,b=line.split()
        used.add((int(a),int(b)))
except Exception: pass
cands=[]
for (x1,y1,x2,y2) in eds:
    cx=(x1+x2)//2; cy=(y1+y2)//2
    if y1 >= lab[1]-40 and abs(cy-lab[3]) < 320 and not (x2 < lab[0]-120 or x1 > lab[2]+120):
        if any(abs(cx-u[0])<=30 and abs(cy-u[1])<=30 for u in used): continue
        cands.append((abs(cy-lab[3]), cx, cy))
if cands:
    cands.sort(); print(cands[0][1], cands[0][2])
PY
}
kb_shown() { adb shell dumpsys input_method 2>/dev/null | grep -q 'mInputShown=true'; }
hide_kb() { if kb_shown; then adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 1; fi; }
clear_dialog() { local i t xy; for i in 1 2 3; do dump
  for t in 'ALLOW' "DON'T ALLOW" 'أثناء استخدام التطبيق' 'السماح' 'فهمت' 'GOT IT'; do
    xy=$(center text "$t"); [ -n "${xy:-}" ] && { adb shell input tap $xy >/dev/null 2>&1; sleep 1; }
  done
  has 'رفيق' && return 0
 done; return 0; }
set_theme() { # set_theme <light|dark|amoled>
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><boolean name=\"rfq_welcome_seen\" value=\"true\" /><string name=\"rfq_perms_done\">1</string><string name=\"theme\">$1</string><string name=\"rfq_lang\">ar</string></map>" > /tmp/sv_local.xml
  adb push /tmp/sv_local.xml /data/local/tmp/sv_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" mkdir -p shared_prefs >/dev/null 2>&1 || true
  adb shell run-as "$PKG" cp /data/local/tmp/sv_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1 || true
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 9
  clear_dialog
  log "theme=$1 stored=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -o 'theme\">[a-z]*' | head -1) pid=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')"
}
top_of_home() { local i; for i in 1 2 3 4; do adb shell input swipe 540 700 540 1900 300 >/dev/null 2>&1; sleep 1; done; }
open_expenses() { # الرئيسية → كارت المصروفات (content-desc) → حارس «صرفت الشهر ده»
  local xy i
  top_of_home; dump
  xy=$(center desc 'المصروفات'); [ -z "${xy:-}" ] && xy=$(center text 'المصروفات')
  if [ -z "${xy:-}" ]; then
    log "--- «المصروفات» مش في شجرة الرئيسية — بمرّر لفوق وأحاول تاني"
    adb shell input swipe 540 900 540 1800 300 >/dev/null 2>&1; sleep 2; dump
    xy=$(center desc 'المصروفات'); [ -z "${xy:-}" ] && xy=$(center text 'المصروفات')
  fi
  [ -z "${xy:-}" ] && { log "--- FAIL: مفيش كارت «المصروفات» في الشجرة · النصوص: $(texts)"; return 1; }
  log "--- دوسة كارت المصروفات ($xy)"
  adb shell input tap $xy >/dev/null 2>&1; sleep 6
  dump; xy=$(center text 'فهمت'); [ -n "${xy:-}" ] && { adb shell input tap $xy >/dev/null 2>&1; sleep 2; }
  for i in 1 2 3 4; do dump; has 'صرفت الشهر ده' && return 0; sleep 2; done
  log "--- FAIL: «صرفت الشهر ده» مش في الشجرة — مش على شاشة المصروفات · النصوص: $(texts)"
  return 1
}
to_card() { # تمرير لتحت لحد «هدفك الادخاري»
  local i
  for i in 1 2 3 4 5 6 7 8; do
    dump; has 'هدفك الادخاري' && { log "--- «هدفك الادخاري» ظهر بعد $((i-1)) تمريرة"; return 0; }
    adb shell input swipe 540 1800 540 1000 350 >/dev/null 2>&1; sleep 2
  done
  log "--- «هدفك الادخاري» مش في الشجرة بعد ٨ تمريرات · النصوص: $(texts)"
  return 1
}
to_card_body() { # تمرير زيادة لحد ما خانات الكارت وزراره يبانوا (main، ٢٨ ديسمبر: العنوان لوحده مش دليل)
  local i
  # الكارت بيخلص بزرار «حفظ الهدف الادخاري»: لحد ما الزرار يبان، مش لحد أول خانة (main، ٢٨ ديسمبر)
  for i in 1 2 3 4 5 6 7; do
    dump
    if has 'حفظ الهدف الادخاري' || has 'مسح'; then
      log "--- جسم الكارت كامل في الشجرة بعد $((i-1)) تمريرة زيادة"
      return 0
    fi
    adb shell input swipe 540 1800 540 1100 350 >/dev/null 2>&1; sleep 2
  done
  log "--- جسم الكارت مش في الشجرة بعد ٧ تمريرات زيادة · النصوص: $(texts)"
  return 1
}
fill_field() { # fill_field <label> <value>
  local lab=$1 val=$2 xy i
  for i in 1 2 3; do
    dump; xy=$(field_xy "$lab")
    [ -n "${xy:-}" ] && break
    adb shell input swipe 540 1800 540 1200 300 >/dev/null 2>&1; sleep 1
  done
  if [ -z "${xy:-}" ]; then log "--- خانة «$lab» مش في الشجرة بعد ٣ تمريرات (مفيش EditText جواها ولا تحتها)"; return 1; fi
  log "--- خانة «$lab» = $val في ($xy)"
  adb shell input tap $xy >/dev/null 2>&1; sleep 1
  # الخانة بتتفضّى الأول، والقيمة بتتأكد بعد الكتابة: رن ٥٢٤٠٠١١٦٢٥٥ كتب 500 و1000 في نفس الخانة
  # فطلع «5001000» والكارت قال «تم تحقيق 100%» — أرقام غلط بتخلي الفريم دليل كاذب (main، ٢٩ ديسمبر).
  adb shell input keyevent KEYCODE_MOVE_END >/dev/null 2>&1
  for k in 1 2 3 4 5 6 7 8 9 10 11 12; do adb shell input keyevent KEYCODE_DEL >/dev/null 2>&1; done
  adb shell input text "$val" >/dev/null 2>&1; sleep 2
  hide_kb; sleep 1
  dump
  echo "$xy" >> /tmp/sv_used
  if has "$val"; then log "--- خانة «$lab» فيها $val ✔"; else log "--- خانة «$lab» مش فيها $val بعد الكتابة ✘ · النصوص: $(texts)"; fi
  return 0
}
digits_check() { # أي رقم عربي-هندي في الشجرة = عيب
  python3 - /tmp/sv.xml <<'PY' 2>/dev/null || true
import re,sys
try: s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
except Exception: sys.exit(0)
bad=[]
for m in re.finditer(r'text="([^"]+)"', s):
    t=m.group(1)
    if re.search(r'[\u0660-\u0669]', t): bad.append(t[:30])
print(("عيب: أرقام عربية-هندية: " + " | ".join(bad[:5])) if bad else "أرقام لاتينية ✔")
PY
}
savings() { # savings <theme>
  local th=$1
  rm -f /tmp/sv_used   # كل ثيم بيبدأ بخانات جديدة
  set_theme "$th"
  if ! open_expenses; then cap "SAVINGS-$th"; return 1; fi
  to_card || { cap "SAVINGS-$th"; return 1; }
  to_card_body || true
  # التلات خانات — لو الكارت محفوظ من دور سابق، مفيش خانات وبنلتقط الحالة المحفوظة
  fill_field 'المبلغ المستهدف' 12000 || true
  fill_field 'المدخّر' 500 || true
  fill_field 'تحويش شهري' 1000 || true
  dump
  log "--- [SAVINGS-$th] قبل الحفظ: $(texts)"
  xy=""
  for i in 1 2 3; do
    dump   # بلا dump الإحداثيات بتفضل من الشجرة القديمة بعد التمرير (رن ٥٢٤٠١٨٧٢٨٥٩)
    xy=$(center text 'حفظ الهدف الادخاري'); [ -n "${xy:-}" ] && break
    adb shell input swipe 540 1800 540 1200 300 >/dev/null 2>&1; sleep 2
  done
  if [ -n "${xy:-}" ]; then
    log "--- [SAVINGS-$th] دوسة «حفظ الهدف الادخاري» ($xy)"
    adb shell input tap $xy >/dev/null 2>&1; sleep 4; dump
    # بعد الحفظ الكارت بيعرض النسبة والموعد وتحته «مسح» — بندوّر تحت مش فوق (رن ٥٢٤٠٠١١٦٢٥٥)
    for i in 1 2 3 4; do
      { has 'تم تحقيق' || has 'مسح'; } && break
      adb shell input swipe 540 1800 540 1150 300 >/dev/null 2>&1; sleep 2; dump
    done
  else
    log "--- [SAVINGS-$th] مفيش زرار «حفظ الهدف الادخاري» — الكارت غالبًا محفوظ من الدور اللي قبله"
  fi
  # «فاضل 11,500.00» مش «11,500»: الكارت بيكتب القرشين، والبحث بالحرف القديم كان بيطلّع ✘ كداب
  # على قيمة موجودة في الفريم (رن ٥٢٤٠٦٥٣٠٧١٥، main ٢٩ ديسمبر).
  for s in 'المبلغ المستهدف' 'المدخّر' 'تحويش شهري' 'حفظ الهدف الادخاري' 'تم تحقيق 4%' 'فاضل' '11,500' 'مسح' 'اتحفظ هدفك على حسابك.'; do
    if has "$s"; then log "--- [SAVINGS-$th] ✔ «$s»"; else log "--- [SAVINGS-$th] ✘ «$s» مش في الشجرة"; fi
  done
  log "--- [SAVINGS-$th] الأرقام: $(digits_check)"
  log "--- [SAVINGS-$th] النصوص: $(texts)"
  cap "SAVINGS-$th"
  return 0
}
DP=${WP_WIDTH_DP:-390}
PX=$(python3 -c "print(round($DP*2.75))")
adb shell wm size "${PX}x2167" 2>&1 | tee "$OUT/savings-size.txt"
adb shell wm density 440 2>&1 | tee -a "$OUT/savings-size.txt"
adb shell pm clear "$PKG" >/dev/null 2>&1; sleep 1
for perm in android.permission.POST_NOTIFICATIONS android.permission.ACCESS_FINE_LOCATION android.permission.ACCESS_COARSE_LOCATION; do
  adb shell pm grant "$PKG" "$perm" >/dev/null 2>&1 || true
done
{ echo "== savings goal $(date -u +%H:%M:%SZ)"
  echo "installed sha (from artifact): $(cat "$OUT/installed-apk-sha256.txt" 2>/dev/null)"
  echo "release-apk.txt: $(cat "$OUT/release-apk.txt" 2>/dev/null | tr '\n' ' ')"
  echo "app-sha stamp: $(cat app-sha.txt 2>/dev/null)"
  echo "versionCode: $(adb shell dumpsys package "$PKG" 2>/dev/null | grep -m1 versionCode | tr -d '\r')"
  echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ') density: $(adb shell wm density 2>/dev/null | tr -d '\r' | tr '\n' ' ')"; } >> "$J" 2>&1

savings light
savings dark
savings amoled
adb logcat -d -b crash > "$OUT/savings-crash.txt" 2>&1 || true
log "pid=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')"
log "savings done: $(date -u +%H:%M:%SZ)"
