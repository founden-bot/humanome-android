#!/bin/bash
# The store's pictures in every language of the app: WalkTest#i_pictures in each, sent back as store/<language>/<name>.png.
OUT=$1
for L in de es fr it nl pt-BR; do
  adb shell input keyevent HOME; adb shell pm clear co.humanome.app > /dev/null; sleep 1
  adb shell cmd locale set-app-locales co.humanome.app --user 0 --locales "$L"; sleep 1
  adb shell am instrument -w -e class "co.humanome.app.WalkTest#i_pictures" co.humanome.app.test/androidx.test.runner.AndroidJUnitRunner > "$OUT/store-$L.txt" 2>&1
  grep -q "^OK" "$OUT/store-$L.txt" && echo "$(date -u +%T) $L taken" || { echo "$(date -u +%T) $L FAILED"; grep -m3 -E "Error|Exception" "$OUT/store-$L.txt"; }
  mkdir -p "$OUT/store"; adb pull -q /sdcard/Android/data/co.humanome.app/files/shots "$OUT/store/$L" > /dev/null 2>&1
  adb shell cmd uimode night no > /dev/null
  sh /tmp/send.sh part
done
