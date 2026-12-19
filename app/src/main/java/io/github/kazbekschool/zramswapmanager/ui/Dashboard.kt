@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.kazbekschool.zramswapmanager.ui

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column as VColumn
import androidx.compose.foundation.layout.ColumnScope as VColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kazbekschool.zramswapmanager.core.Format
import io.github.kazbekschool.zramswapmanager.data.EngineStatus
import io.github.kazbekschool.zramswapmanager.data.Parser
import io.github.kazbekschool.zramswapmanager.data.SourceResult

private val String.orDash: String get() = if (isBlank()) "—" else this

private fun dash(s: String?): String = if (s.isNullOrBlank()) "—" else s

@Composable
fun DashboardScreen() {
    val app = LocalContext.current.applicationContext as Application
    val clipboard = LocalClipboardManager.current
    val vm: DashboardVM = viewModel(factory = DashboardVMFactory(app))
    val state by vm.state.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showPathDialog by remember { mutableStateOf(false) }
    var showApplyDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (state.result == null) vm.refresh()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ZRAM Swap Manager") },
                actions = {
                    TextButton(onClick = { vm.toggleMode() }) {
                        Text(if (state.mode == SourceMode.DEMO) "ДЕМО" else "ROOT")
                    }
                    IconButton(onClick = { vm.refresh() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Обновить")
                    }
                },
            )
        },
    ) { innerPadding ->
        VColumn(
            Modifier
                .padding(innerPadding)
                .fillMaxSize(),
        ) {
            state.result?.let { r ->
                StatusBanner(
                    result = r,
                    onEditPath = { showPathDialog = true },
                    onRetry = { vm.refresh() },
                    onCopy = { clipboard.setText(AnnotatedString(diagnosticText(r))) },
                )
            }
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            TabRow(selectedTabIndex = tab) {
                listOf("Обзор", "Детали", "Сырые данные", "Настройки").forEachIndexed { i, title ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(title) })
                }
            }
            val status = (state.result as? SourceResult.Ok)?.status
            ScrollableContent {
                when (tab) {
                    0 -> OverviewPane(status, state.mode, app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "—")
                    1 -> DetailsPane(status)
                    2 -> RawPane(
                        status = status,
                        onCopy = { status?.let { clipboard.setText(AnnotatedString(Parser.pretty(it))) } },
                    )
                    else -> SettingsPane(state, vm, onApply = { showApplyDialog = true })
                }
            }
        }
    }

    if (showPathDialog) {
        PathDialog(
            initial = state.enginePath,
            onDismiss = { showPathDialog = false },
            onSave = {
                vm.setEnginePath(it)
                showPathDialog = false
                vm.refresh()
            },
        )
    }
    if (showApplyDialog) {
        AlertDialog(
            onDismissRequest = { showApplyDialog = false },
            title = { Text("Подтвердить применение") },
            text = {
                VColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Будут выполнены реальные операции с root-доступом:")
                    Text("• временный swapoff активного zram и swapfile")
                    Text("• reset zram, смена алгоритма и disksize")
                    Text("• создание/пересоздание swapfile, chmod 600, mkswap и swapon")
                    Text("Swap будет временно отключён во время resize. Writeback автоматически не включается.", color = MaterialTheme.colorScheme.error)
                    val used = (state.result as? SourceResult.Ok)?.status?.swaps?.sumOf { it.usedKb } ?: 0
                    if (used > 0) Text("Предупреждение: сейчас используется ${Format.kbHuman(used)} swap.", color = MaterialTheme.colorScheme.error)
                    Text("План:\n${state.plan ?: "сначала нажмите «Показать план»"}", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(enabled = state.plan != null && !state.applyInProgress && state.mode == SourceMode.ENGINE, onClick = { showApplyDialog = false; vm.applyControl() }) { Text("ПРИМЕНИТЬ") } },
            dismissButton = { TextButton(onClick = { showApplyDialog = false }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun SettingsPane(state: UiState, vm: DashboardVM, onApply: () -> Unit) {
    var path by remember(state.snapshotPath) { mutableStateOf(state.snapshotPath) }
    val algorithm = state.algorithm
    val zram = state.zramSizeMiB
    val swapPath = state.swapPath
    val swapSize = state.swapSizeMiB
    val priority = state.swapPriority
    val zramPrio = state.zramPriority
    var logDirInput by remember(state.logDir) { mutableStateOf(state.logDir ?: "/storage/emulated/0") }
    val clipboard = LocalClipboardManager.current
    val status = (state.result as? SourceResult.Ok)?.status
    val supported = status?.zram?.compression?.supported.orEmpty()
    // Apply only makes sense when the form differs from what is running right now.
    val zramNow = status?.zram
    val zramMiB = zram.trim().toLongOrNull()
    val swapMiB = swapSize.trim().toLongOrNull()
    val prio = priority.trim().toLongOrNull()
    val zprio = zramPrio.trim().toLongOrNull()
    val zramSwapNow = status?.swaps?.firstOrNull { it.name.contains("zram") }
    val swapNow = status?.swaps?.firstOrNull { it.name == swapPath.trim() }
    val unchanged = zramNow != null && zramMiB != null && swapMiB != null && prio != null &&
        zramNow.compression?.current == algorithm.trim() &&
        kotlin.math.abs(zramNow.diskSizeBytes - zramMiB * 1048576L) <= 1048576L &&
        (swapMiB == 0L || (swapNow != null && kotlin.math.abs(swapNow.sizeKb - swapMiB * 1024L) <= 64L && swapNow.priority == prio)) &&
        zprio != null && zramSwapNow?.priority == zprio
    val liveAlg = zramNow?.compression?.current?.takeIf { it.isNotBlank() }
    val liveZramMiB = zramNow?.diskSizeBytes?.takeIf { it > 0 }?.let { (it + 524288L) / 1048576L }
    val diskNow = status?.swaps?.firstOrNull { !it.name.contains("zram") }
    val stock = status?.stock
    val stockAlg = stock?.algorithm?.takeIf { it.isNotBlank() }
    val zramSwap = status?.swaps?.firstOrNull { it.name.contains("zram") }
    val stockNote = stock?.takeIf { it.capturedAt > 0 }?.let {
        val src = when (it.source) { "boot" -> "при загрузке"; "apply" -> "перед первым Apply"; else -> "вручную" }
        "Сток запомнен $src, ${java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.getDefault()).format(java.util.Date(it.capturedAt * 1000L))}."
    }
    val stockMiB = stock?.zramBytes?.takeIf { it > 0 }?.let { ((it + 524288L) / 1048576L).toString() }
    val bootNow = status?.bootApply?.takeIf { it.enabled }
    val bootMatches = bootNow != null && zramMiB != null && swapMiB != null && prio != null &&
        bootNow.algorithm == algorithm.trim() && bootNow.zramSizeMiB == zramMiB && bootNow.swapSizeMiB == swapMiB &&
        (swapMiB == 0L || (bootNow.swapPath == swapPath.trim() && bootNow.swapPriority == prio)) && bootNow.zramPriority == zprio
    // Nothing to apply only when the running state AND (if "apply at boot" is ticked) the saved boot setting already match.
    val nothingToDo = unchanged && (!state.persistBoot || bootMatches)
    val needKb = (zramNow?.mmStat?.origData ?: 0L) / 1024L + 262144L
    val availKb = status?.ram?.availableKb ?: 0L
    val lowMemory = status != null && availKb > 0 && availKb < needKb
    SectionCard("Возможности и preflight", listOf(
        "SELinux enforcing" to Format.bool((state.result as? SourceResult.Ok)?.status?.preflight?.selinux?.enforcing),
        "Безопасно для apply" to Format.bool((state.result as? SourceResult.Ok)?.status?.preflight?.safeForApply),
        "Режим" to if (state.mode == SourceMode.DEMO) "демо: apply запрещён" else "root: управление доступно",
    ))
    Card(Modifier.fillMaxWidth()) { VColumn(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Снимок JSON / лог", style = MaterialTheme.typography.titleMedium)
        Text("Папка логов", style = MaterialTheme.typography.titleSmall)
        Text("Файл: ${state.logFile ?: PROJECT_LOG_PATH}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
        OutlinedTextField(logDirInput, { logDirInput = it }, label = { Text("Папка для логов") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.applyLogDir(logDirInput) }) { Text("Применить и скопировать лог") }
            TextButton(onClick = { vm.applyLogDir("default") }) { Text("По умолчанию") }
        }
        Text("Можно указывать /storage/emulated/0/…, карту памяти /storage/XXXX-XXXX/…, /sdcard/… или /data/adb/zram-swap-manager/…. Текущий лог копируется в новую папку; старый файл остаётся на месте.", style = MaterialTheme.typography.bodySmall)
        Text("Ограниченный append-log: только запуск, операции и результаты; stdout целиком не записывается.", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.writeTestMarker() }) { Text("Записать тестовую отметку") }
        }
        Text("Разрешены только /data/adb/.../snapshots/*.json или Download/ZramSwapManager/*.json.", style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(path, { path = it }, label = { Text("Путь") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.setSnapshotPath(path); vm.saveSnapshot() }) { Text("Сохранить снимок JSON") }
            Button(onClick = { vm.runBenchmark() }) { Text("Benchmark (3 s)") }
        }
        Text("Benchmark читает только /proc и zram sysfs, максимум 10 секунд; swap не отключается.", style = MaterialTheme.typography.bodySmall)
        Text("Управление ZRAM и disk swap", style = MaterialTheme.typography.titleMedium)
        Text("Алгоритмы из status: ${supported.joinToString().ifBlank { "нет данных" }}", style = MaterialTheme.typography.bodySmall)
        if (supported.isNotEmpty()) {
            AlgorithmDropdown(algorithm, supported) { vm.updateForm(algorithm = it) }
            if (algorithm.trim() !in supported) Text("«$algorithm» нет в списке ядра: Apply будет отклонён.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
        } else {
            OutlinedTextField(algorithm, { vm.updateForm(algorithm = it) }, label = { Text("Алгоритм") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("Список алгоритмов ядра недоступен (нет данных от движка): введите вручную.", style = MaterialTheme.typography.labelSmall)
        }
        FieldHint(liveAlg ?: "—", "Сток", stockAlg) { vm.updateForm(algorithm = it) }
        AlgorithmHelp(supported)
        OutlinedTextField(zram, { vm.updateForm(zram = it) }, label = { Text("ZRAM MiB (256..8192)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        FieldHint(liveZramMiB?.let { "$it MiB" } ?: "—", "Сток", stockMiB) { vm.updateForm(zram = it) }
        if (status != null && zramNow?.present == true && zramSwap == null) Text("Внимание: zram сейчас НЕ используется как swap. Повторите Apply или перезагрузите телефон (после перезагрузки вернётся штатный zram).", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
        OutlinedTextField(zramPrio, { vm.updateForm(zramPriority = it) }, label = { Text("Приоритет zram swap (0..32767, больше = раньше)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        FieldHint(zramSwap?.priority?.toString() ?: "—", "По умолчанию", DEFAULT_ZRAM_PRIORITY) { vm.updateForm(zramPriority = it) }
        stock?.let { Text("Сток ROM: приоритет ${it.zramSwapPriority} (автоматический). Важен порядок, а не число: zram должен быть выше disk swap.", style = MaterialTheme.typography.labelSmall) }
        stockNote?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
        OutlinedTextField(swapPath, { vm.updateForm(swapPath = it) }, label = { Text("Путь disk swap") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        FieldHint(diskNow?.name ?: "disk swap не настроен", "По умолчанию", DEFAULT_SWAP_PATH) { vm.updateForm(swapPath = it) }
        OutlinedTextField(swapSize, { vm.updateForm(swapSize = it) }, label = { Text("Disk swap MiB (0 = не нужен; 128..8192)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        FieldHint(diskNow?.let { "${(it.sizeKb + 512L) / 1024L} MiB" } ?: "нет", "По умолчанию", DEFAULT_SWAP_SIZE) { vm.updateForm(swapSize = it) }
        OutlinedTextField(priority, { vm.updateForm(priority = it) }, label = { Text("Приоритет disk swap (ниже, чем у zram)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        FieldHint(diskNow?.priority?.toString() ?: "—", "По умолчанию", DEFAULT_SWAP_PRIORITY) { vm.updateForm(priority = it) }
        Text("Swap используется от большего приоритета к меньшему. Поэтому zram (быстрый, в ОЗУ) должен быть выше disk swap: тогда диск включается только когда zram заполнен. Отрицательные приоритеты ядро явно не принимает, используйте числа от 0.", style = MaterialTheme.typography.labelSmall)
        Text("Disk swap 0 = менять только zram (рекомендуется). Значение больше нуля создаёт swap-файл; если файловая система (например f2fs на ядре 4.14) не принимает файл напрямую, используется loop-устройство.", style = MaterialTheme.typography.labelSmall)
        if (stock == null) Text("«Сток» — настройки ROM, которые модуль запоминает при загрузке; появятся после перезагрузки с этой версией модуля.", style = MaterialTheme.typography.labelSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.setControlValues(algorithm, zram, swapPath, swapSize, priority); vm.planControl() }) { Text("Показать план") }
            Button(enabled = state.plan != null && state.mode == SourceMode.ENGINE && !nothingToDo, onClick = onApply) { Text("Apply") }
        }
        TextButton(onClick = { vm.resetFormToLive() }) { Text("Подставить текущие значения") }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            androidx.compose.material3.Checkbox(checked = state.persistBoot, onCheckedChange = { vm.setPersist(it) })
            Text("Применять при каждой загрузке", style = MaterialTheme.typography.bodyMedium)
        }
        if (bootNow != null) {
            Text("Автоприменение включено: ${bootNow.algorithm}, zram ${bootNow.zramSizeMiB} МиБ, disk swap ${if (bootNow.swapSizeMiB == 0L) "нет" else "${bootNow.swapSizeMiB} МиБ"}.", style = MaterialTheme.typography.labelSmall)
            TextButton(onClick = { vm.clearPersist() }) { Text("Отключить автоприменение") }
        } else {
            Text("Автоприменение выключено: после перезагрузки вернётся штатный zram. Apply без галочки действует только до перезагрузки.", style = MaterialTheme.typography.labelSmall)
        }
        if (nothingToDo) Text("Параметры совпадают с тем, что работает сейчас: применять нечего.", style = MaterialTheme.typography.bodySmall)
        else if (lowMemory) Text("Сейчас свободной памяти (${Format.kbHuman(availKb)}) меньше, чем нужно для безопасной миграции zram (${Format.kbHuman(needKb)}): движок, скорее всего, отклонит Apply. Надёжнее применять сразу после перезагрузки.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        state.plan?.let { Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) }
        Text("Apply требует точного подтверждения APPLY; writeback не включается автоматически.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        state.operationMessage?.let { msg ->
            SelectionContainer { Text(msg, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) }
            TextButton(onClick = { clipboard.setText(AnnotatedString(msg)) }) { Text("Копировать сообщение") }
        }
    } }
}

/** Algorithm picker fed by the kernel's own list (/sys/block/zram0/comp_algorithm), so a typo is impossible. */
@Composable
private fun AlgorithmDropdown(value: String, options: List<String>, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text("Алгоритм сжатия") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor().fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { o -> DropdownMenuItem(text = { Text(o) }, onClick = { onSelect(o); expanded = false }) }
        }
    }
}

private data class AlgoRow(val name: String, val speed: String, val ratio: String, val cpu: String)

private val algoRows = listOf(
    AlgoRow("lzo", "Высокая", "Средняя", "Низкая"),
    AlgoRow("lzo-rle", "Высокая", "Средняя", "Низкая"),
    AlgoRow("lz4", "Очень высокая", "Низкая–средняя", "Очень низкая"),
    AlgoRow("zstd", "Средняя", "Очень высокая", "Средняя–высокая"),
    AlgoRow("deflate", "Низкая", "Высокая", "Высокая"),
)

/** Rule-of-thumb comparison; rows the running kernel does not offer are greyed out. */
@Composable
private fun AlgorithmHelp(supported: List<String>) {
    Text("Справка по алгоритмам", style = MaterialTheme.typography.labelLarge)
    val head = MaterialTheme.typography.labelSmall
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Алгоритм", style = head, modifier = Modifier.weight(1.1f))
        Text("Скорость сжатия", style = head, modifier = Modifier.weight(1.2f))
        Text("Степень сжатия", style = head, modifier = Modifier.weight(1.2f))
        Text("Нагрузка CPU", style = head, modifier = Modifier.weight(1.2f))
    }
    algoRows.forEach { r ->
        val on = r.name in supported
        val color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(r.name + if (on) "" else " (нет)", style = head, color = color, modifier = Modifier.weight(1.1f))
            Text(r.speed, style = head, color = color, modifier = Modifier.weight(1.2f))
            Text(r.ratio, style = head, color = color, modifier = Modifier.weight(1.2f))
            Text(r.cpu, style = head, color = color, modifier = Modifier.weight(1.2f))
        }
    }
    Text("Ориентировочно: результат зависит от данных и ядра. «нет» — этого алгоритма ядро не предлагает, выбрать его нельзя.", style = head)
}

/** Small caption under a field: what is running now, and a tappable default/stock value to put back. */
@Composable
private fun FieldHint(now: String, defaultLabel: String, defaultValue: String?, onUse: (String) -> Unit) {
    VColumn {
        Text("Сейчас: $now", style = MaterialTheme.typography.labelSmall)
        if (defaultValue != null) {
            Text(
                "$defaultLabel: $defaultValue  ↺ вернуть",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { onUse(defaultValue) },
            )
        } else {
            Text("$defaultLabel: пока нет данных", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun ScrollableContent(content: @Composable VColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    VColumn(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
private fun StatusBanner(
    result: SourceResult,
    onEditPath: () -> Unit,
    onRetry: () -> Unit,
    onCopy: () -> Unit,
) {
    when (result) {
        is SourceResult.Ok -> if (result.warnings.isNotEmpty()) {
            Banner(
                tone = Tone.Warn,
                title = "Предупреждения движка (${result.durationMs} мс)",
                body = result.warnings.joinToString("\n"),
                actions = { CopyButton(onCopy) },
            )
        }
        is SourceResult.NoRoot -> Banner(
            tone = Tone.Error,
            title = "Нет root-доступа",
            body = "Magisk не выдал root-шелл.\n\n${result.details}",
            actions = {
                CopyButton(onCopy)
                TextButton(onClick = onRetry) { Text("Повторить") }
            },
        )
        is SourceResult.EngineMissing -> Banner(
            tone = Tone.Error,
            title = "Движок не найден",
            body = "По пути ${result.path} нет zswapmgr. Установи Magisk-модуль или укажи путь вручную.",
            actions = {
                CopyButton(onCopy)
                TextButton(onClick = onEditPath) { Text("Задать путь") }
                TextButton(onClick = onRetry) { Text("Повторить") }
            },
        )
        is SourceResult.EngineFailed -> Banner(
            tone = Tone.Error,
            title = "Движок вернул код ${result.code}",
            body = result.stderr.ifBlank { "stderr пуст" },
            actions = {
                CopyButton(onCopy)
                TextButton(onClick = onRetry) { Text("Повторить") }
            },
        )
        is SourceResult.Timeout -> Banner(
            tone = Tone.Error,
            title = "Таймаут ${result.timeoutMs} мс",
            body = "Команда по ${result.path} не завершилась вовремя. Телефон не завис — это только чтение.",
            actions = {
                CopyButton(onCopy)
                TextButton(onClick = onRetry) { Text("Повторить") }
            },
        )
        is SourceResult.BadOutput -> Banner(
            tone = Tone.Error,
            title = "Некорректный JSON",
            body = result.error + "\n\n" + result.snippet,
            mono = true,
            actions = { CopyButton(onCopy) },
        )
        is SourceResult.IoFailed -> Banner(
            tone = Tone.Error,
            title = "Сбой root-шелла",
            body = result.message,
            actions = { CopyButton(onCopy) },
        )
    }
}

@Composable
private fun RowScope.CopyButton(onCopy: () -> Unit) {
    TextButton(onClick = onCopy) { Text("Копировать") }
}

private fun diagnosticText(result: SourceResult): String = when (result) {
    is SourceResult.Ok -> result.warnings.joinToString("\n")
    is SourceResult.NoRoot -> "Нет root-доступа\n${result.details}"
    is SourceResult.EngineMissing -> "Движок не найден: ${result.path}"
    is SourceResult.EngineFailed -> "Движок вернул код ${result.code}\n${result.stderr}"
    is SourceResult.Timeout -> "Таймаут ${result.timeoutMs} мс: ${result.path}"
    is SourceResult.BadOutput -> "${result.error}\n\n${result.snippet}"
    is SourceResult.IoFailed -> result.message
}

private enum class Tone { Error, Warn }

@Composable
private fun Banner(
    tone: Tone,
    title: String,
    body: String,
    mono: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val container = if (tone == Tone.Error) colors.errorContainer else colors.tertiaryContainer
    Surface(
        color = container,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        VColumn(Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            )
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth(), content = actions)
        }
    }
}

@Composable
private fun SectionCard(title: String, rows: List<Pair<String, String>>) {
    Card(Modifier.fillMaxWidth()) {
        VColumn(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            rows.forEach { (k, v) ->
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        k,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(v, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun OverviewPane(status: EngineStatus?, mode: SourceMode, appVersion: String) {
    if (status == null) {
        Text("Нет данных. Режим: ${if (mode == SourceMode.DEMO) "демо" else "root"}. Кнопка справа сверху — обновить.")
        return
    }
    val d = status.device
    SectionCard(
        "Устройство",
        listOf(
            "Приложение" to appVersion,
            "Модель" to (dash(d?.model)),
            "Платформа" to (dash(d?.board)),
            "Android API" to (d?.androidSdk?.toString() ?: "—"),
            "Ядро" to (dash(d?.kernel)),
            "Magisk" to (dash(d?.magisk)),
            "Движок" to (dash(status.engine?.version)),
            "Аптайм" to Format.uptime(status.uptimeS),
            "Снимок" to Format.epoch(status.ts),
        ),
    )
    val ram = status.ram
    if (ram == null) {
        SectionCard("RAM", listOf("Источник" to "нет данных (/proc/meminfo не прочитан)"))
    } else {
        val used = (ram.totalKb - ram.availableKb).coerceAtLeast(0)
        SectionCard(
            "Память",
            listOf(
                "Всего" to Format.kbHuman(ram.totalKb),
                "Используется (total − available)" to "${Format.kbHuman(used)} · ${Format.percent(used, ram.totalKb)}",
                "Доступно" to Format.kbHuman(ram.availableKb),
                "Free" to Format.kbHuman(ram.freeKb),
                "Buffers + Cached" to Format.kbHuman(ram.buffersKb + ram.cachedKb),
                "Dirty" to Format.kbHuman(ram.dirtyKb),
            ),
        )
    }
    val z = status.zram
    if (z == null || !z.present) {
        SectionCard("ZRAM", listOf("zram" to "не обнаружен в /sys/block"))
    } else {
        val mm = z.mmStat
        val rows = mutableListOf(
            "disksize" to Format.bytesHuman(z.diskSizeBytes),
            "backing_dev" to z.backingDev.orDash,
            "приоритет" to z.priority.toString(),
            "io_active" to Format.bool(z.ioActive),
            "алгоритм сжатия" to (z.compression?.current ?: "нет данных"),
            "доступные алгоритмы" to (z.compression?.supported?.joinToString(", ") ?: "нет данных"),
        )
        if (mm != null) {
            rows += listOf(
                "Сжато" to "${Format.bytesHuman(mm.origData)} → ${Format.bytesHuman(mm.compData)} (${Format.compRatio(mm.origData, mm.compData)})",
                "Память zram" to Format.bytesHuman(mm.memUsedTotal),
                "Лимит памяти" to if (mm.memLimit == 0L) "без лимита" else Format.bytesHuman(mm.memLimit),
                "Память zram (max)" to Format.bytesHuman(mm.memUsedMax),
                "Same pages" to mm.samePages.toString(),
                "Упаковано страниц" to mm.pagesCompacted.toString(),
                "Huge pages" to mm.hugePages.toString(),
                "Huge pages since" to mm.hugePagesSince.toString(),
            )
        } else {
            rows += "mm_stat" to "не прочитан"
        }
        SectionCard("ZRAM", rows)
    }
    val swapSize = status.swaps.sumOf { it.sizeKb }
    val swapUsed = status.swaps.sumOf { it.usedKb }
    val swapRows = mutableListOf(
        "Всего swap" to Format.kbHuman(swapSize),
        "Занято" to "${Format.kbHuman(swapUsed)} · ${Format.percent(swapUsed, swapSize)}",
    )
    status.swaps.forEach { swapRows += it.name to "${Format.kbHuman(it.usedKb)} / ${Format.kbHuman(it.sizeKb)} (prio ${it.priority})" }
    if (status.swaps.isEmpty()) swapRows += "Активных swap" to "нет"
    SectionCard("Swap", swapRows)
}

@Composable
private fun DetailsPane(status: EngineStatus?) {
    if (status == null) {
        Text("Нет данных для деталей.")
        return
    }
    SectionCard(
        "Sysctls",
        if (status.sysctls.isEmpty()) listOf("—" to "пусто") else status.sysctls.map { it.key to it.value },
    )
    SectionCard(
        "Возможности ядра (best-effort)",
        if (status.kernelFeatures.isEmpty()) listOf("—" to "пусто")
        else status.kernelFeatures.map { it.key to Format.bool(it.value) },
    )
    SectionCard(
        "Что доступно движку (capabilities)",
        if (status.capabilities.isEmpty()) listOf("—" to "пусто")
        else status.capabilities.map { it.key to Format.bool(it.value) },
    )
    if (status.warnings.isNotEmpty()) {
        SectionCard("Warnings от движка", status.warnings.mapIndexed { i, w -> "${i + 1}." to w })
    }
}

@Composable
private fun RawPane(status: EngineStatus?, onCopy: () -> Unit) {
    if (status == null) {
        Text("Сырого JSON пока нет — переключись в рабочий режим и обнови.")
        return
    }
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        VColumn {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onCopy) { Text("Копировать JSON") }
            }
            Text(
                Parser.pretty(status),
                Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

@Composable
private fun PathDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Путь к движку") },
        text = {
            VColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Ожидается скрипт zswapmgr (после установки Magisk-модуля):")
                Text(DEFAULT_ENGINE_PATH, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(text, { text = it }, label = { Text("Путь") }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
