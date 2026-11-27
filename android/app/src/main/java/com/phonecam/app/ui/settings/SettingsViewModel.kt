package com.phonecam.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.phonecam.app.PhoneCamApplication
import com.phonecam.app.settings.Lens
import com.phonecam.app.settings.Resolution
import com.phonecam.app.settings.SettingsRepository
import com.phonecam.app.settings.StreamSettings
import com.phonecam.app.stream.CameraCatalog
import com.phonecam.app.stream.StreamController
import com.phonecam.app.stream.StreamPhase
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: StreamSettings = StreamSettings(),
    val resolutions: List<Resolution> = Resolution.entries,
    val fpsChoices: List<Int> = listOf(30),
    val lenses: List<Lens> = listOf(Lens.BACK),
)

class SettingsViewModel(
    private val repository: SettingsRepository,
    private val controller: StreamController,
    private val catalog: CameraCatalog,
) : ViewModel() {
    private val lenses = catalog.availableLenses()

    val uiState: StateFlow<SettingsUiState> =
        combine(repository.settings, controller.state) { settings, _ ->
            SettingsUiState(
                settings = settings,
                resolutions = catalog.resolutions(settings.lens),
                fpsChoices = catalog.fpsChoices(settings.lens),
                lenses = lenses,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    private val restartHints = Channel<Unit>(Channel.CONFLATED)

    /** Emits when a change needs a stream restart to take effect (the UI offers "Restart now"). */
    val restartNeeded: Flow<Unit> = restartHints.receiveAsFlow()

    private val isRunning: Boolean
        get() = controller.state.value.phase.let {
            it == StreamPhase.STARTING || it == StreamPhase.WAITING || it == StreamPhase.LIVE
        }

    fun setResolution(value: Resolution) = saveThenHint { repository.setResolution(value) }

    fun setFps(value: Int) = saveThenHint { repository.setFps(value) }

    fun setBitrateMbps(value: Int) = saveThenHint { repository.setBitrateMbps(value) }

    /** The lens switches live when it can, so it never needs the restart hint in that case. */
    fun setLens(value: Lens) {
        viewModelScope.launch {
            repository.setLens(value)
            if (isRunning && !controller.switchLens(value)) restartHints.send(Unit)
        }
    }

    fun setShowLatency(value: Boolean) {
        viewModelScope.launch { repository.setShowLatency(value) }
    }

    fun setMicrophone(value: Boolean) = saveThenHint { repository.setMicrophone(value) }

    fun setKeepScreenOn(value: Boolean) {
        viewModelScope.launch { repository.setKeepScreenOn(value) }
    }

    fun restartNow() = controller.restart()

    private fun saveThenHint(save: suspend () -> Unit) {
        viewModelScope.launch {
            save()
            if (isRunning) restartHints.send(Unit)
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as PhoneCamApplication).container
                SettingsViewModel(container.settingsRepository, container.streamController, container.cameraCatalog)
            }
        }
    }
}
