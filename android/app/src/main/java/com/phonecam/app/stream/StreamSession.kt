package com.phonecam.app.stream

import android.content.Context
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraDevice
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Size
import android.view.Surface
import com.phonecam.app.settings.Lens
import com.phonecam.app.settings.StreamSettings
import java.net.InetAddress

/**
 * One streaming run: camera -> hardware H.264 encoder -> TCP servers (PCAM v2 on 5050 for
 * OBS, behind the pairing code over Wi-Fi; raw H.264 on 5051 for ffplay, localhost only so it
 * needs USB). Created by [StreamingService] on start, dropped on stop.
 *
 * Every method is called from the main thread. The camera has its own thread, the encoder
 * drains on its own thread and each server sends from its own thread.
 */
class StreamSession(
    context: Context,
    private val settings: StreamSettings,
    pairingCode: String,
    /** Null when the microphone is off in Settings or RECORD_AUDIO is not granted. */
    audioSpec: AudioSpec?,
    private val onError: (StreamError) -> Unit,
) {
    private val catalog = CameraCatalog(context)
    private val cameraThread = HandlerThread("camera").apply { start() }
    private val camera = CameraSource(context, Handler(cameraThread.looper))
    private val mainHandler = Handler(Looper.getMainLooper())

    private var cameraId: String = catalog.cameraId(settings.lens) ?: camera.backCameraId
    var lens: Lens = settings.lens
        private set

    val size: Size = camera.pickSize(cameraId, listOf(Size(settings.resolution.width, settings.resolution.height)))
    val format = VideoFormat(size.width, size.height, settings.fps, settings.bitrateMbps)

    /** Sensor exposure start to encoded frame out: the phone's share of the latency. */
    private val captureToEncoded = LatencyMeter()

    @Volatile private var sensorClockNanos: () -> Long = camera.sensorClockNanos(cameraId)

    private var encoder: H264Encoder? = null
    private val microphone: MicrophoneSource? = audioSpec?.let { spec ->
        MicrophoneSource(spec, camera.isBootTimeClock(cameraId), sensorClockNanos) { chunk -> pcamServer.offer(chunk) }
    }
    private val pcamServer: StreamServer
    private val rawServer: StreamServer
    private val counters = mutableMapOf<StreamServer, Pair<Long, Long>>()
    private var previewSurface: Surface? = null

    /** Checked at each Wi-Fi connection, so a new code applies without a restart. */
    @Volatile var pairingCode: String = pairingCode

    var controls: CameraControls = controlsFor(cameraId)
        private set

    init {
        val requestKeyFrame = { encoder?.requestKeyFrame() ?: Unit }
        pcamServer = StreamServer(
            PCAM_PORT,
            PcamFraming(size.width, size.height, settings.fps, audioSpec),
            gate = PcamHandshake(code = { this.pairingCode }),
            onKeyFrameNeeded = requestKeyFrame,
        )
        // No handshake on the debug port, so it must not be reachable from the Wi-Fi.
        rawServer = StreamServer(
            RAW_PORT,
            RawAnnexBFraming,
            bindAddress = InetAddress.getLoopbackAddress(),
            onKeyFrameNeeded = requestKeyFrame,
        )
    }

    fun start(previewTexture: SurfaceTexture?) {
        val enc = H264Encoder(size.width, size.height, settings.bitrateMbps * 1_000_000, settings.fps) { frame ->
            if (!frame.isConfig) captureToEncoded.record(sensorClockNanos() / 1000 - frame.ptsUs)
            pcamServer.offer(frame)
            rawServer.offer(frame)
        }
        encoder = enc
        pcamServer.start()
        rawServer.start()
        enc.start()
        // A busy microphone (another app recording) must not stop the picture: the header
        // still announces audio, the PC simply gets none.
        if (microphone?.start() == false) android.util.Log.w(TAG, "Microphone unavailable, streaming without sound")
        previewSurface = previewTexture?.let { surfaceFor(it) }
        camera.open(cameraId, outputs(), settings.fps, ::onCameraFailure)
    }

    private fun outputs(): List<Surface> = listOfNotNull(previewSurface, encoder?.inputSurface)

    private fun surfaceFor(texture: SurfaceTexture): Surface {
        texture.setDefaultBufferSize(size.width, size.height)
        return Surface(texture)
    }

    private fun onCameraFailure(message: String, code: Int?) {
        val error = when (code) {
            CameraDevice.StateCallback.ERROR_CAMERA_IN_USE,
            CameraDevice.StateCallback.ERROR_MAX_CAMERAS_IN_USE,
            CameraSource.ERROR_DISCONNECTED,
            -> StreamError.CAMERA_BUSY
            CameraDevice.StateCallback.ERROR_CAMERA_DISABLED -> StreamError.CAMERA_DISABLED
            else -> StreamError.CAMERA_FAILED
        }
        android.util.Log.w(TAG, "Camera failure: $message")
        mainHandler.post { onError(error) }
    }

    /** The app came on screen: draw the camera into its preview too. */
    fun attachPreview(texture: SurfaceTexture) {
        val old = previewSurface
        previewSurface = surfaceFor(texture)
        camera.setOutputs(outputs()) { old?.release() }
    }

    /**
     * The preview is going away (screen off, app in background). [onReleased] runs on the main
     * thread once the camera no longer draws into it, so the texture can be released safely.
     */
    fun detachPreview(onReleased: () -> Unit) {
        val old = previewSurface
        previewSurface = null
        camera.setOutputs(outputs()) {
            old?.release()
            mainHandler.post(onReleased)
        }
    }

    fun setTorch(on: Boolean) {
        if (!controls.torchAvailable) return
        controls = controls.copy(torchOn = on)
        camera.setTorch(on)
    }

    fun setZoom(ratio: Float) {
        val clamped = ratio.coerceIn(controls.zoomRange)
        controls = controls.copy(zoom = clamped)
        camera.setZoom(clamped)
    }

    fun focusAt(x: Float, y: Float) = camera.focusAt(x, y)

    /**
     * Switches to the other camera without dropping the PC: the encoder and the servers keep
     * running (same size), only the camera reopens. Returns false if the other camera cannot
     * produce this size, in which case the caller restarts the whole session.
     */
    fun switchLens(target: Lens): Boolean {
        val id = catalog.cameraId(target) ?: return false
        if (camera.pickSize(id, listOf(size)) != size) return false
        camera.close()
        cameraId = id
        lens = target
        sensorClockNanos = camera.sensorClockNanos(id)
        controls = controlsFor(id)
        camera.open(id, outputs(), settings.fps, ::onCameraFailure)
        encoder?.requestKeyFrame()
        return true
    }

    private fun controlsFor(id: String) = CameraControls(
        torchAvailable = camera.hasTorch(id),
        torchOn = false,
        zoom = 1f,
        zoomRange = camera.zoomRange(id),
    )

    /** Called once a second: who is watching and how the stream is doing. */
    fun sample(): Pair<Viewer?, StreamStats?> {
        val pcamViewer = pcamServer.viewerAddress
        val rawViewer = rawServer.viewerAddress
        val viewer = when {
            pcamViewer != null -> Viewer(pcamViewer, linkOf(pcamViewer), isObs = true)
            rawViewer != null -> Viewer(rawViewer, linkOf(rawViewer), isObs = false)
            else -> null
        }
        val active = if (pcamViewer != null || rawViewer == null) pcamServer else rawServer
        val latency = captureToEncoded.takeSummary()
        val pcamRates = rates(pcamServer)
        val rawRates = rates(rawServer) // both every second, so each counter stays current
        val (fps, mbps) = if (active === pcamServer) pcamRates else rawRates
        val stats = StreamStats(
            fps = fps,
            mbps = mbps,
            dropped = active.framesDropped.get(),
            captureToEncodedMs = latency?.averageMs,
            captureToEncodedMaxMs = latency?.maxMs,
        )
        return viewer to stats
    }

    private fun rates(server: StreamServer): Pair<Int, Double> {
        val frames = server.framesSent.get()
        val bytes = server.bytesSent.get()
        val (lastFrames, lastBytes) = counters[server] ?: (frames to bytes)
        counters[server] = frames to bytes
        return (frames - lastFrames).toInt() to (bytes - lastBytes) * 8 / 1_000_000.0
    }

    private fun linkOf(address: String) = if (NetworkAddress.isLoopback(address)) Link.USB else Link.NETWORK

    fun stop() {
        microphone?.stop()
        camera.close()
        encoder?.stop()
        encoder = null
        pcamServer.stop()
        rawServer.stop()
        previewSurface?.release()
        previewSurface = null
        cameraThread.quitSafely()
    }

    companion object {
        private const val TAG = "StreamSession"
        const val PCAM_PORT = 5050 // PCAM v2, for the OBS plugin (docs/protocol.md)
        const val RAW_PORT = 5051 // raw H.264, for ffplay
    }
}
