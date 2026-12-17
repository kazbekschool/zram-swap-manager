#!/system/bin/sh
# The priv-app lives inside the module overlay and disappears with it.
rm -f /data/adb/zram-swap-manager-bootapply.log /data/adb/zram-swap-manager-boot.log /data/adb/zram-swap-manager-cleanup.log
rm -f /data/adb/zram-swap-manager-apk.sha256 /data/adb/zram-swap-manager-pm-install.log /data/adb/zram-swap-manager-pm-uninstall.log
