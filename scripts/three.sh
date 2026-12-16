#!/usr/bin/env bash
# The three defects that had no evidence: the community card, the vault, and the very end of the mushaf.
#
# Every step writes a png AND a hierarchy, and every "not there" is written with the screen's own text list, so a
# skip in this run is a readable fact instead of "غير مثبت". The mushaf is walked to its last page by tapping
# «التالي» at the coordinates the hierarchy gives for it, and the loop stops only when the page indicator says
# «صفحة 604 من المصحف» — the number is read back, never assumed.
set -u
OUT=${OUT:-shots}; PKG=eg.rafeeq.app
mkdir -p "$OUT"
log() { echo "[three] $*"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
shot() { adb shell screencap -p /sdcard/s.png >/dev/null 2>&1; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; }
labels() { python3 - "$1" <<'PY'
import sys, re, xml.etree.ElementTree as ET
try: t = ET.parse(sys.argv[1])
except Exception: print(""); raise SystemExit
seen = []
for n in t.iter('node'):
    for k in ('text', 'content-desc'):
        v = (n.get(k) or '').strip()
        if v and v not in seen: seen.append(v)
print(" | ".join(seen))
PY
}
tap() { # tap <label...>
  local xy; xy=$(python3 scripts/tap-label.py /tmp/ui.xml "$@" 2>/dev/null || true)
  [ -n "${xy:-}" ] || return 1
  set -- $xy; adb shell input tap "$1" "$2"; return 0
}

adb wait-for-device
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1
sleep 8
dump
for want in "تخطى دلوقتي" "يلا نبدأ"; do
  if grep -qF "$want" /tmp/ui.xml 2>/dev/null; then tap "$want" && sleep 3 && dump && log "dismissed «$want»"; fi
done

# ---------------------------------------------------------------- 1. the home screen, and the community card
shot three-1-home
dump; cp /tmp/ui.xml "$OUT/three-1-home-hierarchy.xml" 2>/dev/null || true
labels /tmp/ui.xml > "$OUT/three-1-home-text.txt"
log "home text: $(cat "$OUT/three-1-home-text.txt")"

got_community=no
for attempt in 1 2 3; do
  dump
  if tap "اسأل مجرب"; then
    sleep 5; shot three-2-community
    dump; cp /tmp/ui.xml "$OUT/three-2-community-hierarchy.xml" 2>/dev/null || true
    labels /tmp/ui.xml > "$OUT/three-2-community-text.txt"
    log "community: $(cat "$OUT/three-2-community-text.txt")"
    got_community=yes
    adb shell input keyevent 4; sleep 2
    break
  fi
  # not on the visible part of home: scroll down and look again
  adb shell input swipe 585 1700 585 900 300; sleep 1.5
done
[ "$got_community" = yes ] || log "NOT FOUND: اسأل مجرب on home (text saved above)"

# ---------------------------------------------------------------- 2. the vault
got_vault=no
for attempt in 1 2 3; do
  dump
  if tap "الخزنة"; then
    sleep 4; shot three-3-vault
    dump; cp /tmp/ui.xml "$OUT/three-3-vault-hierarchy.xml" 2>/dev/null || true
    labels /tmp/ui.xml > "$OUT/three-3-vault-text.txt"
    log "vault: $(cat "$OUT/three-3-vault-text.txt")"
    got_vault=yes
    adb shell input keyevent 4; sleep 2
    break
  fi
  adb shell input swipe 585 1700 585 900 300; sleep 1.5
done
[ "$got_vault" = yes ] || log "NOT FOUND: الخزنة on home (text saved above)"

# ---------------------------------------------------------------- 3. the mushaf, to its last page
adb shell input swipe 585 1100 585 1900 300; sleep 1
dump
if tap "ورقك" || tap "المصحف"; then
  sleep 4; dump
  if tap "المصحف"; then sleep 4; dump; fi
  if tap "كمّل من هنا"; then sleep 4; dump; fi
  if tap "GOT IT"; then sleep 1; dump; log "dismissed the overlay"; fi
  labels /tmp/ui.xml > "$OUT/three-4-mushaf-start-text.txt"
  log "mushaf start: $(cat "$OUT/three-4-mushaf-start-text.txt")"
  # «التالي» centre from the hierarchy: x 681-771, y 2038-2102.
  NEXT_X=726; NEXT_Y=2070
  xy=$(python3 scripts/tap-label.py /tmp/ui.xml "التالي" 2>/dev/null || true)
  if [ -n "${xy:-}" ]; then set -- $xy; NEXT_X=$1; NEXT_Y=$2; fi
  log "التالي at $NEXT_X,$NEXT_Y"
  page=""
  for i in $(seq 1 40); do
    for j in $(seq 1 20); do adb shell input tap $NEXT_X $NEXT_Y; sleep 0.08; done
    sleep 0.8; dump
    page=$(grep -o "صفحة [0-9]* من المصحف" /tmp/ui.xml | head -1)
    log "after $((i * 20)) taps: ${page:-no page indicator}"
    case "$page" in *"صفحة 604"*) break;; esac
  done
  shot three-5-mushaf-last
  dump; cp /tmp/ui.xml "$OUT/three-5-mushaf-last-hierarchy.xml" 2>/dev/null || true
  labels /tmp/ui.xml > "$OUT/three-5-mushaf-last-text.txt"
  log "mushaf last: ${page:-no page indicator} | $(cat "$OUT/three-5-mushaf-last-text.txt")"
else
  log "NOT FOUND: the mushaf entry"
fi

log "done"
