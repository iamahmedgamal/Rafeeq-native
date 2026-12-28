#!/usr/bin/env bash
# ٢٨ ديسمبر ١٦:٥٠ — تصحيح من الوالد: المصحف ليه أوضاع ورق خاصة (نهاري/ورقي/ليلي) مش ثيم التطبيق.
# الجولة دي: (١) اختبار ثيم التطبيق في «حسابي» بالشريحة نفسها، (٢) التلات أوضاع من جوه القارئ.
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
OUT=${OUT:-shots}; mkdir -p "$OUT"
J="$OUT/mushaf549.txt"
sheet_off() { local i; for i in 1 2 3 4; do dump; grep -qF "تخطّي" /tmp/ui.xml 2>/dev/null || return 0; tap "تخطّي" >/dev/null 2>&1 || true; sleep 4; done; return 0; }
cap() { adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; cp /tmp/ui.xml "$OUT/$1.xml" 2>/dev/null || true; texts > "$OUT/$1-text.txt" 2>&1; log "cap $1 $(stat -c %s "$OUT/$1.png" 2>/dev/null || echo 0)"; }
tooltip_off() { local i; for i in 1 2 3; do dump; if tap "GOT IT" "فهمت" >/dev/null 2>&1; then sleep 3; else return 0; fi; done; return 0; }
chrome_state() { if grep -qE 'السابق|التالي|تفسير|استماع|صفحة [0-9٠-٩]+ من المصحف' /tmp/ui.xml 2>/dev/null; then echo "ظاهر"; else echo "مخفي"; fi; }
tabbar_state() { if grep -qE 'الرئيسية|حسابي|صلاتك' /tmp/ui.xml 2>/dev/null; then echo "شريط-تابات-ظاهر"; else echo "مفيش-شريط-تابات"; fi; }
seg_state() { python3 - /tmp/ui.xml <<'PYSEG'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
out = []
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if t in ('فاتح', 'غامق', 'أسود', 'تلقائي'):
        out.append(f"{t}:selected={n.get('selected')}")
print(' '.join(out) or 'مفيش-شرايح')
PYSEG
}
center_tap() { adb shell input tap 585 1164 >/dev/null 2>&1; }
mode_label() { python3 - /tmp/ui.xml <<'PYM'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    if t in ('نهاري', 'ليلي', 'ورقي'):
        print(t); break
PYM
}
enter_reader() {
  navtab prayer >/dev/null 2>&1 || log "reader: تاب صلاتك مش اتفتح"
  sleep 6; clear_overlays || true; dump
  local i
  for i in 1 2 3; do
    dump
    tapx "^المصحف$" >/dev/null 2>&1 || tap "المصحف" >/dev/null 2>&1 || true
    sleep 7; dump
    if grep -qF 'كمّل من هنا' /tmp/ui.xml 2>/dev/null; then tap_after_scroll 'كمّل من هنا' >/dev/null 2>&1 || true; sleep 8; dump; fi
    if grep -qE 'صفحة [0-9٠-٩]+ من المصحف|السابق|تفسير' /tmp/ui.xml 2>/dev/null; then return 0; fi
    if ! grep -qE 'الرئيسية|حسابي' /tmp/ui.xml 2>/dev/null; then return 0; fi
    log "reader: محاولة $i — الشاشة: $(texts | head -3 | tr '\n' ' | ')"
  done
  return 1
}

adb shell settings put system font_scale 1.0 >/dev/null 2>&1
{ echo "== mushaf v7 $(date -u +%H:%M:%SZ)"; echo "sha: $(sha256sum "${RELAPK_PATH:-/dev/null}" 2>/dev/null)"; } > "$J" 2>&1

# ===== ١) ثيم التطبيق في «حسابي»: الشريحة نفسها اتحركت ولا لأ =====
restart_home; sleep 5; sheet_off || true
navtab account >/dev/null 2>&1 || log "account: مش اتفتح"
sleep 5; clear_overlays || true
i=0; while [ "$i" -lt 7 ]; do dump; grep -qF "المظهر" /tmp/ui.xml 2>/dev/null && break; adb shell input swipe 585 1800 585 1250 300 >/dev/null 2>&1; sleep 2; i=$((i+1)); done
dump
echo "--- [T0] شرايح المظهر قبل: $(seg_state)" >> "$J"
cap "T0-account-before"
tapx "^فاتح$" >/dev/null 2>&1 || tap "فاتح" >/dev/null 2>&1 || log "account: «فاتح» مش اتضغط"
sleep 4; dump
echo "--- [T1] شرايح المظهر بعد دوس «فاتح»: $(seg_state)" >> "$J"
cap "T1-account-after-light-tap"
sleep 4; dump
echo "--- [T2] بعد ٨ ثواني كمان: $(seg_state)" >> "$J"
cap "T2-account-light-settled"

# ===== ٢) المصحف: أوضاع الورق من جوه القارئ =====
if enter_reader; then
  sleep 3; dump; tooltip_off; dump
  M1=$(mode_label); echo "--- [R1] الوضع الحالي: $M1 | chrome=$(chrome_state) | $(tabbar_state)" >> "$J"
  cap "R1-mode-$M1"
  # لف على الأوضاع: دوس على شيب الوضع الحالي
  for step in 2 3 4; do
    dump; CUR=$(mode_label)
    [ -z "${CUR:-}" ] && { center_tap; sleep 3; dump; CUR=$(mode_label); }
    [ -z "${CUR:-}" ] && { log "modes: مفيش شيب وضع في الشجرة"; break; }
    tapx "^$CUR$" >/dev/null 2>&1 || tap "$CUR" >/dev/null 2>&1 || { log "modes: «$CUR» مش اتضغط"; break; }
    sleep 6; dump; tooltip_off; dump
    NEW=$(mode_label); echo "--- [R$step] بعد دوس «$CUR»: $NEW | chrome=$(chrome_state)" >> "$J"
    cap "R$step-mode-$NEW"
  done
  # ===== ٣) السحب: بصمات =====
  dump; [ "$(chrome_state)" = "ظاهر" ] && { center_tap; sleep 3; dump; }
  adb shell input motionevent DOWN 950 1300 >/dev/null 2>&1; sleep 1; cap "S1-drag-start"
  adb shell input motionevent MOVE 700 1300 >/dev/null 2>&1; sleep 1; cap "S2-drag-mid"
  adb shell input motionevent MOVE 400 1300 >/dev/null 2>&1; sleep 1; cap "S3-drag-far"
  adb shell input motionevent UP 400 1300 >/dev/null 2>&1; sleep 3; cap "S4-after-release"
  echo "--- [S] بصمات السحب: $(md5sum "$OUT/S1-drag-start.png" "$OUT/S2-drag-mid.png" "$OUT/S3-drag-far.png" 2>/dev/null | awk '{print substr($1,1,8)}' | tr '\n' ' ')" >> "$J"
else
  log "mushaf: القارئ مافتحش"
fi
log "mushaf v7 done: $(date -u +%H:%M:%SZ)"
