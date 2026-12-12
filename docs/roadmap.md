# Roadmap

## M3 (этот релиз) — read-only
Дашборд из одного JSON + модуль с движком `zswapmgr`. Ни одной записи.

## v1 — настройки (после закрытия P0-диагностики)
Безопасные sysctl: `vm.swappiness`, `vm.vfs_cache_pressure`. Запись — только
через root exec движком, с white-list, никогда в /sys напрямую из APK.

## v2 — живой лог и boot-настройки
Кольцевой лог в `/dev/__properties__`-безопасной области (файл в `/data/adb`),
применение настроек в `post-fs-data.sh`.

## v3 — управление zram
Resize `disksize` (только когда zram не активен: swapoff → reset → размер → mkswap → swapon).
Отдельный экран «опасных» действий с подтверждением.

## v4 — дисковый swap / writeback
Классический swap-файл на microSD **не вариант**: слот у Redmi Note 8 Pro гибридный,
vfat/exfat swap не поддерживают, adoptable storage в MIUI мёртв. Рабочая ставка:
`back_writeback` zram в файл на /data (f2fs/ext4) через loop-устройство — при
`CONFIG_ZRAM_WRITEBACK=y` в ядре. Проверяется флагом `kernelFeatures.zramWriteback`
из схемы v1: если false — фича в UI не показывается вовсе.

## P0-диагностика (заполняется после первой установки на устройство)
Чек-лист — в README, раздел «Диагностика на устройстве».
