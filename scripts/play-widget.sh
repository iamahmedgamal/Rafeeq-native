#!/usr/bin/env bash
# إطار ودجت الصلاة على شاشة رئيسية حقيقية لمتجر Play (main، ٢٧ ديسمبر): 1080x2167 @440، شريط الحالة
# والملاحة موجودين، من غير أي كروم تشخيصي. دارك الأول، ولو الجهاز قبل، لايت كمان.
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app
mkdir -p "$OUT"
log() { echo "[playwidget] $*"; printf '%s\n' "[playwidget] $*" >> "$OUT/run.log" 2>/dev/null; true; }
shot() { adb shell screencap -p /sdcard/pw.png >/dev/null 2>&1 && adb pull /sdcard/pw.png "$OUT/$1.png" >/dev/null 2>&1 && log "shot $1"; }
# بصمة الفريم: الصورة المطابقة للتانية مش دليل على حاجة، فهي فشل صريح (main، ٢٩ ديسمبر).
sha() { sha256sum "$OUT/$1.png" 2>/dev/null | cut -d' ' -f1; }
# الفشل بيوقف المرحلة: الرن 52496079693 كمّل وصوّر بعد ما place_and_shoot رجعت 1، فطلع فريمين مش بتوع الودجت.
die() { log "$*"; echo "[playwidget] FAIL: $*" >&2; exit 1; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
texts() { python3 - /tmp/ui.xml <<'PYT' 2>/dev/null || true
import sys, xml.etree.ElementTree as ET
try: t=ET.parse(sys.argv[1])
except Exception: sys.exit(0)
for n in t.iter('node'):
    s=(n.get('text') or '')+' '+(n.get('content-desc') or '')
    if s.strip(): print(s.strip())
PYT
}
tap_label() { local xy; xy=$(python3 - /tmp/ui.xml "$@" <<'PYX' 2>/dev/null || true
import sys, re, xml.etree.ElementTree as ET
try: t=ET.parse(sys.argv[1])
except Exception: sys.exit(0)
want=sys.argv[2:]
best=None
for n in t.iter('node'):
    hay=((n.get('text') or '')+' '+(n.get('content-desc') or ''))
    if not any(w in hay for w in want): continue
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1,y1,x2,y2=map(int,m.groups())
    if x2-x1<2 or y2-y1<2: continue
    best=((x1+x2)//2,(y1+y2)//2)
if best: print(*best)
PYX
)
  [ -n "${xy:-}" ] || return 1; adb shell input tap $xy; return 0; }

adb shell wm size 1080x2167 >/dev/null 2>&1
adb shell wm density 440 >/dev/null 2>&1
adb shell cmd uimode night yes >/dev/null 2>&1
sleep 2

place_and_shoot() { # place_and_shoot <name>
  local name=$1
  adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 3
  local opened=0
  for pt in "540 1500" "540 400" "200 2000"; do
    set -- $pt
    adb shell input swipe "$1" "$2" "$1" "$2" 1400 >/dev/null 2>&1; sleep 3
    dump
    if tap_label "الودجات" "ودجات" "Widgets" "Widget"; then opened=1; break; fi
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 1
  done
  [ "$opened" = 1 ] || { log "$name: picker did not open"; return 1; }
  sleep 4; dump
  for i in 1 2 3 4 5 6; do dump; grep -q "رفيق" /tmp/ui.xml && break; adb shell input swipe 540 1800 540 900 300 >/dev/null 2>&1; sleep 2; done
  # الضغط على «رفيق» ممكن ياخد على قايمة التطبيقات نفسها لو النقرة وقعت على صف تاني — بنعيد المحاولة
  # لحد تلات مرات مع تمرير، وبنسجّل الشجرة كل مرة (رن 52172649599 وقف هنا: القايمة فضلت على التطبيقات).
  local opened_app=0
  for attempt in 1 2 3; do
    if tap_label "رفيق"; then sleep 3; dump; opened_app=1; break; fi
    adb shell input swipe 540 1700 540 900 300 >/dev/null 2>&1; sleep 2; dump
  done
  [ "$opened_app" = 1 ] || { cp /tmp/ui.xml "$OUT/$name-picker.xml" 2>/dev/null; log "$name: رفيق not in the picker"; return 1; }
  cp /tmp/ui.xml "$OUT/$name-apps.xml" 2>/dev/null
  # المعاينات تحتاج تمرير: البطاقات مش كلها على الشاشة، والقائمة بتفتح من فوق.
  for i in 1 2 3 4 5 6 7 8; do
    sleep 2; dump
    grep -qE 'مواقيت الصلاة|الصلاة' /tmp/ui.xml && break
    adb shell input swipe 540 1700 540 700 300 >/dev/null 2>&1
  done
  cp /tmp/ui.xml "$OUT/$name-previews.xml" 2>/dev/null
  # على الليشر مفيش منتقي: الشجرة فيها «Search Gallery» وأيقونات الهوم. التصوير هنا بيكدب، فبنفشل.
  if texts | grep -q "Search Gallery"; then
    die "$name: على الليشر مش على منتقي الودجت — الشجرة فيها Search Gallery"
  fi
  log "$name: preview texts: $(texts | head -c 200 | tr '\n' ' ')"
  local PT
  PT=$(python3 - /tmp/ui.xml <<'PYA' 2>/dev/null || true
import sys, re, xml.etree.ElementTree as ET
try: t=ET.parse(sys.argv[1])
except Exception: sys.exit(0)
best=None
for n in t.iter('node'):
    hay=((n.get('content-desc') or '')+' '+(n.get('text') or ''))
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m: continue
    x1,y1,x2,y2=map(int,m.groups())
    if ('مواقيت الصلاة' in hay or 'الصلاة' in hay) and (y2-y1)>150 and (x2-x1)>300:
        if best is None or (x2-x1)*(y2-y1)>(best[2]-best[0])*(best[3]-best[1]): best=(x1,y1,x2,y2)
print(" ".join(map(str,best)) if best else "")
PYA
)
  [ -n "${PT:-}" ] || { log "$name: prayer preview not in the tree"; return 1; }
  set -- $PT
  local pcx=$(( ($1+$3)/2 )) pcy=$(( ($2+$4)/2 ))
  adb shell input draganddrop "$pcx" "$pcy" 540 800 1800 >/dev/null 2>&1; sleep 6
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
  adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 4
  shot "$name"
  dump; log "$name: home says $(texts | head -c 160 | tr '\n' ' ')"
  return 0
}

place_and_shoot playwidget-dark || die "playwidget-dark: الودجت ما اتحطش — مش بنصوّر حاجة بعده"
# الودجت بياخد ثيمه من التطبيق (WidgetPalette) وبيتعاد رسمه لما التطبيق ييجي للمقدمة، فتبديل وضع
# النظام لوحده ما بيلمسش الكارت (شوفنا ده في الرن 52170409677: الشوت اللايت طلع غامق).
adb shell cmd uimode night no >/dev/null 2>&1; sleep 2
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 6
adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 4
shot playwidget-light
LIGHT_SHA=$(sha playwidget-light)

# AMOLED (main, 29 Dec 2026): the third theme, and the one the card is drawn darkest in. The widget takes its
# theme from the app's own setting (WidgetPalette reads the sealed `theme` key), so this walks the app's picker
# rather than touching the pref: SharedPreferences is sealed, and writing plaintext over it would leave the app
# unable to read its own setting. «أسود» is the AMOLED segment in ProfileScreen.
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 6; dump
# Opening the app on a fresh install raises the notification permission dialog, and it sits over everything: the
# first attempt at this frame (run 524943466… , 29 Dec) logged «on screen: Allow رفيق to send you notifications?»
# and never reached the profile tab. Answer it, then carry on.
if tap_label "ALLOW" "Allow" "السماح" "سماح"; then sleep 3; dump; fi
# The tab is «حسابي»; it may already be the open tab, so a failed tap is not fatal.
tap_label "حسابي" "حسابى" >/dev/null 2>&1 || true
sleep 3; dump
# The theme segment sits below the header and is not always on screen at 440dpi: the first run (52492280198) logged
# «أسود not in the tree» and shipped two frames. Scroll to it, and if it is still not there say what IS on screen
# so the next attempt does not guess.
for i in 1 2 3 4 5; do
  grep -q "أسود" /tmp/ui.xml && break
  adb shell input swipe 540 1500 540 800 300 >/dev/null 2>&1; sleep 2; dump
done
if tap_label "أسود"; then
  sleep 4; dump
  # الاختيار لازم يبان في الشجرة قبل ما نسيب الشاشة: «أسود» المختار بيتحط في content-desc/selected.
  log "playwidget-amoled: بعد اختيار الثيم، على الشاشة: $(texts | head -c 160 | tr '\n' ' ')"
  adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 5
  shot playwidget-amoled
  dump; log "playwidget-amoled: home says $(texts | head -c 160 | tr '\n' ' ')"
  AMOLED_SHA=$(sha playwidget-amoled)
  # الثيم ما اتغيرش لو الفريم مطابق لللايت بايت ببايت: ده مش فريم، ده نفس الفريم باسم تاني.
  if [ -n "${LIGHT_SHA:-}" ] && [ "$AMOLED_SHA" = "$LIGHT_SHA" ]; then
    die "الثيم ما اتغيرش: playwidget-amoled.png مطابق لـplaywidget-light.png ($AMOLED_SHA)"
  fi
else
  # Not a silent skip: the phase expects this frame, and a missing one is reported by the run, not swallowed here.
  die "playwidget-amoled: «أسود» مش في الشجرة — على الشاشة: $(texts | head -c 200 | tr '\n' ' ')"
fi
log "done"
exit 0
