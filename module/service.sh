#!/system/bin/sh
# Runs in late_start service mode on every boot. M3: read-only, no settings applied.
MODDIR=${0%/*}

# Wait until /data is truly ready (Magisk usually guarantees this; double safety).
i=0
while [ "$i" -lt 30 ]; do
  [ -x /data/adb/magisk/magisk ] || [ -d /data/adb/magisk ] && break
  sleep 2
  i=$((i+1))
done

# Warm-up check: log one line so we can verify the engine runs after boot.
LOG=/data/adb/zram-swap-manager-boot.log
{
  echo "boot check: $(date)"
  sh "$MODDIR/zswapmgr" version
} > "$LOG" 2>&1
chmod 0640 "$LOG"

# v2+ TODO (see docs/roadmap.md): live logger (vmstat ring), applied settings,
# writeback/disk-swap control. M3 intentionally does nothing else.
