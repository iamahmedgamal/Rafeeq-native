#!/usr/bin/env bash
# شيت سعر الدولار (main، ٢٨ ديسمبر ٢٠٢٦): طرف الدولار في الشريط اللي جوه كارت الصلاة على الرئيسية.
# المطلوب نشوف بالعين إيه اللي بيتفتح لما ندوس عليه — في الوضع الغامق و AMOLED.
#
# الحكم مش من الاسم: السكربت بيلتقط فريمين لكل وضع (الشريط، وبعد الدوسة) واللوج بيسجّل بالحرف:
#   هل ظهر شيت؟ علاماته في الشجرة: «آخر تحديث:» أو «جنيه، أسعار العملات» أو «سعر الدولار مش متاح دلوقتي»
#   ولا اتفتحت شاشة تانية؟ وبيعرض أول ١٢ نص في الشجرة عشان اللي بيقرأ اللوج يشوف الشاشة من غير ما يفتح الصورة.
# الفريمين بيتصوّروا في كل الحالات، فلو الطرف مش في الشجرة الفريم بيوري الرئيسية نفسها واللوج بيقول السطر اللي بدوّر عليه.
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app
mkdir -p "$OUT"; J="$OUT/fx.txt"
log() { echo "[fx] $*"; printf '%s\n' "[fx] $*" >> "$J" 2>/dev/null; true; }
dump() { adb shell uiautomator dump /sdcard/fx.xml >/dev/null 2>&1; adb pull /sdcard/fx.xml /tmp/fx.xml >/dev/null 2>&1; }
has() { grep -qF "$1" /tmp/fx.xml 2>/dev/null; }
texts() { python3 - /tmp/fx.xml <<'PY' 2>/dev/null || true
import re,sys
try: s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
except Exception: sys.exit(0)
out=[]
for m in re.finditer(r'text="([^"]+)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s):
    t=m.group(1).strip()
    if t: out.append("y%s-%s %s" % (m.group(3), m.group(5), t[:40]))
print(" | ".join(out[:12]))
PY
}
cap() { adb shell screencap -p /sdcard/fx.png >/dev/null 2>&1; adb pull /sdcard/fx.png "$OUT/$1.png" >/dev/null 2>&1
  cp /tmp/fx.xml "$OUT/$1.xml" 2>/dev/null || true; texts > "$OUT/$1-text.txt" 2>&1
  if [ -s "$OUT/$1.png" ]; then log "cap $1 OK $(stat -c %s "$OUT/$1.png")"; else log "cap $1 FAILED"; fi; }
center() { # center <text|desc> <needle> — مركز أول عقدة فيها النص
  python3 - /tmp/fx.xml "$1" "$2" <<'PY' 2>/dev/null || true
import re,sys
try: s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
except Exception: sys.exit(0)
attr='text' if sys.argv[2]=='text' else 'content-desc'
for m in re.finditer(r'%s="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % attr, s):
    if sys.argv[3] in m.group(1):
        x1,y1,x2,y2=map(int,m.groups()[1:]); print((x1+x2)//2,(y1+y2)//2); sys.exit(0)
PY
}
clear_dialog() { local i t xy; for i in 1 2 3; do dump
  for t in 'ALLOW' "DON'T ALLOW" 'أثناء استخدام التطبيق' 'السماح' 'فهمت' 'GOT IT'; do
    xy=$(center text "$t"); [ -n "${xy:-}" ] && { adb shell input tap $xy >/dev/null 2>&1; sleep 1; }
  done
  has 'رفيق' && return 0
 done; return 0; }
set_theme() { # set_theme <light|dark|amoled>
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><boolean name=\"rfq_welcome_seen\" value=\"true\" /><string name=\"rfq_perms_done\">1</string><string name=\"theme\">$1</string><string name=\"rfq_lang\">ar</string></map>" > /tmp/fx_local.xml
  adb push /tmp/fx_local.xml /data/local/tmp/fx_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" mkdir -p shared_prefs >/dev/null 2>&1 || true
  adb shell run-as "$PKG" cp /data/local/tmp/fx_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1 || true
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 9
  clear_dialog
  log "theme=$1 stored=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -o 'theme\">[a-z]*' | head -1) pid=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')"
}
top_of_home() { local i; for i in 1 2 3 4; do adb shell input swipe 540 700 540 1900 300 >/dev/null 2>&1; sleep 1; done; }
strip_xy() { # مركز طرف الدولار في أعلى الرئيسية + نصه
  python3 - /tmp/fx.xml <<'PY' 2>/dev/null || true
import re,sys
try: s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
except Exception: sys.exit(0)
for m in re.finditer(r'text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s):
    t=m.group(1)
    if 'الدولار' in t:
        x1,y1,x2,y2=map(int,m.groups()[1:])
        if y1 < 1000:
            print((x1+x2)//2,(y1+y2)//2,t[:40]); break
PY
}
DP=${WP_WIDTH_DP:-390}
PX=$(python3 -c "print(round($DP*2.75))")
adb shell wm size "${PX}x2167" 2>&1 | tee "$OUT/fx-size.txt"
adb shell wm density 440 2>&1 | tee -a "$OUT/fx-size.txt"
adb shell pm clear "$PKG" >/dev/null 2>&1; sleep 1
for perm in android.permission.POST_NOTIFICATIONS android.permission.ACCESS_FINE_LOCATION android.permission.ACCESS_COARSE_LOCATION; do
  adb shell pm grant "$PKG" "$perm" >/dev/null 2>&1 || true
done
{ echo "== fx sheet $(date -u +%H:%M:%SZ)"
  echo "installed sha (from artifact): $(cat "$OUT/installed-apk-sha256.txt" 2>/dev/null)"
  echo "release-apk.txt: $(cat "$OUT/release-apk.txt" 2>/dev/null | tr '\n' ' ')"
  echo "app-sha stamp: $(cat app-sha.txt 2>/dev/null)"
  echo "versionCode: $(adb shell dumpsys package "$PKG" 2>/dev/null | grep -m1 versionCode | tr -d '\r')"
  echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ') density: $(adb shell wm density 2>/dev/null | tr -d '\r' | tr '\n' ' ')"; } >> "$J" 2>&1

fxshot() { # fxshot <theme> <suffix>
  local th=$1 sf=$2 strip xy
  set_theme "$th"
  top_of_home; dump
  strip=$(strip_xy)
  if [ -z "${strip:-}" ]; then
    log "--- [FX-$sf] «الدولار» مش في شجرة الرئيسية — الطرف مش ظاهر · النصوص: $(texts)"
    cap "FX-strip-$sf"; cap "FX-after-$sf"; return 0
  fi
  log "--- [FX-$sf] الطرف: $strip"
  cap "FX-strip-$sf"
  set -- $strip; xy="$1 $2"
  adb shell input tap $xy >/dev/null 2>&1; sleep 4; dump
  if has 'جنيه، أسعار العملات' || has 'آخر تحديث:' || has 'سعر الدولار مش متاح دلوقتي'; then
    log "--- [FX-$sf] بعد الدوسة ($xy): شيت ظاهر ✔ · النصوص: $(texts)"
  else
    log "--- [FX-$sf] بعد الدوسة ($xy): مفيش شيت — علاماته («آخر تحديث:» / «جنيه، أسعار العملات») مش في الشجرة · النصوص: $(texts)"
  fi
  cap "FX-after-$sf"
}
fxshot dark dark
fxshot amoled amoled
adb logcat -d -b crash > "$OUT/fx-crash.txt" 2>&1 || true
log "pid=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')"
log "fx done: $(date -u +%H:%M:%SZ)"
