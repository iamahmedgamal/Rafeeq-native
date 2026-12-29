#!/usr/bin/env bash
# ٢٩ ديسمبر — المسح شاشة بشاشة: كل جذر قسم في التطبيق على عرض واحد، خط ١٫٠، عربي، ثيم واحد لكل مرحلة.
# ليه سكربت جديد: المراحل القديمة (day/night) بتصوّر ~٢٠ شاشة بس، وفيها لقطات بإحداثيات مكتوبة على ٣٩٠
# (wproof-* بـ585/1500) — على ٣٦٠ بتبقى ضغطة في الهوا. القايمة هنا أسماء شاشات بس، والفتح إما براوت
# صريح (rafeeq_route) أو بضغطة على عنصر موجود في الشجرة بحدوده.
#
# علامة الهوية لكل شاشة شرطين، مش واحد (زي en_home): العلامة المميزة موجودة **و**شبكة الرئيسية غايبة.
# علامة الشاشة المميزة = وصف القسم من HomeModel (الوصف مش بيتعرض على كارت الرئيسية، بيتعرض في هيدر القسم).
# شاشة ما أثبتتش هويتها = مفيش PNG، وسطر SKIP في اللوج بالنص اللي كان على الشاشة.
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
OUT=${OUT:-shots}; mkdir -p "$OUT"

WP_WIDTH_DP=${WP_WIDTH_DP:-360}
SWEEP_THEME=${SWEEP_THEME:-light}
ONLY=${ONLY:-}

adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
adb shell settings put system font_scale 1.0 >/dev/null 2>&1
{
  echo "theme=$SWEEP_THEME width_dp=$WP_WIDTH_DP"
  echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"
  echo "density: $(adb shell wm density 2>/dev/null | tr -d '\r' | tr '\n' ' ')"
  echo "font_scale: $(adb shell settings get system font_scale 2>/dev/null | tr -d '\r')"
} | tee "$OUT/sweep-$SWEEP_THEME-env.txt"

PKG=${PKG:-eg.rafeeq.app}

# welcome_guard وset_lang في widgets-proof.sh بعد علامة الـeval، فمش بيوصلوا هنا — نسخة محلية.
welcome_guard() {
  local i=0
  while [ "$i" -lt 3 ]; do
    dump
    if grep -qE 'أهلًا بيك في رفيق|Welcome to Rafeeq|ظبط الأذونات|Set up permissions' /tmp/ui.xml 2>/dev/null; then
      log "welcome_guard: بوابة الترحيب مفتوحة — «تخطّي» (محاولة $((i+1))/3)"
      tap "تخطّي|Skip" >/dev/null 2>&1 || log "welcome_guard: مفيش «تخطّي» في الشجرة"
      sleep 3; i=$((i+1)); continue
    fi
    return 0
  done
  dump
  grep -qE 'أهلًا بيك في رفيق|Welcome to Rafeeq' /tmp/ui.xml 2>/dev/null && log "welcome_guard: البوابة لسه مفتوحة بعد ٣ محاولات · $(texts | tr '\n' '|' | cut -c1-160)"
  return 0
}

set_lang() { # set_lang <theme> <lang>
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  local theme_val="$1"
  case "${THEME_INPUT:-}" in
    light) adb shell cmd uimode night no >/dev/null 2>&1; theme_val=system ;;
    dark)  adb shell cmd uimode night yes >/dev/null 2>&1; theme_val=system ;;
  esac
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><boolean name=\"rfq_welcome_seen\" value=\"true\" /><string name=\"rfq_perms_done\">1</string><string name=\"theme\">$theme_val</string><string name=\"rfq_lang\">$2</string></map>" > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true
  local seed
  seed=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -o 'name="[a-z_]*"' | tr '\n' ',')
  {
    echo "seed_keys=$seed"
    echo "uimode=$(adb shell cmd uimode night 2>/dev/null | tr -d '\r')"
  } >> "$OUT/sweep-$SWEEP_THEME-env.txt"
  log "lang=$2 theme=$theme_val seed=[$seed] uimode=$(adb shell cmd uimode night 2>/dev/null | tr -d '\r')"
  welcome_guard
}

THEME_INPUT=$SWEEP_THEME
export THEME_INPUT
set_lang system ar

# شبكة الرئيسية: لو واحد من دول لسه على الشاشة، إحنا على الرئيسية مش على القسم.
HOME_GRID='دليل المنتجات|خلّص ورقك|أروح إزاي؟|فاتورتك بكام؟|الخزنة|مدارس ولادك|دليل المكاتب|أهدافك|المصروفات|اسأل مجرب|سفر وفلوس|الطوارئ'
still_home() { python3 - /tmp/ui.xml "$HOME_GRID" <<'PY'
import re,sys
xml=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
pat=re.compile(sys.argv[2])
texts=re.findall(r'(?:text|content-desc)="([^"]*)"',xml)
hit=[t for t in texts if pat.search(t)]
# شاشة القسم نفسها بتحمل عنوان القسم (مثلاً «الخزنة») — فبنعدّ الشبكة موجودة بس لو ٣ عناوين أو أكتر
# ظاهرين مع بعض. عنوان واحد = هيدر قسم، مش شبكة.
print(len(set(hit)))
PY
}

home_top() { # home_top — الرئيسية بتفضل متمرّرة من الشاشة اللي قبلها، فالكارت الأول مش في الشجرة
  local i
  for i in 1 2 3 4 5; do
    adb shell input swipe $((WP_WIDTH_DP * 3 / 2)) 700 $((WP_WIDTH_DP * 3 / 2)) 2200 250 >/dev/null 2>&1
    sleep 1
  done
}

open_lane() { # open_lane <route|-> <tile-label|->
  local route="$1" tile="$2"
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  # -f 0x10008000 = NEW_TASK|CLEAR_TASK: التطبيق كان بيرجّع تمرير الرئيسية من الحالة المحفوظة،
  # فالكارت الأول («دليل المنتجات») و«بطاقة اليوم» ما كانوش في الشجرة أصلًا (رن 52462913568).
  if [ "$route" != "-" ]; then
    adb shell am start -n "$PKG/.MainActivity" -f 0x10008000 --es rafeeq_route "$route" >/dev/null 2>&1
  else
    adb shell am start -n "$PKG/.MainActivity" -f 0x10008000 >/dev/null 2>&1
  fi
  sleep 7
  clear_overlays || true
  if [ "$tile" != "-" ]; then
    home_top
    dump
    if ! tap_after_scroll "$tile" >/dev/null 2>&1; then
      log "SCREEN tile «$tile» مش موجود — محاولة تانية بعد رجوع لأول الرئيسية"
      home_top; dump
      tap_after_scroll "$tile" >/dev/null 2>&1 || { log "SCREEN tile «$tile» مش موجود في الشجرة"; return 1; }
    fi
    sleep 5
    clear_overlays || true
  fi
  sleep 1
  return 0
}

one() { # one <id> <route|-> <tile|-> <marker|-> [<mode>]
  local id="$1" route="$2" tile="$3" marker="$4" mode="${5:-}"
  local name="$id-$SWEEP_THEME" why=""
  [ -n "$ONLY" ] && case " $ONLY " in *" $id "*) ;; *) return 0 ;; esac
  if ! open_lane "$route" "$tile"; then
    dump; texts > "$OUT/$name-text.txt" 2>&1
    shot "$name-UNVERIFIED"
    echo "$id|$SWEEP_THEME|UNVERIFIED|tile «$tile» مش موجود في الشجرة|$(texts 2>/dev/null | tr '\n' ' ' | cut -c1-160)" >> "$OUT/screens.txt"
    log "SCREEN $id UNVERIFIED: عنصر الفتح «$tile» مش في الشجرة"
    return 0
  fi
  dump
  local n; n=$(still_home 2>/dev/null || echo 0)
  # الرئيسية هي الشبكة نفسها — فحص «لسه على الشبكة» مش عليها.
  [ "$id" = "home" ] && n=0
  if [ -n "$marker" ] && [ "$marker" != "-" ] && ! grep -qF -- "$marker" /tmp/ui.xml; then
    why="marker «$marker» مش في الشجرة"
  elif [ "$n" -ge 3 ] 2>/dev/null; then
    why="لسه على شبكة الرئيسية ($n عناوين)"
  fi
  if [ -n "$why" ]; then
    texts > "$OUT/$name-text.txt" 2>&1
    # الفريم بيتحفظ بس باسم UNVERIFIED: الشاشة اللي ما أثبتتش هويتها ما بتتسمّاش باسم الشاشة.
    shot "$name-UNVERIFIED"
    echo "$id|$SWEEP_THEME|UNVERIFIED|$why|$(texts 2>/dev/null | tr '\n' ' ' | cut -c1-160)" >> "$OUT/screens.txt"
    log "SCREEN $id UNVERIFIED: $why · الشاشة: $(texts 2>/dev/null | tr '\n' '|' | cut -c1-180)"
    return 0
  fi
  if [ "$mode" = "unverified" ]; then name="$name-UNVERIFIED"; fi
  shot "$name"
  keep "$name"
  texts > "$OUT/$name-text.txt" 2>&1
  echo "$id|$SWEEP_THEME|ok|marker [$marker] grid=$n|" >> "$OUT/screens.txt"
  log "SCREEN $id OK ($name) grid=$n"
}

# الترتيب: الرئيسية الأول، وبعدها التابات (راوت صريح)، وبعدها الأقسام اللي بتتفتح من كارت.
# العلامات دي من نص الشاشة الحقيقي (ملخّص رن 52462913568)، مش من أوصاف HomeModel.
one home        -           -                "البحث في رفيق"
one services    services    -                "دوّر على خدمة أو إجراء"
one transit     transit     -                "من الباب للباب"
one worship     worship     -                "المسبحة"
one profile     profile     -                "باقات Pro"
one expenses    expenses    -                "صرفت الشهر ده"
one community   community   -                "سجّل دخولك عشان تشوف مشاركات المجتمع"
one bills       -           "فاتورتك بكام؟"   "احسبها قبل ما تدفع"
one vault       -           "الخزنة"          "عيّن رقم سري للخزنة"
one schools     -           "مدارس ولادك"     "أقسام المدارس"
one goals       -           "أهدافك"          "لسه ما حددتش أهداف"
one abroad      -           "سفر وفلوس"       "أسعار العملات"
one emergency   -           "الطوارئ"         "اضغط على الرقم للاتصال على طول"
# الأربعة دول لسه من غير علامة حقيقية: بيتصوّروا باسم UNVERIFIED + نص الشاشة، ومن النص تتحدد علامتهم.
one inbox       inbox       -                -                unverified
one products    -           "دليل المنتجات"   -                unverified
one offices     -           "دليل المكاتب"    -                unverified
one cards       -           "بطاقة اليوم"     -                unverified

ok_n=$(grep -c '|ok|' "$OUT/screens.txt" 2>/dev/null || echo 0)
un_n=$(grep -c '|UNVERIFIED|' "$OUT/screens.txt" 2>/dev/null || echo 0)
log "sweep $SWEEP_THEME خلص: $ok_n متحقَّقة، $un_n UNVERIFIED"

# ملخّص الرن: بيتعرض على صفحة الرن نفسها، مقروء من غير ما حد ينزّل الأرتيفاكت.
if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
  {
    echo "### screens-$SWEEP_THEME · ${WP_WIDTH_DP}dp · font 1.0 · ar"
    echo ""
    echo "| شاشة | نتيجة | السبب | أول النص اللي كان على الشاشة |"
    echo "|---|---|---|---|"
    awk -F'|' '{printf "| %s | %s | %s | %s |\n", $1, $3, $4, substr($5,1,110)}' "$OUT/screens.txt"
    echo ""
    echo "#### نص كل شاشة (أول ١٠ أسطر من الشجرة — منه بتتحدد علامة الهوية)"
    echo ""
    for f in "$OUT"/*-"$SWEEP_THEME"-text.txt; do
      [ -f "$f" ] || continue
      b=$(basename "$f" -text.txt)
      echo "- **$b**: $(head -10 "$f" | tr '\n' '·' | cut -c1-400)"
    done
    echo ""
    echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ') · font_scale: $(adb shell settings get system font_scale 2>/dev/null | tr -d '\r') · uimode: $(adb shell cmd uimode night 2>/dev/null | tr -d '\r')"
  } >> "$GITHUB_STEP_SUMMARY"
fi
#!/usr/bin/env bash
# ٢٩ ديسمبر — المسح شاشة بشاشة: كل جذر قسم في التطبيق على عرض واحد، خط ١٫٠، عربي، ثيم واحد لكل مرحلة.
# ليه سكربت جديد: المراحل القديمة (day/night) بتصوّر ~٢٠ شاشة بس، وفيها لقطات بإحداثيات مكتوبة على ٣٩٠
# (wproof-* بـ585/1500) — على ٣٦٠ بتبقى ضغطة في الهوا. القايمة هنا أسماء شاشات بس، والفتح إما براوت
# صريح (rafeeq_route) أو بضغطة على عنصر موجود في الشجرة بحدوده.
#
# علامة الهوية لكل شاشة شرطين، مش واحد (زي en_home): العلامة المميزة موجودة **و**شبكة الرئيسية غايبة.
# علامة الشاشة المميزة = وصف القسم من HomeModel (الوصف مش بيتعرض على كارت الرئيسية، بيتعرض في هيدر القسم).
# شاشة ما أثبتتش هويتها = مفيش PNG، وسطر SKIP في اللوج بالنص اللي كان على الشاشة.
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
OUT=${OUT:-shots}; mkdir -p "$OUT"

WP_WIDTH_DP=${WP_WIDTH_DP:-360}
SWEEP_THEME=${SWEEP_THEME:-light}
ONLY=${ONLY:-}

adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
adb shell settings put system font_scale 1.0 >/dev/null 2>&1
{
  echo "theme=$SWEEP_THEME width_dp=$WP_WIDTH_DP"
  echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"
  echo "density: $(adb shell wm density 2>/dev/null | tr -d '\r' | tr '\n' ' ')"
  echo "font_scale: $(adb shell settings get system font_scale 2>/dev/null | tr -d '\r')"
} | tee "$OUT/sweep-$SWEEP_THEME-env.txt"

PKG=${PKG:-eg.rafeeq.app}

# welcome_guard وset_lang في widgets-proof.sh بعد علامة الـeval، فمش بيوصلوا هنا — نسخة محلية.
welcome_guard() {
  local i=0
  while [ "$i" -lt 3 ]; do
    dump
    if grep -qE 'أهلًا بيك في رفيق|Welcome to Rafeeq|ظبط الأذونات|Set up permissions' /tmp/ui.xml 2>/dev/null; then
      log "welcome_guard: بوابة الترحيب مفتوحة — «تخطّي» (محاولة $((i+1))/3)"
      tap "تخطّي|Skip" >/dev/null 2>&1 || log "welcome_guard: مفيش «تخطّي» في الشجرة"
      sleep 3; i=$((i+1)); continue
    fi
    return 0
  done
  dump
  grep -qE 'أهلًا بيك في رفيق|Welcome to Rafeeq' /tmp/ui.xml 2>/dev/null && log "welcome_guard: البوابة لسه مفتوحة بعد ٣ محاولات · $(texts | tr '\n' '|' | cut -c1-160)"
  return 0
}

set_lang() { # set_lang <theme> <lang>
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  local theme_val="$1"
  case "${THEME_INPUT:-}" in
    light) adb shell cmd uimode night no >/dev/null 2>&1; theme_val=system ;;
    dark)  adb shell cmd uimode night yes >/dev/null 2>&1; theme_val=system ;;
  esac
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><boolean name=\"rfq_welcome_seen\" value=\"true\" /><string name=\"rfq_perms_done\">1</string><string name=\"theme\">$theme_val</string><string name=\"rfq_lang\">$2</string></map>" > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true
  local seed
  seed=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -o 'name="[a-z_]*"' | tr '\n' ',')
  {
    echo "seed_keys=$seed"
    echo "uimode=$(adb shell cmd uimode night 2>/dev/null | tr -d '\r')"
  } >> "$OUT/sweep-$SWEEP_THEME-env.txt"
  log "lang=$2 theme=$theme_val seed=[$seed] uimode=$(adb shell cmd uimode night 2>/dev/null | tr -d '\r')"
  welcome_guard
}

THEME_INPUT=$SWEEP_THEME
export THEME_INPUT
set_lang system ar

# شبكة الرئيسية: لو واحد من دول لسه على الشاشة، إحنا على الرئيسية مش على القسم.
HOME_GRID='دليل المنتجات|خلّص ورقك|أروح إزاي؟|فاتورتك بكام؟|الخزنة|مدارس ولادك|دليل المكاتب|أهدافك|المصروفات|اسأل مجرب|سفر وفلوس|الطوارئ'
still_home() { python3 - /tmp/ui.xml "$HOME_GRID" <<'PY'
import re,sys
xml=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
pat=re.compile(sys.argv[2])
texts=re.findall(r'(?:text|content-desc)="([^"]*)"',xml)
hit=[t for t in texts if pat.search(t)]
# شاشة القسم نفسها بتحمل عنوان القسم (مثلاً «الخزنة») — فبنعدّ الشبكة موجودة بس لو ٣ عناوين أو أكتر
# ظاهرين مع بعض. عنوان واحد = هيدر قسم، مش شبكة.
print(len(set(hit)))
PY
}

home_top() { # home_top — الرئيسية بتفضل متمرّرة من الشاشة اللي قبلها، فالكارت الأول مش في الشجرة
  local i
  for i in 1 2 3 4 5; do
    adb shell input swipe $((WP_WIDTH_DP * 3 / 2)) 700 $((WP_WIDTH_DP * 3 / 2)) 2200 250 >/dev/null 2>&1
    sleep 1
  done
}

open_lane() { # open_lane <route|-> <tile-label|->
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
    home_top
    dump
    if ! tap_after_scroll "$tile" >/dev/null 2>&1; then
      log "SCREEN tile «$tile» مش موجود في الشجرة"
      return 1
    fi
    sleep 5
    clear_overlays || true
  fi
  sleep 1
  return 0
}

one() { # one <id> <route|-> <tile|-> <marker|-> [<mode>]
  local id="$1" route="$2" tile="$3" marker="$4" mode="${5:-}"
  local name="$id-$SWEEP_THEME" why=""
  [ -n "$ONLY" ] && case " $ONLY " in *" $id "*) ;; *) return 0 ;; esac
  if ! open_lane "$route" "$tile"; then
    dump; texts > "$OUT/$name-text.txt" 2>&1
    shot "$name-UNVERIFIED"
    echo "$id|$SWEEP_THEME|UNVERIFIED|tile «$tile» مش موجود في الشجرة|$(texts 2>/dev/null | tr '\n' ' ' | cut -c1-160)" >> "$OUT/screens.txt"
    log "SCREEN $id UNVERIFIED: عنصر الفتح «$tile» مش في الشجرة"
    return 0
  fi
  dump
  local n; n=$(still_home 2>/dev/null || echo 0)
  # الرئيسية هي الشبكة نفسها — فحص «لسه على الشبكة» مش عليها.
  [ "$id" = "home" ] && n=0
  if [ -n "$marker" ] && [ "$marker" != "-" ] && ! grep -qF -- "$marker" /tmp/ui.xml; then
    why="marker «$marker» مش في الشجرة"
  elif [ "$n" -ge 3 ] 2>/dev/null; then
    why="لسه على شبكة الرئيسية ($n عناوين)"
  fi
  if [ -n "$why" ]; then
    texts > "$OUT/$name-text.txt" 2>&1
    # الفريم بيتحفظ بس باسم UNVERIFIED: الشاشة اللي ما أثبتتش هويتها ما بتتسمّاش باسم الشاشة.
    shot "$name-UNVERIFIED"
    echo "$id|$SWEEP_THEME|UNVERIFIED|$why|$(texts 2>/dev/null | tr '\n' ' ' | cut -c1-160)" >> "$OUT/screens.txt"
    log "SCREEN $id UNVERIFIED: $why · الشاشة: $(texts 2>/dev/null | tr '\n' '|' | cut -c1-180)"
    return 0
  fi
  if [ "$mode" = "unverified" ]; then name="$name-UNVERIFIED"; fi
  shot "$name"
  keep "$name"
  texts > "$OUT/$name-text.txt" 2>&1
  echo "$id|$SWEEP_THEME|ok|marker [$marker] grid=$n|" >> "$OUT/screens.txt"
  log "SCREEN $id OK ($name) grid=$n"
}

# الترتيب: الرئيسية الأول، وبعدها التابات (راوت صريح)، وبعدها الأقسام اللي بتتفتح من كارت.
one home        -           -                الرئيسية
one services    services    -                "الأوراق والرسوم وأقرب مكتب"
one transit     transit     -                "مترو وباصات وقطارات في مكان واحد"
one worship     worship     -                "مواقيت"
one profile     profile     -                "حسابي"
one expenses    expenses    -                "سجّل مصروفك في ثواني"
one community   community   -                "غرف نقاش"
one inbox       inbox       -                -                unverified
one products    -           "دليل المنتجات"   "ابحث بالاسم أو الباركود"
one bills       -           "فاتورتك بكام؟"   "حاسبة"
one vault       -           "الخزنة"          "مستنداتك"
one schools     -           "مدارس ولادك"     "بوابات"
one offices     -           "دليل المكاتب"    "عناوين وتليفونات"
one goals       -           "أهدافك"          "وفّر"
one abroad      -           "سفر وفلوس"       "عملات"
one emergency   -           "الطوارئ"         "أرقام ساخنة"
one cards       -           "بطاقة اليوم"     -

ok_n=$(grep -c '|ok|' "$OUT/screens.txt" 2>/dev/null || echo 0)
un_n=$(grep -c '|UNVERIFIED|' "$OUT/screens.txt" 2>/dev/null || echo 0)
log "sweep $SWEEP_THEME خلص: $ok_n متحقَّقة، $un_n UNVERIFIED"

# ملخّص الرن: بيتعرض على صفحة الرن نفسها، مقروء من غير ما حد ينزّل الأرتيفاكت.
if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
  {
    echo "### screens-$SWEEP_THEME · ${WP_WIDTH_DP}dp · font 1.0 · ar"
    echo ""
    echo "| شاشة | نتيجة | السبب | أول النص اللي كان على الشاشة |"
    echo "|---|---|---|---|"
    awk -F'|' '{printf "| %s | %s | %s | %s |\n", $1, $3, $4, substr($5,1,110)}' "$OUT/screens.txt"
    echo ""
    echo "#### نص كل شاشة (أول ١٠ أسطر من الشجرة — منه بتتحدد علامة الهوية)"
    echo ""
    for f in "$OUT"/*-"$SWEEP_THEME"-text.txt; do
      [ -f "$f" ] || continue
      b=$(basename "$f" -text.txt)
      echo "- **$b**: $(head -10 "$f" | tr '\n' '·' | cut -c1-400)"
    done
    echo ""
    echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ') · font_scale: $(adb shell settings get system font_scale 2>/dev/null | tr -d '\r') · uimode: $(adb shell cmd uimode night 2>/dev/null | tr -d '\r')"
  } >> "$GITHUB_STEP_SUMMARY"
fi
#!/usr/bin/env bash
# ٢٩ ديسمبر — المسح شاشة بشاشة: كل جذر قسم في التطبيق على عرض واحد، خط ١٫٠، عربي، ثيم واحد لكل مرحلة.
# ليه سكربت جديد: المراحل القديمة (day/night) بتصوّر ~٢٠ شاشة بس، وفيها لقطات بإحداثيات مكتوبة على ٣٩٠
# (wproof-* بـ585/1500) — على ٣٦٠ بتبقى ضغطة في الهوا. القايمة هنا أسماء شاشات بس، والفتح إما براوت
# صريح (rafeeq_route) أو بضغطة على عنصر موجود في الشجرة بحدوده.
#
# علامة الهوية لكل شاشة شرطين، مش واحد (زي en_home): العلامة المميزة موجودة **و**شبكة الرئيسية غايبة.
# علامة الشاشة المميزة = وصف القسم من HomeModel (الوصف مش بيتعرض على كارت الرئيسية، بيتعرض في هيدر القسم).
# شاشة ما أثبتتش هويتها = مفيش PNG، وسطر SKIP في اللوج بالنص اللي كان على الشاشة.
set -u
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
OUT=${OUT:-shots}; mkdir -p "$OUT"

WP_WIDTH_DP=${WP_WIDTH_DP:-360}
SWEEP_THEME=${SWEEP_THEME:-light}
ONLY=${ONLY:-}

adb shell wm size $((WP_WIDTH_DP * 3))x2532 >/dev/null 2>&1
adb shell settings put system font_scale 1.0 >/dev/null 2>&1
{
  echo "theme=$SWEEP_THEME width_dp=$WP_WIDTH_DP"
  echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')"
  echo "density: $(adb shell wm density 2>/dev/null | tr -d '\r' | tr '\n' ' ')"
  echo "font_scale: $(adb shell settings get system font_scale 2>/dev/null | tr -d '\r')"
} | tee "$OUT/sweep-$SWEEP_THEME-env.txt"

PKG=${PKG:-eg.rafeeq.app}

# welcome_guard وset_lang في widgets-proof.sh بعد علامة الـeval، فمش بيوصلوا هنا — نسخة محلية.
welcome_guard() {
  local i=0
  while [ "$i" -lt 3 ]; do
    dump
    if grep -qE 'أهلًا بيك في رفيق|Welcome to Rafeeq|ظبط الأذونات|Set up permissions' /tmp/ui.xml 2>/dev/null; then
      log "welcome_guard: بوابة الترحيب مفتوحة — «تخطّي» (محاولة $((i+1))/3)"
      tap "تخطّي|Skip" >/dev/null 2>&1 || log "welcome_guard: مفيش «تخطّي» في الشجرة"
      sleep 3; i=$((i+1)); continue
    fi
    return 0
  done
  dump
  grep -qE 'أهلًا بيك في رفيق|Welcome to Rafeeq' /tmp/ui.xml 2>/dev/null && log "welcome_guard: البوابة لسه مفتوحة بعد ٣ محاولات · $(texts | tr '\n' '|' | cut -c1-160)"
  return 0
}

set_lang() { # set_lang <theme> <lang>
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  local theme_val="$1"
  case "${THEME_INPUT:-}" in
    light) adb shell cmd uimode night no >/dev/null 2>&1; theme_val=system ;;
    dark)  adb shell cmd uimode night yes >/dev/null 2>&1; theme_val=system ;;
  esac
  printf '%s' "<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><boolean name=\"rfq_welcome_seen\" value=\"true\" /><string name=\"rfq_perms_done\">1</string><string name=\"theme\">$theme_val</string><string name=\"rfq_lang\">$2</string></map>" > /tmp/rafeeq_local.xml
  adb push /tmp/rafeeq_local.xml /data/local/tmp/rafeeq_local.xml >/dev/null 2>&1
  adb shell run-as "$PKG" cp /data/local/tmp/rafeeq_local.xml shared_prefs/rafeeq_local.xml >/dev/null 2>&1
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 10
  clear_overlays || true
  local seed
  seed=$(adb shell run-as "$PKG" cat shared_prefs/rafeeq_local.xml 2>/dev/null | tr -d '\r' | grep -o 'name="[a-z_]*"' | tr '\n' ',')
  {
    echo "seed_keys=$seed"
    echo "uimode=$(adb shell cmd uimode night 2>/dev/null | tr -d '\r')"
  } >> "$OUT/sweep-$SWEEP_THEME-env.txt"
  log "lang=$2 theme=$theme_val seed=[$seed] uimode=$(adb shell cmd uimode night 2>/dev/null | tr -d '\r')"
  welcome_guard
}

THEME_INPUT=$SWEEP_THEME
export THEME_INPUT
set_lang system ar

# شبكة الرئيسية: لو واحد من دول لسه على الشاشة، إحنا على الرئيسية مش على القسم.
HOME_GRID='دليل المنتجات|خلّص ورقك|أروح إزاي؟|فاتورتك بكام؟|الخزنة|مدارس ولادك|دليل المكاتب|أهدافك|المصروفات|اسأل مجرب|سفر وفلوس|الطوارئ'
still_home() { python3 - /tmp/ui.xml "$HOME_GRID" <<'PY'
import re,sys
xml=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
pat=re.compile(sys.argv[2])
texts=re.findall(r'(?:text|content-desc)="([^"]*)"',xml)
hit=[t for t in texts if pat.search(t)]
# شاشة القسم نفسها بتحمل عنوان القسم (مثلاً «الخزنة») — فبنعدّ الشبكة موجودة بس لو ٣ عناوين أو أكتر
# ظاهرين مع بعض. عنوان واحد = هيدر قسم، مش شبكة.
print(len(set(hit)))
PY
}

open_lane() { # open_lane <route|-> <tile-label|->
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
    dump
    if ! tap_after_scroll "$tile" >/dev/null 2>&1; then
      log "SCREEN tile «$tile» مش موجود في الشجرة"
      return 1
    fi
    sleep 5
    clear_overlays || true
  fi
  sleep 1
  return 0
}

one() { # one <id> <route|-> <tile|-> <marker|-> [<mode>]
  local id="$1" route="$2" tile="$3" marker="$4" mode="${5:-}"
  local name="$id-$SWEEP_THEME" why=""
  [ -n "$ONLY" ] && case " $ONLY " in *" $id "*) ;; *) return 0 ;; esac
  if ! open_lane "$route" "$tile"; then
    dump; texts > "$OUT/$name-text.txt" 2>&1
    shot "$name-UNVERIFIED"
    echo "$id|$SWEEP_THEME|UNVERIFIED|tile «$tile» مش موجود في الشجرة|$(texts 2>/dev/null | tr '\n' ' ' | cut -c1-160)" >> "$OUT/screens.txt"
    log "SCREEN $id UNVERIFIED: عنصر الفتح «$tile» مش في الشجرة"
    return 0
  fi
  dump
  local n; n=$(still_home 2>/dev/null || echo 0)
  # الرئيسية هي الشبكة نفسها — فحص «لسه على الشبكة» مش عليها.
  [ "$id" = "home" ] && n=0
  if [ -n "$marker" ] && [ "$marker" != "-" ] && ! grep -qF -- "$marker" /tmp/ui.xml; then
    why="marker «$marker» مش في الشجرة"
  elif [ "$n" -ge 3 ] 2>/dev/null; then
    why="لسه على شبكة الرئيسية ($n عناوين)"
  fi
  if [ -n "$why" ]; then
    texts > "$OUT/$name-text.txt" 2>&1
    # الفريم بيتحفظ بس باسم UNVERIFIED: الشاشة اللي ما أثبتتش هويتها ما بتتسمّاش باسم الشاشة.
    shot "$name-UNVERIFIED"
    echo "$id|$SWEEP_THEME|UNVERIFIED|$why|$(texts 2>/dev/null | tr '\n' ' ' | cut -c1-160)" >> "$OUT/screens.txt"
    log "SCREEN $id UNVERIFIED: $why · الشاشة: $(texts 2>/dev/null | tr '\n' '|' | cut -c1-180)"
    return 0
  fi
  if [ "$mode" = "unverified" ]; then name="$name-UNVERIFIED"; fi
  shot "$name"
  keep "$name"
  texts > "$OUT/$name-text.txt" 2>&1
  echo "$id|$SWEEP_THEME|ok|marker [$marker] grid=$n|" >> "$OUT/screens.txt"
  log "SCREEN $id OK ($name) grid=$n"
}

# الترتيب: الرئيسية الأول، وبعدها التابات (راوت صريح)، وبعدها الأقسام اللي بتتفتح من كارت.
one home        -           -                الرئيسية
one services    services    -                "الأوراق والرسوم وأقرب مكتب"
one transit     transit     -                "مترو وباصات وقطارات في مكان واحد"
one worship     worship     -                "مواقيت"
one profile     profile     -                "حسابي"
one expenses    expenses    -                "سجّل مصروفك في ثواني"
one community   community   -                "غرف نقاش"
one inbox       inbox       -                -                unverified
one products    -           "دليل المنتجات"   "ابحث بالاسم أو الباركود"
one bills       -           "فاتورتك بكام؟"   "حاسبة"
one vault       -           "الخزنة"          "مستنداتك"
one schools     -           "مدارس ولادك"     "بوابات"
one offices     -           "دليل المكاتب"    "عناوين وتليفونات"
one goals       -           "أهدافك"          "وفّر"
one abroad      -           "سفر وفلوس"       "عملات"
one emergency   -           "الطوارئ"         "أرقام ساخنة"
one cards       -           "بطاقة اليوم"     -

ok_n=$(grep -c '|ok|' "$OUT/screens.txt" 2>/dev/null || echo 0)
un_n=$(grep -c '|UNVERIFIED|' "$OUT/screens.txt" 2>/dev/null || echo 0)
log "sweep $SWEEP_THEME خلص: $ok_n متحقَّقة، $un_n UNVERIFIED"

# ملخّص الرن: بيتعرض على صفحة الرن نفسها، مقروء من غير ما حد ينزّل الأرتيفاكت.
if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
  {
    echo "### screens-$SWEEP_THEME · ${WP_WIDTH_DP}dp · font 1.0 · ar"
    echo ""
    echo "| شاشة | نتيجة | السبب | أول النص اللي كان على الشاشة |"
    echo "|---|---|---|---|"
    awk -F'|' '{printf "| %s | %s | %s | %s |\n", $1, $3, $4, substr($5,1,110)}' "$OUT/screens.txt"
    echo ""
    echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ') · font_scale: $(adb shell settings get system font_scale 2>/dev/null | tr -d '\r') · uimode: $(adb shell cmd uimode night 2>/dev/null | tr -d '\r')"
  } >> "$GITHUB_STEP_SUMMARY"
fi
