package io.github.kazbekschool.zramswapmanager.ui

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.kazbekschool.zramswapmanager.data.DemoSource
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

enum class SourceMode { DEMO, ENGINE }

data class UiState(
    val mode: SourceMode = SourceMode.DEMO,
    val loading: Boolean = false,
    val result: SourceResult? = null,
    val enginePath: String = DEFAULT_ENGINE_PATH,
)

class DashboardVM(
    private val demo: StatusSource,
    private val root: StatusSource,
    private val prefs: android.content.SharedPreferences?,
) : ViewModel() {

    private val _state = MutableStateFlow(
        UiState(
            enginePath = prefs?.getString(KEY_ENGINE_PATH, DEFAULT_ENGINE_PATH) ?: DEFAULT_ENGINE_PATH,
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
