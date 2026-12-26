ui_print "- This module is only for ColorOS 17"
[ "$ARCH" = "arm64" ] || abort "! Only arm64 is supported"
[ "$API" -ge 37 ] || abort "! Android 17 (API 37) is required, found $API"
if [ ! -d /data/adb/modules/zygisksu ] && [ ! -d /data/adb/modules_update/zygisksu ]; then
  ui_print "! Zygisk Next was not found. The module does nothing without it."
fi
battery=$(dumpsys package com.oplus.battery 2>/dev/null | grep -m1 versionName | cut -d= -f2)
ui_print "- Battery version: ${battery:-unknown}"
[ "$battery" = "1.3.7" ] || ui_print "! Written for Battery 1.3.7. On other versions the tab may not appear."
ui_print "- Reboot, then open Settings > Battery"
