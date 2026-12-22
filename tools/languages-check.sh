#!/bin/bash
# Goes through the app in each of LANGS with a picture of every screen, sent back as <language>-<screen>.png. It uses the
# debug build, whose words are the same, and changes the language while the app is in memory, as a person's settings do.
OUT=$1; shift; mkdir -p "$OUT/languages"
adb logcat -c
shot() { sleep 1; adb exec-out screencap -p > "$OUT/languages/$L-$1.png"; }
word() { python3 -c "import json,sys;w=json.load(open('app/src/main/assets/text-${L%-*}.json'));print({**w['words'],**w['ui']}[sys.argv[1]])" "$1"; }
# Where the thing with this id, text or spoken label is, tapped in its middle.
tap() {
  for i in 1 2 3 4 5 6; do
    adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb exec-out cat /sdcard/ui.xml > /tmp/ui.xml
    at=$(python3 - "$1" <<'P'
import re,sys,html
for n in re.findall(r"<node [^>]+>", open("/tmp/ui.xml", encoding="utf-8", errors="replace").read()):
    a = {k: html.unescape(v) for k, v in re.findall(r'([a-z-]+)="([^"]*)"', n)}
    if sys.argv[1] in (a.get("resource-id"), a.get("text"), a.get("content-desc")):
        x0, y0, x1, y1 = map(int, re.findall(r"\d+", a["bounds"])); print((x0 + x1) // 2, (y0 + y1) // 2); break
P
)
    [ -n "$at" ] && { adb shell input tap $at; sleep 1.5; return 0; }
    sleep 1.5
  done
  echo "$L: no $1"; shot "missing-${1//[^a-zA-Z0-9-]/_}"; return 1
}
start() { adb shell am start "$@" -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n co.humanome.app/.MainActivity > /dev/null; }
adb shell am force-stop co.humanome.app
for L in ${LANGS:-de es}; do
  # As new: each language sees the first quiz and the page that sells Pro.
  adb shell input keyevent HOME; adb shell pm clear co.humanome.app > /dev/null; sleep 1
  adb shell cmd locale set-app-locales co.humanome.app --user 0 --locales "$L"; sleep 1
  start; sleep 7; shot body
  tap search && adb shell input text femur && sleep 2 && shot search && tap "$(word 'Femur (left)')" && sleep 2 && shot part
  tap "$(word More)" 2>/dev/null && shot part-more
  tap layers && shot layers; adb shell input keyevent BACK; sleep 1
  tap tab-Practice && shot practice && tap start-first && sleep 3 && shot question && tap option-0 && sleep 1 && shot verdict; tap close-quiz
  tap tab-Library && shot library; tap tab-You && shot you; tap see-pro && sleep 3 && shot pro; tap back
  adb shell am force-stop co.humanome.app; start --ez pro true; sleep 6
  title=$(python3 -c "
import json;a=json.load(open('app/src/main/assets/atlas.json'));print(json.load(open('app/src/main/assets/text-${L%-*}.json'))['words'][next(s['title'] for s in a['sets'] if s['id']=='heart')])")
  # The keyboard of a device under test types plain letters only.
  tap tab-Practice; tap search-field; adb shell input text "$(python3 -c "import sys,unicodedata as u;print(u.normalize('NFD',sys.argv[1].replace('œ','oe')).encode('ascii','ignore').decode().split()[-1])" "$title")"; sleep 1; shot quiz-search
  tap set-heart
  shot quiz-levels; tap level-describe && sleep 3 && shot describe; tap close-quiz
  sh /tmp/send.sh part
done
adb shell cmd locale set-app-locales co.humanome.app --user 0 --locales ""
# What comes after starts as new again: a round answered here would hide the first quiz.
adb shell pm clear co.humanome.app > /dev/null
adb logcat -d | grep -E -A12 "FATAL EXCEPTION|Fatal signal|ANR in co.humanome" | head -40 > "$OUT/languages-crash.txt"
[ -s "$OUT/languages-crash.txt" ] && { echo "languages FAILED: it crashed"; head -6 "$OUT/languages-crash.txt"; } || echo "languages walked without a crash"
