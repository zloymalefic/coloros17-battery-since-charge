#!/system/bin/sh
# Exports the log to Download so that no terminal is needed.
out=/sdcard/Download/since_charge_log.txt
{
  grep -E '^(version|versionCode)=' "${0%/*}/module.prop"
  echo "build: $(getprop ro.build.display.id)"
  dumpsys package com.oplus.battery | grep -m1 versionName
  grep '^version=' /data/adb/modules/zygisksu/module.prop
  for f in /data/user_de/0/com.oplus.battery/files/since_charge.log \
           /data/user/0/com.oplus.battery/files/since_charge.log; do
    [ -f "$f" ] && { echo "== $f"; cat "$f"; }
  done
  echo "== logcat"
  logcat -d -s SinceCharge:V | tail -n 200
} > "$out" 2>&1
[ -s "$out" ] && echo "Saved: $out" || echo "Could not write $out"
