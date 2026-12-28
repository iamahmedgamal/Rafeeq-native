#!/usr/bin/env bash
# ٢٨ ديسمبر ١٥:٥٦ — «حسابي» مش بيوقّع (الرن اللي فات: pid ثابت وcrash=0)، بس «المظهر» تحت في الصفحة
# ومحتاج تمرير. الجولة دي: تمرير لحد «المظهر» → الثيم → دخول المصحف بمسح شجرة تاب صلاتك.
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
OUT=${OUT:-shots}; mkdir -p "$OUT"
J="$OUT/mushaf549.txt"
sheet_off() { local i; for i in 1 2 3 4; do dump; grep -qF "تخطّي" /tmp/ui.xml 2>/dev/null || return 0; tap "تخطّي" >/dev/null 2>&1 || true; sleep 4; done; return 0; }
cap() { adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; cp /tmp/ui.xml "$OUT/$1.xml" 2>/dev/null || true; texts > "$OUT/$1-text.txt" 2>&1; log "cap $1 $(stat -c %s "$OUT/$1.png" 2>/dev/null || echo 0)"; }
snap() { adb logcat -b crash -d > "$OUT/$1-crash.log" 2>&1 || true; adb shell dumpsys dropbox --print data_app_crash > "$OUT/$1-dropbox.txt" 2>&1 || true; adb logcat -d -v threadtime 2>/dev/null | grep -iE "eg\.rafeeq\.app|FATAL|AndroidRuntime" > "$OUT/$1-logcat.txt" 2>&1 || true; echo "--- [$1] pid=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r') crash=$(wc -l < "$OUT/$1-crash.log" 2>/dev/null || echo 0) dropbox=$(wc -l < "$OUT/$1-dropbox.txt" 2>/dev/null || echo 0) logcat=$(wc -l < "$OUT/$1-logcat.txt" 2>/dev/null || echo 0)" >> "$J"; }
chrome_state() { if grep -qE 'السابق|التالي|تفسير|استماع|صفحة [0-9٠-٩]+ من المصحف' /tmp/ui.xml 2>/dev/null; then echo "ظاهر"; else echo "مخفي"; fi; }
tooltip_off() { local i; for i in 1 2 3; do dump; if tap "GOT IT" "فهمت" >/dev/null 2>&1; then sleep 3; else return 0; fi; done; return 0; }
tabbar_state() { if grep -qE 'الرئيسية|حسابي|صلاتك' /tmp/ui.xml 2>/dev/null; then echo "شريط-تابات-ظاهر"; else echo "مفيش-شريط-تابات"; fi; }
center_tap() { adb shell input tap 585 1164 >/dev/null 2>&1; }

adb shell settings put system font_scale 1.0 >/dev/null 2>&1
{ echo "== mushaf v3 $(date -u +%H:%M:%SZ)"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)"; echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"; } > "$J" 2>&1

set_theme_via_profile() { # <فاتح|غامق|أسود>
  local lbl=$1 i
  navtab account >/dev/null 2>&1 || log "profile: تاب حسابي مش اتفتح"
  sleep 5; clear_overlays || true
  i=0
  while [ "$i" -lt 7 ]; do
    dump; grep -qF "المظهر" /tmp/ui.xml 2>/dev/null && break
    adb shell input swipe 585 1800 585 1250 300 >/dev/null 2>&1; sleep 2; i=$((i+1))
  done
  dump
  { echo "--- [theme:$lbl] الشاشة فيها «المظهر»؟ $(grep -cF 'المظهر' /tmp/ui.xml 2>/dev/null) — النص: $(texts | grep -oE 'المظهر|فاتح|غامق|أسود|تلقائي|اللغة|قوة الاهتزاز' | tr '\n' ' ')"; } >> "$J" 2>&1
  if grep -qF "المظهر" /tmp/ui.xml 2>/dev/null; then
    tapx "^$lbl$" >/dev/null 2>&1 || tap "$lbl" >/dev/null 2>&1 || log "profile: خيار «$lbl» مش في الشجرة"
    sleep 4; dump
    adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 2
    adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 12
    clear_overlays || true; dump
    { echo "--- [theme:$lbl] بعد إعادة الفتح: $(texts | head -3 | tr '\n' ' | ')"; } >> "$J" 2>&1
    snap "theme-$lbl"
    return 0
  fi
  return 1
}

enter_reader() {
  navtab prayer >/dev/null 2>&1 || log "reader: تاب صلاتك مش اتفتح"
  sleep 6; clear_overlays || true; dump
  { echo "--- [صلاتك] الشجرة: $(texts | tr '\n' ' | ' | cut -c1-500)"; } >> "$J" 2>&1
  cap "P0-prayer-tab"
  local i
  for i in 1 2 3 4; do
    dump
    if tapx "^المصحف$" >/dev/null 2>&1 || tap "المصحف" >/dev/null 2>&1; then
      sleep 8; dump
      # صفحة المصحف بتفتح الأول، والقارئ بيفتح بـ«كمّل من هنا» (شجرة رن 52309837403)
      if grep -qF 'كمّل من هنا' /tmp/ui.xml 2>/dev/null; then
        log "reader: صفحة المصحف مفتوحة — بندوس «كمّل من هنا»"
        tap_after_scroll 'كمّل من هنا' >/dev/null 2>&1 || tap "كمّل من هنا" >/dev/null 2>&1 || log "reader: «كمّل من هنا» مش اتضغط"
        sleep 8; dump
      fi
      if grep -qE 'صفحة [0-9٠-٩]+ من المصحف|Viewing full screen|نسخ|تفسير' /tmp/ui.xml 2>/dev/null; then return 0; fi
      if ! grep -qE 'الرئيسية|حسابي' /tmp/ui.xml 2>/dev/null; then return 0; fi
      log "reader: لسه مش القارئ (محاولة $i) — الشاشة: $(texts | head -4 | tr '\n' ' | ')"
    fi
    adb shell input swipe 585 1800 585 1250 300 >/dev/null 2>&1; sleep 2
  done
  return 1
}

run_theme() { # <theme> <label>
  local TH=$1 LBL=$2
  if ! set_theme_via_profile "$LBL"; then log "mushaf($TH): «المظهر» مش موجود في حسابي — الثيم مش اتغيّر"; fi
  if ! enter_reader; then log "mushaf($TH): القارئ مافتحش"; echo "--- [$TH] القارئ مافتحش" >> "$J"; return 0; fi
  sleep 4; dump; tooltip_off; dump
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
  echo "--- [$TH] بصمات السحب: $(md5sum "$OUT/M4-$TH-swipe-1.png" "$OUT/M4b-$TH-swipe-2.png" "$OUT/M4c-$TH-swipe-3.png" 2>/dev/null | awk '{print substr($1,1,8)}' | tr '\n' ' ')" >> "$J"
  echo "--- [$TH] بعد السحب: chrome=$(chrome_state)" >> "$J"
  cap "M5-$TH-after-swipe"
  snap "mushaf-$TH"
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 3
}

restart_home; sleep 5; sheet_off || true
snap A0-after-launch
run_theme light "فاتح"
run_theme dark "غامق"
run_theme amoled "أسود"
log "mushaf v3 done: $(date -u +%H:%M:%SZ)"
