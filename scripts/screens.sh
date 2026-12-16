#!/usr/bin/env bash
# Cities first, stations under them — and does a CITY pick actually reach the companies' stations?
#   70-board-dark      the bus board; the «اختار محطة» field is read from this frame's pixels
#   71-from-cairo      «من» = القاهرة, picked the way a person does: type "cairo", take the city row
#   72-to-alexandria   «إلى» = الإسكندرية, typed "alexandria"
#   73-trips           «اعرض الرحلات» pressed; every text node of the board's answer
#   live-seats-log.txt every RafeeqLive line (operator + HTTP code + reply size)
set -uo pipefail

OUT=${OUT:-shots}
PKG=${PKG:-eg.rafeeq.app}
mkdir -p "$OUT"
REPORT="$OUT/report.txt"
: > "$REPORT"
log() { echo "[bus] $*" | tee -a "$REPORT"; }

W=$(adb shell wm size | tr -d '\r' | sed -n 's/.*Override size: \([0-9]*\)x.*/\1/p')
H=$(adb shell wm size | tr -d '\r' | sed -n 's/.*Override size: [0-9]*x\([0-9]*\).*/\1/p')
[ -z "${W:-}" ] && W=1080
[ -z "${H:-}" ] && H=2400
log "display ${W}x${H}"

dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1; }
shot() { adb shell screencap -p /sdcard/s.png && adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null; }
has() { grep -qF -- "$1" /tmp/ui.xml 2>/dev/null; }
tap_frac() {
  local x y
  x=$(awk -v w="$W" -v f="$1" 'BEGIN{printf "%d", w*f}')
  y=$(awk -v h="$H" -v f="$2" 'BEGIN{printf "%d", h*f}')
  adb shell input tap "$x" "$y"; sleep 1.2
}
tap_label() {
  dump
  local xy
  xy=$(python3 scripts/tap-label.py /tmp/ui.xml "$@" || true)
  [ -z "${xy:-}" ] && return 1
  set -- $xy
  adb shell input tap "$1" "$2"; sleep 1.5
  return 0
}
dismiss_intro() {
  local i
  for i in 1 2 3; do
    dump
    if has "فهمت"; then if tap_label "فهمت"; then sleep 1; continue; fi; fi
    return 0
  done
}
# every text node in the tree, with bounds — nothing filtered by where it sits on the screen
allnodes() {
  python3 - "$1" <<'PY' | tee -a "$REPORT"
import re, sys, xml.etree.ElementTree as ET
root = ET.parse('/tmp/ui.xml').getroot()
def b(n):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
    return tuple(map(int, m.groups())) if m else None
out = []
for n in root.iter('node'):
    hay = ((n.get('text') or '') + ' ' + (n.get('content-desc') or '')).strip()
    if not hay: continue
    out.append(f"{hay[:48]}{list(b(n)) if b(n) else ''}")
print(f"{sys.argv[1]}: {len(out)} text nodes")
print(" || ".join(out))
PY
}

adb wait-for-device
adb logcat -c >/dev/null 2>&1 || true
adb shell cmd uimode night yes >/dev/null 2>&1
adb shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 9
dump
for want in "تخطى دلوقتي" "يلا نبدأ"; do if has "$want"; then tap_label "$want" && sleep 1; fi; done

tap_frac 0.50 0.905
board=0
for i in 1 2 3; do
  dismiss_intro; dump
  if has "سوبر جيت والشركات"; then board=1; break; fi
  tap_label "سوبر جيت" || adb shell input swipe $((W / 2)) $((H * 7 / 10)) $((W / 2)) $((H * 45 / 100)) 300
  sleep 3
done
if [ "$board" != 1 ]; then log "SKIPPED (the bus board never came up)"; log done; exit 0; fi

# The board loads every company's station list on entry: «جارٍ تحميل المحطات…» is not a field yet, and a tap
# sent while it shows lands on nothing (run 49782446329 lost its «من» pick exactly there). Wait it out.
ready=no
for i in $(seq 1 12); do
  dump
  if has "اختار محطة" && ! has "جارٍ تحميل المحطات"; then ready=yes; break; fi
  sleep 5
done
log "board ready=${ready} after ${i} waits"
sleep 2
dump
shot 70-board-dark
allnodes 70-board-dark

# The city is taken from the list itself, not typed: the keyboard's autocorrect turns «cairo» into
# «Cairo's» on the runner, and a proof run must not depend on the IME's mood. Cities are the first rows now.
pick() { # pick <row label>
  local row="$1" i
  # The opened list grows downwards from the field, and the «إلى» field sits low enough that the list starts
  # below the fold: swipe the page up until the row is really in the tree before tapping it.
  for i in 1 2 3 4; do
    sleep 2
    dump
    if [ "$i" = 1 ]; then
      allnodes "picker-open-for-$row"
      # Pixels, not only the tree: a list that is composed but clipped away is invisible to a person too.
      shot "picker-open-for-$row"
    fi
    if tap_label "$row"; then
      sleep 2
      return 0
    fi
    adb shell input swipe $((W / 2)) $((H * 85 / 100)) $((W / 2)) $((H * 45 / 100)) 400
    sleep 2
  done
  log "row «$row» not in the picker's open list after ${i} swipes"
  return 1
}

# FIRST, the control: does the ARRIVAL picker have rows before anything is chosen? If it does here and is empty
# after «من» is picked, the departure choice is what empties it — a product bug, not the harness.
if tap_label "اختار محطة"; then
  sleep 3
  dump
  allnodes "arrival-before-any-pick"
  tap_label "اختار محطة" || true
  sleep 1
else
  log "could not open the arrival picker for the control dump"
fi

# «من» = القاهرة
if tap_label "اختار محطة"; then
  sleep 2
  if pick "القاهرة"; then
    dump
    shot 71-from-cairo
    allnodes 71-from-cairo
  fi
else
  log "SKIPPED 71-from-cairo (no «من» field)"
fi

# «إلى» = الإسكندرية
if tap_label "اختار محطة"; then
  sleep 2
  if pick "الإسكندرية"; then
    dump
    shot 72-to-alexandria
    allnodes 72-to-alexandria
  fi
else
  log "SKIPPED 72-to-alexandria (no «إلى» field)"
fi

# The button may sit below the fold; scroll until it is really in the tree, then press it.
found=no
for i in $(seq 1 8); do
  dump
  if has "اعرض الرحلات"; then found=yes; break; fi
  adb shell input swipe $((W / 2)) $((H * 85 / 100)) $((W / 2)) $((H * 35 / 100)) 400
  sleep 2
done
if [ "$found" = yes ]; then
  if tap_label "اعرض الرحلات"; then
    log "pressed اعرض الرحلات — waiting for the live answers"
    sleep 30
    dump
    shot 73-trips
    allnodes 73-trips
    # The board renders one screen of cards; the rest (the 23:00 trip among them) are below. Walk the board and
    # record every card's texts, so the times, seats and fares are read off the screen instead of assumed.
    for i in $(seq 1 10); do
      # Start the drag on the trips list itself (below the section header), not on the page background.
      adb shell input swipe $((W / 2)) $((H * 70 / 100)) $((W / 2)) $((H * 40 / 100)) 600
      sleep 4
      dump
      allnodes "trips-scroll-$i"
      shot "74-trips-scroll-$i"
    done
  else
    log "SKIPPED 73-trips (button present but not tappable)"
  fi
else
  log "SKIPPED 73-trips (اعرض الرحلات never came into view after 4 scrolls)"
fi

# Every live seat call writes its own line: operator + HTTP code + reply size (tag: RafeeqLive)
adb logcat -d -s RafeeqLive:* > "$OUT/live-seats-log.txt" 2>&1 || true
adb logcat -d -s RafeeqBus:* > "$OUT/bus-log.txt" 2>&1 || true
log done
exit 0
