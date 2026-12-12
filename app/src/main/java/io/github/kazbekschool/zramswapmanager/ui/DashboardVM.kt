package io.github.kazbekschool.zramswapmanager.ui

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.kazbekschool.zramswapmanager.data.DemoSource
import io.github.kazbekschool.zramswapmanager.data.EngineOperations
import io.github.kazbekschool.zramswapmanager.data.RootEngineSource
import io.github.kazbekschool.zramswapmanager.data.SourceResult
import io.github.kazbekschool.zramswapmanager.data.StatusSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

const val DEFAULT_ENGINE_PATH = "/data/adb/modules/ZramSwapManager/zswapmgr"
const val PREFS_NAME = "zsm_prefs"
const val KEY_ENGINE_PATH = "engine_path"
const val KEY_SNAPSHOT_PATH = "snapshot_path"

enum class SourceMode { DEMO, ENGINE }

data class UiState(
    val mode: SourceMode = SourceMode.DEMO,
    val loading: Boolean = false,
    val result: SourceResult? = null,
    val enginePath: String = DEFAULT_ENGINE_PATH,
    val snapshotPath: String = "/data/adb/zram-swap-manager/snapshots/status.json",
    val operationMessage: String? = null,
)

class DashboardVM(
    private val demo: StatusSource,
    private val root: StatusSource,
    private val prefs: android.content.SharedPreferences?,
) : ViewModel() {

    private val _state = MutableStateFlow(
        UiState(
            enginePath = prefs?.getString(KEY_ENGINE_PATH, DEFAULT_ENGINE_PATH) ?: DEFAULT_ENGINE_PATH,
            snapshotPath = prefs?.getString(KEY_SNAPSHOT_PATH, "/data/adb/zram-swap-manager/snapshots/status.json") ?: "/data/adb/zram-swap-manager/snapshots/status.json",
        ),
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    fun refresh() {
        val current = _state.value
        if (current.loading) return
        _state.value = current.copy(loading = true)
        viewModelScope.launch {
            val source = if (current.mode == SourceMode.DEMO) demo else root
            val result = source.status()
            _state.value = _state.value.copy(loading = false, result = result)
        }
    }

    fun toggleMode() {
        val next = if (_state.value.mode == SourceMode.DEMO) SourceMode.ENGINE else SourceMode.DEMO
        _state.value = _state.value.copy(mode = next, result = null)
        refresh()
    }

    fun setSnapshotPath(path: String) {
        val trimmed = path.trim()
        if (trimmed.isEmpty()) return
        prefs?.edit()?.putString(KEY_SNAPSHOT_PATH, trimmed)?.apply()
        _state.value = _state.value.copy(snapshotPath = trimmed)
    }

    fun saveSnapshot() {
        val ops = root as? EngineOperations ?: return
        val path = _state.value.snapshotPath
        viewModelScope.launch {
            val r = ops.snapshot(path)
            _state.value = _state.value.copy(operationMessage = if (r.code == 0) "Снимок сохранён: $path" else "Снимок отклонён: ${r.err}")
        }
    }

    fun runBenchmark() {
        val ops = root as? EngineOperations ?: return
        viewModelScope.launch {
            val r = ops.benchmark(3)
            _state.value = _state.value.copy(operationMessage = if (r.code == 0) "Benchmark: ${r.out.trim()}" else "Benchmark недоступен: ${r.err}")
        }
    }

    fun setEnginePath(path: String) {
        val trimmed = path.trim()
        if (trimmed.isEmpty()) return
        prefs?.edit()?.putString(KEY_ENGINE_PATH, trimmed)?.apply()
        _state.value = _state.value.copy(enginePath = trimmed)
    }
}

@Suppress("UNCHECKED_CAST")
class DashboardVMFactory(private val app: Application) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val prefs = app.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
        val path = { prefs.getString(KEY_ENGINE_PATH, DEFAULT_ENGINE_PATH) ?: DEFAULT_ENGINE_PATH }
        return DashboardVM(DemoSource(app.assets), RootEngineSource(path), prefs) as T
    }
}
