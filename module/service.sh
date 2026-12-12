#!/system/bin/sh
# Runs in late_start service mode on every boot. Installs the bundled APK and
# keeps the read-only engine available to the dashboard.
MODDIR=${0%/*}

# Wait until /data is truly ready (Magisk usually guarantees this; double safety).
i=0
while [ "$i" -lt 30 ]; do
  [ -x /data/adb/magisk/magisk ] || [ -d /data/adb/magisk ] && break
  sleep 2
  i=$((i+1))
done

# Install/update the bundled APK once per APK content. The APK is signed with
# the stable personal key configured in app/build.gradle.kts, so pm can update
# it in place without requiring an uninstall between module releases.
APK="$MODDIR/ZramSwapManager.apk"
APK_MARKER=/data/adb/zram-swap-manager-apk.sha256
if [ -f "$APK" ] && command -v sha256sum >/dev/null 2>&1; then
  APK_HASH=$(sha256sum "$APK" | awk '{print $1}')
  OLD_HASH=$(cat "$APK_MARKER" 2>/dev/null)
  if [ "$APK_HASH" != "$OLD_HASH" ]; then
    if pm install -r -d --user 0 "$APK" >/data/adb/zram-swap-manager-pm-install.log 2>&1; then
      printf '%s\n' "$APK_HASH" > "$APK_MARKER"
      chmod 0600 "$APK_MARKER"
    fi
  fi
fi

# Warm-up check: log one line so we can verify the engine runs after boot.
sh "$MODDIR/zswapmgr" log module_startup "service ready" >/dev/null 2>&1 || true
LOG=/data/adb/zram-swap-manager-boot.log
{
  echo "boot check: $(date)"
  sh "$MODDIR/zswapmgr" version
} > "$LOG" 2>&1
chmod 0640 "$LOG"

# v2+ TODO (see docs/roadmap.md): live logger (vmstat ring), applied settings,
# writeback/disk-swap control. M3 intentionally does nothing else.
