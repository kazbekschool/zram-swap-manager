#!/system/bin/sh
# Runs once at install time (Magisk installer). The control app is NOT installed
# with `pm install` any more: it ships inside the module as a systemless
# priv-app (system/priv-app/ZramSwapManager), so Package Manager is not needed.
SKIPUNZIP=0

if [ "$ARCH" = "x86" ] || [ "$ARCH" = "x86_64" ]; then
  abort "ZRAM Swap Manager supports ARM devices only."
fi

ui_print "- ZRAM Swap Manager v0.1.0-M5.15 (control app as system priv-app)"

PKG=io.github.kazbekschool.zramswapmanager
APK_DIR="$MODPATH/system/priv-app/ZramSwapManager"
[ -f "$APK_DIR/ZramSwapManager.apk" ] || abort "Bundled APK is missing: system/priv-app/ZramSwapManager/ZramSwapManager.apk"

set_perm_recursive "$MODPATH/system" 0 0 0755 0644
chmod 0750 "$MODPATH/zswapmgr" "$MODPATH/service.sh" "$MODPATH/uninstall.sh" "$MODPATH/bootapply.sh" 2>/dev/null
chown -R root:root "$MODPATH" 2>/dev/null

# A copy installed earlier with `pm install` (/data/app) would shadow or clash
# with the priv-app (different signature or version). Remove it if we can; if
# Package Manager is unavailable in this context, service.sh retries after boot.
if command -v pm >/dev/null 2>&1; then
  case "$(pm path "$PKG" 2>/dev/null | head -n 1)" in
    package:/data/app/*)
      ui_print "- Removing the old user-installed copy of the app"
      pm uninstall "$PKG" >/dev/null 2>&1 && ui_print "  done" || ui_print "  not removed now; will retry after boot"
      ;;
  esac
fi

# Self-test: engine must print valid JSON with `version`.
OUT=$(sh "$MODPATH/zswapmgr" version 2>&1)
case "$OUT" in
  *'"name":"zswapmgr"'*) ui_print "- Engine self-test OK" ;;
  *) abort "Engine self-test failed: $OUT" ;;
esac

ui_print "- Reboot to activate the system app."
