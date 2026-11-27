package com.phonecam.app.stream

import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.phonecam.app.PhoneCamApplication
import com.phonecam.app.settings.StreamSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service (type camera) that owns the camera, the encoder and the servers, so the
 * stream keeps going with the screen off or the app in the background. Android only lets a
 * camera foreground service start while the app is visible, which is the case: the user taps
 * Start. The notification carries a Stop action.
 */
class StreamingService : LifecycleService() {
    private val container by lazy { (application as PhoneCamApplication).container }
    private val controller get() = container.streamController
    private val locks by lazy { StreamLocks(this) }

    private var session: StreamSession? = null
    private var sampler: Job? = null
    private var lastNotified: Pair<StreamPhase, Viewer?>? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START, ACTION_RESTART -> {
                if (!promoteToForeground()) return START_NOT_STICKY
                if (intent.action == ACTION_START && session != null) return START_NOT_STICKY
                lifecycleScope.launch {
                    val settings = container.settingsRepository.current()
                    val pairingCode = container.settingsRepository.pairingCode()
                    stopSession(error = null)
                    startSession(settings, pairingCode)
                }
            }
            else -> {
                // ACTION_STOP, or a restart by the system (null intent): never resume on our own.
                stopSession(error = null)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    /** Must happen within seconds of startForegroundService, before the slow camera work. */
    private fun promoteToForeground(): Boolean = try {
        val type = if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA else 0
        ServiceCompat.startForeground(
            this,
            StreamNotification.ID,
            StreamNotification.build(this, controller.state.value.copy(phase = StreamPhase.STARTING)),
            type,
        )
        true
    } catch (e: RuntimeException) {
        // SecurityException without the camera permission, or the app was not in front.
        Log.w(TAG, "Cannot start the foreground service", e)
        controller.onSessionStopped(StreamError.CAMERA_FAILED)
        stopSelf()
        false
    }

    private fun startSession(settings: StreamSettings, pairingCode: String) {
        val started = try {
            StreamSession(this, settings, pairingCode) { error -> onCameraError(error) }
        } catch (e: Exception) {
            Log.e(TAG, "Cannot create the stream", e)
            onCameraError(StreamError.CAMERA_FAILED)
            return
        }
        session = started
        controller.onSessionStarted(started)
        started.start(controller.previewTexture)
        locks.acquire()
        sampler = lifecycleScope.launch {
            while (isActive) {
                delay(SAMPLE_PERIOD_MS)
                val (viewer, stats) = started.sample()
                controller.onSample(viewer, stats)
                updateNotification()
            }
        }
    }

    private fun onCameraError(error: StreamError) {
        stopSession(error)
        stopSelf()
    }

    private fun updateNotification() {
        val state = controller.state.value
        val key = state.phase to state.viewer
        if (key == lastNotified) return
        lastNotified = key
        getSystemService(NotificationManager::class.java)
            .notify(StreamNotification.ID, StreamNotification.build(this, state))
    }

    private fun stopSession(error: StreamError?) {
        sampler?.cancel()
        sampler = null
        val running = session
        if (running == null) {
            if (error != null) controller.onSessionStopped(error)
            return
        }
        session = null
        running.stop()
        locks.release()
        lastNotified = null
        controller.onSessionStopped(error)
    }

    override fun onDestroy() {
        stopSession(error = null)
        super.onDestroy()
    }

    companion object {
        private const val TAG = "StreamingService"
        private const val SAMPLE_PERIOD_MS = 1000L
        const val ACTION_START = "com.phonecam.app.action.START"
        const val ACTION_RESTART = "com.phonecam.app.action.RESTART"
        const val ACTION_STOP = "com.phonecam.app.action.STOP"
    }
}
