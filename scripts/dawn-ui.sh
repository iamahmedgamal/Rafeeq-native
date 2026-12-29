#!/usr/bin/env bash
# The Fajr screen without the alarm (main, 29 Dec 2026). The alarm path is already proven on 52382466707: four
# attempts with a rising counter, «مش واضحة، جرّب تاني» on the screen, and the puzzle after the fifth. What is not
# photographed yet is the keypad direction and the puzzle's height, and neither needs the alarm to open.
# The activity is exported=false, so this needs adb root - the emulator has it.
set -u
OUT="${OUT:-shots}"
PKG=eg.rafeeq.app
J="$OUT/dawnui.txt"
mkdir -p "$OUT"
log(){ echo "--- $*" | tee -a "$J"; }
dump(){ adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/dui.xml >/dev/null 2>&1; }
has(){ grep -q "$1" /tmp/dui.xml 2>/dev/null; }
texts(){ python3 - /tmp/dui.xml <<'PY'
import re,sys
try: s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
except Exception: sys.exit(0)
print(' | '.join(m.group(1) for m in re.finditer(r'text="([^"]+)"', s))[:400])
PY
}
center(){ python3 - /tmp/dui.xml "$1" <<'PY'
import re,sys
try: s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
except Exception: sys.exit(0)
needle=sys.argv[2]
hits=[]
for m in re.finditer(r'text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s):
    if needle in m.group(1):
        x1,y1,x2,y2=map(int,m.groups()[1:])
        hits.append((0 if m.group(1).strip()==needle else 1, (x1+x2)//2, (y1+y2)//2))
# «صوّر» هو نص الزرار، و«صوّر سجادة الصلاة أو الحوض» هو سطر الإرشاد فوقه. البحث بالاحتواء دوس على
# سطر الإرشاد (585,519) والعدّاد فضل ٠ من ٥ في رن ٥٢٤٠٨٤٩٨١٥٤ (main، ٢٩ ديسمبر).
if hits:
    hits.sort(); print(hits[0][1], hits[0][2])
PY
}
cap(){ adb shell screencap -p "/sdcard/$1.png" >/dev/null 2>&1 && adb pull "/sdcard/$1.png" "$OUT/$1.png" >/dev/null 2>&1; log "cap $1"; }
rows(){ python3 - /tmp/dui.xml <<'PY'
import re,sys
try: s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
except Exception: sys.exit(0)
items=[]
for m in re.finditer(r'text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s):
    t=m.group(1).strip()
    if t in list('0123456789') or t in ('مسح','تأكيد'):
        items.append((int(m.group(3)), int(m.group(2)), t))
items.sort()
bands=[]; cur=[]; last=None
for y,x,t in items:
    if last is None or abs(y-last)<=40:
        cur.append((x,t)); last=y if last is None else last
    else:
        bands.append(sorted(cur)); cur=[(x,t)]; last=y
if cur: bands.append(sorted(cur))
for b in bands: print('   ' + ' · '.join(t for _,t in b))
PY
}
{ echo "== dawn ui $(date -u +%H:%M:%SZ)"; } > "$J"
adb root >/dev/null 2>&1; sleep 3
# الصلاحية قبل الشاشة: الديالوج بيظهر فوقها وبيمنعها، ونصّه إنجليزي مفيهوش «السماح» بالعربي (main، ٢٩ ديسمبر).
for perm in android.permission.CAMERA android.permission.RECORD_AUDIO android.permission.POST_NOTIFICATIONS; do
  adb shell pm grant $PKG $perm >/dev/null 2>&1 || true
done
adb shell am force-stop $PKG >/dev/null 2>&1; sleep 1
adb shell am start -n $PKG/.dawn.DawnAlarmActivity >/dev/null 2>&1
opened=0
for i in 1 2 3 4 5 6 7 8; do dump; if has 'صوّر'; then opened=1; break; fi; sleep 2; done
if [ "$opened" = 0 ]; then
  log "FAIL: شاشة الفجر مافتحتش · النصوص: $(texts)"
  cap DAWN-ui-open
  exit 1
fi
log "شاشة الفجر اتفتحت بالـintent"
cap DAWN-ui-open
# بنلف لحد ما المسألة تبان، مش عدد ثابت: أول دوسة في رن ٥٢٤٠٩٩٨٠٧٣٢ ماعدّتش محاولة
# («camera not bound») فالخمس دوسات وقفوا عند ٤ من ٥ (main، ٢٩ ديسمبر).
n=0
while [ "$n" -lt 9 ]; do
  n=$((n+1))
  dump
  if has 'تأكيد'; then log "المسألة ظهرت بعد $((n-1)) دوسة"; break; fi
  xy=$(center 'صوّر')
  if [ -z "${xy:-}" ]; then log "دوسة $n: مفيش زرار «صوّر»"; break; fi
  adb shell input tap $xy >/dev/null 2>&1
  log "دوسة $n: «صوّر» ($xy)"
  sleep 7; dump
  log "دوسة $n: $(texts)"
  cap "DAWN-ui-attempt$n"
done
sleep 2; dump
cap DAWN-ui-after
if has 'تأكيد'; then
  log "لوحة الأرقام ظاهرة — الصفوف (يسار → يمين):"
  rows | tee -a "$J"
else
  log "لوحة الأرقام مش ظاهرة · النصوص: $(texts)"
fi
adb logcat -d -v threadtime 2>/dev/null | grep -iE 'RafeeqDawn|DawnAlarm|FATAL|AndroidRuntime' > "$OUT/dawnui-logcat.txt" 2>&1 || true

# ===== الوضع الغامق على نفس البناء (main، ٢٩ ديسمبر): لوحة الأرقام في الثيمين =====
set_theme() {
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><boolean name=\"rfq_welcome_seen\" value=\"true\" /><string name=\"rfq_perms_done\">1</string><string name=\"theme\">$1</string><string name=\"rfq_lang\">ar</string></map>" > /tmp/dui_local.xml
  adb push /tmp/dui_local.xml /data/local/tmp/dui_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" mkdir -p shared_prefs >/dev/null 2>&1 || true
  adb shell run-as "$PKG" cp /data/local/tmp/dui_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1 || true
}
log "===== الوضع الغامق"
set_theme dark
adb shell am start -n $PKG/.dawn.DawnAlarmActivity >/dev/null 2>&1
opened=0
for i in 1 2 3 4 5 6 7 8; do dump; if has 'صوّر'; then opened=1; break; fi; sleep 2; done
if [ "$opened" = 0 ]; then
  log "FAIL: شاشة الفجر الغامقة مافتحتش · النصوص: $(texts)"
  cap DAWN-ui-dark-open
else
  cap DAWN-ui-dark-open
  n=0
  while [ "$n" -lt 9 ]; do
    n=$((n+1))
    dump
    if has 'تأكيد'; then log "الغامق: المسألة ظهرت بعد $((n-1)) دوسة"; break; fi
    xy=$(center 'صوّر')
    if [ -z "${xy:-}" ]; then log "الغامق: مفيش زرار «صوّر»"; break; fi
    adb shell input tap $xy >/dev/null 2>&1
    log "الغامق دوسة $n: «صوّر» ($xy)"
    sleep 7; dump
    log "الغامق دوسة $n: $(texts)"
    cap "DAWN-ui-dark-attempt$n"
  done
  sleep 2; dump
  cap DAWN-ui-dark-after
  if has 'تأكيد'; then
    log "الغامق: لوحة الأرقام ظاهرة — الصفوف (يسار → يمين):"
    rows | tee -a "$J"
  else
    log "الغامق: لوحة الأرقام مش ظاهرة · النصوص: $(texts)"
  fi
fi
log "dawn ui done: $(date -u +%H:%M:%SZ)"
