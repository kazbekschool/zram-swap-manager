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

# Install/update the bundled APK. The SHA marker is only an optimization: also
# verify that the package exists and that its versionName matches module.prop.
# This prevents a stale APK from surviving a module update or a failed pm call.
APK="$MODDIR/ZramSwapManager.apk"
APK_MARKER=/data/adb/zram-swap-manager-apk.sha256
PACKAGE=io.github.kazbekschool.zramswapmanager
PM_LOG=/data/adb/zram-swap-manager-pm-install.log
if [ -f "$APK" ] && command -v sha256sum >/dev/null 2>&1; then
  APK_HASH=$(sha256sum "$APK" | awk '{print $1}')
  OLD_HASH=$(cat "$APK_MARKER" 2>/dev/null)
  EXPECTED_VERSION=$(sed -n 's/^version=v//p' "$MODDIR/module.prop")
  INSTALLED_VERSION=$(dumpsys package "$PACKAGE" 2>/dev/null | sed -n 's/.*versionName=\([^ ]*\).*/\1/p' | head -n 1)
  PACKAGE_PRESENT=false
  pm path "$PACKAGE" >/dev/null 2>&1 && PACKAGE_PRESENT=true
  if [ "$APK_HASH" != "$OLD_HASH" ] || [ "$PACKAGE_PRESENT" != true ] || [ "$INSTALLED_VERSION" != "$EXPECTED_VERSION" ]; then
    {
      echo "=== ZramSwapManager APK install $(date) ==="
      echo "expected=$EXPECTED_VERSION installed=${INSTALLED_VERSION:-missing} packagePresent=$PACKAGE_PRESENT"
      echo "apkSha256=$APK_HASH previousMarker=$OLD_HASH"
      pm install -r --user 0 "$APK" || pm install -r -d --user 0 "$APK"
    } >"$PM_LOG" 2>&1
    if [ "$?" -eq 0 ]; then
      printf '%s\n' "$APK_HASH" > "$APK_MARKER"
      chmod 0600 "$APK_MARKER"
      sh "$MODDIR/zswapmgr" log module_update "APK installed version=$EXPECTED_VERSION" >/dev/null 2>&1 || true
    fi
  else
    printf 'APK already current: version=%s sha256=%s\n' "$INSTALLED_VERSION" "$APK_HASH" >"$PM_LOG"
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
