#!/system/bin/sh
# Runs once at install time ( Magisk recovery shell ). M3: verification only, no runtime changes.
SKIPUNZIP=0

if [ "$ARCH" = "x86" ] || [ "$ARCH" = "x86_64" ]; then
  abort "ZRAM Swap Manager supports ARM devices only."
fi

ui_print "- ZRAM Swap Manager v0.1.0-M5.3 (validated ZRAM/swap control)"

# The zip should carry exec bits already; re-assert them just in case.
chmod 0750 "$MODPATH/zswapmgr" "$MODPATH/service.sh" "$MODPATH/uninstall.sh" "$MODPATH/customize.sh"
chown -R root:root "$MODPATH"

# Self-test: engine must print valid JSON with `version`.
OUT=$(sh "$MODPATH/zswapmgr" version 2>&1)
case "$OUT" in
  *'"name":"zswapmgr"'*) ui_print "- Engine self-test OK" ;;
  *) abort "Engine self-test failed: $OUT" ;;
esac
