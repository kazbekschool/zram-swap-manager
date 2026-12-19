#!/system/bin/sh
# Replays the zram/swap settings saved with "apply at every boot" (boot.conf). Called by service.sh once boot has settled,
# after the stock zram setup has been recorded. Every value is validated again by `zswapmgr apply`.
MODDIR=${0%/*}
# Magisk runs module scripts in BusyBox standalone mode; the engine must run in the system shell with system tools first.
PATH=/system/bin:/system/xbin:$PATH
ENGINE_DIR=/data/adb/zram-swap-manager
BC=$ENGINE_DIR/boot.conf
LOG=/data/adb/zram-swap-manager-bootapply.log

[ -r "$BC" ] || exit 0
if [ -e "$ENGINE_DIR/disable-boot-apply" ]; then echo "apply at boot skipped: $ENGINE_DIR/disable-boot-apply exists" > "$LOG"; exit 0; fi

EN=""; A=""; ZM=""; SP=""; SM=""; PR=""; ZP=""
while IFS='=' read -r k v; do
  case "$k" in enabled) EN=$v;; algorithm) A=$v;; zramSizeMiB) ZM=$v;; swapPath) SP=$v;; swapSizeMiB) SM=$v;; swapPriority) PR=$v;; zramPriority) ZP=$v;; esac
done < "$BC"
[ "$EN" = 1 ] || exit 0

{
  echo "=== apply at boot $(date) ==="
  echo "settings: algorithm=$A zram=${ZM}MiB disk=${SM}MiB path=$SP priority=$PR"
  /system/bin/sh "$MODDIR/zswapmgr" apply --algorithm "$A" --zram-size-mib "$ZM" --swap-path "$SP" --swap-size-mib "$SM" --swap-priority "$PR" --zram-priority "${ZP:-100}" --confirm APPLY
  echo "rc=$?"
} > "$LOG" 2>&1
chmod 0640 "$LOG" 2>/dev/null
RC=$(sed -n 's/^rc=//p' "$LOG" | tail -n 1)
[ "$RC" = 0 ] || /system/bin/sh "$MODDIR/zswapmgr" log error "apply at boot failed (rc=$RC), see $LOG" >/dev/null 2>&1
exit 0
