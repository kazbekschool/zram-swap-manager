#!/system/bin/sh
# Runs in late_start service mode on every boot. The app itself is a priv-app
# provided by the module overlay, so nothing is installed here.
MODDIR=${0%/*}
# Magisk runs this script in BusyBox standalone mode (BusyBox applets instead of system tools): use the system shell/tools.
PATH=/system/bin:/system/xbin:$PATH
PACKAGE=io.github.kazbekschool.zramswapmanager
LOG=/data/adb/zram-swap-manager-boot.log
CLEAN_LOG=/data/adb/zram-swap-manager-cleanup.log

{
  echo "boot check: $(date)"
  /system/bin/sh "$MODDIR/zswapmgr" version
} > "$LOG" 2>&1
chmod 0640 "$LOG"
/system/bin/sh "$MODDIR/zswapmgr" log module_startup "service ready" >/dev/null 2>&1 || true

# Background, best effort: a leftover user-installed copy (/data/app) from the
# old pm-install scheme is removed once Android has finished booting, so the
# system priv-app version is the one that runs. Not needed on clean installs.
(
  i=0
  while [ "$(getprop sys.boot_completed)" != 1 ] && [ "$i" -lt 150 ]; do sleep 2; i=$((i+1)); done
  sleep 5
  # Remember the ROM's own zram setup once boot has settled (nothing has been applied yet this boot).
  sleep 20
  /system/bin/sh "$MODDIR/zswapmgr" stock save boot >/dev/null 2>&1 || true
  # Replay the settings the user chose to keep ("apply at every boot"), if any.
  /system/bin/sh "$MODDIR/bootapply.sh" >/dev/null 2>&1 || true
  # Re-apply the saved cached-process limit (it lives only in system_server memory).
  /system/bin/sh "$MODDIR/zswapmgr" proclimit boot >/dev/null 2>&1 || true
  case "$(pm path "$PACKAGE" 2>/dev/null | head -n 1)" in
    package:/data/app/*)
      {
        echo "=== cleanup $(date) ==="
        pm path "$PACKAGE"
        pm uninstall "$PACKAGE"
      } > "$CLEAN_LOG" 2>&1
      ;;
  esac
) >/dev/null 2>&1 </dev/null &
