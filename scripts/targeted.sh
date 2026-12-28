#!/usr/bin/env bash
# ٢٨ ديسمبر ١٥:٣٦ — المصحف: تشخيص وقوع التطبيق عند «حسابي» أولًا (الرن اللي فات مات من غير سبب محفوظ)،
# وبعدها فريمات المصحف. الثيم الفاتح/الغامق بنظام الجهاز (cmd uimode)، والأسود من «حسابي ← المظهر».
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
OUT=${OUT:-shots}; mkdir -p "$OUT"
J="$OUT/mushaf549.txt"
sheet_off() { local i; for i in 1 2 3 4; do dump; grep -qF "تخطّي" /tmp/ui.xml 2>/dev/null || return 0; tap "تخطّي" >/dev/null 2>&1 || true; sleep 4; done; return 0; }
cap() { adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; cp /tmp/ui.xml "$OUT/$1.xml" 2>/dev/null || true; texts > "$OUT/$1-text.txt" 2>&1; if [ -s "$OUT/$1.png" ]; then log "cap $1 OK $(stat -c %s "$OUT/$1.png")"; else log "cap $1 FAILED"; fi; }
pid_up() { adb shell pidof "$PKG" 2>/dev/null | tr -d '\r' | grep -q '[0-9]'; }
save_logcat() { adb logcat -d -v threadtime 2>/dev/null | grep -iE "eg\.rafeeq\.app|FATAL|AndroidRuntime: " > "$OUT/$1-logcat.txt" 2>&1 || true; adb logcat -b crash -d > "$OUT/$1-crash.log" 2>&1 || true; echo "    [$1] pid=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r') crash=$(grep -cE 'FATAL|Exception' "$OUT/$1-crash.log" 2>/dev/null || echo 0)" >> "$J"; }
chrome_state() { if grep -qE 'نسخ|تفسير|استمع من هنا|صفحة [0-9٠-٩]+ من المصحف' /tmp/ui.xml 2>/dev/null; then echo "ظاهر"; else echo "مخفي"; fi; }
tabbar_state() { if grep -qE 'الرئيسية|حسابي|صلاتك' /tmp/ui.xml 2>/dev/null; then echo "شريط-تابات-ظاهر"; else echo "مفيش-شريط-تابات"; fi; }
center_tap() { adb shell input tap 585 1164 >/dev/null 2>&1; }

adb shell settings put system font_scale 1.0 >/dev/null 2>&1
{ echo "== mushaf 549 $(date -u +%H:%M:%SZ)"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"; } > "$J" 2>&1

# ===== أ) «حسابي» بيوقّع التطبيق؟ =====
adb logcat -c >/dev/null 2>&1 || true; adb logcat -b crash -c >/dev/null 2>&1 || true
restart_home; sleep 4; sheet_off || true; dump
echo "--- [A0] بعد الفتح: pid=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r') | $(texts | head -3 | tr '\n' ' | ')" >> "$J"
cap "A0-home"
ACC=0
if pid_up; then
  tap "حسابي" >/dev/null 2>&1 || log "A: تاب حسابي مش في الشجرة"
  sleep 6; dump
  save_logcat A1-account
  { echo "--- [A1] الشاشة: $(texts | head -6 | tr '\n' ' | ')"; } >> "$J" 2>&1
  cap "A1-account"
  if pid_up; then ACC=1; echo "--- [A1] التطبيق عايش بعد حسابي" >> "$J"; else echo "--- [A1] التطبيق وقع بعد دوس حسابي" >> "$J"; fi
else
  echo "--- [A0] التطبيق مش شغال أصلًا بعد الفتح" >> "$J"
fi

# ===== ب) الثيم الأسود من «حسابي ← المظهر» (لو حسابي شغال) =====
AMOLED_OK=0
if [ "$ACC" = "1" ]; then
  dump
  if grep -qF "المظهر" /tmp/ui.xml 2>/dev/null || { adb shell input swipe 585 1800 585 1100 300 >/dev/null 2>&1; sleep 3; dump; grep -qF "المظهر" /tmp/ui.xml 2>/dev/null; }; then
    tapx "^أسود$" >/dev/null 2>&1 || tap "أسود" >/dev/null 2>&1 || log "A: خيار «أسود» مش في الشجرة"
    sleep 5; dump; save_logcat A2-amoled
    { echo "--- [A2] بعد اختيار أسود: $(texts | grep -o 'أسود\|المظهر' | tr '\n' ' ')"; } >> "$J" 2>&1
    cap "A2-amoled-set"
    AMOLED_OK=1
  else
    echo "--- [A2] «المظهر» مش في شاشة حسابي" >> "$J"
  fi
fi

# ===== ج) فريمات المصحف =====
run_theme() { # run_theme <theme> <light|dark|amoled>
  local TH=$1 MODE=$2
  case "$MODE" in
    light) adb shell cmd uimode night no >/dev/null 2>&1 ;;
    dark)  adb shell cmd uimode night yes >/dev/null 2>&1 ;;
  esac
  sleep 5
  navtab prayer >/dev/null 2>&1 || log "mushaf($TH): تاب صلاتك مش اتفتح"
  sleep 4; clear_overlays || true; dump
  if ! enter_mushaf; then log "mushaf($TH): القارئ مافتحش"; echo "--- [$TH] القارئ مافتحش" >> "$J"; return 0; fi
  sleep 4; dump
  echo "--- [$TH] أول دخول: chrome=$(chrome_state) tabs=$(tabbar_state)" >> "$J"
  [ "$(chrome_state)" = "ظاهر" ] && { center_tap; sleep 4; dump; }
  echo "--- [$TH] M1 chrome=$(chrome_state) tabs=$(tabbar_state)" >> "$J"
  cap "M1-$TH-fullscreen"
  center_tap; sleep 4; dump
  echo "--- [$TH] M2 chrome=$(chrome_state) tabs=$(tabbar_state)" >> "$J"
  cap "M2-$TH-chrome-visible"
  center_tap; sleep 4; dump
  echo "--- [$TH] M3 chrome=$(chrome_state) tabs=$(tabbar_state)" >> "$J"
  cap "M3-$TH-chrome-hidden-again"
  adb shell input motionevent DOWN 950 1300 >/dev/null 2>&1; sleep 1; cap "M4-$TH-swipe-1"
  adb shell input motionevent MOVE 640 1300 >/dev/null 2>&1; sleep 1; cap "M4b-$TH-swipe-2"
  adb shell input motionevent MOVE 330 1300 >/dev/null 2>&1; sleep 1; cap "M4c-$TH-swipe-3"
  adb shell input motionevent UP 330 1300 >/dev/null 2>&1; sleep 3; dump
  echo "--- [$TH] بعد السحب: chrome=$(chrome_state)" >> "$J"
  cap "M5-$TH-after-swipe"
  save_logcat "mushaf-$TH"
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 3
}

run_theme light light
run_theme dark dark
if [ "$AMOLED_OK" = "1" ]; then run_theme amoled amoled; else log "mushaf: AMOLED مش متاح — «حسابي/المظهر» مش شغال"; fi
adb shell cmd uimode night no >/dev/null 2>&1
log "mushaf v2 done: $(date -u +%H:%M:%SZ)"
