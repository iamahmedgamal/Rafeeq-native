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
  printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><boolean name="rfq_welcome_seen" value="true" /><string name="rfq_perms_done">1</string><string name="theme">system</string><string name="rfq_lang">ar</string></map>' > /tmp/rafeeq_local.xml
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

endscroll_one() { # endscroll_one <name> <route|-> <tile|-> <marker|-> 
  local name="$1" route="$2" tile="$3" marker="$4" i prev="" cur
  open_any "$route" "$tile" || { log "endscroll $name: الشاشة مافتحتش"; return 1; }
  dump
  if [ -n "$marker" ] && [ "$marker" != "-" ] && ! grep -qF -- "$marker" /tmp/ui.xml; then
    texts > "$OUT/$name-SKIP-text.txt" 2>&1
    log "endscroll $name: العلامة «$marker» مش في الشجرة — مفيش لقطة · $(texts | tr '\n' '|' | cut -c1-160)"
    return 1
  fi
  for i in 1 2 3 4 5 6 7 8; do
    adb shell input swipe 585 1750 585 650 300 >/dev/null 2>&1
    sleep 2; dump
    cur=$(tree_sig)
    if [ "$cur" = "$prev" ]; then log "endscroll $name: آخر الشاشة بعد $((i-1)) سحبة (الشجرة ما اتغيّرتش)"; break; fi
    prev="$cur"
  done
  shot "$name"; keep "$name"; texts > "$OUT/$name-text.txt" 2>&1
  echo "$name ok at-end" >> "$OUT/endscroll.txt"
  log "endscroll $name: اتصوّرت"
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
cands = []
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    d = (n.get('content-desc') or '').strip()
    if kind == 'text':
        ok = (t == val)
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
# الشاشة 1080x2532 على كل المراحل — «النص التحتاني» = y أكبر من 1266.
bottom = [c for c in cands if c[1] > 1266]
pick = bottom[0] if bottom else cands[0]
print('PICK %d %d' % (pick[0], pick[1]))
PYDESC
}

press_one() { # press_one <name> <selector> [change|same]
  local name="$1" sel="$2" want="${3:-change}" res xy x y d u
  dump
  res=$(find_xy "$name" "$sel" || true)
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
  endscroll_one endscroll-transit transit -              'أروح إزاي؟'
}

phase_press() {
  if [ ! -f scripts/press-buttons.txt ]; then
    echo "::error::press: scripts/press-buttons.txt مش موجود — مفيش ضغطات ومفيش دليل"
    return 1
  fi
  seed_prefs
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

case "$EXTRA_PHASE" in
  endscroll) phase_endscroll ;;
  press) phase_press ;;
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
  printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><boolean name="rfq_welcome_seen" value="true" /><string name="rfq_perms_done">1</string><string name="theme">system</string><string name="rfq_lang">ar</string></map>' > /tmp/rafeeq_local.xml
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

endscroll_one() { # endscroll_one <name> <route|-> <tile|-> <marker|-> 
  local name="$1" route="$2" tile="$3" marker="$4" i prev="" cur
  open_any "$route" "$tile" || { log "endscroll $name: الشاشة مافتحتش"; return 1; }
  dump
  if [ -n "$marker" ] && [ "$marker" != "-" ] && ! grep -qF -- "$marker" /tmp/ui.xml; then
    texts > "$OUT/$name-SKIP-text.txt" 2>&1
    log "endscroll $name: العلامة «$marker» مش في الشجرة — مفيش لقطة · $(texts | tr '\n' '|' | cut -c1-160)"
    return 1
  fi
  for i in 1 2 3 4 5 6 7 8; do
    adb shell input swipe 585 1750 585 650 300 >/dev/null 2>&1
    sleep 2; dump
    cur=$(tree_sig)
    if [ "$cur" = "$prev" ]; then log "endscroll $name: آخر الشاشة بعد $((i-1)) سحبة (الشجرة ما اتغيّرتش)"; break; fi
    prev="$cur"
  done
  shot "$name"; keep "$name"; texts > "$OUT/$name-text.txt" 2>&1
  echo "$name ok at-end" >> "$OUT/endscroll.txt"
  log "endscroll $name: اتصوّرت"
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
cands = []
for n in root.iter('node'):
    t = (n.get('text') or '').strip()
    d = (n.get('content-desc') or '').strip()
    if kind == 'text':
        ok = (t == val)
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
# الشاشة 1080x2532 على كل المراحل — «النص التحتاني» = y أكبر من 1266.
bottom = [c for c in cands if c[1] > 1266]
pick = bottom[0] if bottom else cands[0]
print('PICK %d %d' % (pick[0], pick[1]))
PYDESC
}

press_one() { # press_one <name> <selector> [change|same]
  local name="$1" sel="$2" want="${3:-change}" res xy x y d u
  dump
  res=$(find_xy "$name" "$sel" || true)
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
  endscroll_one endscroll-transit transit -              'MARKER_TRANSIT'
}

phase_press() {
  if [ ! -f scripts/press-buttons.txt ]; then
    echo "::error::press: scripts/press-buttons.txt مش موجود — مفيش ضغطات ومفيش دليل"
    return 1
  fi
  seed_prefs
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

case "$EXTRA_PHASE" in
  endscroll) phase_endscroll ;;
  press) phase_press ;;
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
