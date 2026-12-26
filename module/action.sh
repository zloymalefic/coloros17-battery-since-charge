#!/system/bin/sh
# Saves the log to Download, then offers to share its last lines. Nothing is sent by itself.
out=/sdcard/Download/since_charge_log.txt
{
  grep -E '^(version|versionCode)=' "${0%/*}/module.prop"
  echo "build: $(getprop ro.build.display.id)"
  dumpsys package com.oplus.battery | grep -m1 versionName
  grep '^version=' /data/adb/modules/zygisksu/module.prop
} > "$out" 2>&1
# One message has to fit into a chat, so the shared text is shorter than the file.
head=$(cat "$out" 2>/dev/null)
tail=
{
  for f in /data/user_de/0/com.oplus.battery/files/since_charge.log \
           /data/user/0/com.oplus.battery/files/since_charge.log; do
    [ -f "$f" ] || continue
    echo "== $f"
    cat "$f"
    [ -n "$tail" ] || tail=$(tail -c 3000 "$f")
  done
  echo "== logcat"
  logcat -d -s SinceCharge:V | tail -n 200
} >> "$out" 2>&1
[ -s "$out" ] || { echo "Could not write $out"; exit 1; }
echo "Saved: $out"
if am start -a android.intent.action.SEND -t text/plain -f 0x10000000 \
    --es android.intent.extra.SUBJECT "Since charge tab log" \
    --es android.intent.extra.TEXT "$head
$tail" > /dev/null 2>&1; then
  echo "Pick where to send it. Nothing is sent until you do."
else
  echo "The share menu did not open. Send the saved file instead."
fi
