package io.github.onear233.misans.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.onear233.misans.data.ModuleEnvironment
import io.github.onear233.misans.data.RootRepository
import io.github.onear233.misans.data.WeightConfig
import io.github.onear233.misans.data.WeightPreset
import io.github.onear233.misans.data.WeightSlot
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val environment: ModuleEnvironment = ModuleEnvironment(),
    val savedConfig: WeightConfig = WeightConfig.DEFAULT,
    val draftConfig: WeightConfig = WeightConfig.DEFAULT,
    val offsetBaseConfig: WeightConfig = WeightConfig.DEFAULT,
    val globalOffset: Int = 0,
    val showAllWeights: Boolean = false,
    val rebootRequired: Boolean = false,
) {
    val hasUnsavedChanges: Boolean
        get() = draftConfig != savedConfig

    val activePreset: WeightPreset?
        get() = WeightPreset.entries.firstOrNull { it.config == draftConfig }
}

sealed interface UiEvent {
    data class ShowMessage(val message: String, val offerReboot: Boolean = false) : UiEvent
}

class MiSansViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = RootRepository()

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>()
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val env = repository.inspectEnvironment(getApplication<Application>().cacheDir)
            _uiState.update { state ->
                state.copy(
                    isLoading = false,
                    environment = env,
                    savedConfig = env.activeConfig,
                    draftConfig = env.activeConfig,
                    offsetBaseConfig = env.activeConfig,
                    globalOffset = 0,
                )
            }
        }
    }

    fun selectPreset(preset: WeightPreset) {
        _uiState.update { state ->
            state.copy(
                draftConfig = preset.config,
                offsetBaseConfig = preset.config,
                globalOffset = 0,
            )
        }
    }

    fun updateGlobalOffset(delta: Int) {
        val clampedDelta = delta.coerceIn(-80, 80)
        _uiState.update { state ->
            state.copy(
                globalOffset = clampedDelta,
                draftConfig = state.offsetBaseConfig.shifted(clampedDelta),
            )
        }
    }

    fun updateSlot(slot: WeightSlot, value: Int) {
        _uiState.update { state ->
            val updated = state.draftConfig.withSlot(slot, value)
            state.copy(
                draftConfig = updated,
                offsetBaseConfig = updated,
                globalOffset = 0,
            )
        }
    }

    fun stepSlot(slot: WeightSlot, delta: Int) {
        val current = _uiState.value.draftConfig.get(slot)
        updateSlot(slot, current + delta)
    }

    fun toggleShowAllWeights() {
        _uiState.update { it.copy(showAllWeights = !it.showAllWeights) }
    }

    fun resetToDefault() {
        selectPreset(WeightPreset.BALANCED)
        viewModelScope.launch {
            _events.emit(UiEvent.ShowMessage("已重置为推荐默认字重（点击保存后生效）"))
        }
    }

    fun saveConfig(rebootAfterSave: Boolean = false) {
        val state = _uiState.value
        if (!state.environment.rootGranted) {
            viewModelScope.launch {
                _events.emit(UiEvent.ShowMessage("未获取 Root 权限，请在 APatch 中授权后重试"))
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            val result = repository.saveConfig(state.draftConfig)
            result.onSuccess {
                _uiState.update { current ->
                    current.copy(
                        isSaving = false,
                        savedConfig = current.draftConfig,
                        offsetBaseConfig = current.draftConfig,
                        globalOffset = 0,
                        rebootRequired = true,
                        environment = current.environment.copy(
                            configSource = "用户持久配置 (${RootRepository.PERSISTENT_CONF})",
                            activeConfig = current.draftConfig,
                        ),
                    )
                }
                if (rebootAfterSave) {
                    rebootDevice()
                } else {
                    _events.emit(UiEvent.ShowMessage("字重配置已保存，重启后生效", offerReboot = true))
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isSaving = false) }
                _events.emit(UiEvent.ShowMessage(err.message ?: "保存失败"))
            }
        }
    }

    fun rebootDevice() {
        viewModelScope.launch {
            val result = repository.rebootDevice()
            result.onFailure { err ->
                _events.emit(UiEvent.ShowMessage(err.message ?: "无法重启设备"))
            }
        }
    }
}
