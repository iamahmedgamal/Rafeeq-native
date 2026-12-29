#!/usr/bin/env bash
# ٢٩ ديسمبر — مرحلتين إضافيتين، كل واحدة مرحلة لوحدها (مش جوه targeted):
#   endscroll: لكل شاشة فيها سكرول — نوصل لآخرها بإثبات (الشجرة ما بتتغيّرش بعد سحبة) ونصوّر وآخر صف
#              والزر العائم في نفس الكادر.
#   press:     لكل زرار — DOWN ← لقطة، UP ← لقطة، ولازم يختلفوا. لو اتطابقوا بايت-بايت: ::error:: بالسطر.
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
OUT=${OUT:-shots}; mkdir -p "$OUT"
WP_WIDTH_DP=${WP_WIDTH_DP:-360}
EXTRA_PHASE=${EXTRA_PHASE:-endscroll}
PKG=${PKG:-eg.rafeeq.app}

adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
adb shell settings put system font_scale 1.0 >/dev/null 2>&1
adb shell cmd uimode night no >/dev/null 2>&1
{
  echo "phase=$EXTRA_PHASE width_dp=$WP_WIDTH_DP"
  echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"
  echo "font_scale: $(adb shell settings get system font_scale 2>/dev/null | tr -d '\r')"
  echo "uimode: $(adb shell cmd uimode night 2>/dev/null | tr -d '\r')"
} | tee "$OUT/extra-$EXTRA_PHASE-env.txt"

# welcome_guard وset_lang بعد علامة الـeval في widgets-proof.sh — نسخة محلية.
welcome_guard() {
  local i=0
  while [ "$i" -lt 3 ]; do
    dump
    if grep -qE 'أهلًا بيك في رفيق|Welcome to Rafeeq|ظبط الأذونات|Set up permissions' /tmp/ui.xml 2>/dev/null; then
      tap "تخطّي|Skip" >/dev/null 2>&1 || true
      sleep 3; i=$((i+1)); continue
    fi
    return 0
  done
  return 0
}
seed_prefs() {
  printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><boolean name="rfq_welcome_seen" value="true" /><string name="rfq_perms_done">1</string><string name="theme">system</string><string name="rfq_lang">ar</string><string name="rafeeq_last_mushaf_page">604</string></map>' > /tmp/rafeeq_local.xml
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 9
  clear_overlays || true
  welcome_guard
}

home_top() { local i; for i in 1 2 3 4 5; do adb shell input swipe 585 700 585 2200 250 >/dev/null 2>&1; sleep 1; done; }

open_any() { # open_any <route|-> <tile|->
  local route="$1" tile="$2"
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  if [ "$route" != "-" ]; then
    adb shell am start -n "$PKG/.MainActivity" --es rafeeq_route "$route" >/dev/null 2>&1
  else
    adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1
  fi
  sleep 7
  clear_overlays || true
  if [ "$tile" != "-" ]; then
    home_top; dump
    if ! tap_after_scroll "$tile" >/dev/null 2>&1; then log "open_any: الكارت «$tile» مش في الشجرة"; return 1; fi
    sleep 5; clear_overlays || true
  fi
  sleep 1
}

tree_sig() { md5sum /tmp/ui.xml 2>/dev/null | cut -d' ' -f1; }

tab_clip_check() { # tab_clip_check <name> — القص محسوب على نافذة السكرول نفسها، مش على شريط التابات
  # رن 52469941408: الفحص القديم قاس شريط التابات نفسه (عقدة bottom=2364) وقال CLIP على كل الشاشات.
  # دلوقتي: النافذة = أكبر عقدة scrollable="true" في الشجرة، والقص = عنصر جوّه النافذة وحدّه السفلى تحت حدها.
  local name="$1" res
  res=$(python3 - <<'PYTAB'
import re, xml.etree.ElementTree as ET
root = ET.parse('/tmp/ui.xml').getroot()
def rect(n):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    return tuple(map(int, m.groups())) if m else None
win = None
for n in root.iter('node'):
    if n.get('scrollable') != 'true':
        continue
    r = rect(n)
    if not r:
        continue
    if win is None or (r[3] - r[1]) > (win[3] - win[1]):
        win = r
if win is None:
    print('NOSCROLL')
    raise SystemExit
clipped = []
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    d = (n.get('content-desc') or '').strip()
    if not t and not d:
        continue
    r = rect(n)
    if not r:
        continue
    if r[1] < win[1] or r[1] >= win[3]:
        continue
    if r[3] > win[3]:
        clipped.append(((t or d), r[3], r))
if clipped:
    clipped.sort(key=lambda c: -c[1])
    label, bottom, r = clipped[0]
    print('CLIP %d %d %s [%d,%d][%d,%d]' % (bottom, win[3], label[:30], r[0], r[1], r[2], r[3]))
else:
    print('OK %d %d' % (win[3], win[3]))
PYTAB
)
  case "$res" in
    CLIP*)
      set -- $res
      echo "::error::endscroll $name: آخر عنصر مقطوع بالتابات (bottom=$2 tabtop=$3) — العنصر: $4 $5 $6"
      log "endscroll $name: مقطوع — bottom=$2 window_bottom=$3 · العنصر: $4 $5 $6"
      echo "$name CLIP bottom=$2 window=$3" >> "$OUT/endscroll.txt" ;;
    OK*)
      set -- $res
      log "endscroll $name: آخر عنصر جوه النافذة (window bottom=$2)" ;;
    *)
      log "endscroll $name: مفيش نافذة سكرول في الشجرة ($res) — مفيش فحص قص" ;;
  esac
}

endscroll_one() { # endscroll_one <name> <route|-> <tile|-> <marker|-> 
  local name="$1" route="$2" tile="$3" marker="$4" i sig1 sig2
  open_any "$route" "$tile" || { log "endscroll $name: الشاشة مافتحتش"; return 1; }
  dump
  if [ -n "$marker" ] && [ "$marker" != "-" ] && ! grep -qF -- "$marker" /tmp/ui.xml; then
    texts > "$OUT/$name-SKIP-text.txt" 2>&1
    log "endscroll $name: العلامة «$marker» مش في الشجرة — مفيش لقطة · $(texts | tr '\n' '|' | cut -c1-160)"
    return 1
  fi
  # سحب ثابت عميق: ١٠ سحبات × ٨٠٠px. «الشجرة ما اتغيّرتش» مش دليل إننا في الآخر — رن 52466159539
  # وقف عند كارت المدارس الرابع والتالت لسه تحت (٥ كروت، ٤ زراير في الشجرة). السحب الزيادة مش بيأذي.
  for i in 1 2 3 4 5 6 7 8 9 10; do
    adb shell input swipe 585 1700 585 900 220 >/dev/null 2>&1
    sleep 0.7
  done
  sleep 1; dump
  sig1=$(tree_sig)
  # سحبتين زيادة: لو الشجرة لسه بتتغيّر، دي قايمة مالهاش آخر (دليل المدارس ١٢٨٧ مدرسة) — مش عيب.
  adb shell input swipe 585 1700 585 900 220 >/dev/null 2>&1; sleep 1
  adb shell input swipe 585 1700 585 900 220 >/dev/null 2>&1; sleep 1
  dump
  sig2=$(tree_sig)
  shot "$name"; keep "$name"; texts > "$OUT/$name-text.txt" 2>&1
  if [ "$sig1" != "$sig2" ]; then
    log "endscroll $name: long list, no end within 10 swipes"
    echo "endscroll $name: long list, no end within 10 swipes"
    echo "$name long-list" >> "$OUT/endscroll.txt"
    log "endscroll $name: اتصوّرت — قايمة طويلة، مفيش فحص قص"
    return 0
  fi
  echo "$name ok at-end" >> "$OUT/endscroll.txt"
  tab_clip_check "$name"
  # الزر العائم بيختفي مع السكرول لتحت — لو مش على الشاشة بنقول كده، مش بنحسبها نجاح ولا فشل.
  if grep -q 'content-desc="[^"]*اسأل رفيق' /tmp/ui.xml 2>/dev/null; then
    fabcheck "$name" >/dev/null 2>&1 || true
    log "endscroll $name: fab=visible (fabcheck)"
  else
    log "endscroll $name: fab=hidden"
  fi
  log "endscroll $name: اتصوّرت"
}


# ---------- subs: التبويبات الفرعية (دفعة ١: صلاتك + المواصلات) ----------
sub_texts_fresh() { python3 - "$1" "$2" <<'PYSUB'
import sys
def load(p):
    out=[]
    for l in open(p,encoding='utf-8',errors='ignore'):
        for x in l.split('|'):
            x=x.strip()
            if x: out.append(x)
    return out
scr=load(sys.argv[1])
par=set(load(sys.argv[2]))
new=[x for x in scr if x not in par and len(x)>=8]
print('%d|%s' % (len(new), new[0] if new else ''))
PYSUB
}
tap_sel() { # tap_sel <name> <sel> — يضغط عنصر بالـselector، 1 لو مش موجود
  local name="$1" sel="$2" pick
  dump
  pick=$(find_xy "$name" "$sel" 2>/dev/null | sed -n 's/^PICK //p')
  [ -n "$pick" ] || return 1
  set -- $pick
  adb shell input tap "$1" "$2"
  return 0
}
sub_one() { # sub_one <id> <route> <parent-sel|-> <label>
  local id="$1" route="$2" parent_sel="$3" label="$4"
  local name="sub-$id" parent="$OUT/sub-$id-parent.txt" res fresh marker h
  open_any "$route" -; sleep 6; clear_overlays || true
  if [ -n "$parent_sel" ] && [ "$parent_sel" != "-" ]; then
    tap_sel "$name-p" "text:$parent_sel" || { echo "$id|SKIP|عنصر الأب «$parent_sel» مش في الشجرة|" >> "$OUT/subs.txt"; return 0; }
    sleep 4; clear_overlays || true
  fi
  dump; texts > "$parent"
  if ! tap_sel "$name" "text:$label"; then
    echo "$id|SKIP|«$label» مش في الشجرة|" >> "$OUT/subs.txt"; return 0
  fi
  sleep 4; clear_overlays || true
  dump; texts > "$OUT/$name-text.txt"
  res=$(sub_texts_fresh "$OUT/$name-text.txt" "$parent"); fresh=${res%%|*}; marker=${res#*|}
  if [ "${fresh:-0}" -lt 3 ]; then
    echo "$id|NO-IDENTITY|«$label» — نصوص جديدة=${fresh:-0} (<3)|" >> "$OUT/subs.txt"
    log "sub $id NO-IDENTITY: fresh=${fresh:-0}"
    return 0
  fi
  shot_fast "$name"
  h=$(md5sum "$OUT/$name.png" 2>/dev/null | cut -d' ' -f1)
  if [ -z "$h" ] || [ ! -s "$OUT/$name.png" ]; then echo "$id|NO-FRAME|اللقطة فاضية|" >> "$OUT/subs.txt"; return 0; fi
  if grep -q -- "|$h" "$OUT/subs.txt" 2>/dev/null; then
    echo "$id|DUPLICATE|نفس فريم شاشة تانية ($h)|" >> "$OUT/subs.txt"; return 0
  fi
  echo "$id|ok|marker «$marker» · fresh=$fresh · $h|" >> "$OUT/subs.txt"
  log "sub $id OK marker=«$marker» fresh=$fresh"
}

phase_subs() {
  seed_prefs
  : > "$OUT/subs.txt"
  local spec id route psel label
  spec="worship-quran|worship|-|المصحف
worship-adhkar|worship|-|الأذكار
worship-listen|worship|-|الاستماع
worship-tasbih|worship|-|المسبحة
worship-qibla|worship|-|افتح البوصلة واعرف اتجاه الكعبة من مكانك
transit-metro|transit|-|المترو
transit-trains|transit|-|القطارات
transit-intercity|transit|-|سوبر جيت
transit-buses|transit|-|النقل العام
transit-stands|transit|-|مواقف وميكروباص
transit-brt|transit|-|الترددي BRT
transit-lrt|transit|-|قطار العاصمة
transit-monorail|transit|-|المونوريل"
  while IFS='|' read -r id route psel label; do
    [ -n "${id:-}" ] || continue
    # </dev/null مهم: adb shell بيسحب من stdin، وكان بيقفل الـhere-string بعد أول سطح (رن 52499921778:
    # سطر واحد بس في الجدول والباقي MISSING SHOT).
    sub_one "$id" "$route" "$psel" "$label" < /dev/null
  done <<< "$spec"
}

shot_fast() { # shot_fast <name> — screencap من غير dump (الضغط ماسك مدة محدودة)
  adb exec-out screencap -p > "$OUT/$1.png" 2>/dev/null
  if [ -s "$OUT/$1.png" ]; then log "shot_fast $1 OK $(stat -c %s "$OUT/$1.png")"; else log "shot_fast $1 FAILED"; fi
}

find_xy() { # find_xy <name> <selector>  — selector: text:<نص> أو desc:<content-desc>
  # النص: لو فيه أكتر من عنصر بنفس النص، بناخد أول واحد في **النص التحتاني من الشاشة** (منطقة الكيبورد)،
  # وبنسجّل كل المرشحين والإحداثي اللي اتضرب في اللوج — مش بنضرب على أول حاجة بالصدفة.
  local name="$1" sel="$2"
  python3 - "$name" "$sel" "$OUT" <<'PYDESC'
import re, sys, xml.etree.ElementTree as ET
name, sel, out = sys.argv[1], sys.argv[2], sys.argv[3]
kind, _, val = sel.partition(':')
root = ET.parse('/tmp/ui.xml').getroot()
def norm(s):  # الشجرة بتحط نقطة/فاصلة في آخر الجملة والسبيك مش — بنطابق من غيرها
    return s.strip().rstrip(' .،,؛:').strip()
cands = []
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    d = (n.get('content-desc') or '').strip()
    if kind == 'text':
        ok = (t == val) or (norm(t) == norm(val))
    elif kind == 'desc':
        ok = bool(d) and bool(re.search(val, d))
    else:
        ok = False
    if not ok:
        continue
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    if not m:
        continue
    x1, y1, x2, y2 = map(int, m.groups())
    cands.append(((x1 + x2) // 2, (y1 + y2) // 2, y2))
with open('%s/press-%s-candidates.txt' % (out, name), 'w', encoding='utf-8') as f:
    f.write('selector=%s\n' % sel)
    for c in cands:
        f.write('candidate %d,%d (bottom %d)\n' % c)
if not cands:
    print('NONE')
    sys.exit(0)
# «خريطة المترو» موجودة مرتين على شاشة المواصلات (كارت المعاينة + الخريطة الكاملة):
# بناخد **التانية** (آخر واحدة في ترتيب الشجرة)، وكل المرشحين بيتسجلوا في ملف جانب اللوج.
pick = cands[-1]
print('PICK %d %d' % (pick[0], pick[1]))
PYDESC
}

press_one() { # press_one <name> <selector> [change|same]
  local name="$1" sel="$2" want="${3:-change}" res xy x y d u tries=0
  # العنصر ممكن يكون تحت الطيّة («خريطة المترو» بعد «باقات المترو» و«مسار الخطوط»): بنمرّر لحد ٦ مرات
  # قبل ما نحكم SKIP — رن 52468829013 طلع SKIP لأنه دوّر من غير ما يمرّر.
  while :; do
    dump
    res=$(find_xy "$name" "$sel" || true)
    [ "${res:-NONE}" != "NONE" ] && [ -n "${res:-}" ] && break
    [ "$tries" -ge 6 ] && break
    adb shell input swipe 585 1700 585 900 250 >/dev/null 2>&1
    sleep 1.2
    tries=$((tries+1))
  done
  [ "$tries" -gt 0 ] && log "press $name: احتاج $tries سحبة لحد ما «$sel» بان"
  if [ "${res:-NONE}" = "NONE" ] || [ -z "${res:-}" ]; then
    log "press $name: SKIP — العنصر «$sel» مش في الشجرة · الشاشة: $(texts | tr '\n' '|' | cut -c1-160)"
    echo "$name SKIP $sel" >> "$OUT/press.txt"
    return 0
  fi
  set -- $res
  shift
  x="$1"; y="$2"
  log "press $name: ضربت على ($x,$y) · selector=$sel · المرشحين: $(head -3 "$OUT/press-$name-candidates.txt" 2>/dev/null | tr '\n' ' ')"
  adb shell input swipe "$x" "$y" "$x" "$y" 2000 >/dev/null 2>&1 &
  sleep 0.7
  shot_fast "press-$name-down"
  wait
  sleep 0.8
  shot_fast "press-$name-up"
  d=$(md5sum "$OUT/press-$name-down.png" 2>/dev/null | cut -d' ' -f1)
  u=$(md5sum "$OUT/press-$name-up.png" 2>/dev/null | cut -d' ' -f1)
  if [ -z "$d" ] || [ -z "$u" ]; then
    echo "::error::press $name: لقطة ناقصة (down=[$d] up=[$u]) — «$sel»"
    return 1
  fi
  if [ "$want" = "same" ]; then
    # «مفيش تغيير» هنا هو الصح: العنصر بيمتص الضغطة عن قصد (clickable(enabled=false)).
    if [ "$d" = "$u" ]; then
      log "press $name: SAME-AS-EXPECTED ($d) — مفيش تغيير، وده المتوقع لـ«$sel»"
      echo "$name SAME-AS-EXPECTED $sel" >> "$OUT/press.txt"
    else
      echo "::error::press $name: اتوقعنا مفيش تغيير على «$sel» لكن الصورتين اختلفوا (down=$d up=$u)"
      echo "$name CHANGED-UNEXPECTEDLY $sel" >> "$OUT/press.txt"
    fi
    return 0
  fi
  if [ "$d" = "$u" ]; then
    echo "::error::press $name: الصورتين متطابقتين بايت-بايت ($d) — الضغط على «$sel» ما عملش أى تغيير بصري"
    log "press $name: IDENTICAL ($d)"
    echo "$name IDENTICAL $sel" >> "$OUT/press.txt"
  else
    log "press $name: مختلفين down=$d up=$u"
    echo "$name DIFF $sel" >> "$OUT/press.txt"
  fi
}

phase_endscroll() {
  seed_prefs
  endscroll_one endscroll-home    -       -              'الخزنة'
  endscroll_one endscroll-worship worship -              'المسبحة'
  endscroll_one endscroll-bills   -       'فاتورتك بكام؟' 'احسبها قبل ما تدفع'
  endscroll_one endscroll-schools -       'مدارس ولادك'   'أقسام المدارس'
  endscroll_one endscroll-abroad  -       'سفر وفلوس'     'أسعار العملات'
  endscroll_one endscroll-transit transit -              'من الباب للباب'
}

phase_press() {
  if [ ! -f scripts/press-buttons.txt ]; then
    echo "::error::press: scripts/press-buttons.txt مش موجود — مفيش ضغطات ومفيش دليل"
    return 1
  fi
  seed_prefs
  # الزرار الوحيد (خريطة المترو) جوه تاب المواصلات — رن 52466223756 قعد على الرئيسية فطلع SKIP.
  open_any transit - || { echo "::error::press: تاب المواصلات مافتحش"; return 1; }
  dump
  log "press: على المواصلات — عدد عناصر «خريطة المترو» في الشجرة: $(grep -o 'خريطة المترو' /tmp/ui.xml 2>/dev/null | wc -l)"
  local n=0
  while IFS='|' read -r pname psel pexp; do
    case "${pname:-}" in ''|\#*) continue ;; esac
    psel=$(printf '%s' "${psel:-}" | sed 's/[[:space:]]*$//')
    pexp=$(printf '%s' "${pexp:-change}" | tr -d '[:space:]')
    [ -n "$pexp" ] || pexp=change
    press_one "$pname" "$psel" "$pexp"
    n=$((n+1))
  done < scripts/press-buttons.txt
  log "press: خلص — $n زرار"
}

# ---------- transitfilter: شاشة المواصلات — خانة البحث وسطر الفلترة في كادر واحد (طلب الوالد، ٢٩ ديسمبر) ----------
# الحكم على الشاشة بيتاخد من الكادر نفسه: لازم العنصرين يبانوا مع بعض في صورة واحدة. أي عنصر مش موجود
# بيتقال بالسطر اللي اتلوّر عليه وبالنص اللي الشجرة فيه فعلًا — مش «مش لاقيه».
TF_CHIPS='المترو|القطارات|سوبر جيت|النقل العام|مواقف وميكروباص|الترددي BRT|قطار العاصمة|المونوريل'
tf_theme_proof() { # tf_theme_proof <dark|light> — الوضع بيتطبّق بـuimode مش بـpref
  # ليه: التطبيق بيخزّن القيم في PrefsStore المختوم (SealedKeyValueStore)، فـ`theme=dark` مكتوب نص عادي
  # في shared_prefs مش بيتقرا — الشاشة فضلت فاتحة في ٦١ و٦٣ (mean=237.8 للاتنين، darkPct=0).
  # المسار اللي بيفتح الغامق فعلًا هو `cmd uimode night yes` مع theme=system — وده اللي screens-sweep.sh
  # بيستخدمه (سطور ١٧٥-١٧٦) وطلع منه فريمات غامقة حقيقية.
  local want="$1" uimode stored
  if [ "$want" = dark ]; then adb shell cmd uimode night yes >/dev/null 2>&1
  else adb shell cmd uimode night no >/dev/null 2>&1; fi
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 8
  clear_overlays || true
  uimode=$(adb shell cmd uimode night 2>/dev/null | tr -d '\r')
  stored=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -o 'name="theme">[a-z]*' | sed 's/.*>//' | head -1)
  echo "want=$want uimode=$uimode theme_pref=${stored:-}" >> "$OUT/theme-proof.txt"
  log "theme-proof: want=$want uimode=$uimode theme_pref=${stored:-}"
}

tf_lum() { # tf_lum <file> — متوسط سطوع RGB 0..1، الحكم منه مش من الهاش (الساعة بتغيّر البايتات)
  # -alpha off مهم: من غيره القياس بيحسب قناة الشفافية (١.٠) فالفريم الغامق طلع 0.58 بدل 0.15.
  convert "$1" -alpha off -colorspace Gray -format "%[fx:mean]" info: 2>/dev/null || echo "nan"
}

tf_theme_gate() { # بعد الفريمين: الغامق لازم يبقى أغمق بفرق واضح، وإلا الرن أحمر
  local d l
  d=$(tf_lum "$OUT/61-transit-dark.png"); l=$(tf_lum "$OUT/63-transit-light.png")
  echo "mean 61-transit-dark=$d 63-transit-light=$l" >> "$OUT/tf.txt"
  log "tf-lum: dark=$d light=$l"
  if ! awk -v d="$d" -v l="$l" 'BEGIN{ exit !(d+0 < 0.30 && d+0 < l-0.15) }'; then
    echo "::error::الوضع الغامق مش متطبّق: متوسط سطوع 61-transit-dark=$d مقابل 63-transit-light=$l — الفريم مش دليل على الوضع الغامق" >&2
    return 1
  fi
  return 0
}

tf_screen() { # tf_screen <tag> <theme>
  local tag="$1" theme="$2" chips="" c n=0
  set_lang system ar
  tf_theme_proof "$theme"
  restart_home
  navtab transit >/dev/null 2>&1 || log "$tag: تاب مواصلات مش اتفتح"
  sleep 6; clear_overlays || true
  home_top
  dump; texts > "$OUT/$tag-tree.txt"
  : > "$OUT/$tag-elements.txt"
  # ١) خانة البحث: EditText، أو نص إرشادي معروف للخانة.
  if grep -q 'EditText' /tmp/ui.xml; then
    n=$(grep -c 'EditText' /tmp/ui.xml)
    echo "SEARCH: موجودة — $n عنصر EditText" >> "$OUT/$tag-elements.txt"
  else
    echo "SEARCH: مش موجودة — دوّرت على class=\"android.widget.EditText\" في $OUT/$tag-tree.txt، مفيش ولا واحد" >> "$OUT/$tag-elements.txt"
    for c in 'اسم المدينة' 'اسم المحطة' 'من مكان لمكان' 'دوّر على'; do
      grep -qF "$c" /tmp/ui.xml && echo "SEARCH-HINT: «$c» موجود كنص عادي مش خانة" >> "$OUT/$tag-elements.txt"
    done
  fi
  # ٢) سطر الفلترة: شرائح وسائل المواصلات، وكل واحدة بإحداثياتها.
  local IFS='|'
  for c in $TF_CHIPS; do
    if grep -qF "text=\"$c\"" /tmp/ui.xml; then chips="$chips «$c»"; fi
  done
  unset IFS
  if [ -n "$chips" ]; then
    echo "FILTER: موجود — الشرائح:$chips" >> "$OUT/$tag-elements.txt"
  else
    echo "FILTER: مش موجود — دوّرت على «المترو» و«القطارات» و«سوبر جيت» … (٨ شرائح) في $OUT/$tag-tree.txt" >> "$OUT/$tag-elements.txt"
  fi
  shot "$tag"
  log "$tag: $(tr '\n' ' · ' < "$OUT/$tag-elements.txt" | cut -c1-260)"
}

tf_filter() { # الفلترة بالإيد: الضغط على شريحة، والنص قبل/بعد، والكادر بعد الضغط
  local before="$OUT/tf-filter-before.txt" after="$OUT/tf-filter-after.txt" pick res fresh marker
  dump; texts > "$before"
  pick=$(find_xy tf-filter 'text:القطارات' | sed -n 's/^PICK //p')
  if [ -z "${pick:-}" ]; then
    echo "SKIP|القطارات|«القطارات» مش في الشجرة — مفيش ضغط" >> "$OUT/tf.txt"
    log "tf-filter: SKIP — «القطارات» مش في الشجرة · الشاشة: $(head -c 200 "$before" | tr '\n' ' ')"
    return 0
  fi
  set -- $pick
  local x="$1" y="$2"
  adb shell input tap "$x" "$y"
  sleep 5; clear_overlays || true
  dump; texts > "$after"
  res=$(sub_texts_fresh "$after" "$before"); fresh=${res%%|*}; marker=${res#*|}
  if [ "${fresh:-0}" -lt 1 ]; then
    echo "NO-CHANGE|القطارات|ضغطت على $x,$y والشاشة ما اتغيّرتش (fresh=0)" >> "$OUT/tf.txt"
    log "tf-filter: ضغطت «القطارات» على $x,$y — الشاشة ما اتغيّرتش"
  else
    echo "CHANGED|القطارات|ضغطت على $x,$y · نصوص جديدة=$fresh · أولها «$marker»" >> "$OUT/tf.txt"
    log "tf-filter: ضغطت «القطارات» على $x,$y — نصوص جديدة=$fresh أولها «$marker»"
  fi
  shot_fast tf-filter-after
  log "tf-filter: الكادر بعد الضغط محفوظ في $OUT/tf-filter-after.png"
}

tf_metro() { # فريم المترو نفسه: المترو هو التبويب الافتراضي، فالضغط عليه من غير ما نغيّر حاجة مش دليل
  # (قرار الوالد، ٢٩ ديسمبر: الخيار (ب) — نفتح تاب تاني الأول وبعدين نرجع للمترو).
  local pick
  # بعد ضغط «القطارات» الشريط بيتحرّك، فـ«المترو» خرج من الشجرة (رن 52510482544: SKIP).
  # بنرجّع الشاشة لأعلى الأول، وبنقبل «مترو» من غير «ال» كمان.
  # بعد ضغط «القطارات» الشاشة بتتغيّر لوحة القطارات ومابيفضلش غير «رجوع» — الشجرة اللي شوفتها في
  # رن 52518704617: «رجوع | القطارات | من الباب للباب | …» مفيش فيها شرائح. بنرجع بـtap (اللي بيتعامل
  # مع اختلاف التشكيل) وبـKEYCODE_BACK كخطة تانية، وبنقول في اللوج أنهي واحدة رجّعت الشرائح.
  dump; texts > "$OUT/tf-metro-before.txt"
  if ! grep -qF 'المترو' /tmp/ui.xml; then
    log "tf-metro: سطر الشرائح مش في الشجرة — بنرجع"
    tap 'رجوع' >/dev/null 2>&1 || true
    sleep 4; clear_overlays || true; dump; texts > "$OUT/tf-metro-after-back.txt"
    if ! grep -qF 'المترو' /tmp/ui.xml; then
      log "tf-metro: «رجوع» ما رجّعتش الشرائح — KEYCODE_BACK"
      adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1 || true
      sleep 4; clear_overlays || true; dump; texts > "$OUT/tf-metro-after-back2.txt"
    fi
  fi
  home_top; sleep 2
  dump; texts > "$OUT/tf-metro-before.txt"
  pick=$(find_xy tf-metro 'text:المترو' | sed -n 's/^PICK //p')
  if [ -z "${pick:-}" ]; then sleep 2; dump; pick=$(find_xy tf-metro 'text:مترو' | sed -n 's/^PICK //p'); fi
  if [ -z "${pick:-}" ]; then
    log "tf-metro: الشجرة اللي شوفتها: $(head -c 300 "$OUT/tf-metro-before.txt" | tr '\n' ' ')"
    echo "SKIP|المترو|«المترو» مش في الشجرة" >> "$OUT/tf.txt"
    log "tf-metro: SKIP — «المترو» مش في الشجرة"
    return 0
  fi
  set -- $pick
  adb shell input tap "$1" "$2"
  sleep 5; clear_overlays || true
  dump; texts > "$OUT/tf-metro-tree.txt"
  if grep -qF 'باقات المترو' /tmp/ui.xml; then
    shot 65-transit-metro
    echo "OK|المترو|رجعت من «القطارات» للمترو وظهر «باقات المترو» — الفريم 65-transit-metro" >> "$OUT/tf.txt"
    log "tf-metro: ok — «باقات المترو» ظاهر"
  else
    echo "NO-IDENTITY|المترو|ضغطت على $1,$2 و«باقات المترو» مش في الشجرة" >> "$OUT/tf.txt"
    log "tf-metro: مفيش هوية — الشاشة: $(head -c 200 "$OUT/tf-metro-tree.txt" | tr '\n' ' ')"
  fi
}

phase_transitfilter() {
  seed_prefs
  : > "$OUT/tf.txt"
  tf_screen 61-transit-dark dark
  tf_filter
  tf_metro
  tf_screen 63-transit-light light
  # الفريم المطابق مش دليل (قرار الوالد، ٢٩ ديسمبر): البوابة على السطوع مش على الهاش، لأن الساعة
  # بتغيّر البايتات فالهاش بيختلف حتى لو الشاشتين فاتحتين. لو الغامق مش أغمق بفرق واضح الرن يبقى أحمر.
  if [ -s "$OUT/61-transit-dark.png" ] && [ -s "$OUT/63-transit-light.png" ]; then
    tf_theme_gate || exit 1
  fi
  log "transitfilter done"
}

# ---------- mushafhighlight: آية متظللة أثناء التلاوة، ٣ ثيمات (طلب الوالد، ٢٩ ديسمبر) ----------
# من الكود (MushafReaderScreen.kt:250-252): «selected ayah(s) are marked in the list (◆) — the screen draws
# no highlight overlay on the page itself yet» و«sound starts only from the actions row («استمع من هنا»)».
# فالفريم مش دليل إلا لو: الصوت شغال فعلًا (media_session state=3) **و** الصفحة اتغيّرت بعد التحديد.
mh_set_theme() { # mh_set_theme <light|dark|amoled>
  local t="$1"
  if [ "$t" = light ]; then adb shell cmd uimode night no >/dev/null 2>&1
  else adb shell cmd uimode night yes >/dev/null 2>&1; fi
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 8
  clear_overlays || true
  echo "theme=$t uimode=$(adb shell cmd uimode night 2>/dev/null | tr -d '\r')" >> "$OUT/mh-proof.txt"
}
mh_playing() { adb shell dumpsys media_session 2>/dev/null | grep -cE 'state=PlaybackState \{state=3'; }
mh_open() {
  # تنبيه «Viewing full screen / GOT IT» بيبلع الشجرة والقارئ بيدخل ملء الشاشة (رن mushaf).
  adb shell settings put secure immersive_mode_confirmations confirmed >/dev/null 2>&1 || echo "FAILED: immersive_mode_confirmations rc=$?" >> "$OUT/mh-proof.txt"
  # navtab مفاتيحه: home · paper · transit · prayer · account — **مفيش worship**. النداء بـworship
  # كان بيسيب ar/en فاضيين و`set -u` بيقتل الشِل عند أول استخدام (الترايس وقف بالحرف عند
  # `+ navtab worship` في رن 52538752323، والخطوة عاشت دقيقتين بس). التاب اسمه prayer.
  navtab prayer >/dev/null 2>&1 || echo "FAILED: navtab prayer rc=$?" >> "$OUT/mh-proof.txt"
  sleep 4; clear_overlays || true
  # رن 52541940795: الضغط على تاب «المصحف» جوه «صلاتك» مش بيفتح القارئ — بيفضل على الكارت
  # (٣ فريمات لتاب «صلاتك» نفسه، و«استمع من هنا» مكانش في الشجرة أصلًا). القارئ بيفتح بـ«كمّل من هنا»
  # (widgets-proof.sh:920-940)، والهوية من نص «صفحة N من المصحف».
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 9
  navtab prayer >/dev/null 2>&1 || echo "FAILED: navtab prayer rc=$?" >> "$OUT/mh-proof.txt"
  sleep 4; clear_overlays || true
  tap 'المصحف' >/dev/null 2>&1 || echo "FAILED: tap المصحف rc=$?" >> "$OUT/mh-proof.txt"
  sleep 4; clear_overlays || true
  tap 'كمّل من هنا' >/dev/null 2>&1 || echo "FAILED: tap كمّل من هنا rc=$?" >> "$OUT/mh-proof.txt"
  sleep 8; clear_overlays || true
  dump || true
  if ! grep -q 'صفحة [0-9]* من المصحف' /tmp/ui.xml; then
    log "mh: القارئ مفتحش من أول مرة — محاولة تانية"
    tap 'صلاتك' >/dev/null 2>&1 || true; sleep 3; clear_overlays || true
    tap 'المصحف' >/dev/null 2>&1 || true; sleep 4; clear_overlays || true
    tap 'كمّل من هنا' >/dev/null 2>&1 || true; sleep 8; clear_overlays || true
    dump || true
  fi
  if grep -q 'صفحة [0-9]* من المصحف' /tmp/ui.xml; then
    echo "reader: $(grep -o 'صفحة [0-9]* من المصحف' /tmp/ui.xml | head -1)" >> "$OUT/mh-proof.txt"
    log "mh: $(grep -o 'صفحة [0-9]* من المصحف' /tmp/ui.xml | head -1)"
  else
    echo "FAILED: القارئ مفتحش — الشجرة: $(texts 2>/dev/null | head -c 200 | tr '\n' ' ')" >> "$OUT/mh-proof.txt"
    log "mh: القارئ مفتحش"
  fi
}
mh_diff() { convert "$1" "$2" -compose difference -composite -colorspace Gray -alpha off -format "%[fx:mean]" info: 2>/dev/null || echo nan; }
mh_set_amoled() { # الأموليد بيتظبط من الشاشة: حسابي ← المظهر ← أسود (HomeProfileChrome.kt:352-359)
  # قرار الوالد (٢٩ ديسمبر): الطريق الحقيقي هو شاشة التطبيق، مش uimode — والأموليد مش غامق.
  # رن 52545728082: التطبيق كان لسه جوّه القارئ (مفيش شريط تحتاني) فـ«حسابي» مش موجود والثيم فضل غامق.
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 9
  clear_overlays || true
  navtab account >/dev/null 2>&1 || log "mh amoled: تاب حسابي مش اتفتح"
  sleep 4; clear_overlays || true
  dump || true
  tapscroll 'المظهر' 'Appearance' >/dev/null 2>&1 || log "mh amoled: «المظهر» مش في الشجرة"
  sleep 3; clear_overlays || true
  dump || true
  if tap 'أسود' 'Black' >/dev/null 2>&1; then log "mh amoled: دوسنا «أسود»"
  else log "mh amoled: «أسود» مش في الشجرة · الشجرة: $(texts 2>/dev/null | head -c 200 | tr '\n' ' ')"; fi
  sleep 3; clear_overlays || true
  dump || true; texts > "$OUT/mh-amoled-picker.txt" || true
  if grep -qE 'text="أسود"[^>]*selected="true"|selected="true"[^>]*text="أسود"' /tmp/ui.xml; then
    echo "amoled picker: «أسود» مختار (من الشجرة)" >> "$OUT/mh-proof.txt"; log "mh amoled: «أسود» مختار من الشجرة"
  elif grep -qF 'أسود' /tmp/ui.xml; then
    echo "amoled picker: «أسود» ظاهر — الاختيار مش مؤكد من الشجرة" >> "$OUT/mh-proof.txt"
  else
    echo "amoled picker: «أسود» مش في الشجرة" >> "$OUT/mh-proof.txt"
  fi
}

mh_select_and_play() { # mh_select_and_play <tag> [<seconds-before-second-frame>]
  local tag=$1 second=${2:-} sel=0 pt d l play i
  for pt in "585 1240" "585 1000"; do
    set -- $pt
    adb shell input swipe "$1" "$2" "$1" "$2" 800 >/dev/null 2>&1 || true
    sleep 3; clear_overlays || true
    dump || true
    if grep -q 'استمع من هنا' /tmp/ui.xml; then
      sel=1; echo "select[$tag]: long-press $1,$2 -> actions row ظهر" >> "$OUT/mh-proof.txt"
      log "mh $tag: صف الإجراءات ظهر عند $1,$2"; break
    fi
  done
  [ "$sel" = 1 ] || { echo "FAILED[$tag]: صف الإجراءات مش ظاهر — «استمع من هنا» مش في الشجرة" >> "$OUT/mh-proof.txt"; log "mh $tag: مفيش صف إجراءات"; }
  shot_fast "mh-$tag-before"
  if tap 'استمع من هنا' >/dev/null 2>&1; then log "mh $tag: دوسنا «استمع من هنا»"
  else log "mh $tag: «استمع من هنا» مش في الشجرة"; fi
  i=0; play=0
  while [ "$i" -lt 10 ]; do sleep 2; [ "$(mh_playing)" -gt 0 ] && { play=1; break; }; i=$((i+1)); done
  echo "tag=$tag msession=$play" >> "$OUT/mh-proof.txt"
  shot "mh-$tag-playing" || log "mh $tag: shot فشل — الاسم مش في القائمة أو الختم فشل"
  # الدليل الحقيقى على التشغيل مش MediaSession (التطبيق مش بيسجّلها): «إيقاف» فى الشجرة.
  dump || true
  if grep -q 'إيقاف' /tmp/ui.xml; then
    echo "tag=$tag playback=«إيقاف» ظاهر (شغال)" >> "$OUT/mh-proof.txt"; log "mh $tag: التشغيل مؤكد"
  else
    echo "::error::mh $tag: التشغيل مش مؤكد — مفيش «إيقاف» فى الشجرة" >&2
    echo "tag=$tag playback=مفيش «إيقاف»" >> "$OUT/mh-proof.txt"
  fi
  d=$(mh_diff "$OUT/mh-$tag-before.png" "$OUT/mh-$tag-playing.png")
  echo "tag=$tag diff=$d" >> "$OUT/mh-proof.txt"; log "mh $tag: فرق قبل/بعد = $d"
  awk -v d="$d" 'BEGIN{ exit !(d+0 > 0.002) }' || echo "::error::mh $tag: مفيش تغيير باين — الفريمين متطابقين تقريبًا (فرق $d)" >&2
  l=$(tf_lum "$OUT/mh-$tag-playing.png"); echo "tag=$tag lum=$l" >> "$OUT/mh-proof.txt"; log "mh $tag: lum=$l"
  case "$tag" in
    dark|amoled) awk -v l="$l" 'BEGIN{ exit !(l+0 < 0.30) }' || echo "::error::mh $tag: الوضع مش غامق (متوسط السطوع $l)" >&2 ;;
    light) awk -v l="$l" 'BEGIN{ exit !(l+0 > 0.60) }' || echo "::error::mh light: الفريم مش فاتح (متوسط السطوع $l)" >&2 ;;
  esac
  if [ -n "$second" ]; then sleep "$second"; shot "mh-$tag-playing2" || log "mh $tag: الفريم التانى فشل"; fi
}

phase_mushafhighlight() {
  # الخطوة بتتنفّذ بـsh -e؛ بنفصل عنها ونحكم من الشروط الصريحة تحت.
  set +e
  exec 2> "$OUT/mh-trace.txt"
  set -x
  log "mh: بداية mushafhighlight"
  seed_prefs
  : > "$OUT/mh-proof.txt"
  local l

  # ---------- (١) فاتح: التطبيق فاتح، وبعده القارئ أول فتح — بيتبع ثيم التطبيق ولا فاضل غامق؟ ----------
  mh_set_theme light
  dump || true; shot mh-light-home || log "mh light: shot الصفحة الرئيسية فشل"
  l=$(tf_lum "$OUT/mh-light-home.png"); echo "light home lum=$l" >> "$OUT/mh-proof.txt"; log "mh light home: lum=$l"
  awk -v l="$l" 'BEGIN{ exit !(l+0 > 0.60) }' || echo "::error::mh light: شاشة التطبيق نفسها مش فاتحة (lum $l) — المشكلة فى الثيم مش فى القارئ" >&2
  mh_open
  dump || true; shot mh-light-reader || log "mh light: shot القارئ فشل"
  l=$(tf_lum "$OUT/mh-light-reader.png"); echo "light reader first-open lum=$l" >> "$OUT/mh-proof.txt"; log "mh light reader: lum=$l"
  if awk -v l="$l" 'BEGIN{ exit !(l+0 < 0.30) }'; then
    echo "ANSWER: التطبيق فاتح (lum>0.60) والقارئ فتح غامق (lum $l) — القارئ مش بيتبع ثيم التطبيق" >> "$OUT/mh-proof.txt"
    log "mh light: القارئ فتح غامق تحت ثيم فاتح — بنطفي «ليلي»"
    tap 'ليلي' >/dev/null 2>&1 || echo "FAILED: «ليلي» مش فى الشجرة" >> "$OUT/mh-proof.txt"
    sleep 5; clear_overlays || true
    dump || true; shot_fast mh-light-after-nightoff
    l=$(tf_lum "$OUT/mh-light-after-nightoff.png"); echo "light reader after «ليلي» lum=$l" >> "$OUT/mh-proof.txt"; log "mh light reader after ليلي: lum=$l"
  else
    echo "ANSWER: التطبيق فاتح والقارئ فتح فاتح (lum $l) — القارئ بيتبع ثيم التطبيق" >> "$OUT/mh-proof.txt"
  fi
  mh_select_and_play light

  # ---------- (٢) غامق: + فريم تانى بعد ٨ ثوانى يحكم إذا كان التظليل بيتحرك مع التلاوة ----------
  mh_set_theme dark
  mh_open
  mh_select_and_play dark 8

  # ---------- (٣) أموليد من شاشة التطبيق ----------
  mh_set_amoled
  mh_open
  mh_select_and_play amoled

  set +x
  log "mushafhighlight done"
}

# ---------- mhpair: فريمين بينهم ٨ ثوانى تشغيل على نفس الصفحة (طلب الوالد، ٢٩ ديسمبر) ----------
# الفكرة: الحركة هى الإثبات. لو الشريط الأخضر اتنقل من آية لآية يبقى التظليل بيتبع التلاوة؛
# لو فضل مكانه يبقى المتظلل هو المحدد بس. مفيش أحكام من وجود اللون.
phase_mhpair() {
  set +e
  exec 2> "$OUT/mhpair-trace.txt"
  set -x
  log "mhpair: بداية"
  seed_prefs
  : > "$OUT/mhpair.txt"
  mh_set_theme dark
  mh_open
  dump || true
  echo "page: $(grep -o 'صفحة [0-9]* من المصحف' /tmp/ui.xml | head -1)" >> "$OUT/mhpair.txt"
  local sel=0 pt f g
  for pt in "585 1240" "585 1000"; do
    set -- $pt
    adb shell input swipe "$1" "$2" "$1" "$2" 800 >/dev/null 2>&1 || true
    sleep 3; clear_overlays || true
    dump || true
    if grep -q 'استمع من هنا' /tmp/ui.xml; then
      sel=1; echo "select: long-press $1,$2 -> actions row" >> "$OUT/mhpair.txt"; break
    fi
  done
  [ "$sel" = 1 ] || echo "FAILED: صف الإجراءات مش ظاهر — «استمع من هنا» مش في الشجرة" >> "$OUT/mhpair.txt"
  if tap 'استمع من هنا' >/dev/null 2>&1; then echo "play: دوسنا «استمع من هنا»" >> "$OUT/mhpair.txt"
  else echo "FAILED: «استمع من هنا» مش اتضغط" >> "$OUT/mhpair.txt"; fi
  sleep 6
  dump || true
  if grep -q 'إيقاف' /tmp/ui.xml; then echo "t0 playback=«إيقاف» ظاهر" >> "$OUT/mhpair.txt"
  else echo "t0 playback=مفيش «إيقاف» — التشغيل مش مؤكد" >> "$OUT/mhpair.txt"; fi
  echo "t0 page: $(grep -o 'صفحة [0-9]* من المصحف' /tmp/ui.xml | head -1)" >> "$OUT/mhpair.txt"
  shot mh-hl-1 || log "mhpair: shot mh-hl-1 فشل"
  sleep 8
  dump || true
  if grep -q 'إيقاف' /tmp/ui.xml; then echo "t1 playback=«إيقاف» ظاهر" >> "$OUT/mhpair.txt"
  else echo "t1 playback=مفيش «إيقاف»" >> "$OUT/mhpair.txt"; fi
  echo "t1 page: $(grep -o 'صفحة [0-9]* من المصحف' /tmp/ui.xml | head -1)" >> "$OUT/mhpair.txt"
  shot mh-hl-2 || log "mhpair: shot mh-hl-2 فشل"
  for f in mh-hl-1 mh-hl-2; do
    [ -s "$OUT/$f.png" ] || continue
    g=$(convert "$OUT/$f.png" -fuzz 15% -fill white -opaque 'srgb(58,92,70)' -colorspace Gray -threshold 92% -format "%[fx:mean]" info: 2>/dev/null || echo nan)
    echo "$f green=$g lum=$(tf_lum "$OUT/$f.png")" >> "$OUT/mhpair.txt"
  done
  set +x
  log "mhpair done"
}

case "$EXTRA_PHASE" in
  endscroll) phase_endscroll ;;
  press) phase_press ;;
  subs) phase_subs ;;
  transitfilter) phase_transitfilter ;;
  mushafhighlight) phase_mushafhighlight ;;
  mhpair) phase_mhpair ;;
  *) echo "::error::EXTRA_PHASE غير معروف: $EXTRA_PHASE"; exit 1 ;;
esac
# ملخّص الرن: مقروء من صفحة الرن من غير تنزيل أرتيفاكت.
if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
  {
    echo "### $EXTRA_PHASE · ${WP_WIDTH_DP}dp · font 1.0 · ar"
    echo ""
    if [ -f "$OUT/press.txt" ]; then
      echo "| زرار | نتيجة | selector |"
      echo "|---|---|---|"
      awk '{printf "| %s | %s | %s |\n", $1, $2, $3}' "$OUT/press.txt"
      echo ""
    fi
    if [ -f "$OUT/subs.txt" ]; then
      echo "| سطح | نتيجة | التفصيل |"
      echo "|---|---|---|"
      awk -F'|' '{printf "| %s | %s | %s |\n", $1, $2, $3}' "$OUT/subs.txt"
      echo ""
    fi
    if [ -f "$OUT/endscroll.txt" ]; then
      echo "| شاشة | نتيجة |"
      echo "|---|---|"
      awk '{printf "| %s | %s |\n", $1, $2}' "$OUT/endscroll.txt"
      echo ""
    fi
    for f in "$OUT"/*-SKIP-text.txt; do
      [ -f "$f" ] || continue
      echo "- **$(basename "$f" -SKIP-text.txt)**: $(head -8 "$f" | tr '\n' '·' | cut -c1-300)"
    done
  } >> "$GITHUB_STEP_SUMMARY"
fi

log "extra $EXTRA_PHASE done: $(date -u +%H:%M:%SZ)"
