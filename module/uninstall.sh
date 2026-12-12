#!/system/bin/sh
if [ -f /data/adb/zram-swap-manager-apk.sha256 ]; then
  pm uninstall io.github.kazbekschool.zramswapmanager >/data/adb/zram-swap-manager-pm-uninstall.log 2>&1
  rm -f /data/adb/zram-swap-manager-apk.sha256
fi
rm -f /data/adb/zram-swap-manager-boot.log
rm -f /data/adb/zram-swap-manager-pm-install.log /data/adb/zram-swap-manager-pm-uninstall.log
