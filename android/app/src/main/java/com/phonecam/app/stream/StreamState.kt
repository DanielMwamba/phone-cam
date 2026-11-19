package com.phonecam.app.stream

import com.phonecam.app.settings.Lens

/** Where the streaming service is. The UI, the notification and the status pill read it. */
enum class StreamPhase { STOPPED, STARTING, WAITING, LIVE, ERROR }

enum class StreamError { CAMERA_BUSY, CAMERA_DISABLED, CAMERA_FAILED }

/** How the PC reached the phone. Over USB, `adb forward` makes the plugin connect from localhost. */
enum class Link { USB, NETWORK }

data class Viewer(val address: String, val link: Link, val isObs: Boolean)

data class VideoFormat(val width: Int, val height: Int, val fps: Int, val bitrateMbps: Int)

/** Measured over the last second. */
data class StreamStats(
    val fps: Int,
    val mbps: Double,
    val dropped: Long,
    val captureToEncodedMs: Double?,
    val captureToEncodedMaxMs: Double?,
)

data class CameraControls(
    val torchAvailable: Boolean = false,
    val torchOn: Boolean = false,
    val zoom: Float = 1f,
    val zoomRange: ClosedFloatingPointRange<Float> = 1f..1f,
)

data class StreamState(
    val phase: StreamPhase = StreamPhase.STOPPED,
    val error: StreamError? = null,
    val format: VideoFormat? = null,
    val lens: Lens = Lens.BACK,
    val viewer: Viewer? = null,
    /** Phone address on the local network, to type in OBS. Null when there is no network. */
    val localAddress: String? = null,
    val port: Int = StreamSession.PCAM_PORT,
    val stats: StreamStats? = null,
    val camera: CameraControls = CameraControls(),
)
