#!/system/bin/sh
for d in /data/user_de/0 /data/user/0; do
  rm -f "$d/com.oplus.battery/files/since_charge.log" "$d/com.oplus.battery/files/since_charge.guard"
done
