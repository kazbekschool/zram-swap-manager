#!/system/bin/sh
# Runs once at install time ( Magisk recovery shell ). M3: verification only, no runtime changes.
SKIPUNZIP=0

if [ "$ARCH" = "x86" ] || [ "$ARCH" = "x86_64" ]; then
  abort "ZRAM Swap Manager supports ARM devices only."
fi

ui_print "- ZRAM Swap Manager v0.1.0-M5.4.1 (validated ZRAM/swap control)"

# The zip should carry exec bits already; re-assert them just in case.
chmod 0750 "$MODPATH/zswapmgr" "$MODPATH/service.sh" "$MODPATH/uninstall.sh" "$MODPATH/customize.sh"
chown -R root:root "$MODPATH"

# Best-effort immediate APK install. Package Manager may not be ready in the
# installer context, so service.sh repeats the version/hash check after boot.
APK="$MODPATH/ZramSwapManager.apk"
APK_LOG=/data/adb/zram-swap-manager-pm-install.log
if [ -f "$APK" ] && command -v pm >/dev/null 2>&1; then
  mkdir -p /data/adb 2>/dev/null || true
  {
    echo "=== immediate APK install $(date) ==="
    pm install -r --user 0 "$APK" || pm install -r -d --user 0 "$APK"
  } >"$APK_LOG" 2>&1 || ui_print "- APK install deferred; service.sh will retry after boot"
fi

# Self-test: engine must print valid JSON with `version`.
OUT=$(sh "$MODPATH/zswapmgr" version 2>&1)
case "$OUT" in
  *'"name":"zswapmgr"'*) ui_print "- Engine self-test OK" ;;
  *) abort "Engine self-test failed: $OUT" ;;
esac
