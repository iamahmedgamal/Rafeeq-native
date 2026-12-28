#!/usr/bin/env bash
# ورق القارئ (main، ٢٥ ديسمبر ٢٠٢٦): «القارئ مش بيتبع ثيم التطبيق» مش عيب — القارئ عنده ورق خاص
# بيه (day / sepia / night، المفتاح rafeeq_mushaf_mode في MushafSettings، والافتراضي night).
# اللي محتاجين نثبته بالصورة: ورق النهار بيبان صح ومالي الشاشة، وعلى **صفحة كاملة** — صفحة ٢ حبرها
# بيخلص عند ٤٧٪ من الصفحة (شوف mushaf-margins.sh) فمش مقياس للحكم ده.
#
# الطريقة زي mushaf-margins.sh: الصفحة والورق بيتكتبوا في تفضيلات التطبيق اللي هو نفسه بيقراها،
# والهوية (theme/lang) بتتكتب معاهم في نفس الملف عشان ما تتمسحش. القارئ بيرسم على canvas فالصورة
# هي الدليل، ومستطيل الصفحة من الشجرة (content-desc «صفحة N من المصحف») بيقول نسبة الأرضية اللي
# الورق ماليها — العرض والارتفاع الاتنين، مش الطول بس.
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app
DP=${WP_WIDTH_DP:-390}
PX=$((DP * 3)); H=2532
mkdir -p "$OUT"
log() { echo "[mushaf-paper] $*"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
shot() { adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; }
tap() { local xy; xy=$(python3 scripts/tap-label.py /tmp/ui.xml "$@" 2>/dev/null || true); [ -n "${xy:-}" ] || return 1; set -- $xy; adb shell input tap "$1" "$2"; }
page() { grep -o "صفحة [0-9]* من المصحف" /tmp/ui.xml | head -1; }
tap_frac() { local x y; x=$(awk -v f="$1" -v w="$PX" 'BEGIN{printf "%d", w*f}'); y=$(awk -v f="$2" -v h="$H" 'BEGIN{printf "%d", h*f}'); adb shell input tap "$x" "$y"; }
clear_overlays() { local i; for i in 1 2 3; do dump; if tap "GOT IT" || tap "فهمت" || tap "إغلاق"; then sleep 2; else return 1; fi; done; }
# ملء الشاشة بيخفي مستطيل الصفحة من الشجرة، فلازم يتقفل الأول (نفس exit_full_screen في الهارنس).
leave_full_screen() {
  local i=0
  while [ "$i" -lt 3 ]; do
    dump
    [ -n "$(page)" ] && return 0
    tap "GOT IT" || tap "Got it" || true; sleep 1
    # (main، ٢٥ ديسمبر) السحب من فوق لتحت بيفتح شريط الإشعارات ويصوّره بدل القارئ — رن 51785183374
    # فريم 222 طلع شيد النظام. القارئ بيقلّب الكروم بضغطة على نص الصفحة (onTap ← chromeVisible)،
    # وده نفس اللي بيعمله exit_full_screen في الهارنس.
    adb shell input tap $((PX / 2)) $((H * 46 / 100)) >/dev/null 2>&1
    sleep 3
    dump
    if [ -z "$(page)" ]; then
      # (main، ٢٥ ديسمبر) لو الضغطة ما قلبتش الكروم، BACK وبعدها نرجع للقارئ لو خرج منه.
      adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 3
    fi
    i=$((i + 1))
  done
  dump
  [ -n "$(page)" ]
}
page_rect() {
  python3 - /tmp/ui.xml "$PX" "$H" <<'PY'
import sys, re, xml.etree.ElementTree as ET
w_screen, h_screen = int(sys.argv[2]), int(sys.argv[3])
try: t = ET.parse(sys.argv[1])
except Exception: print("page_rect: unreadable"); raise SystemExit
for n in t.iter('node'):
    d = (n.get('content-desc') or '')
    if d.startswith('صفحة ') and 'من المصحف' in d:
        b = n.get('bounds') or ''
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', b)
        if m:
            x1,y1,x2,y2 = map(int, m.groups())
            print(f"{d} | bounds={b} | w={x2-x1} h={y2-y1} | wfrac={(x2-x1)/w_screen:.4f} hfrac={(y2-y1)/h_screen:.4f}")
            raise SystemExit
print("page_rect: no page node in the tree")
PY
}
# open_reader <page> <mode> <theme>
open_reader() {
  local pg=$1 mode=$2 theme=$3
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  # (main، ٢٥ ديسمبر) القارئ بيفضّل سجل «كمّل وردك» (rfq_wird_last_read) على rafeeq_last_mushaf_page:
  # MushafReader.kt:66 `settings.resumePage().takeIf { it != 0 } ?: settings.lastPageFallback()`.
  # رن 51790743529: الفريم 222 اسمه page3 وطلع **صفحة ١٥١** (الأعراف) لأن السجل كان مكتوب من قراءة
  # سابقة. بنكتب السجلين مع بعض فالواحد يغلب التاني على نفس الصفحة.
  local now_ms; now_ms=$(($(date +%s) * 1000))
  printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="rfq_perms_done">1</string><string name="theme">'"$theme"'</string><string name="rfq_lang">ar</string><string name="rafeeq_last_mushaf_page">'"$pg"'</string><string name="rafeeq_mushaf_mode">'"$mode"'</string><string name="rfq_wird_last_read">{"page":'"$pg"',"surahNum":0,"surahName":"","at":'"$now_ms"'}</string></map>' > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" mkdir -p shared_prefs
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 9
  clear_overlays || true
  tap_frac 0.30 0.905; sleep 3
  clear_overlays || true
  if tap "المصحف"; then sleep 4; else log "NOT FOUND: المصحف chip"; fi
  clear_overlays || true
  if tap "كمّل من هنا"; then sleep 5; clear_overlays || true; else log "NOT FOUND: كمّل من هنا"; fi
  sleep 2
  leave_full_screen || log "page $pg: ملء الشاشة ما خرجش — الفريم هيتصوّر زي ما هو"
  local stored
  stored=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -o 'name="rafeeq_mushaf_mode">[a-z]*' | sed 's/.*>//' | head -1)
  echo "dp=$DP px=${PX}x${H} page=$pg mode_written=$mode theme_written=$theme mode_stored=${stored:-?} wm_size=$(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')" >> "$OUT/paper-proof.txt"
  log "page=$pg mode=$mode theme=$theme stored=${stored:-?} wm=$(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"
}
set_paper() { # set_paper <day|sepia|night> — يقلّب زرار الورق جوّه القارئ لحد ما يوصله
  local want=$1 lbl i
  case "$want" in day) lbl="نهاري" ;; sepia) lbl="ورقي" ;; night) lbl="ليلي" ;; esac
  for i in 1 2 3 4; do
    dump
    grep -qF "$lbl" /tmp/ui.xml && { log "paper: القارئ على «$lbl» (محاولة $i)"; return 0; }
    # (main، ٢٥ ديسمبر) زرار الورق في الشريط العلوي، والشريط بيختفي لوحده بعد ثواني — لازم نتأكد
    # إن الشريط ظاهر قبل ما نضغط، وإلا الضغطة بتروح على نص الصفحة والورق ما بيتغيّرش (رن 51796218298:
    # الفريم طلع سطوع 238 = ورق نهار، والصفحة صح ٣).
    if ! grep -qF 'نهاري' /tmp/ui.xml && ! grep -qF 'ورقي' /tmp/ui.xml && ! grep -qF 'ليلي' /tmp/ui.xml; then
      log "paper: الشريط مش ظاهر — ضغطة على نص الصفحة تظهره ($i)"
      adb shell input tap $((PX / 2)) $((H * 46 / 100)) >/dev/null 2>&1
      sleep 3; dump
    fi
    grep -qF "$lbl" /tmp/ui.xml && { log "paper: القارئ على «$lbl» (محاولة $i)"; return 0; }
    tap "نهاري" >/dev/null 2>&1 || tap "ورقي" >/dev/null 2>&1 || tap "ليلي" >/dev/null 2>&1 || {
      log "paper: زرار الورق مش في الشجرة — الفريم هيتصوّر على الورق الحالي"; return 1; }
    sleep 3
  done
  log "paper: ما وصلتش لـ«$lbl» بعد ٤ ضغطات"
  return 1
}
capture() {
  local tag=$1
  dump
  log "$tag opens at: $(page)"
  shot "$tag"
  cp /tmp/ui.xml "$OUT/$tag.xml" 2>/dev/null || true
  page_rect | tee -a "$OUT/$tag-rect.txt"
}

adb wait-for-device
adb shell wm size "${PX}x${H}" >/dev/null 2>&1
adb shell wm density 480 >/dev/null 2>&1
log "width_dp=$DP px=${PX}x${H} density=480"

# ورق النهار على صفحة كاملة (٣)، وصفحة كاملة تانية (٤) — الحكم «مالية الشاشة» على محتوى كامل.
open_reader 3 day light
capture 220-mushaf-paper-day-page3
open_reader 4 day light
capture 221-mushaf-paper-day-page4
# للمقارنة: الورق الليلي (الافتراضي) على نفس الصفحة ٣، في الوضع الغامق — ده اللي بيشوفه أحمد النهاردة.
# (main، ٢٥ ديسمبر) الفتح بمود=night من التفضيلات فتح **صفحة ١٥١** بدل ٣ مرتين ورا بعض
# (رن 51790743529 و51793846997)، حتى بعد ما كتبنا سجل «كمّل وردك» — يعني مود الليل بيفتح من مكان
# تاني مش من rafeeq_last_mushaf_page. الحل: نفتح صفحة ٣ نهاري (ده مثبت إنه بيفتح ٣) وبعدين **نقلّب
# الورق من جوّه القارئ** — زرار أعلى القارئ بيكتب مودّه الحالي وبيقلّب بالضغط (MushafReaderScreen.kt:362).
open_reader 3 day light
set_paper night
# (main، ٢٥ ديسمبر) الشريط اللي بيظهر عشان نوصل لزرار الورق بياخد مساحة من الصفحة (رن 51797613480:
# مستطيل 0.95×0.70 بدل 1.0×0.955) — بنخفيه تاني بضغطة على نص الصفحة عشان الفريم يبقى قابل للمقارنة مع ٢٢٠.
adb shell input tap $((PX / 2)) $((H * 46 / 100)) >/dev/null 2>&1; sleep 3; dump
capture 222-mushaf-paper-night-page3

log "done"
