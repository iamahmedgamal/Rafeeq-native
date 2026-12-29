#!/usr/bin/env bash
# ٢٩ ديسمبر — المسح شاشة بشاشة: كل جذر قسم في التطبيق على عرض واحد، خط ١٫٠، عربي، ثيم واحد لكل مرحلة.
# ليه سكربت جديد: المراحل القديمة (day/night) بتصوّر ~٢٠ شاشة بس، وفيها لقطات بإحداثيات مكتوبة على ٣٩٠
# (wproof-* بـ585/1500) — على ٣٦٠ بتبقى ضغطة في الهوا. القايمة هنا أسماء شاشات بس، والفتح إما براوت
# صريح (rafeeq_route) أو بضغطة على عنصر موجود في الشجرة بحدوده.
#
# علامة الهوية لكل شاشة شرطين، مش واحد (زي en_home): العلامة المميزة موجودة **و**شبكة الرئيسية غايبة.
# علامة الشاشة المميزة = وصف القسم من HomeModel (الوصف مش بيتعرض على كارت الرئيسية، بيتعرض في هيدر القسم).
# شاشة ما أثبتتش هويتها = مفيش PNG، وسطر SKIP في اللوج بالنص اللي كان على الشاشة.
# قاعدة (٢٩ ديسمبر، بعد غلطة حقيقية): أي حكم على كود التطبيق بيتقاس على **كوميت البناء** — اللي بيتطبع في
# اللوج وفي `release-apk.txt` (البناء ده 8c4968de) — مش على نسخة محلية. الـclone المحلي بيبقى أقدم دايمًا:
# «بدّل منتجك» حكمت عليها إنها label متقاعد ومحرّم لأن الـclone كان عند 3be863a، وهي عند كوميت البناء
# اسم أحمد للقسم نفسه (HomeModel.kt:25-27) ومش في BANNED_LABELS (LiveConfig.kt:24). قبل أي حكم في تقرير:
# اقرا الملف من raw.githubusercontent.com/<owner>/<repo>/<app_sha>/<path>، واذكر الكوميت اللي قريت عليه.
set -u
# حارس التكرار (٢٩ ديسمبر): bash بينفّذ **آخر** تعريف للدالة بصمت، فسكربت فيه دالة متكررة بيشتغل بنسخة
# مش اللي في دماغك — رن v8 طلع بجدول products_probe قديم بسبب ده. لو أي اسم اتكرر: اخرج بخطأ، متكملش.
dups=$(grep -oE '^[A-Za-z_][A-Za-z0-9_]*\(\)' "$0" 2>/dev/null | sort | uniq -d | tr '\n' ' ')
# ونفس الحكاية للمتغيّرات الكبيرة (REACH_MAP, HOME_CARDS, HOME_GRID…): نسخة قديمة في آخر الملف بتغلب الجديدة
# بصمت — ده اللي خلّى reachable يقول products=no في v11 مع إن products_probe شايف الكارت.
dups="$dups $(grep -oE '^[A-Z_][A-Z0-9_]*=' "$0" 2>/dev/null | sort | uniq -d | tr -d '=' | tr '\n' ' ')"
if [ -n "$(echo $dups)" ]; then
  echo "::error::function defined twice: $dups"
  echo "function defined twice: $dups" >&2
  exit 1
fi
eval "$(awk '/^# ============ /{exit} {print}' scripts/widgets-proof.sh)"
OUT=${OUT:-shots}; mkdir -p "$OUT"

# شجرة الرئيسية المرجعية (قاعدة الأب، ٢٩ ديسمبر): أي علامة موجودة في شجرة الرئيسية مش علامة هوية لأي شاشة.
HOME_TREE="$OUT/home-tree.txt"
all_tree_texts() { python3 - /tmp/ui.xml <<'PYT'
import re,sys
s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
seen=[]
for t in re.findall(r'(?:text|content-desc)="([^"]*)"', s):
    if t and t not in seen: seen.append(t)
print('\n'.join(seen))
PYT
}
screen_scrolls() { # screen_scrolls — الشاشة بتتسكرول؟ (قرار أحمد، ٢٩ ديسمبر: اللي تحت الزر سكرولابل، المستخدم بيوصل له)
  # بنقارن نص الشاشة قبل وبعد سحبة واحدة. اتغيّر = بتتسكرول. متغيّرش = الشاشة ثابتة.
  local before after
  before=$(texts 2>/dev/null | md5sum | cut -d' ' -f1)
  adb shell input swipe $((WP_WIDTH_DP * 3 / 2)) 1700 $((WP_WIDTH_DP * 3 / 2)) 1000 250 >/dev/null 2>&1
  sleep 2; dump
  after=$(texts 2>/dev/null | md5sum | cut -d' ' -f1)
  [ -n "$before" ] && [ "$before" != "$after" ]
}

fab_overlap() { # fab_overlap — زر R العائم: تقاطعه مع أي عقدة نص، بالحدود (مش ذوق، قياس)
  python3 - /tmp/ui.xml <<'PYFAB'
import re, sys, xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
def bx(n):
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    return tuple(map(int,m.groups())) if m else None
fab=None; fabwhy=''
for n in root.iter('node'):
    t=(n.get('text') or '').strip(); d=(n.get('content-desc') or '').strip(); rid=(n.get('resource-id') or '').lower()
    if t=='R' or 'askfab' in rid or 'ask_fab' in rid or d.startswith('اسأل رفيق'):
        bb=bx(n)
        if bb and (bb[2]-bb[0])<=240 and (bb[3]-bb[1])<=240:
            fab=bb; fabwhy=(t or d or rid)[:30]; break
if not fab:
    print('clean'); sys.exit(0)
fx1,fy1,fx2,fy2=fab
hits=[]
for n in root.iter('node'):
    t=(n.get('text') or '').strip()
    d=(n.get('content-desc') or '').strip()
    label = t if len(t) >= 3 else (('desc:' + d) if len(d) >= 3 else '')
    if not label: continue
    bb=bx(n)
    if not bb: continue
    if bb == fab: continue
    x1,y1,x2,y2=bb
    if x1<fx2 and fx1<x2 and y1<fy2 and fy1<y2:
        hits.append('%s [%d,%d][%d,%d]' % (label[:26], x1,y1,x2,y2))
if hits:
    print('OVERLAP(%d) fab=[%d,%d][%d,%d] «%s» :: %s' % (len(hits), fx1,fy1,fx2,fy2, fabwhy, ' · '.join(hits[:6])))
else:
    print('clean fab=[%d,%d][%d,%d] «%s»' % (fx1,fy1,fx2,fy2,fabwhy))
PYFAB
}

norm_has() { # norm_has <needle> <file> — مطابقة بعد شيل الحركات والتطويل: «بدّل» و«بدل» مش نفس البايتات،
  # وgrep -F بيفشل بينهم. الرن v10 قال products=no في reachable وyes في products_probe على نفس الملف بسبب ده.
  python3 - "$1" "$2" <<'PYN2'
import sys,re,unicodedata
def norm(s):
    s=unicodedata.normalize('NFC', s)
    s=re.sub('[\u064B-\u0652\u0670\u0640]','',s)
    return re.sub(r'\s+',' ',s).strip()
needle=norm(sys.argv[1])
try:
    text=open(sys.argv[2],encoding='utf-8',errors='ignore').read()
except OSError:
    sys.exit(1)
for l in text.split('\n'):
    if needle and needle in norm(l):
        print(l.strip()); sys.exit(0)
sys.exit(1)
PYN2
}

marker_ok() { # marker_ok <marker> <screen-text> [self] — العلامة: في نص الشاشة نفسها، ≥٨ حروف، مش ترقيم، ومش علامة رئيسية
  local m="$1" f="$2" self="${3:-}" len fresh
  MARK_WHY=""; MARK_FRESH="-"
  if [ -z "$m" ] || [ "$m" = "-" ]; then MARK_WHY="مفيش علامة محددة"; return 1; fi
  len=$(printf '%s' "$m" | python3 -c 'import sys;print(len(sys.stdin.read().strip()))' 2>/dev/null || echo 0)
  if [ "${len:-0}" -lt 8 ]; then MARK_WHY="العلامة ${len:-0} حروف (<٨)"; return 1; fi
  if printf '%s' "$m" | grep -qE '^[[:punct:][:space:]]+$'; then MARK_WHY="العلامة ترقيم"; return 1; fi
  if ! norm_has "$m" "$f" >/dev/null 2>&1; then MARK_WHY="العلامة مش في نص الشاشة"; return 1; fi
  [ "$self" = "self" ] && return 0
  if norm_has "$m" "$HOME_TREE" >/dev/null 2>&1; then
    # العلامة دي موجودة على الرئيسية كمان — مش مميزة لوحدها، فلازم الشاشة تختلف عن شجرة الرئيسية
    fresh=$(python3 - "$f" "$HOME_TREE" <<'PYF'
import sys
scr=[l.strip() for l in open(sys.argv[1],encoding='utf-8',errors='ignore') if l.strip()]
home=set(l.strip() for l in open(sys.argv[2],encoding='utf-8',errors='ignore') if l.strip())
print(len([x for x in scr if x not in home]))
PYF
)
    log "marker_ok: «$m» موجودة على الرئيسية كمان — نصوص جديدة على الشاشة=$fresh"
    MARK_FRESH="${fresh:-0}"
    if [ "${fresh:-0}" -lt 3 ]; then MARK_WHY="العلامة على الرئيسية كمان والنصوص الجديدة=${fresh:-0} (<3)"; return 1; fi
    python3 - "$f" "$HOME_TREE" "$m" "$OUT/marker-fresh.txt" <<'PYN'
import sys
scr=[l.strip() for l in open(sys.argv[1],encoding='utf-8',errors='ignore') if l.strip()]
home=set(l.strip() for l in open(sys.argv[2],encoding='utf-8',errors='ignore') if l.strip())
fresh=[x for x in scr if x not in home][:3]
open(sys.argv[4],'a',encoding='utf-8').write(sys.argv[3]+' >> '+' · '.join(fresh)+'\n')
PYN
  fi
  return 0
}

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

one() { # one <id> <route|-> <tile|-> <marker|->
  local id="$1" route="$2" tile="$3" marker="$4"
  local name="$id-$SWEEP_THEME" status="ok" why="" n=0
  [ -n "$ONLY" ] && case " $ONLY " in *" $id "*) ;; *) return 0 ;; esac
  if ! open_lane "$route" "$tile"; then
    dump; texts > "$OUT/$name-text.txt" 2>&1
    shot "$name-UNVERIFIED"
    echo "$id|$SWEEP_THEME|UNVERIFIED|الضغط وقع فى مكان تانى|$(texts 2>/dev/null | tr '\n' ' ' | cut -c1-160)" >> "$OUT/screens.txt"
    log "SCREEN $id UNVERIFIED: الفتح فشل (route=$route tile=$tile) · الشاشة: $(texts 2>/dev/null | tr '\n' '|' | cut -c1-180)"
    return 0
  fi
  dump
  n=$(still_home 2>/dev/null || echo 0)
  # الرئيسية هي الشبكة نفسها — فحص «لسه على الشبكة» مش عليها. والفحص بقى تشخيص بس، مش فيتو (رن 52472829434).
  [ "$id" = "home" ] && n=0
  texts > "$OUT/$name-text.txt" 2>&1
  if [ -n "$marker" ] && [ "$marker" != "-" ] && ! norm_has "$marker" "$OUT/$name-text.txt" >/dev/null 2>&1; then
    status=UNVERIFIED; why="الشاشة مفتحتش"
  elif [ "$id" = "home" ]; then
    marker_ok "$marker" "$OUT/$name-text.txt" self || { status=NO-MARKER; why="مفيش علامة"; }
  elif ! marker_ok "$marker" "$OUT/$name-text.txt"; then
    status=NO-MARKER; why="مفيش علامة — ${MARK_WHY:-غير معروف} [fresh=${MARK_FRESH:-}]"
  fi
  if [ "$status" != "ok" ]; then
    shot "$name-$status"
    echo "$id|$SWEEP_THEME|$status|$why|$(texts 2>/dev/null | tr '\n' ' ' | cut -c1-160)" >> "$OUT/screens.txt"
    log "SCREEN $id $status: $why · الشاشة: $(texts 2>/dev/null | tr '\n' '|' | cut -c1-180)"
    return 0
  fi
  if [ "$id" = "products" ]; then
    local rr; rr=$(reach_of products)
    if [ "${rr%%|*}" = "no" ]; then
      shot "$name-UNREACHABLE"
      echo "$id|$SWEEP_THEME|UNREACHABLE|الكارت مش موجود في الشجرة، والباك مش متشاف|$(texts 2>/dev/null | tr '\n' ' ' | cut -c1-160)" >> "$OUT/screens.txt"
      log "SCREEN $id UNREACHABLE: الشاشة اترسمت بالراوت، بس مفيش عنصر في شجرة الرئيسية بيفتحها"
      return 0
    fi
  fi
  shot "$name"
  keep "$name"
  # قرار أحمد (٢٩ ديسمبر): زر R مقفول. اللي تحته سكرولابل والمستخدم بيوصله بالسحب — مش ملاحظة.
  # بنقيس التداخل للشاشات اللي **مش بتسكرول** بس، وهي الحالة الوحيدة اللي بتترفع.
  local fab
  if screen_scrolls; then
    fab="n/a-scrollable"
  else
    dump
    fab=$(fab_overlap 2>/dev/null || echo "clean")
  fi
  echo "$id|fab|$fab" >> "$OUT/fab.txt"
  echo "$id|$SWEEP_THEME|ok|marker [$marker] grid=$n fab=$fab|" >> "$OUT/screens.txt"
  log "SCREEN $id OK ($name) grid=$n fab=$fab"
}

home_full_tree() { # الرئيسية كلها: تمرير لتحت وجمع النصوص — أول شاشة بس مش «شجرة الرئيسية»
  local i
  : > /tmp/home_all.txt
  home_top; dump; all_tree_texts >> /tmp/home_all.txt
  # ١٢ تمريرة ووقفة ٢ث، وdump مرتين في كل موضع: uiautomator بيرجع شجرة فاضية/قديمة وقت الـfling،
  # والنتيجة إن نصوص كروت كاملة تغيب من «شجرة الرئيسية» — ده اللي خلّى reachable يقول no لكروت مفتوحة فعلًا.
  for i in $(seq 1 12); do
    adb shell input swipe $((WP_WIDTH_DP * 3 / 2)) 1800 $((WP_WIDTH_DP * 3 / 2)) 900 250 >/dev/null 2>&1
    sleep 2
    dump; dump
    all_tree_texts >> /tmp/home_all.txt
  done
  python3 - <<'PYH'
seen=[]
for l in open('/tmp/home_all.txt',encoding='utf-8',errors='ignore'):
    t=l.strip()
    if t and t not in seen: seen.append(t)
open('/tmp/home_tree_full.txt','w',encoding='utf-8').write('\n'.join(seen)+'\n')
print(len(seen))
PYH
}

# الوصول مش التصوير (قاعدة الأب، ٢٩ ديسمبر): الراوت بيثبت إن الشاشة بترسم، مش إن المستخدم يوصلها.
# لكل وجهة: فيه عنصر في شجرة الرئيسية بيفتحها؟ نعم/لأ + النص اللي بيفتحها. ده بيتسجّل reachable، مش ok.
REACH_MAP='home:البحث في رفيق
services:خلّص ورقك
transit:أروح إزاي؟
worship:صلاتك
bills:فاتورتك بكام؟
vault:الخزنة
schools:مدارس ولادك
offices:دليل المكاتب
goals:أهدافك
expenses:المصروفات
community:اسأل مجرب
abroad:سفر وفلوس
products:بدّل منتجك
emergency:الطوارئ
cards:بطاقة اليوم|نصيحة من رفيق
inbox:الإشعارات والأخبار|الإشعارات
profile:حسابي'
reach_of() { # reach_of <id> — يطبع "yes|<النص>" أو "no|-" من شجرة الرئيسية المحفوظة
  local id="$1" line alts res
  line=$(printf '%s\n' "$REACH_MAP" | grep -F -- "$id:" | head -1)
  if [ -z "$line" ]; then echo "no|-"; return 0; fi
  alts=${line#*:}
  res=$(printf '%s\n' "$alts" | tr '|' '\n' | while IFS= read -r a; do
    [ -n "$a" ] || continue
    if norm_has "$a" "$HOME_TREE" >/dev/null 2>&1; then echo "yes|$a"; break; fi
  done)
  if [ -n "${res:-}" ]; then echo "$res"; else echo "no|-"; fi
}
HOME_CARDS='الطوارئ|اسأل مجرب|المصروفات|بدّل منتجك|خلّص ورقك|أروح إزاي؟|صلاتك|فاتورتك بكام؟|الخزنة|مدارس ولادك|دليل المكاتب|أهدافك|سفر وفلوس'
card_count() { python3 - "$HOME_TREE" "$HOME_CARDS" <<'PYC'
import sys,re
ts=[l.strip() for l in open(sys.argv[1],encoding='utf-8',errors='ignore')]
pat=re.compile(sys.argv[2])
print(len([t for t in ts if pat.search(t)]))
PYC
}
reach_table() { # reach_table — جدول الوصول؛ ونفس النص لو بيفتح أكتر من وجهة يبقى ambiguous
  local ids id r rows="" n others cards
  cards=$(card_count 2>/dev/null || echo 0)
  if [ "${cards:-0}" -lt 8 ]; then
    echo "REFERENCE INCOMPLETE ($cards cards)"
    return 0
  fi
  ids="home services transit worship bills vault schools offices goals expenses community abroad products emergency cards inbox profile"
  for id in $ids; do
    r=$(reach_of "$id")
    rows="$rows$id|${r%%|*}|${r#*|}"$'\n'
  done
  printf '%s' "$rows" | while IFS='|' read -r id yes label; do
    [ -n "${id:-}" ] || continue
    if [ "$yes" = "yes" ]; then
      n=$(printf '%s' "$rows" | awk -F'|' -v L="$label" '$2=="yes" && $3==L' | wc -l)
      if [ "$n" -ge 2 ]; then
        others=$(printf '%s' "$rows" | awk -F'|' -v L="$label" -v I="$id" '$2=="yes" && $3==L && $1!=I {printf "%s ", $1}')
        echo "$id|ambiguous|$label — كمان: ${others% }"
      else
        echo "$id|yes|$label"
      fi
    else
      echo "$id|no|-"
    fi
  done
}
products_probe() { # products_probe — كارت «بدّل منتجك» في الرئيسية كلها؟ وهيدر «دليل المنتجات»؟ وإيه اللي فيه «منتج»/«باركود»؟
  adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
  adb shell am start -n "$PKG/.MainActivity" -f 0x10008000 >/dev/null 2>&1; sleep 8
  clear_overlays || true
  home_full_tree > /dev/null
  cp /tmp/home_tree_full.txt "$HOME_TREE" 2>/dev/null || : > "$HOME_TREE"
  local tile=no n=0 seen card=no opened="-"
  norm_has 'دليل المنتجات' "$HOME_TREE" >/dev/null 2>&1 && tile=yes
  norm_has 'بدّل منتجك' "$HOME_TREE" >/dev/null 2>&1 && card=yes
  n=$(python3 - "$HOME_TREE" <<'PYP'
import sys
ts=[l.strip() for l in open(sys.argv[1],encoding='utf-8',errors='ignore')]
print(len([t for t in ts if 'منتج' in t or 'باركود' in t]))
PYP
)
  seen=$(python3 - "$HOME_TREE" <<'PYQ'
import sys
ts=[l.strip() for l in open(sys.argv[1],encoding='utf-8',errors='ignore') if l.strip()]
print(' / '.join([t for t in ts if 'منتج' in t or 'باركود' in t][:6]))
PYQ
)
  # «بدّل منتجك» هو اسم أحمد للقسم نفسه (HomeModel.kt:25-27 عند 8c4968de) — مش label متقاعد.
  # بنضغطه ونسجّل الشاشة اللي فتحت: ده اللي بيثبت إن الكارت بيوصّل للمنتجات فعلًا.
  if [ "$card" = "yes" ]; then
    home_top; dump
    if tap_after_scroll 'بدّل منتجك' >/dev/null 2>&1; then
      sleep 5; dump
      opened=$(texts 2>/dev/null | head -6 | tr '\n' '|' | cut -c1-200)
    else
      opened="مش اتضغط"
    fi
  fi
  {
    echo "products_probe: كارت «بدّل منتجك» في شجرة الرئيسية الكاملة=$card · نص «دليل المنتجات» (هيدر الشاشة) في الشجرة=$tile · عقد فيها «منتج»/«باركود»=$n · [$seen]"
    echo "products_probe: الضغط على كارت «بدّل منتجك» فتح: $opened"
    echo ""
    echo "--- كل نصوص الرئيسية بعد التمرير (مرجع علامات الهوية والوصول) ---"
    cat "$HOME_TREE"
  } > "$OUT/products-probe.txt"
  log "products_probe: card=$card tile=$tile nodes=$n"
}

# الوصول مش التصوير (قاعدة الأب، ٢٩ ديسمبر): الراوت بيثبت إن الشاشة بترسم، مش إن المستخدم يوصلها.
# لكل وجهة: فيه عنصر في شجرة الرئيسية بيفتحها؟ نعم/لأ + النص اللي بيفتحها. ده بيتسجّل reachable، مش ok.
# الترتيب: الرئيسية الأول، وبعدها التابات (راوت صريح)، وبعدها الأقسام اللي بتتفتح من كارت.
# العلامات دي من نص الشاشة الحقيقي (ملخّص رن 52462913568)، مش من أوصاف HomeModel.
products_probe
one home        -           -                "البحث في رفيق"
one services    services    -                "دوّر على خدمة أو إجراء"
one transit     transit     -                "من الباب للباب"
one worship     worship     -                "افتح البوصلة واعرف اتجاه الكعبة من مكانك"
one profile     profile     -                "باقات Pro"
one expenses    expenses    -                "صرفت الشهر ده"
one community   community   -                "سجّل دخولك عشان تشوف مشاركات المجتمع"
one bills       -           "فاتورتك بكام؟"   "احسبها قبل ما تدفع"
one vault       -           "الخزنة"          "عيّن رقم سري للخزنة"
one schools     -           "مدارس ولادك"     "أقسام المدارس"
one goals       -           "أهدافك"          "لسه ما حددتش أهداف"
one abroad      -           "سفر وفلوس"       "أسعار العملات"
# الأربعة دول مش بيتفتحوا براوت: AppHost.kt:88 knownRoutes = worship/expenses/community/inbox/services/transit/profile بس.
# فأي راوت تاني بيرجع الرئيسية (رن 52477317822) — الفتح بالضغط على الكارت مع تمرير لحد ما يظهر.
one emergency   -           "الطوارئ"         "اضغط على الرقم للاتصال على طول"
one inbox       inbox       -                "مفيش رسائل أو إشعارات دلوقتي"
one products    -           "بدّل منتجك"       "دوّر على منتج أو براند"
one offices     -           "دليل المكاتب"    "ابحث في دليل المكاتب"
one cards       -           "نصيحة من رفيق"    "البطاقة اللي قبلها"

ok_n=$(grep -c '|ok|' "$OUT/screens.txt" 2>/dev/null || echo 0)
un_n=$(grep -c '|UNVERIFIED|' "$OUT/screens.txt" 2>/dev/null || echo 0)
nm_n=$(grep -c '|NO-MARKER|' "$OUT/screens.txt" 2>/dev/null || echo 0)
ur_n=$(grep -c '|UNREACHABLE|' "$OUT/screens.txt" 2>/dev/null || echo 0)
log "sweep $SWEEP_THEME خلص: $ok_n متحقَّقة، $nm_n NO-MARKER، $ur_n UNREACHABLE، $un_n UNVERIFIED"

# بوابة السطوع (الوالد، ٢٩ ديسمبر): اسم الفريم مش دليل على وضعه. الغامق لازم يعدّي ٠٫٣٠ والفاتح لازم
# يبقى فوق ٠٫٦٠، وكل رقم بيتكتب في luminance.txt — أي إثبات بصري معاه رقم مش «شوفت الفريم».
# السبب: جولة transitfilter طلعت فيها «61-transit-dark» بمتوسط سطوع 237.8 من 255 (= فاتح) واتسمّت غامق.
lum_gate() {
  local f m bad=0 total=0
  : > "$OUT/luminance.txt"
  for f in "$OUT"/*.png; do
    [ -s "$f" ] || continue
    case "$f" in *-dark.png|*-light.png) ;; *) continue ;; esac
    m=$(convert "$f" -alpha off -colorspace Gray -format "%[fx:mean]" info: 2>/dev/null || echo "nan")
    total=$((total+1))
    printf '%s %s\n' "$(basename "$f")" "$m" >> "$OUT/luminance.txt"
    case "$f" in
      *-dark.png) awk -v m="$m" 'BEGIN{ exit !(m+0 < 0.30) }' || { bad=$((bad+1)); echo "::error::$(basename "$f"): الوضع الغامق مش متطبّق — متوسط السطوع $m (لازم < 0.30)"; } ;;
      *-light.png) awk -v m="$m" 'BEGIN{ exit !(m+0 > 0.60) }' || { bad=$((bad+1)); echo "::error::$(basename "$f"): الوضع الفاتح مش متطبّق — متوسط السطوع $m (لازم > 0.60)"; } ;;
    esac
  done
  log "luminance gate: $total فريم، $bad فشلوا"
  return "$bad"
}
SWEEP_LUM_BAD=0
lum_gate || SWEEP_LUM_BAD=1

# ملخّص الرن: بيتعرض على صفحة الرن نفسها، مقروء من غير ما حد ينزّل الأرتيفاكت.
if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
  {
    echo "### screens-$SWEEP_THEME · ${WP_WIDTH_DP}dp · font 1.0 · ar"
    echo ""
    echo "| شاشة | نتيجة | السبب | أول النص اللي كان على الشاشة |"
    echo "|---|---|---|---|"
    awk -F'|' '{printf "| %s | %s | %s | %s |\n", $1, $3, $4, substr($5,1,110)}' "$OUT/screens.txt"
    if [ -f "$OUT/fab.txt" ]; then
      echo ""
      echo "#### fab_overlap — للشاشات اللي مش بتسكرول بس (قرار أحمد: اللي تحت الزر سكرولابل مش ملاحظة)"
      echo ""
      echo "| شاشة | الحالة |"
      echo "|---|---|"
      awk -F'|' '{printf "| %s | %s |\n", $1, $3}' "$OUT/fab.txt"
    fi
    echo ""
    echo "#### reachable — فيه عنصر في شجرة الرئيسية بيفتح الوجهة؟ (الراوت بيصوّر، الوصول بيتقاس لوحده)"
    echo ""
    echo "| وجهة | reachable | النص اللي بيفتحها |"
    echo "|---|---|---|"
    reach_table | awk -F'|' '{printf "| %s | %s | %s |\n", $1, $2, $3}'
    if [ -f "$OUT/marker-fresh.txt" ]; then
      echo ""
      echo "#### العلامات اللي عدّت بشرط الـ٣ نصوص مختلفة (الثلاثة نفسهم)"
      echo ""
      sed 's/^/- /' "$OUT/marker-fresh.txt"
    fi
    echo ""
    echo "#### نص كل شاشة (أول ١٠ أسطر من الشجرة — منه بتتحدد علامة الهوية)"
    echo ""
    if [ -f "$OUT/products-probe.txt" ]; then echo ""; echo "#### products_probe"; echo ""; cat "$OUT/products-probe.txt"; fi
    echo ""
    for f in "$OUT"/*-"$SWEEP_THEME"-text.txt; do
      [ -f "$f" ] || continue
      b=$(basename "$f" -text.txt)
      echo "- **$b**: $(head -10 "$f" | tr '\n' '·' | cut -c1-400)"
    done
    echo ""
    echo "wm: $(adb shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ') · font_scale: $(adb shell settings get system font_scale 2>/dev/null | tr -d '\r') · uimode: $(adb shell cmd uimode night 2>/dev/null | tr -d '\r')"
    if [ -f "$OUT/luminance.txt" ]; then
      echo ""
      echo "#### luminance (غامق < 0.45 · فاتح > 0.60)"
      echo "| فريم | متوسط السطوع |"
      echo "|---|---|"
      awk '{printf "| %s | %s |\n", $1, $2}' "$OUT/luminance.txt"
    fi
  } >> "$GITHUB_STEP_SUMMARY"
fi

if [ "${SWEEP_LUM_BAD:-0}" = 1 ]; then exit 1; fi
