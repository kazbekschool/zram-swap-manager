# ZRAM Swap Manager

Magisk-модуль + Android-приложение для управления zram и дисковым swap на
Xiaomi Redmi Note 8 Pro (begonia, Android 14, ядро 4.14).
Связанный проект: [miui-recents-magisk](https://github.com/kazbekschool/miui-recents-magisk).

**Текущий милестоун — M3: только чтение.** Приложение ничего не меняет на телефоне:
один root-запуск `sh <ENGINE_PATH> status`, разбор JSON, отрисовка.
Ни одной записи в `/sys`, `/proc`, sysprops. У APK **нет разрешения INTERNET** —
он физически не может ничего отправить из устройства.

## Где взять

| Что | Откуда |
|---|---|
| APK (debug) | Actions → последний успешный run → артефакт `app-debug-apk`; либо pre-release с тегом `v*` |
| Magisk-модуль | тот же run → артефакт `magisk-module-zip`; либо файл `ZramSwapManager-v*.zip` в pre-release |

Сборка полностью в GitHub Actions (`./gradlew testDebugUnitTest assembleDebug`).
Локально Gradle не нужен.

## Установка

1. Magisk → Install Module → выбрать `ZramSwapManager-*.zip` → перезагрузка.
   Модуль кладёт read-only движок `zswapmgr` в `/data/adb/modules/ZramSwapManager/`.
2. Поставить APK, открыть. По умолчанию показывается демо-дашборд (кнопка `ДЕМО`/`ROOT` справа сверху).
3. В режиме `ROOT` приложение выполнит `sh /data/adb/modules/ZramSwapManager/zswapmgr status`
   (запросит root в Magisk) и отрисует живые данные. Путь меняется в диалоге
   «Задать путь» (появляется, если движок не найден).

> Важно: `id` модуля и путь движка совпадают с исходной спекой M3
> (`…/modules/ZramSwapManager/zswapmgr`). Magisk допускает в `id` и верхний, и
> нижний регистр (regex `^[a-zA-Z][a-zA-Z0-9._-]+$`), так что путь из спеки валиден —
> единый трактат с тем, что уже может лежать в ветке Claude.

## Протокол движка

Единственный контракт — JSON схемы v1: см. [docs/engine-protocol.md](docs/engine-protocol.md),
пример — `app/src/main/assets/demo_status.json` (он же демо-данные и тестовый ресурс парсера).
Поле `capabilities` — то, ради чего существует M3: что реально читается на этом
прошивке из root-шелла. Поле `warnings` — лакуни.

## Диагностика на устройстве (P0-чеклист)

После первой установки: режим `ROOT` → вкладка «Сырые данные» → прислать этот JSON
(сюда/в Claude/в Manus). По нему закрываем:

1. доступность `/proc/meminfo`, `/proc/swaps`, `/sys/block/zram0/*` из root;
2. наличие `/proc/config.gz` и `CONFIG_ZRAM_WRITEBACK` (ставка v4 — writeback в файл на /data);
3. фактический приоритет/размер zram на вашем ROM;
4. `capabilities.*` — где движок спотыкается о SELinux/MIUI;
5. для v4: есть ли карта в гибридном слоте (`/proc/partitions`) — swap-файл на vfat/exfat
   невозмож в принципе, поэтому дисковый swap планируем как zram back_writeback.

## Структура

```
app/            Android-приложение (Kotlin, Compose, M3, kotlinx.serialization, libsu)
module/         содержимое Magisk-модуля: module.prop, zswapmgr, service.sh, customize.sh
.github/        ci.yml (сборка+артефакты), release.yml (pre-release по тегу v*)
docs/           протокол движка, roadmap
```

## Дорожная карта

[v1 — настройки](docs/roadmap.md) → v2 живой лог → v3 управление zram →
v4 дисковый swap (writeback). Каждый шаг — отдельный милестоун с белым списком
разрешённых записей.

## Ограничения M3

- Нет настроек, графиков истории, виджетов, boot-применения.
- Таймаут root-команды 5 с; зависший su-процесс дожидается своего возврата (поток-жертва) — осознанно.
- Подпись debug: для личного использования. Release-keystore — отдельное решение владельца.
