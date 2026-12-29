#!/usr/bin/env bash
# english-proof.sh — بوابة الترحيب الأول بتتقفل بالواجهة قبل مرحلة english، وبعدها المرحلة نفسها
# بتتنفّذ من widgets-proof.sh زي ما هي.
#
# ليه الملف ده موجود (٢٩ ديسمبر): مرحلة english كانت بتفشل عند أول فريم (91-sheet-en-boycotted) والتطبيق
# واقف على شاشة الترحيب. والسبب إن بذرة الـprefs ما بقتش تنفع: الملف على الجهاز بيبقى مختوم (قيم بتبدأ
# «rfq1:»)، فكتابة XML عادي مش بتغيّر حاجة. وأسوأ من كده إن الشجرة بتتأخر عن الفريم: الرن كان بيوري
# الرئيسية اللي ورا شاشة الترحيب مش الشاشة نفسها.
# فالحل هنا: نحكم على الشاشة بالواجهة — نعيد الـdump، نضغط «تخطّي» بالنص لو ظهر، وبالموقع لو الشجرة
# عميا — وبعد ما شريط التابات يظهر بنسلّم للمرحلة الأصلية.
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app
mkdir -p "$OUT"
export OUT
log() { echo "[enproof] $*"; [ -n "${OUT:-}" ] && printf '%s\n' "[enproof] $*" >> "$OUT/run.log" 2>/dev/null; true; }
dump() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  sed -i -e 's/\xe2\x81\xa6//g' -e 's/\xe2\x81\xa7//g' -e 's/\xe2\x81\xa8//g' -e 's/\xe2\x81\xa9//g' /tmp/ui.xml 2>/dev/null || true
}
texts() { grep -o 'text="[^"]*"' /tmp/ui.xml 2>/dev/null | sed 's/text="//;s/"$//' | grep -v '^$'; }
TABRE='text="(رئيسية|ورقك|مواصلات|صلاتك|حسابي|Home|Papers|Transit|Prayer|Account)"'
WELCOME_RE='أهلًا بيك في رفيق|Welcome to Rafeeq|ظبط الأذونات|Set up permissions|تخطّي|Skip'


adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 12
log "english: التطبيق فتح، بنشوف البوابة"

# ديالوجات النظام بتمنع الوصول (رن 52444825930: «Allow رفيق to send you notifications? | ALLOW | DON'T ALLOW»)
# وبتتقفل بعنصر موجود في الشجرة بنصّه — مفيش إحداثى ثابت هنا كمان.
sysdialogs() {
  local k
  for k in 1 2 3 4; do
    dump
    if grep -qF "DON'T ALLOW" /tmp/ui.xml 2>/dev/null; then
      tapx "DON'T ALLOW" && log "sysdialogs: اتقفل ديالوج الإشعارات بـ«DON'T ALLOW» ($k)" && sleep 2 && continue
    fi
    if grep -qF 'ALLOW' /tmp/ui.xml 2>/dev/null; then
      tapx "ALLOW" && log "sysdialogs: اتقفل ديالوج النظام بـ«ALLOW» ($k)" && sleep 2 && continue
    fi
    return 0
  done
  return 0
}
tapx() { # tapx <exact text> — الضغط بحدود العنصر من الشجرة، ولو مش موجود بيرجّع 1
  local xy
  xy=$(python3 - /tmp/ui.xml "$1" <<'PY' 2>/dev/null || true
import re,sys
want=sys.argv[2]
try: s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
except Exception: sys.exit(0)
for m in re.finditer(r'text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s):
    if m.group(1).strip()==want:
        x1,y1,x2,y2=map(int,m.groups()[1:]); print((x1+x2)//2,(y1+y2)//2); sys.exit(0)
PY
)
  [ -n "${xy:-}" ] || return 1
  adb shell input tap $xy >/dev/null 2>&1
  return 0
}

i=0
while [ "$i" -lt 6 ]; do
  sysdialogs
  dump
  if grep -qE "$TABRE" /tmp/ui.xml 2>/dev/null && ! grep -qE "$WELCOME_RE" /tmp/ui.xml 2>/dev/null; then
    log "english: شريط التابات ظاهر بعد $i محاولة — مفيش بوابة"
    break
  fi
  # (٢٩ ديسمبر) مفيش ضغطة بإحداثى ثابت خالص: ضغطة عميا هى اللى فتحت شاشة المجتمع فى رنّين.
  # بنعيد الـdump الأول (الشجرة بتتأخر عن الشاشة)، وبعدين ندوس «تخطّي» بحدودها من الشجرة بس.
  xy=""
  if grep -qE 'text="تخطّي"' /tmp/ui.xml 2>/dev/null; then
    xy=$(python3 - /tmp/ui.xml <<'PY' 2>/dev/null || true
import re,sys
try: s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
except Exception: sys.exit(0)
for m in re.finditer(r'text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s):
    if m.group(1).strip()=='تخطّي':
        x1,y1,x2,y2=map(int,m.groups()[1:]); print((x1+x2)//2,(y1+y2)//2); sys.exit(0)
PY
)
  fi
  if [ -z "${xy:-}" ]; then
    sleep 2; dump
    if grep -qE 'text="تخطّي"' /tmp/ui.xml 2>/dev/null; then
      xy=$(python3 - /tmp/ui.xml <<'PY' 2>/dev/null || true
import re,sys
try: s=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
except Exception: sys.exit(0)
for m in re.finditer(r'text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', s):
    if m.group(1).strip()=='تخطّي':
        x1,y1,x2,y2=map(int,m.groups()[1:]); print((x1+x2)//2,(y1+y2)//2); sys.exit(0)
PY
)
    fi
  fi
  if [ -z "${xy:-}" ]; then
    echo "::error::english: «تخطّي» مش في الشجرة ومفيش شريط تابات — مش بدوس على إحداثى ثابت · الشاشة: $(texts | tr '\n' '|' | cut -c1-250)" >&2
    log "HARD FAIL english: الشجرة مش وارية «تخطّي» ولا شريط التابات — مفيش ضغطة عميا · الشاشة: $(texts | tr '\n' '|' | cut -c1-250)"
    exit 1
  fi
  log "english: «تخطّي» في الشجرة عند ($xy) — بنضغطه (محاولة $((i+1))/6)"
  adb shell input tap $xy >/dev/null 2>&1
  sleep 3; i=$((i+1))
done

dump
if ! grep -qE "$TABRE" /tmp/ui.xml 2>/dev/null; then
  echo "::error::english: شريط التابات مش في الشجرة بعد ٦ محاولات — الشاشة: $(texts | cut -c1-200)" >&2
  log "HARD FAIL english: البوابة ما اتقفلتش — الشاشة: $(texts | cut -c1-200)"
  exit 1
fi
log "english: البوابة اتقفلت — بنسلّم لـwidgets-proof.sh"
exec bash scripts/widgets-proof.sh
