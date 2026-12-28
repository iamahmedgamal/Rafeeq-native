#!/usr/bin/env bash
# ٢٨ ديسمبر ١٧:٢٣ — (١) هل الثيم المختار بيتطبّق فعلًا؟ (٢) أوضاع الورق التلاتة في ملء شاشة (الكروم مخفي)،
# (٣) تقليب الصفحة بسحب حقيقي + قراءة رقم الصفحة، ولقطة وسط سحب صناعي بخطوات أكتر.
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
OUT=${OUT:-shots}; mkdir -p "$OUT"
J="$OUT/mushaf549.txt"
sheet_off() { local i; for i in 1 2 3 4; do dump; grep -qF "تخطّي" /tmp/ui.xml 2>/dev/null || return 0; tap "تخطّي" >/dev/null 2>&1 || true; sleep 4; done; return 0; }
cap() { adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; cp /tmp/ui.xml "$OUT/$1.xml" 2>/dev/null || true; texts > "$OUT/$1-text.txt" 2>&1; log "cap $1 $(stat -c %s "$OUT/$1.png" 2>/dev/null || echo 0)"; }
tooltip_off() { local i; for i in 1 2 3; do dump; if tap "GOT IT" "فهمت" >/dev/null 2>&1; then sleep 3; else return 0; fi; done; return 0; }
chrome_state() { if grep -qE 'السابق|التالي|تفسير|استماع|صفحة [0-9٠-٩]+ من المصحف' /tmp/ui.xml 2>/dev/null; then echo "ظاهر"; else echo "مخفي"; fi; }
tabbar_state() { if grep -qE 'الرئيسية|حسابي|صلاتك' /tmp/ui.xml 2>/dev/null; then echo "شريط-تابات-ظاهر"; else echo "مفيش-شريط-تابات"; fi; }
mode_label() { python3 - /tmp/ui.xml <<'PYM'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if t in ('نهاري', 'ليلي', 'ورقي'):
        print(t); break
PYM
}
page_no() { python3 - /tmp/ui.xml <<'PYP'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    m = re.search(r'صفحة\s*([0-9٠-٩]+)', t)
    if m:
        print(m.group(1)); break
PYP
}
center_tap() { adb shell input tap 585 1164 >/dev/null 2>&1; }
theme_pick() { # theme_pick <label>
  navtab account >/dev/null 2>&1 || true; sleep 5; clear_overlays || true
  local i=0
  while [ "$i" -lt 7 ]; do dump; grep -qF "المظهر" /tmp/ui.xml 2>/dev/null && break; adb shell input swipe 585 1800 585 1250 300 >/dev/null 2>&1; sleep 2; i=$((i+1)); done
  dump; tapx "^$1$" >/dev/null 2>&1 || tap "$1" >/dev/null 2>&1 || log "theme: «$1» مش اتضغط"
  sleep 3; dump
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 2
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 12
  clear_overlays || true; dump
}
enter_reader() {
  navtab prayer >/dev/null 2>&1 || true; sleep 6; clear_overlays || true; dump
  local i
  for i in 1 2 3; do
    dump; tapx "^المصحف$" >/dev/null 2>&1 || tap "المصحف" >/dev/null 2>&1 || true
    sleep 7; dump
    if grep -qF 'كمّل من هنا' /tmp/ui.xml 2>/dev/null; then tap_after_scroll 'كمّل من هنا' >/dev/null 2>&1 || true; sleep 8; dump; fi
    grep -qE 'صفحة [0-9٠-٩]+ من المصحف|السابق|تفسير' /tmp/ui.xml 2>/dev/null && return 0
    ! grep -qE 'الرئيسية|حسابي' /tmp/ui.xml 2>/dev/null && return 0
    log "reader: محاولة $i"
  done
  return 1
}

adb shell settings put system font_scale 1.0 >/dev/null 2>&1
{ echo "== mushaf v8 $(date -u +%H:%M:%SZ)"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)"; } > "$J" 2>&1

# ===== ١) الثيم بيتطبّق؟ =====
theme_pick "أسود"
navtab home >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
echo "--- [P1] بعد اختيار «أسود» وإعادة الفتح — الرئيسية: $(texts | head -3 | tr '\n' ' | ')" >> "$J"
cap "P1-home-after-amoled"
navtab account >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
cap "P2-account-after-amoled"
theme_pick "فاتح"
navtab home >/dev/null 2>&1 || true; sleep 4; clear_overlays || true; dump
echo "--- [P3] بعد اختيار «فاتح» وإعادة الفتح — الرئيسية: $(texts | head -3 | tr '\n' ' | ')" >> "$J"
cap "P3-home-after-light"

# ===== ٢) أوضاع الورق في ملء شاشة =====
if enter_reader; then
  sleep 3; dump; tooltip_off; dump
  for step in 1 2 3 4; do
    dump
    [ "$(chrome_state)" = "مخفي" ] && { center_tap; sleep 3; dump; }
    CUR=$(mode_label)
    if [ -n "${CUR:-}" ]; then
      tapx "^$CUR$" >/dev/null 2>&1 || tap "$CUR" >/dev/null 2>&1 || log "modes: «$CUR» مش اتضغط"
      sleep 5; dump
    fi
    MODE=$(mode_label)
    [ "$(chrome_state)" = "ظاهر" ] && { center_tap; sleep 4; dump; }
    echo "--- [F$step] الوضع=$MODE chrome=$(chrome_state) $(tabbar_state) صفحة=$(page_no)" >> "$J"
    cap "F$step-fullscreen-$MODE"
  done
  # ===== ٣) تقليب الصفحة =====
  dump; P_BEFORE=$(page_no)
  adb shell input swipe 900 1300 300 1300 400 >/dev/null 2>&1; sleep 4; dump
  P_AFTER=$(page_no)
  echo "--- [SW] قبل=$P_BEFORE بعد=$P_AFTER" >> "$J"
  cap "SW-after-real-swipe"
  # لقطة وسط سحب صناعي بخطوات أكتر
  adb shell input motionevent DOWN 950 1300 >/dev/null 2>&1; sleep 1; cap "D1-drag-down"
  adb shell input motionevent MOVE 850 1300 >/dev/null 2>&1; sleep 1
  adb shell input motionevent MOVE 700 1300 >/dev/null 2>&1; sleep 1; cap "D2-drag-mid"
  adb shell input motionevent MOVE 550 1300 >/dev/null 2>&1; sleep 1
  adb shell input motionevent MOVE 400 1300 >/dev/null 2>&1; sleep 1; cap "D3-drag-far"
  adb shell input motionevent UP 400 1300 >/dev/null 2>&1; sleep 3; cap "D4-after-release"
  echo "--- [D] بصمات: $(md5sum "$OUT/D1-drag-down.png" "$OUT/D2-drag-mid.png" "$OUT/D3-drag-far.png" 2>/dev/null | awk '{print substr($1,1,8)}' | tr '\n' ' ')" >> "$J"
else
  log "mushaf: القارئ مافتحش"
fi
log "mushaf v8 done: $(date -u +%H:%M:%SZ)"
