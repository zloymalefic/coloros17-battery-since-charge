#!/usr/bin/env bash
# Takes screenshots on a running emulator.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p build/shots
adb install -r build/preview/preview.apk
adb shell wm size 1080x2376
adb shell wm density 480
adb logcat -c
shot() { # name, night yes|no, blocks, scroll 0|1, language, details true|false
  adb shell am force-stop io.github.sincecharge
  adb shell cmd uimode night "$2" > /dev/null
  adb shell am start -W -n io.github.sincecharge/.PreviewActivity --ei blocks "$3" \
    --es lang "${5:-en}" --ez details "${6:-false}" > /dev/null
  sleep 2
  if [ "$4" = 1 ]; then adb shell input swipe 540 1500 540 300 400; sleep 2; fi
  adb shell dumpsys window | grep mCurrentFocus | grep -q sincecharge
  adb exec-out screencap -p > "build/shots/$1.png"
}
shot day-light no 48 0
shot day-light-apps no 48 1
shot day-dark yes 48 0
shot short no 5 0
shot week no 300 0
shot details-light no 48 0 ru true
shot details-dark yes 48 0 ru true
shot details-dark-end yes 48 1 ru true
shot details-short no 3 0 en true
shot apps-dark-ru yes 48 1 ru
if adb logcat -d | grep -A20 'FATAL EXCEPTION'; then exit 1; fi
