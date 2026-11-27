package com.phonecam.app.stream

import android.content.Context
import android.content.Intent
import android.graphics.SurfaceTexture
import androidx.core.content.ContextCompat
import com.phonecam.app.settings.Lens
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The app's single entry point to streaming (one instance, held by the app container).
 *
 * [StreamingService] owns the running [StreamSession] and its lifetime; this class is the
 * in-process facade the ViewModels talk to: it exposes the state as a StateFlow, starts and
 * stops the service with intents, and forwards camera controls to the session while one runs.
 * Preview, torch and zoom calls must come from the main thread.
 */
class StreamController(context: Context) {
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(StreamState())
    val state: StateFlow<StreamState> = _state.asStateFlow()

    private var session: StreamSession? = null

    /** The on-screen preview, kept while no session runs so the next one can draw into it. */
    var previewTexture: SurfaceTexture? = null
        private set

    fun start() {
        ContextCompat.startForegroundService(appContext, serviceIntent(StreamingService.ACTION_START))
    }

    fun restart() {
        ContextCompat.startForegroundService(appContext, serviceIntent(StreamingService.ACTION_RESTART))
    }

    fun stop() {
        if (_state.value.phase == StreamPhase.STOPPED) return
        appContext.startService(serviceIntent(StreamingService.ACTION_STOP))
    }

    fun clearError() {
        _state.update { if (it.phase == StreamPhase.ERROR) it.copy(phase = StreamPhase.STOPPED, error = null) else it }
    }

    private fun serviceIntent(action: String) = Intent(appContext, StreamingService::class.java).setAction(action)

    fun attachPreview(texture: SurfaceTexture) {
        previewTexture = texture
        session?.attachPreview(texture)
    }

    /** The preview view is gone. The texture is released once the camera stops drawing into it. */
    fun detachPreview(texture: SurfaceTexture) {
        if (previewTexture !== texture) {
            texture.release()
            return
        }
        previewTexture = null
        val running = session
        if (running == null) texture.release() else running.detachPreview { texture.release() }
    }

    fun setTorch(on: Boolean) = withSession { it.setTorch(on) }

    fun setZoom(ratio: Float) = withSession { it.setZoom(ratio) }

    /** A new pairing code applies to the next Wi-Fi connection; the PC already live stays. */
    fun setPairingCode(code: String) {
        session?.pairingCode = code
    }

    fun focusAt(x: Float, y: Float) {
        session?.focusAt(x, y)
    }

    /** Returns false when the session must restart to use [lens] (it cannot keep the same size). */
    fun switchLens(lens: Lens): Boolean {
        val running = session ?: return true
        val switched = running.switchLens(lens)
        if (switched) _state.update { it.copy(lens = lens, camera = running.controls) }
        return switched
    }

    private fun withSession(block: (StreamSession) -> Unit) {
        val running = session ?: return
        block(running)
        _state.update { it.copy(camera = running.controls) }
    }

    internal fun onSessionStarted(started: StreamSession) {
        session = started
        _state.update {
            it.copy(
                phase = StreamPhase.STARTING,
                error = null,
                format = started.format,
                lens = started.lens,
                camera = started.controls,
                viewer = null,
                stats = null,
                localAddress = NetworkAddress.localIpv4(),
            )
        }
    }

    internal fun onSample(viewer: Viewer?, stats: StreamStats?) {
        _state.update {
            it.copy(
                phase = if (viewer != null) StreamPhase.LIVE else StreamPhase.WAITING,
                viewer = viewer,
                stats = stats,
                localAddress = NetworkAddress.localIpv4(),
            )
        }
    }

    internal fun onSessionStopped(error: StreamError?) {
        session = null
        _state.update {
            it.copy(
                phase = if (error != null) StreamPhase.ERROR else StreamPhase.STOPPED,
                error = error,
                viewer = null,
                stats = null,
                camera = it.camera.copy(torchOn = false, zoom = 1f),
            )
        }
    }
}
