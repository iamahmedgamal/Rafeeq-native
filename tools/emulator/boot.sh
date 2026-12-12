#!/usr/bin/env bash
# Boots one emulator for the walk. Same shape as the web repo's boot script, trimmed to what this job needs: one
# image, one AVD, headless, and a hard failure if the device never answers.
set -euo pipefail
export PATH="${ANDROID_HOME:?}/platform-tools:${ANDROID_HOME}/emulator:${ANDROID_HOME}/cmdline-tools/latest/bin:$PATH"
export ANDROID_AVD_HOME="${RUNNER_TEMP:?}/rafeeq-avd"
export ANDROID_SERIAL=emulator-5554
image='system-images;android-34;google_apis;x86_64'
mkdir -p "$ANDROID_AVD_HOME"
echo "no" | avdmanager create avd -n rafeeq -k "$image" -d pixel_5 --force
"${ANDROID_HOME}/emulator/emulator" -avd rafeeq -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect \
  -no-snapshot -accel on > "$RUNNER_TEMP/emulator.log" 2>&1 &
adb wait-for-device
for i in $(seq 1 90); do
  booted=$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')
  [ "$booted" = "1" ] && break
  sleep 2
done
test "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" || { echo "::error::the emulator never finished booting"; tail -40 "$RUNNER_TEMP/emulator.log"; exit 1; }
adb shell input keyevent 82 || true
echo "booted: $(adb shell getprop ro.build.version.sdk | tr -d '\r')"
