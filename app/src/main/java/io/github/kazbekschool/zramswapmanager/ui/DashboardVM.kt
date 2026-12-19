package io.github.kazbekschool.zramswapmanager.ui

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.kazbekschool.zramswapmanager.data.DemoSource
import io.github.kazbekschool.zramswapmanager.data.EngineOperations
import io.github.kazbekschool.zramswapmanager.data.EngineStatus
import io.github.kazbekschool.zramswapmanager.data.RootEngineSource
import io.github.kazbekschool.zramswapmanager.data.SourceResult
import io.github.kazbekschool.zramswapmanager.data.StatusSource
import io.github.kazbekschool.zramswapmanager.data.SwapControlRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

const val DEFAULT_ENGINE_PATH = "/data/adb/modules/ZramSwapManager/zswapmgr"
const val PREFS_NAME = "zsm_prefs"
const val KEY_ENGINE_PATH = "engine_path"
const val KEY_SNAPSHOT_PATH = "snapshot_path"
const val KEY_SWAP_ALGORITHM = "swap_algorithm"
const val KEY_ZRAM_SIZE = "zram_size"
const val KEY_SWAP_PATH = "swap_path"
const val KEY_SWAP_SIZE = "swap_size"
const val KEY_SWAP_PRIORITY = "swap_priority"
const val DEFAULT_SWAP_PATH = "/data/adb/zram-swap-manager/swap/swapfile"
const val DEFAULT_SWAP_SIZE = "0"
const val DEFAULT_SWAP_PRIORITY = "10"
const val DEFAULT_ZRAM_PRIORITY = "100"

/** Priorities are explicit and non-negative (the kernel only takes 0..32767 explicitly); anything else falls back to the default. */
private fun prioOrDefault(v: String?, def: String): String = v?.trim()?.toIntOrNull()?.takeIf { it in 0..32767 }?.toString() ?: def
const val PROJECT_LOG_PATH = "/storage/emulated/0/ZRAM_and_SWAP_project.log"

enum class SourceMode { DEMO, ENGINE }

data class UiState(
    val mode: SourceMode = SourceMode.DEMO,
    val loading: Boolean = false,
    val result: SourceResult? = null,
    val enginePath: String = DEFAULT_ENGINE_PATH,
    val snapshotPath: String = "/data/adb/zram-swap-manager/snapshots/status.json",
    val algorithm: String = "lz4",
    val zramSizeMiB: String = "2048",
    val swapPath: String = "/data/adb/zram-swap-manager/swap/swapfile",
    val swapSizeMiB: String = "1024",
    val swapPriority: String = "10",
    val zramPriority: String = "100",
    val plan: String? = null,
    val applyInProgress: Boolean = false,
    val operationMessage: String? = null,
    val formEdited: Boolean = false,
    val persistBoot: Boolean = true,
    val logDir: String? = null,
    val logFile: String? = null,
)

class DashboardVM(private val demo: StatusSource, private val root: StatusSource, private val prefs: android.content.SharedPreferences?) : ViewModel() {
    private val _state = MutableStateFlow(UiState(
        enginePath = prefs?.getString(KEY_ENGINE_PATH, DEFAULT_ENGINE_PATH) ?: DEFAULT_ENGINE_PATH,
        snapshotPath = prefs?.getString(KEY_SNAPSHOT_PATH, "/data/adb/zram-swap-manager/snapshots/status.json") ?: "/data/adb/zram-swap-manager/snapshots/status.json",
        algorithm = prefs?.getString(KEY_SWAP_ALGORITHM, "lz4") ?: "lz4",
        zramSizeMiB = prefs?.getString(KEY_ZRAM_SIZE, "2048") ?: "2048",
        swapPath = prefs?.getString(KEY_SWAP_PATH, "/data/adb/zram-swap-manager/swap/swapfile") ?: "/data/adb/zram-swap-manager/swap/swapfile",
        swapSizeMiB = prefs?.getString(KEY_SWAP_SIZE, "1024") ?: "1024",
        swapPriority = prioOrDefault(prefs?.getString(KEY_SWAP_PRIORITY, "10"), DEFAULT_SWAP_PRIORITY),
    ))
    val state: StateFlow<UiState> = _state.asStateFlow()

    fun refresh() { val current = _state.value; if (current.loading) return; _state.value = current.copy(loading = true); viewModelScope.launch { val source = if (current.mode == SourceMode.DEMO) demo else root; val result = source.status(); _state.value = _state.value.copy(loading = false, result = result); if (current.mode == SourceMode.ENGINE && result is SourceResult.Ok && !_state.value.formEdited) _state.value = liveForm(result.status, _state.value); if (current.mode == SourceMode.ENGINE && result is SourceResult.Ok && _state.value.logDir == null) loadLogDir() } }
    fun toggleMode() { val next = if (_state.value.mode == SourceMode.DEMO) SourceMode.ENGINE else SourceMode.DEMO; _state.value = _state.value.copy(mode = next, result = null, plan = null, operationMessage = null); if (next == SourceMode.ENGINE) viewModelScope.launch { (root as? EngineOperations)?.log("root_mode", "enabled") }; refresh() }
    fun setSnapshotPath(path: String) { val v = path.trim(); if (v.isEmpty()) return; prefs?.edit()?.putString(KEY_SNAPSHOT_PATH, v)?.apply(); _state.value = _state.value.copy(snapshotPath = v) }
    fun writeTestMarker() { val ops = root as? EngineOperations ?: return; viewModelScope.launch { val r = ops.log("test_mark", "UI test marker"); _state.value = _state.value.copy(operationMessage = if (r.code == 0) "Тестовая отметка записана" else "Лог недоступен") } }
    fun saveSnapshot() { val ops = root as? EngineOperations ?: return; val path = _state.value.snapshotPath; viewModelScope.launch { val r = ops.snapshot(path); ops.log("snapshot", "result=${if (r.code == 0) "ok" else "error"}"); _state.value = _state.value.copy(operationMessage = if (r.code == 0) "Снимок сохранён: $path" else "Снимок отклонён: ${r.err}") } }
    fun runBenchmark() { val ops = root as? EngineOperations ?: return; viewModelScope.launch { val r = ops.benchmark(3); ops.log("benchmark", "result=${if (r.code == 0) "ok" else "error"}"); _state.value = _state.value.copy(operationMessage = if (r.code == 0) "Benchmark: ${r.out.trim()}" else "Benchmark недоступен: ${r.err}") } }
    /** The engine answers with JSON; show its human message instead of the raw object with long file paths. */
    private fun engineMessage(out: String): String =
        runCatching { Json.parseToJsonElement(out.trim()).jsonObject["message"]?.jsonPrimitive?.content }.getOrNull()
            ?: out.trim()

    /** What is running right now, expressed in the form's units (MiB, path, priority). */
    private fun liveForm(s: EngineStatus, cur: UiState): UiState {
        val z = s.zram
        val disk = s.swaps.firstOrNull { !it.name.contains("zram") }
        // What the user asked to keep at every boot wins over what happens to be running right now.
        val b = s.bootApply?.takeIf { it.enabled }
        return cur.copy(
            algorithm = b?.algorithm?.takeIf { it.isNotBlank() } ?: z?.compression?.current?.takeIf { it.isNotBlank() } ?: cur.algorithm,
            zramSizeMiB = b?.zramSizeMiB?.toString() ?: z?.diskSizeBytes?.takeIf { it > 0 }?.let { ((it + 524288L) / 1048576L).toString() } ?: cur.zramSizeMiB,
            swapPath = b?.swapPath?.takeIf { it.isNotBlank() } ?: disk?.name ?: cur.swapPath,
            swapSizeMiB = b?.swapSizeMiB?.toString() ?: disk?.let { ((it.sizeKb + 512L) / 1024L).toString() } ?: "0",
            swapPriority = prioOrDefault(b?.swapPriority?.toString() ?: disk?.priority?.toString(), DEFAULT_SWAP_PRIORITY),
            zramPriority = prioOrDefault(b?.zramPriority?.toString() ?: s.swaps.firstOrNull { it.name.contains("zram") }?.priority?.toString(), DEFAULT_ZRAM_PRIORITY),
        )
    }

    /** Edits are kept in the ViewModel, so they survive tab switches; a refresh never overwrites them. */
    fun updateForm(algorithm: String? = null, zram: String? = null, swapPath: String? = null, swapSize: String? = null, priority: String? = null, zramPriority: String? = null) {
        val s = _state.value
        _state.value = s.copy(
            algorithm = algorithm ?: s.algorithm,
            zramSizeMiB = zram ?: s.zramSizeMiB,
            swapPath = swapPath ?: s.swapPath,
            swapSizeMiB = swapSize ?: s.swapSizeMiB,
            swapPriority = priority ?: s.swapPriority,
            zramPriority = zramPriority ?: s.zramPriority,
            formEdited = true,
        )
    }

    fun setPersist(on: Boolean) { _state.value = _state.value.copy(persistBoot = on) }

    /** Stop re-applying the saved settings at boot (the stock zram comes back after the next reboot). */
    fun clearPersist() {
        val ops = root as? EngineOperations ?: return
        viewModelScope.launch {
            val r = ops.persistClear()
            _state.value = _state.value.copy(operationMessage = if (r.code == 0) "Автоприменение при загрузке отключено." else "Не удалось отключить автоприменение: ${r.err.ifBlank { r.out }}")
            refresh()
        }
    }

    fun resetFormToLive() {
        val st = (_state.value.result as? SourceResult.Ok)?.status ?: return
        _state.value = liveForm(st, _state.value).copy(formEdited = false)
    }

    private fun parseLogDir(out: String): Pair<String, String>? = runCatching {
        val o = Json.parseToJsonElement(out.trim()).jsonObject
        o["logDir"]!!.jsonPrimitive.content to o["logFile"]!!.jsonPrimitive.content
    }.getOrNull()

    fun loadLogDir() {
        val ops = root as? EngineOperations ?: return
        viewModelScope.launch {
            val r = ops.logDirGet()
            if (r.code == 0) parseLogDir(r.out)?.let { (d, f) -> _state.value = _state.value.copy(logDir = d, logFile = f) }
        }
    }

    /** Sets the log directory ("default" resets it); the engine copies the current log into the new folder. */
    fun applyLogDir(path: String) {
        if (_state.value.mode == SourceMode.DEMO) { _state.value = _state.value.copy(operationMessage = "Демо-режим не меняет папку логов"); return }
        val ops = root as? EngineOperations ?: return
        val v = path.trim()
        viewModelScope.launch {
            val r = ops.logDirSet(v)
            if (r.code == 0) {
                val o = runCatching { Json.parseToJsonElement(r.out.trim()).jsonObject }.getOrNull()
                val parsed = parseLogDir(r.out)
                val copied = o?.get("copied")?.jsonPrimitive?.content == "true"
                val note = o?.get("note")?.jsonPrimitive?.content.orEmpty()
                val tail = when {
                    copied -> ". Текущий лог скопирован."
                    note == "target-exists-not-overwritten" -> ". В новой папке лог уже есть, он не перезаписан."
                    note == "copy-failed" -> ". Копирование старого лога не удалось."
                    else -> "."
                }
                _state.value = _state.value.copy(
                    logDir = parsed?.first ?: _state.value.logDir,
                    logFile = parsed?.second ?: _state.value.logFile,
                    operationMessage = "Папка логов: ${parsed?.first ?: v}$tail",
                )
            } else {
                _state.value = _state.value.copy(operationMessage = "Папка логов не изменена: ${r.err.ifBlank { r.out }}")
            }
        }
    }

    fun setEnginePath(path: String) { val v = path.trim(); if (v.isEmpty()) return; prefs?.edit()?.putString(KEY_ENGINE_PATH, v)?.apply(); _state.value = _state.value.copy(enginePath = v) }
    fun setControlValues(algorithm: String, zram: String, path: String, swap: String, priority: String) { prefs?.edit()?.putString(KEY_SWAP_ALGORITHM, algorithm)?.putString(KEY_ZRAM_SIZE, zram)?.putString(KEY_SWAP_PATH, path)?.putString(KEY_SWAP_SIZE, swap)?.putString(KEY_SWAP_PRIORITY, priority)?.apply(); _state.value = _state.value.copy(algorithm = algorithm, zramSizeMiB = zram, swapPath = path, swapSizeMiB = swap, swapPriority = priority) }
    private fun request(): SwapControlRequest? = _state.value.let { runCatching { SwapControlRequest(it.algorithm, it.zramSizeMiB.toInt(), it.swapPath, it.swapSizeMiB.toInt(), it.swapPriority.toInt(), it.persistBoot, it.zramPriority.toInt()) }.getOrNull() }
    fun planControl() { if (_state.value.mode == SourceMode.DEMO) { _state.value = _state.value.copy(operationMessage = "Демо-режим не выполняет plan/apply"); return }; val ops = root as? EngineOperations ?: return; val req = request() ?: run { _state.value = _state.value.copy(operationMessage = "Проверьте числовые поля"); return }; viewModelScope.launch { val r = ops.plan(req); ops.log("plan", "result=${if (r.code == 0) "ok" else "error"}"); _state.value = _state.value.copy(plan = r.out.ifBlank { r.err }, operationMessage = if (r.code == 0) "План построен" else "План отклонён: ${r.err}") } }
    fun applyControl() { if (_state.value.mode == SourceMode.DEMO) { _state.value = _state.value.copy(operationMessage = "Демо-режим не выполняет apply"); return }; val ops = root as? EngineOperations ?: return; val req = request() ?: run { _state.value = _state.value.copy(operationMessage = "Проверьте числовые поля"); return }; _state.value = _state.value.copy(applyInProgress = true); viewModelScope.launch { val r = ops.apply(req); ops.log("apply", "result=${if (r.code == 0) "ok" else "error"}"); _state.value = _state.value.copy(applyInProgress = false, operationMessage = if (r.code == 0) "Применено: ${engineMessage(r.out)}" else "Apply не выполнен: ${r.err.ifBlank { r.out }}"); if (r.code == 0) { _state.value = _state.value.copy(formEdited = false); refresh() } } }
}

@Suppress("UNCHECKED_CAST")
class DashboardVMFactory(private val app: Application) : ViewModelProvider.Factory { override fun <T : ViewModel> create(modelClass: Class<T>): T { val prefs = app.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE); val path = { prefs.getString(KEY_ENGINE_PATH, DEFAULT_ENGINE_PATH) ?: DEFAULT_ENGINE_PATH }; return DashboardVM(DemoSource(app.assets), RootEngineSource(path), prefs) as T } }
