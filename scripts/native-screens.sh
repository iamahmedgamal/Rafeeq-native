#!/usr/bin/env bash
# Walk eleven screens of the app on a booted emulator and capture each one.
#
# Every tap is found by the text or content description on the node, never by a hard-coded
# coordinate: a coordinate rots on the next layout change and the job then captures the wrong
# screen while still reporting success. A screen that cannot be reached is captured as it stands
# and named unreachable; the script always exits 0 so one missing screen never fails the run.
set -uo pipefail

OUT=${OUT:-shots}
PKG=${PKG:-eg.rafeeq.app}
mkdir -p "$OUT"
REPORT="$OUT/report.txt"
: > "$REPORT"

log() { echo "[shots] $*" | tee -a "$REPORT"; }

dump() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml 2>/dev/null > /tmp/ui.xml
}

# tap_any NEEDLE... — tap the node matching a needle, and only believe it when the screen changed.
#
# Every candidate is tried biggest first, and after each tap the hierarchy is compared with the one
# before it. A tap that changes nothing is a tap that hit a label which is not the control, and
# trying the next candidate is what stops the walk from photographing the screen it never left.
tap_any() {
  dump
  # A label in the bottom fifth of the page is under the tab bar or the assistant mark, and a tap
  # there lands on whatever is painted on top of it. The page is scrolled once to bring it up first.
  # Up to three scrolls: the home grid's last row sits under the tab bar and under the assistant
  # mark, and one short swipe is not always enough to bring a card into the band where a tap lands
  # on the card rather than on what is painted over it.
  local tries y0
  for tries in 1 2 3; do
    y0=$(python3 scripts/uifind.py /tmp/ui.xml "$@" | head -1 | awk '{print $2}')
    [ -z "${y0:-}" ] && break
    [ "$y0" -le $(( H_PX * 3 / 5 )) ] && break
    adb shell input swipe 540 $(( H_PX * 3 / 5 )) 540 $(( H_PX * 2 / 5 )) 250
    sleep 0.9
    dump
  done
  local before; before=$(md5sum < /tmp/ui.xml)
  local x y area
  while read -r x y area; do
    [ -z "${x:-}" ] && continue
    adb shell input tap "$x" "$y"
    # A screen transition takes longer than a beat, and a dump taken too early reads as "nothing
    # happened" while the app is still opening. Two looks, a second and a half apart, before the
    # candidate is called a miss.
    sleep 1.5
    dump
    if [ "$(md5sum < /tmp/ui.xml)" = "$before" ]; then
      sleep 1.5
      dump
    fi
    if [ "$(md5sum < /tmp/ui.xml)" != "$before" ]; then
      return 0
    fi
  done < <(python3 scripts/uifind.py /tmp/ui.xml "$@")
  return 1
}

settle() {
  # Wait for the window to stop changing, then a beat longer: a screenshot taken mid-transition
  # is a picture of a fade, not of a screen.
  adb shell uiautomator dump /sdcard/a.xml >/dev/null 2>&1
  local prev="" cur=""
  for _ in 1 2 3 4 5 6; do
    sleep 0.7
    adb shell uiautomator dump /sdcard/b.xml >/dev/null 2>&1
    cur=$(adb shell cat /sdcard/b.xml 2>/dev/null | md5sum)
    [ "$cur" = "$prev" ] && break
    prev=$cur
  done
  sleep 0.6
}

shot() { adb exec-out screencap -p > "$OUT/$1.png"; }

# go_home — back to the home tab from wherever we are, by the tab label, falling back to back presses.
go_home() {
  for _ in 1 2 3; do
    if tap_any "الرئيسية"; then settle; return 0; fi
    adb shell input keyevent KEYCODE_BACK; sleep 0.6
  done
  return 1
}

# reach LABEL... — from the home screen, tap each label in turn, scrolling the page when a label
# is not on it yet. Returns 0 when the last label was tapped.
reach() {
  go_home || true
  local label
  for label in "$@"; do
    local found=1
    for attempt in 1 2 3; do
      if tap_any "$label"; then found=0; break; fi
      # Walk the page to its end before trying again: a card in the last row is under the tab bar
      # until the page has actually scrolled, and one short swipe does not always get there.
      for _ in 1 2 3; do
        adb shell input swipe 540 $(( H_PX * 4 / 5 )) 540 $(( H_PX / 5 )) 300
        sleep 0.7
      done
      dump
    done
    [ "$found" -ne 0 ] && return 1
    settle
  done
  return 0
}

# capture NAME LABEL... — capture one screen; a screen that will not open is still captured.
capture() {
  local name=$1; shift
  if reach "$@"; then
    # A section opens behind its own first-run sheet on a fresh install. The sheet is not the screen,
    # so it is dismissed here rather than photographed: a picture of an intro card is a wrong picture
    # that still looks like a success.
    if tap_any "فهمت"; then settle; fi
    shot "$name"
    log "captured $name ($*)"
  else
    shot "${name}-unreachable"
    log "unreachable $name (could not find: $*; captured the device as it stands as ${name}-unreachable.png)"
  fi
}

adb wait-for-device
# Dark mode before anything is captured: the app is used in the dark theme, and an emulator boots light.
# The setting is read back and written into the report, so "it was dark" is a measured fact and not a hope.
adb shell cmd uimode night yes >/dev/null 2>&1
log "uimode: $(adb shell cmd uimode night 2>&1 | tr -d '\r')"
log "wm size: $(adb shell wm size | tr -d '\r')"
log "wm density: $(adb shell wm density | tr -d '\r')"
H_PX=$(adb shell wm size | tr -d '\r' | sed -n 's/.*Override size: [0-9]*x\([0-9]*\).*/\1/p')
[ -z "${H_PX:-}" ] && H_PX=$(adb shell wm size | tr -d '\r' | sed -n 's/.*Physical size: [0-9]*x\([0-9]*\).*/\1/p')
[ -z "${H_PX:-}" ] && H_PX=2532
log "page height used for the scroll rule: $H_PX px"

adb shell am force-stop "$PKG"
adb shell pm clear "$PKG" >/dev/null 2>&1
# Grant the runtime permissions the manifest asks for before the app starts. Left to itself the app
# raises the system dialog on first open, and a system dialog is drawn in the device's own language:
# the walk then never reaches a single screen and every shot is the same dialog.
for perm in android.permission.ACCESS_FINE_LOCATION android.permission.ACCESS_COARSE_LOCATION android.permission.POST_NOTIFICATIONS; do
  adb shell pm grant "$PKG" "$perm" >/dev/null 2>&1 || true
done
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1
sleep 6

# Onboarding and the permissions sheet stand between a fresh install and the app. Dismiss what is
# there by its own words, and do not insist: a screen that does not offer them is already past.
# The app's own sheet first, then anything the system put on top of it, in either language: a
# permission dialog is drawn in the device locale and would otherwise sit there forever.
for _ in 1 2 3 4 5 6 7 8 9 10 11 12; do
  if tap_any "يلا نبدأ" "تخطّي دلوقتي" "تخطي دلوقتي" "تخطّي" "تخطي" "موافق" "فهمت" "تمام" "التالي" "اسمح" "مش دلوقتي" "بعدين" \
              "WHILE USING THE APP" "ONLY THIS TIME" "Allow" "DON\'T ALLOW" "OK" "Got it"; then
    sleep 1.2
  else
    break
  fi
done
# If the app is not on screen at this point it either crashed or never started, and the frames that
# follow are pictures of the launcher. The log is kept beside them so the reason travels with them.
adb logcat -d > "$OUT/logcat.txt" 2>/dev/null || true
settle
shot "00-after-onboarding"
log "captured 00-after-onboarding (whatever the app opened on)"

# ONLY=name|label|label — capture one screen and stop. Used when one frame is owed on its own and
# the other ten are not worth the emulator time.
if [ -n "${ONLY:-}" ]; then
  IFS='|' read -r one_name one_labels <<< "$ONLY"
  # Relaunch rather than navigate home: go_home presses BACK when it cannot find the tab, and a BACK
  # from the home tab leaves the app on the launcher, where every later tap hits the app drawer.
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1
  # Long enough for the first frame to be drawn and the sheet's entrance animation to finish: taps sent
  # during that animation are swallowed, which is what left the sheet on screen in the earlier attempt.
  sleep 7
  # The setup sheet is a long scrolling page at a narrow width, and its buttons sit at its end: at
  # 320dp they are below the fold, so the sheet is scrolled to its end before anything is tapped.
  for _ in 1 2 3 4 5 6; do
    if tap_any "يلا نبدأ" "تخطي دلوقتي" "تخطّي" "تخطي" "موافق" "فهمت"; then sleep 1.5; else
      adb shell input swipe 540 $(( H_PX * 4 / 5 )) 540 $(( H_PX / 4 )) 300
      sleep 0.9
      dump
    fi
  done
  for _ in 1 2 3 4; do
    if tap_any "يلا نبدأ" "تخطي دلوقتي" "تخطّي" "تخطي" "موافق" "فهمت" "تمام"; then sleep 1; else break; fi
  done
  # Bring the grid up from under the tab bar before looking for the card: the last row is clipped at
  # the top of the page, and a tap there lands on the bar.
  adb shell input swipe 540 $(( H_PX * 3 / 4 )) 540 $(( H_PX / 3 )) 300
  sleep 1.2
  dump
  IFS='|' read -r -a one_set <<< "$one_labels"
  if tap_any "${one_set[@]}"; then
    # The section opens behind its own «فهمت» sheet on a fresh install, and the screen under it is
    # still drawing for a moment. Clear the sheet, give the screen a beat, and capture that.
    if tap_any "فهمت"; then sleep 1.5; fi
    # THEN=label|label opens a control on the screen itself before the shot, so the frame shows the
    # thing being judged rather than the screen with it collapsed.
    if [ -n "${THEN:-}" ]; then
      IFS='|' read -r -a then_set <<< "$THEN"
      for want in "${then_set[@]}"; do
        if tap_any "$want"; then sleep 1.2; else log "could not open: $want"; fi
      done
    fi
    settle
    sleep 1
    shot "$one_name"
    log "captured $one_name (${one_set[*]})"
  else
    shot "$one_name-unreachable"
    log "unreachable $one_name (${one_set[*]})"
  fi
  adb logcat -d > "$OUT/logcat-end.txt" 2>/dev/null || true
  log "done"
  exit 0
fi

capture "01-home"       "الرئيسية"
# The home grid's last row sits under the tab bar until the page scrolls, so the scrolled state is
# captured too: a frame of the unscrolled page cannot say whether that row ever comes clear.
go_home || true
for _ in 1 2 3; do adb shell input swipe 540 $(( H_PX * 4 / 5 )) 540 $(( H_PX / 5 )) 300; sleep 0.7; done
settle
shot "01b-home-scrolled"
log "captured 01b-home-scrolled (home scrolled to its end)"
capture "02-waraq"      "ورقك"
capture "03-transit"    "مواصلات"
capture "04-worship"    "صلاتك"
capture "05-account"    "حسابي"
capture "06-family"     "بيتك" "الأسرة" "العيلة"
capture "07-plans"      "حسابي" "الباقات"
capture "08-qibla"      "صلاتك" "القبلة"
capture "09-listen"     "صلاتك" "الاستماع"
capture "10-vault"      "الخزنة"
capture "11-expenses"   "مصروفاتك" "المصروفات" "مصروفاتي"

adb logcat -d > "$OUT/logcat-end.txt" 2>/dev/null || true
log "done"
exit 0
