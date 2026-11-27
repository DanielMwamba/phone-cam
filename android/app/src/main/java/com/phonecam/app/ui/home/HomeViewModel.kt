package com.phonecam.app.ui.home

import android.graphics.SurfaceTexture
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.phonecam.app.PhoneCamApplication
import com.phonecam.app.settings.Lens
import com.phonecam.app.settings.SettingsRepository
import com.phonecam.app.settings.StreamSettings
import com.phonecam.app.stream.CameraCatalog
import com.phonecam.app.stream.StreamController
import com.phonecam.app.stream.StreamPhase
import com.phonecam.app.stream.StreamState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val stream: StreamState = StreamState(),
    val settings: StreamSettings = StreamSettings(),
    /** To type in OBS for Wi-Fi (USB needs none). Null for the first instant after install. */
    val pairingCode: String? = null,
    val canSwitchLens: Boolean = false,
) {
    val isRunning: Boolean
        get() = stream.phase == StreamPhase.STARTING || stream.phase == StreamPhase.WAITING ||
            stream.phase == StreamPhase.LIVE

    /** Zoom presets the camera can do: its widest (if under 1x), then 1x, 2x, 4x, 8x. */
    val zoomStops: List<Float>
        get() {
            val range = stream.camera.zoomRange
            val wide = range.start.takeIf { it < 0.95f }?.let { (it * 10).toInt() / 10f }
            return (listOfNotNull(wide) + listOf(1f, 2f, 4f, 8f)).filter { it in range }.distinct()
        }
}

class HomeViewModel(
    private val controller: StreamController,
    private val settingsRepository: SettingsRepository,
    catalog: CameraCatalog,
) : ViewModel() {
    private val lenses = catalog.availableLenses()

    val uiState: StateFlow<HomeUiState> =
        combine(controller.state, settingsRepository.settings, settingsRepository.pairingCodeFlow) { stream, settings, code ->
            HomeUiState(stream, settings, code, canSwitchLens = lenses.size > 1)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = HomeUiState(controller.state.value),
        )

    init {
        viewModelScope.launch { settingsRepository.pairingCode() } // creates it on first launch
    }

    fun regeneratePairingCode() {
        viewModelScope.launch { controller.setPairingCode(settingsRepository.regeneratePairingCode()) }
    }

    fun start() {
        controller.clearError()
        controller.start()
    }

    fun stop() = controller.stop()

    fun setTorch(on: Boolean) = controller.setTorch(on)

    fun setZoom(ratio: Float) = controller.setZoom(ratio)

    fun focusAt(x: Float, y: Float) = controller.focusAt(x, y)

    /** Live switch when possible (OBS stays connected), otherwise saved and restarted. */
    fun switchLens() {
        val state = uiState.value
        val current = if (state.isRunning) state.stream.lens else state.settings.lens
        val next = if (current == Lens.BACK) Lens.FRONT else Lens.BACK
        viewModelScope.launch {
            settingsRepository.setLens(next)
            if (state.isRunning && !controller.switchLens(next)) controller.restart()
        }
    }

    fun attachPreview(texture: SurfaceTexture) = controller.attachPreview(texture)

    fun detachPreview(texture: SurfaceTexture) = controller.detachPreview(texture)

    companion object {
        private const val STOP_TIMEOUT_MS = 5_000L

        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as PhoneCamApplication).container
                HomeViewModel(container.streamController, container.settingsRepository, container.cameraCatalog)
            }
        }
    }
}
