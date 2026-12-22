#!/bin/bash
# What each lane does with a commit. $1 is the folder whose files are sent back.
OUT=$1
SDK=${ANDROID_HOME:-/usr/local/lib/android/sdk}; export ANDROID_HOME=$SDK
# One folder for the virtual device, named to both tools: avdmanager and the emulator otherwise look in different ones.
export ANDROID_AVD_HOME="$HOME/avd"; mkdir -p "$ANDROID_AVD_HOME"
export PATH="$SDK/platform-tools:$SDK/emulator:$SDK/cmdline-tools/latest/bin:$PATH"

errors() { grep -E "^e: |error:|FAILED|What went wrong|^\* |> .*(not|fail)|Exception" "$1" | head -80; }

build() {
  gradle -q :app:assembleDebug > "$OUT/debug.log" 2>&1 || { errors "$OUT/debug.log" > "$OUT/errors.txt"; tail -60 "$OUT/debug.log" >> "$OUT/errors.txt"; return 1; }
  sh /tmp/send.sh part
  gradle -q :app:testDebugUnitTest > "$OUT/tests.log" 2>&1; echo "unit tests: exit $?"
  gradle -q :app:bundleRelease :app:lintRelease > "$OUT/release.log" 2>&1; echo "release: exit $?"
  cp app/build/reports/lint-results-release.txt "$OUT/lint.txt" 2>/dev/null || gradle -q :app:lintRelease > /dev/null 2>&1
  cp app/build/outputs/bundle/release/app-release.aab "$OUT/" && ls -la "$OUT/app-release.aab"
  cp -r app/build/reports/lint-results-release.* "$OUT/" 2>/dev/null
  python3 - <<'P'
import glob, xml.etree.ElementTree as E
for f in glob.glob("app/build/test-results/testDebugUnitTest/*.xml"):
    s = E.parse(f).getroot(); print(s.get("name"), "tests", s.get("tests"), "failures", s.get("failures"), "errors", s.get("errors"))
    for c in s.iter("testcase"):
        for x in c.findall("failure"): print("  FAILED", c.get("name"), x.get("message"))
P
}

at() { echo "$(date -u +%T) $*"; }

# Starts the virtual device once a session. Says what it does, and gives up after four minutes instead of waiting for ever.
boot() {
  adb get-state > /dev/null 2>&1 && return 0
  at "getting the system image"
  yes 2>/dev/null | timeout 300 sdkmanager "emulator" "platform-tools" "system-images;android-36;google_apis;x86_64" > /tmp/sdk.log 2>&1; at "sdkmanager: exit $?"; tr "\r" "\n" < /tmp/sdk.log | tail -2
  local device=$1; avdmanager list device -c > /tmp/devices.txt 2>&1
  grep -qx "$device" /tmp/devices.txt || { at "no device $device among: $(grep -E 'pixel|medium' /tmp/devices.txt | tr '\n' ' ')"; device=$(grep -E "$2" /tmp/devices.txt | tail -1); }
  echo no | avdmanager create avd -f -n test -k "system-images;android-36;google_apis;x86_64" -d "$device" 2>&1 | tail -2
  printf 'hw.keyboard=yes\nhw.ramSize=4096\nhw.gpu.enabled=yes\n' >> "$ANDROID_AVD_HOME/test.avd/config.ini"
  nohup emulator -avd test -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -camera-back none > /tmp/emulator.log 2>&1 < /dev/null &
  local pid=$!
  at "emulator started as $device"
  for i in $(seq 120); do
    [ "$(timeout 5 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && { at "booted"; break; }
    kill -0 $pid 2>/dev/null || { at "the emulator ended"; tail -20 /tmp/emulator.log; return 1; }
    [ $i = 120 ] && { at "not booted in time"; tail -20 /tmp/emulator.log; return 1; }
    sleep 2
  done
  adb shell settings put system screen_off_timeout 1800000
  adb shell settings put secure show_ime_with_hard_keyboard 0
  adb shell settings put global heads_up_notifications_enabled 0
  adb shell svc power stayon true
  # The emulator's own home screen hangs now and then, and its message would cover the app. The checks read our own hangs from the log.
  adb shell settings put global hide_error_dialogs 1
  adb shell wm size
}

walk() {
  boot "$1" "$2" &
  gradle -q :app:assembleDebug :app:assembleDebugAndroidTest > "$OUT/debug.log" 2>&1; built=$?
  at "app and walk built: exit $built"; sh /tmp/send.sh part
  [ $built = 0 ] || { errors "$OUT/debug.log" > "$OUT/errors.txt"; tail -60 "$OUT/debug.log" >> "$OUT/errors.txt"; wait; return 1; }
  wait
  adb get-state > /dev/null 2>&1 || return 1
  # The release build first on the phone and last on the tablet, so what the shrinker breaks shows early.
  [ "$LANE" = phone ] && [ ! -f tools/walk-only ] && { bash tools/release-check.sh "$OUT"; sh /tmp/send.sh part; }
  [ -f tools/release-only ] && { [ "$LANE" = phone ] || bash tools/release-check.sh "$OUT"; return; }
  adb uninstall co.humanome.app > /dev/null 2>&1
  adb install -r -g app/build/outputs/apk/debug/app-debug.apk && adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
  adb shell settings put global sysui_demo_allowed 1
  demo() { adb shell am broadcast -a com.android.systemui.demo -e command "$@" > /dev/null; }
  demo enter; demo clock -e hhmm 0941; demo battery -e level 100 -e plugged false; demo network -e wifi show -e level 4 -e fully true; demo network -e mobile hide; demo notifications -e visible false
  case "$LANE" in store-*) bash tools/store-lane.sh "$OUT"; return ;; esac
  # tools/walk-only names the walks to do alone, for a quick look at one thing.
  [ -f tools/walk-only ] && TESTS=$(cat tools/walk-only)
  [ "$LANE" = phone ] && export LANGS="de es fr"; [ "$LANE" = tablet ] && export LANGS="nl it pt-BR"
  [ -f tools/walk-only ] || { bash tools/languages-check.sh "$OUT"; sh /tmp/send.sh part; }
  adb logcat -c
  for t in ${TESTS:-h_store a_bodyAndPart b_layers c_quiz d_findIt e_library f_proAndYou g_tutor j_onAsk}; do
    adb shell am instrument -w -e class "co.humanome.app.WalkTest#$t" co.humanome.app.test/androidx.test.runner.AndroidJUnitRunner > "$OUT/$t.txt" 2>&1
    grep -q "^OK" "$OUT/$t.txt" && echo "$t passed" || { echo "$t FAILED"; grep -m3 -E "Error|Exception" "$OUT/$t.txt"; }
    rm -rf "$OUT/shots"; adb pull -q /sdcard/Android/data/co.humanome.app/files/shots "$OUT/shots" > /dev/null 2>&1
    sh /tmp/send.sh part
  done
  adb logcat -d | grep -E "AndroidRuntime|Body  |FATAL|co.humanome.app.*(E|F) " | tail -80 > "$OUT/logcat.txt"
  sh /tmp/send.sh part
  [ "$LANE" = phone ] || [ -f tools/walk-only ] || bash tools/release-check.sh "$OUT"
}

case "$LANE" in
  build) build ;;
  phone|store-phone) walk pixel_8 '^pixel_[0-9]+$' ;;
  tablet|store-tablet) walk pixel_tablet 'ablet' ;;
esac
