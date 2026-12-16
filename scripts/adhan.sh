#!/usr/bin/env bash
# Proof for the v7 prayer-adhan work, on a real emulator, with no claim that is not in a file here:
#
#   1. the upgrade path: install the build from BEFORE the v7 commit, record the v6 channels it created, then
#      upgrade with the v7 build over it (same data, no pm clear) and record that the v6 channels are gone and
#      the v7 channels carry each prayer's own recording;
#   2. each of the five prayers fired through the app's own AdhanAlarmReceiver, one at a time, twice: the recorded
#      adhan path (RafeeqAdhanService plays res/raw/prayer_<prayer>.mp3) and the plain path (a notification on
#      that prayer's v7 channel), with the service dump, the audio dump, the logcat lines, the shade screenshot,
#      the hierarchy and the notification dump saved next to each one;
#   3. the md5 of every recording as it sits INSIDE the shipped apk, so "the right file" is a number, not a claim.
#
# The receiver is not exported, so the broadcast is sent as the app's own uid (`run-as`), with --user 0: an `am`
# run under an app uid otherwise dies with "asks to run as user -1". Every attempt's full output is kept, so a
# refusal is a file in the artifact, not a silent no-op.
set -u
OUT=${OUT:-shots}
NEW_APK=$(ls app/build/outputs/apk/website/debug/*.apk | head -1)
OLD_APK=${OLD_APK:-/tmp/old.apk}
PKG=eg.rafeeq.app
mkdir -p "$OUT"

say() { echo "--- $*"; }
ver() { adb shell dumpsys package $PKG 2>/dev/null | grep -m1 versionName | tr -d '\r'; }
chans() { adb shell dumpsys notification --noredact 2>/dev/null | grep -E "NotificationChannel\{mId='rafeeq" | sed 's/^ *//' | sed 's/, mLights.*//' ; }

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
sleep 10
{ echo "version: $(ver)"; echo "v6 channels: $(chans | grep -c _v6)"; echo "v7 channels: $(chans | grep -c _v7)"; chans; } | tee "$OUT/adhan-1-old-channels.txt"

say "upgrade to v7 over it, no clear"
adb install -r "$NEW_APK" 2>&1 | tail -2
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || true
sleep 12
{ echo "version: $(ver)"
  echo "v6 channels left: $(chans | grep -c _v6)"
  echo "v7 channels: $(chans | grep -c _v7)"
  chans | grep _v7; } | tee "$OUT/adhan-2-upgraded-channels.txt"
adb shell screencap -p /sdcard/a2.png && adb pull /sdcard/a2.png "$OUT/adhan-2-upgraded-app.png" >/dev/null

# ---------------------------------------------------------------- 2. the five, one by one
send() { # send <logfile> <args...>
  local f=$1; shift
  { echo "\$ run-as $PKG am broadcast --user 0 $*"
    adb shell run-as $PKG am broadcast --user 0 "$@" 2>&1
    echo "exit=$?"
    echo "\$ adb shell am broadcast --user 0 $*"
    adb shell am broadcast --user 0 "$@" 2>&1 | tail -3
  } > "$f"
  echo "    $(grep -cE 'Broadcast completed|result=0' "$f") completions, $(grep -ciE 'SecurityException|Exception' "$f") exceptions -> $f"
}

fire() { # fire <Prayer> <arabic> <id>
  local P=$1 AR=$2 ID=$3
  local RAW="prayer_$(echo "$1" | tr 'A-Z' 'a-z')"
  local CH="rafeeq_prayer_voice_$(echo "$1" | tr 'A-Z' 'a-z')_v7"
  local NOW PAST TITLE
  NOW=$(adb shell date +%s%3N | tr -d '\r')
  PAST=$((NOW - 3600000))
  TITLE="حان الآن وقت أذان $AR"

  say "$P — recorded adhan path (RafeeqAdhanService plays res/raw/$RAW.mp3)"
  send "$OUT/adhan-3-$P-broadcast.txt" -n $PKG/.notif.AdhanAlarmReceiver \
    --ei adhan_alarm_id "$ID" --es prayer "$P" --el scheduled_at_millis "$NOW" \
    --es raw_name "$RAW" --es channel "$CH" --es title "$TITLE" --es sound_label "صوت $AR"
  sleep 2
  adb shell dumpsys activity services $PKG 2>/dev/null | grep -A10 "RafeeqAdhanService" > "$OUT/adhan-3-$P-service.txt"
  adb shell dumpsys audio 2>/dev/null | grep -E "piid|$PKG" | tail -20 > "$OUT/adhan-3-$P-audio.txt"
  adb shell dumpsys media.audio_flinger 2>/dev/null | grep -iE "Tracks of thread|active|$PKG|48000|44100" | head -30 > "$OUT/adhan-3-$P-audioflinger.txt"
  adb logcat -d -t 600 2>/dev/null | grep -iE "RafeeqAdhan|MediaPlayer.*$RAW|AudioTrack" | tail -20 > "$OUT/adhan-3-$P-logcat.txt"
  adb shell cmd statusbar expand-notifications >/dev/null 2>&1
  sleep 1
  adb shell screencap -p /sdcard/p.png && adb pull /sdcard/p.png "$OUT/adhan-3-$P-playing.png" >/dev/null
  adb shell cmd statusbar collapse >/dev/null 2>&1
  sleep 3

  say "$P — plain path (a notification on the $CH channel)"
  send "$OUT/adhan-4-$P-broadcast.txt" -n $PKG/.notif.AdhanAlarmReceiver \
    --ei adhan_alarm_id "$((ID + 100))" --es prayer "$P" --el scheduled_at_millis "$PAST" \
    --es raw_name "$RAW" --es channel "$CH" --es title "$TITLE"
  sleep 2
  adb shell cmd statusbar expand-notifications >/dev/null 2>&1
  sleep 1
  adb shell screencap -p /sdcard/n.png && adb pull /sdcard/n.png "$OUT/adhan-4-$P-shade.png" >/dev/null
  adb shell uiautomator dump /sdcard/n.xml >/dev/null 2>&1; adb pull /sdcard/n.xml "$OUT/adhan-4-$P-shade.xml" >/dev/null 2>&1
  adb shell dumpsys notification --noredact 2>/dev/null | grep -B2 -A14 "pkg=$PKG" | head -60 > "$OUT/adhan-4-$P-posted.txt"
  adb shell cmd statusbar collapse >/dev/null 2>&1
  adb shell run-as $PKG am stopservice --user 0 -n $PKG/.notif.RafeeqAdhanService >/dev/null 2>&1 || true
  sleep 1
}

fire Fajr "الفجر" 9101
fire Dhuhr "الظهر" 9102
fire Asr "العصر" 9103
fire Maghrib "المغرب" 9104
fire Isha "العشاء" 9105

say "how many of the five notifications are posted"
adb shell dumpsys notification --noredact 2>/dev/null | grep -E "حان الآن وقت أذان" | sed 's/^ *//' | sort -u | tee "$OUT/adhan-4-all-posted.txt"

# ---------------------------------------------------------------- 3. the files inside the apk
say "md5 of each recording inside the shipped apk"
python3 - "$NEW_APK" > "$OUT/adhan-5-apk-raw-md5.txt" <<'PY'
import hashlib, sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
for n in sorted(z.namelist()):
    if n.startswith("res/raw/") and "prayer_" in n:
        b = z.read(n)
        print(hashlib.md5(b).hexdigest(), n, len(b))
PY
cat "$OUT/adhan-5-apk-raw-md5.txt"

say "done"
