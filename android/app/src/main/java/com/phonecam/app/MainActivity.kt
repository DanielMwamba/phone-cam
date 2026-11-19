package com.phonecam.app

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Size
import android.view.Surface
import android.view.TextureView
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import java.net.Inet4Address
import java.net.NetworkInterface
import com.phonecam.app.stream.CameraSource
import com.phonecam.app.stream.H264Encoder
import com.phonecam.app.stream.LatencyMeter
import com.phonecam.app.stream.PcamFraming
import com.phonecam.app.stream.RawAnnexBFraming
import com.phonecam.app.stream.StreamServer

class MainActivity : Activity() {
    private lateinit var preview: TextureView
    private lateinit var statusView: TextView

    private val uiHandler = Handler(Looper.getMainLooper())
    private var cameraThread: HandlerThread? = null
    private var camera: CameraSource? = null
    private var encoder: H264Encoder? = null
    private var servers: List<NamedServer> = emptyList()
    private var previewSurface: Surface? = null
    private var previewSize: Size? = null
    private var wifiLock: WifiManager.WifiLock? = null

    @Volatile private var error: String? = null

    /** Sensor exposure start to encoded frame out: the phone's share of the latency. */
    private val captureToEncoded = LatencyMeter()

    /** A server plus what the status overlay needs to show its per-second rates. */
    private class NamedServer(val label: String, val server: StreamServer) {
        var lastFrames = 0L
        var lastBytes = 0L
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        preview = findViewById(R.id.preview)
        statusView = findViewById(R.id.status)
        // The app can resume behind a portrait lock screen and only then turn landscape:
        // re-fit the preview every time the screen size really changes.
        (preview.parent as FrameLayout).addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) previewSize?.let { fitPreview(it) }
        }
    }

    override fun onResume() {
        super.onResume()
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), REQUEST_CAMERA)
            return
        }
        whenPreviewReady { startStreaming(it) }
    }

    override fun onPause() {
        stopStreaming()
        super.onPause()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_CAMERA) return
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            whenPreviewReady { startStreaming(it) }
        } else {
            statusView.text = "Camera permission is required."
        }
    }

    private fun whenPreviewReady(block: (SurfaceTexture) -> Unit) {
        preview.surfaceTexture?.let { return block(it) }
        preview.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) = block(st)
            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = Unit
            override fun onSurfaceTextureDestroyed(st: SurfaceTexture) = true
            override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
        }
    }

    private fun startStreaming(texture: SurfaceTexture) {
        if (encoder != null) return
        error = null

        val thread = HandlerThread("camera").apply { start() }
        cameraThread = thread
        val cam = CameraSource(this, Handler(thread.looper))
        camera = cam

        val size = cam.pickSize(cam.backCameraId, listOf(Size(1920, 1080), Size(1280, 720)))
        previewSize = size
        fitPreview(size)
        texture.setDefaultBufferSize(size.width, size.height)
        val surface = Surface(texture)
        previewSurface = surface

        val requestKeyFrame = { encoder?.requestKeyFrame() ?: Unit }
        servers = listOf(
            NamedServer("OBS", StreamServer(PCAM_PORT, PcamFraming(size.width, size.height, FPS), requestKeyFrame)),
            NamedServer("ffplay", StreamServer(RAW_PORT, RawAnnexBFraming, requestKeyFrame)),
        )
        val sensorClockNanos = cam.sensorClockNanos(cam.backCameraId)
        val enc = H264Encoder(size.width, size.height, BITRATE, FPS) { frame ->
            if (!frame.isConfig) captureToEncoded.record(sensorClockNanos() / 1000 - frame.ptsUs)
            servers.forEach { it.server.offer(frame) }
        }
        encoder = enc

        servers.forEach { it.server.start() }
        enc.start()
        cam.open(cam.backCameraId, listOf(surface, enc.inputSurface), FPS) { error = it }

        uiHandler.post(statsTick)
        acquireWifiLock()
    }

    /**
     * Android's Wi-Fi power save puts the radio to sleep between packets, which adds
     * tens of milliseconds of jitter. LOW_LATENCY turns that off while the app is in front.
     */
    private fun acquireWifiLock() {
        if (wifiLock?.isHeld == true) return
        val wifi = applicationContext.getSystemService(WifiManager::class.java) ?: return
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        } else {
            WifiManager.WIFI_MODE_FULL_HIGH_PERF
        }
        wifiLock = wifi.createWifiLock(mode, "PhoneCam:stream").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun stopStreaming() {
        uiHandler.removeCallbacks(statsTick)
        wifiLock?.release()
        wifiLock = null
        camera?.close()
        camera = null
        encoder?.stop()
        encoder = null
        servers.forEach { it.server.stop() }
        servers = emptyList()
        previewSurface?.release()
        previewSurface = null
        cameraThread?.quitSafely()
        cameraThread = null
    }

    /** Keep the 16:9 image undistorted on a wider phone screen. */
    private fun fitPreview(size: Size) {
        val root = preview.parent as FrameLayout
        root.post {
            val ratio = size.width.toFloat() / size.height
            var w = root.width
            var h = (w / ratio).toInt()
            if (h > root.height) {
                h = root.height
                w = (h * ratio).toInt()
            }
            preview.layoutParams = FrameLayout.LayoutParams(w, h, android.view.Gravity.CENTER)
            configureTransform(w, h, size)
        }
    }

    /**
     * The camera fills the SurfaceTexture upright for the phone held in PORTRAIT (1080x1920).
     * In landscape the TextureView must rotate it back and rescale it, or the preview shows
     * turned 90 degrees and stretched. (The encoder surface does not need this: it gets the
     * sensor image, already landscape.) Same math as Google's Camera2Basic sample.
     */
    private fun configureTransform(viewWidth: Int, viewHeight: Int, size: Size) {
        @Suppress("DEPRECATION")
        val rotation = windowManager.defaultDisplay.rotation
        val matrix = Matrix()
        val viewRect = RectF(0f, 0f, viewWidth.toFloat(), viewHeight.toFloat())
        val bufferRect = RectF(0f, 0f, size.height.toFloat(), size.width.toFloat())
        val cx = viewRect.centerX()
        val cy = viewRect.centerY()
        if (rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270) {
            bufferRect.offset(cx - bufferRect.centerX(), cy - bufferRect.centerY())
            matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL)
            val scale = maxOf(viewHeight.toFloat() / size.height, viewWidth.toFloat() / size.width)
            matrix.postScale(scale, scale, cx, cy)
            matrix.postRotate(90f * (rotation - 2), cx, cy)
        } else if (rotation == Surface.ROTATION_180) {
            matrix.postRotate(180f, cx, cy)
        }
        preview.setTransform(matrix)
    }

    private val statsTick = object : Runnable {
        override fun run() {
            val enc = encoder ?: return
            val ips = localIps().ifEmpty { listOf("no network") }
            statusView.text = buildString {
                appendLine("Phone Cam  ${enc.width}x${enc.height} @ $FPS fps")
                appendLine("IP: ${ips.joinToString()}")
                captureToEncoded.takeSummary()?.let {
                    appendLine("Capture to encoded: %.0f ms avg, %.0f ms max".format(it.averageMs, it.maxMs))
                }
                servers.forEach { appendLine(statusLine(it)) }
                error?.let { appendLine("Error: $it") }
            }
            uiHandler.postDelayed(this, 1000)
        }
    }

    private fun statusLine(named: NamedServer): String {
        val srv = named.server
        val frames = srv.framesSent.get()
        val bytes = srv.bytesSent.get()
        val fps = frames - named.lastFrames
        val mbps = (bytes - named.lastBytes) * 8 / 1_000_000.0
        named.lastFrames = frames
        named.lastBytes = bytes

        val prefix = "${named.label} :${srv.port}"
        val viewer = srv.viewerAddress ?: return "$prefix  waiting"
        return "$prefix  $viewer  $fps fps  %.1f Mbps  dropped ${srv.framesDropped.get()}".format(mbps)
    }

    private fun localIps(): List<String> =
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .mapNotNull { it.hostAddress }

    companion object {
        private const val REQUEST_CAMERA = 1
        const val PCAM_PORT = 5050 // PCAM v1, for the OBS plugin (docs/protocol.md)
        const val RAW_PORT = 5051 // raw H.264, for ffplay
        const val FPS = 30
        const val BITRATE = 10_000_000 // 10 Mbps: clean 1080p30 on 5 GHz Wi-Fi
    }
}
