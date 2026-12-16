#!/usr/bin/env bash
# Proof for the v7 prayer-adhan work, on a real emulator, with no claim that is not in a file here:
#
#   1. the upgrade path: install the pre-v7 build, record the v6 channels it created, then upgrade with the v7
#      build over it (same data, no pm clear) and record that the v6 channels are gone and the v7 channels carry
#      each prayer's own recording;
#   2. each of the five prayers fired through the app's own alarm receiver, one at a time, twice: the recorded
#      adhan path (RafeeqAdhanService plays res/raw/prayer_<prayer>.mp3) and the plain path (a notification on
#      that prayer's v7 channel), with the hierarchy, the shade screenshot, the service dump, the audio dump and
#      the logcat lines saved next to each one;
#   3. the md5 of every recording as it sits INSIDE the shipped apk, so "the right file" is a number, not a claim.
set -u
OUT=${OUT:-shots}
NEW_APK=$(ls app/build/outputs/apk/website/debug/*.apk | head -1)
OLD_APK=${OLD_APK:-/tmp/old.apk}
PKG=eg.rafeeq.app
mkdir -p "$OUT"

say() { echo "--- $*"; }
cap() { # cap <name> <command...>
  local name=$1; shift
  { echo "\$ $*"; "$@" 2>&1; echo; } > "$OUT/$name" || true
  echo "    wrote $OUT/$name"
}

ver() { adb shell dumpsys package $PKG 2>/dev/null | grep -m1 versionName | tr -d '\r'; }

say "old apk"; ls -l "$OLD_APK" || { echo "::error::no old apk"; exit 1; }
{ sha256sum "$OLD_APK" "$NEW_APK"; } | tee "$OUT/adhan-0-apk-hashes.txt"

# ---------------------------------------------------------------- 1. upgrade over an old install
say "install the pre-v7 build"
adb uninstall $PKG >/dev/null 2>&1 || true
adb install -r "$OLD_APK" 2>&1 | tail -2
for perm in android.permission.POST_NOTIFICATIONS android.permission.ACCESS_FINE_LOCATION android.permission.ACCESS_COARSE_LOCATION; do
  adb shell pm grant $PKG "$perm" >/dev/null 2>&1 || true
done
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || true
sleep 8
ver | tee "$OUT/adhan-1-old-version.txt"
adb shell dumpsys notification --noredact 2>/dev/null | grep -E "rafeeq_prayer|rafeeq_adhan" | sed 's/^ *//' | sort -u | tee "$OUT/adhan-1-old-channels.txt"
adb shell dumpsys notification --noredact 2>/dev/null | grep -A12 "rafeeq_prayer_voice_fajr_v6" | head -20 | tee -a "$OUT/adhan-1-old-channels.txt"

say "upgrade to v7 over it, no clear"
adb install -r "$NEW_APK" 2>&1 | tail -2
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || true
sleep 10
ver | tee "$OUT/adhan-2-new-version.txt"
adb shell dumpsys notification --noredact 2>/dev/null | grep -E "rafeeq_prayer|rafeeq_adhan" | sed 's/^ *//' | sort -u | tee "$OUT/adhan-2-upgraded-channels.txt"
for p in fajr dhuhr asr maghrib isha; do
  adb shell dumpsys notification --noredact 2>/dev/null | grep -A10 "rafeeq_prayer_voice_${p}_v7" | grep -E "rafeeq_prayer_voice_${p}_v7|sound=|importance=" | head -4 | tee -a "$OUT/adhan-2-upgraded-channels.txt"
done
adb shell dumpsys notification --noredact 2>/dev/null | grep -c "rafeeq_prayer_voice_.*_v6" | tee "$OUT/adhan-2-v6-left.txt"
adb shell screencap -p /sdcard/a2.png && adb pull /sdcard/a2.png "$OUT/adhan-2-upgraded-app.png" >/dev/null

# ---------------------------------------------------------------- 2. the five, one by one
fire() { # fire <Prayer> <arabic> <id>
  local P=$1 AR=$2 ID=$3 RAW="prayer_$(echo "$1" | tr 'A-Z' 'a-z')" CH="rafeeq_prayer_voice_$(echo "$1" | tr 'A-Z' 'a-z')_v7"
  local NOW PAST
  NOW=$(adb shell date +%s%3N | tr -d '\r')
  PAST=$((NOW - 3600000))
  say "$P — recorded adhan path (service plays res/raw/$RAW.mp3)"
  adb shell run-as $PKG am broadcast -n $PKG/.notif.AdhanAlarmReceiver \
    --ei adhan_alarm_id "$ID" --es prayer "$P" --el scheduled_at_millis "$NOW" \
    --es raw_name "$RAW" --es channel "$CH" --es title "حان الآن وقت أذان $AR" \
    --es sound_label "صوت $AR" 2>&1 | tail -2
  sleep 1
  { adb shell dumpsys activity services $PKG 2>/dev/null | grep -A8 "RafeeqAdhanService"; } | tee "$OUT/adhan-3-$P-service.txt"
  { adb shell dumpsys audio 2>/dev/null | grep -iE "player piid|RafeeqAdhan|$PKG" | tail -25; } > "$OUT/adhan-3-$P-audio.txt"
  { adb shell dumpsys media.audio_flinger 2>/dev/null | grep -iE "^ *[0-9]+ +Tracks|active|$PKG|48000|44100" | head -30; } > "$OUT/adhan-3-$P-audioflinger.txt"
  adb logcat -d -t 400 2>/dev/null | grep -iE "RafeeqAdhan|MediaPlayer|AudioTrack.*start" | tail -15 > "$OUT/adhan-3-$P-logcat.txt"
  sleep 4

  say "$P — plain path (a notification on the $CH channel)"
  adb shell run-as $PKG am broadcast -n $PKG/.notif.AdhanAlarmReceiver \
    --ei adhan_alarm_id "$((ID + 100))" --es prayer "$P" --el scheduled_at_millis "$PAST" \
    --es raw_name "$RAW" --es channel "$CH" --es title "حان الآن وقت أذان $AR" 2>&1 | tail -2
  sleep 2
  adb shell cmd statusbar expand-notifications >/dev/null 2>&1
  sleep 1
  adb shell screencap -p /sdcard/n.png && adb pull /sdcard/n.png "$OUT/adhan-4-$P-shade.png" >/dev/null
  adb shell uiautomator dump /sdcard/n.xml >/dev/null 2>&1; adb pull /sdcard/n.xml "$OUT/adhan-4-$P-shade.xml" >/dev/null 2>&1
  adb shell dumpsys notification --noredact 2>/dev/null | grep -B3 -A12 "حان الآن وقت أذان $AR" | head -40 > "$OUT/adhan-4-$P-posted.txt"
  adb shell cmd statusbar collapse >/dev/null 2>&1
  adb shell run-as $PKG am stopservice -n $PKG/.notif.RafeeqAdhanService >/dev/null 2>&1 || true
}

fire Fajr "الفجر" 9101
fire Dhuhr "الظهر" 9102
fire Asr "العصر" 9103
fire Maghrib "المغرب" 9104
fire Isha "العشاء" 9105

# ---------------------------------------------------------------- 3. the files inside the apk
say "md5 of each recording inside the shipped apk"
python3 - "$NEW_APK" > "$OUT/adhan-5-apk-raw-md5.txt" <<'PY'
import hashlib, sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
for n in sorted(z.namelist()):
    if n.startswith("res/") and "prayer_" in n:
        print(hashlib.md5(z.read(n)).hexdigest(), n, len(z.read(n)))
PY
cat "$OUT/adhan-5-apk-raw-md5.txt"

say "done"
