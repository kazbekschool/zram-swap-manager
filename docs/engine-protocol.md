# Протокол движка `zswapmgr` — схема v1

APK вызывает движок командой `sh <ENGINE_PATH> status` через root `su -c`
(таймаут 5 с) и ждёт **одну строку JSON**. Никаких сетевых каналов обмена.
`version` — JSON с инфо о движке.

## Железные правила

- Только чтение. Ни записи в `/sys`, `/proc`, sysprops, файлами, кроме логом boot-check в `/data/adb`.
- Отдавать JSON за < 2 с; поля-числа — числа, отсутствующие — дефолты, никогда не `null`.
- Не знает про MIUI/устройства: пишет, что нашёл; чего нет — кладёт в `warnings`.
- Изменения схемы — только bump `schema` (дефолт `1`). APK при неизвестной схеме показывает баннер обновления.

## Коды выхода
| код | смысл |
|---|---|
| 0 | JSON напечатан |
| 2 | неизвестная subcommand |

## Поля (schema v2)

| путь | тип | комментарий |
|---|---|---|
| `schema` | int | версия протокола |
| `engine` | obj | name/version/readOnly |
| `ts`, `uptimeS` | int | unix time, аптайм в секундах |
| `device` | obj | model/board/androidSdk/kernel/magisk |
| `ram` | obj | все значения kB (как в /proc/meminfo) |
| `zram.present` | bool | найден блочный узел zram |
| `zram.diskSizeBytes`, `backingDev`, `priority`, `ioActive` | | узел `/sys/block/zramN` |
| `zram.compression` | obj | `current` — алгоритм в квадратных скобках из `comp_algorithm`; `supported` — все алгоритмы ZRAM |
| `zram.mmStat` | obj | `origData`, `compData`, `memUsedTotal`, `memLimit`, `memUsedMax` — байты; `samePages`, `pagesCompacted`, `hugePages`, `hugePagesSince` — счётчики; `memLimit=0` значит без лимита |
| `swaps[]` | obj | name/type/sizeKb/usedKb/priority (kB) |
| `sysctls` | map | значения как строки |
| `kernelFeatures` | map | best-effort, если `capabilities.procConfig=false` |
| `capabilities` | map | **главное для диагностики**: что реально доступно из root-шелла |
| `warnings[]` | list | человекочитаемые лакуни источников |
| `raw` | map | свободные поля (shell и т.п.) |

## Пример

Реальный fixture Redmi Note 8 Pro: `docs/fixtures/redmi-note-8-pro-status.json`; ParserTest валидирует его поля.
См. `app/src/main/assets/demo_status.json` — он же тестовый ресурс парсера.
