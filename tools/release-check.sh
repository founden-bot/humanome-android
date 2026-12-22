#!/bin/bash
# Opens the shrunk release build, the one people get, and goes through its main screens: what the shrinker breaks shows
# only here. $1 is the folder whose files are sent back. Signed with a key made here, for this check alone.
OUT=$1; mkdir -p "$OUT/release-shots"
gradle -q :app:assembleRelease > "$OUT/release-apk.log" 2>&1 || { echo "release apk FAILED"; tail -20 "$OUT/release-apk.log"; exit 1; }
SIGN=$(ls "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -1)
[ -f /tmp/check.p12 ] || keytool -genkeypair -keystore /tmp/check.p12 -storetype PKCS12 -storepass checkcheck -alias check -keyalg RSA -keysize 2048 -dname CN=check > /dev/null 2>&1
cp app/build/outputs/apk/release/app-release-unsigned.apk /tmp/release.apk
"$SIGN" sign --ks /tmp/check.p12 --ks-pass pass:checkcheck /tmp/release.apk || { echo "signing FAILED"; exit 1; }
adb uninstall co.humanome.app > /dev/null 2>&1; adb install /tmp/release.apk > /dev/null || { echo "install FAILED"; exit 1; }
adb logcat -c
adb shell am start -W -n co.humanome.app/.MainActivity | grep -E "Status|TotalTime"
shot() { adb exec-out screencap -p > "$OUT/release-shots/$1.png"; }
# Where the thing with this id or text is, tapped in its middle.
tap() {
  for i in 1 2 3 4 5 6 7 8; do
    adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb exec-out cat /sdcard/ui.xml > /tmp/ui.xml
    at=$(python3 - "$1" <<'P'
import re,sys
for n in re.findall(r"<node [^>]+>", open("/tmp/ui.xml", encoding="utf-8", errors="replace").read()):
    a = dict(re.findall(r'([a-z-]+)="([^"]*)"', n))
    if sys.argv[1] in (a.get("resource-id"), a.get("text")):
        x0, y0, x1, y1 = map(int, re.findall(r"\d+", a["bounds"])); print((x0 + x1) // 2, (y0 + y1) // 2); break
P
)
    [ -n "$at" ] && { adb shell input tap $at; sleep 2; return 0; }
    sleep 2
  done
  echo "release: no $1"; shot "missing-$1"; return 1
}
sleep 8; shot body
tap search && adb shell input text femur && sleep 2 && shot search
tap "Femur (left)" && sleep 3 && shot femur
# Left with Back and opened again: the app lives on, its window is a new one.
adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 1
adb shell am start -n co.humanome.app/.MainActivity > /dev/null
for s in 1 2 3 4; do sleep $s; shot "reopened-$s"; echo "reopened $s: $(adb shell dumpsys window | grep -m1 mCurrentFocus | tr -d '\r')"; done
tap tab-Practice && tap start-first && sleep 3 && tap option-0 && shot quiz
# Turned in the middle of a round, and back: the round goes on where it was.
turn() { adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation "$1"; sleep 4; }
turn 1; shot quiz-turned; turn 0; shot quiz-upright
tap close-quiz; sleep 1
tap tab-You && tap see-pro && sleep 3 && shot pro
# Dark, on its side, and back from the home screen: the body has to be there each time.
tap back; tap tab-Body; sleep 1
adb shell cmd uimode night yes > /dev/null; sleep 4; shot dark; tap tab-Practice && shot dark-practice; tap tab-Body
adb shell input keyevent HOME; sleep 2; adb shell am start -n co.humanome.app/.MainActivity > /dev/null; sleep 3; shot back-again
adb shell cmd uimode night no > /dev/null; sleep 2
turn 1; shot turned; turn 0; shot upright
adb shell input keyevent HOME; sleep 2; adb shell am start -n co.humanome.app/.MainActivity > /dev/null; sleep 3; shot upright-back
# Every window is thrown away as it is left, as when memory runs short.
adb shell settings put global always_finish_activities 1
for i in 1 2 3; do adb shell input keyevent HOME; sleep 1; adb shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n co.humanome.app/.MainActivity > /dev/null; sleep 3; done; shot remade
adb shell settings put global always_finish_activities 0
adb shell dumpsys window displays | grep -m4 -iE "mCurrentRotation|DisplayCutout\{" | cut -c1-200
adb shell am force-stop co.humanome.app; adb shell am start -n co.humanome.app/.MainActivity > /dev/null; sleep 6; shot fresh
adb logcat -d | grep -E -A12 "FATAL EXCEPTION|Fatal signal|ANR in co.humanome" | head -40 > "$OUT/release-crash.txt"
[ -s "$OUT/release-crash.txt" ] && { echo "release FAILED: it crashed"; head -6 "$OUT/release-crash.txt"; } || echo "release walked without a crash"
