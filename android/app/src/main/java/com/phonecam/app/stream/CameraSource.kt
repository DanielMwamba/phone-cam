package com.phonecam.app.stream

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.MeteringRectangle
import android.media.MediaCodec
import android.os.Build
import android.os.Handler
import android.os.SystemClock
import android.util.Range
import android.util.Size
import android.view.Surface

/**
 * Camera2 wrapper: one camera draws into the encoder input and, when the app is on screen,
 * the preview too. No frame ever goes through Kotlin code.
 *
 * The output surfaces can change while the camera stays open ([setOutputs]): the preview
 * comes and goes with the screen, the encoder stays. Camera2 fixes the surfaces of a capture
 * session, so a change rebuilds the session (a few frames), not the camera device.
 *
 * Torch, zoom and focus point live in the repeating request; changing one re-sends it.
 */
class CameraSource(context: Context, private val handler: Handler) {
    private val manager = context.getSystemService(CameraManager::class.java)
    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var cameraId: String? = null
    private var fpsRange: Range<Int>? = null
    private var outputs: List<Surface> = emptyList()
    private var onFailure: (String, Int?) -> Unit = { _, _ -> }

    private var torchOn = false
    private var zoomRatio = 1f
    private var focusPoint: Pair<Float, Float>? = null

    /** Camera id facing [facing] (`CameraCharacteristics.LENS_FACING_*`), or null if none. */
    fun cameraIdFacing(facing: Int): String? = manager.cameraIdList.firstOrNull {
        manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == facing
    }

    val backCameraId: String by lazy {
        cameraIdFacing(CameraCharacteristics.LENS_FACING_BACK) ?: manager.cameraIdList.first()
    }

    /** First size of [wanted] the camera can feed to an encoder. */
    fun pickSize(cameraId: String, wanted: List<Size>): Size {
        val map = manager.getCameraCharacteristics(cameraId)
            .get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val supported = map?.getOutputSizes(MediaCodec::class.java)?.toSet().orEmpty()
        return wanted.firstOrNull { it in supported } ?: wanted.last()
    }

    /**
     * Current time, in nanoseconds, on the same clock as this camera's sensor timestamps
     * (which the encoder passes on as frame timestamps), so "now - pts" is a real latency.
     */
    fun sensorClockNanos(cameraId: String): () -> Long {
        val source = manager.getCameraCharacteristics(cameraId)
            .get(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE)
        return if (source == CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME) {
            SystemClock::elapsedRealtimeNanos
        } else {
            System::nanoTime // UNKNOWN: in practice CLOCK_MONOTONIC
        }
    }

    /** True when [sensorClockNanos] is elapsedRealtime (boot time), false for CLOCK_MONOTONIC. */
    fun isBootTimeClock(cameraId: String): Boolean =
        manager.getCameraCharacteristics(cameraId).get(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE) ==
            CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME

    fun hasTorch(cameraId: String): Boolean =
        manager.getCameraCharacteristics(cameraId).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true

    /** Zoom ratios the camera accepts: optical + digital from Android 11, digital crop before. */
    fun zoomRange(cameraId: String): ClosedFloatingPointRange<Float> {
        val chars = manager.getCameraCharacteristics(cameraId)
        if (Build.VERSION.SDK_INT >= 30) {
            chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)?.let { return it.lower..it.upper }
        }
        val maxDigital = chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1f
        return 1f..maxDigital
    }

    private fun pickFpsRange(cameraId: String, fps: Int): Range<Int>? {
        val ranges = manager.getCameraCharacteristics(cameraId)
            .get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            ?: return null
        // A fixed range (30-30) keeps frame timing steady; otherwise any range ending at fps.
        return ranges.firstOrNull { it.lower == fps && it.upper == fps }
            ?: ranges.filter { it.upper == fps }.maxByOrNull { it.lower }
    }

    /**
     * Opens [cameraId] and streams into [surfaces]. [onFailure] gets a message and, for
     * device errors, the `CameraDevice.StateCallback.ERROR_*` code.
     */
    @SuppressLint("MissingPermission") // checked by the UI before streaming can start
    fun open(cameraId: String, surfaces: List<Surface>, fps: Int, onFailure: (String, Int?) -> Unit) {
        this.cameraId = cameraId
        this.fpsRange = pickFpsRange(cameraId, fps)
        this.outputs = surfaces
        this.onFailure = onFailure
        manager.openCamera(cameraId, object : CameraDevice.StateCallback() {
            override fun onOpened(camera: CameraDevice) {
                device = camera
                startSession(camera, outputs, onConfigured = {})
            }

            override fun onDisconnected(camera: CameraDevice) {
                camera.close()
                if (device === camera) device = null
                onFailure("Camera disconnected", ERROR_DISCONNECTED)
            }

            override fun onError(camera: CameraDevice, error: Int) {
                camera.close()
                if (device === camera) device = null
                onFailure("Camera error $error", error)
            }
        }, handler)
    }

    /**
     * Replaces the output surfaces. [onConfigured] runs on the camera thread once the camera
     * no longer draws into the old surfaces, so a removed surface can be released then.
     */
    fun setOutputs(surfaces: List<Surface>, onConfigured: () -> Unit) {
        handler.post {
            outputs = surfaces
            val camera = device
            if (camera == null) {
                onConfigured() // not open yet: open() will use the new list
            } else {
                startSession(camera, surfaces, onConfigured)
            }
        }
    }

    @Suppress("DEPRECATION") // list-based createCaptureSession is fine down to API 26
    private fun startSession(camera: CameraDevice, surfaces: List<Surface>, onConfigured: () -> Unit) {
        session = null
        camera.createCaptureSession(surfaces, object : CameraCaptureSession.StateCallback() {
            override fun onConfigured(s: CameraCaptureSession) {
                session = s
                sendRepeatingRequest()
                onConfigured()
            }

            override fun onConfigureFailed(s: CameraCaptureSession) {
                onConfigured()
                onFailure("Camera session configuration failed", null)
            }
        }, handler)
    }

    fun setTorch(on: Boolean) {
        handler.post {
            torchOn = on
            sendRepeatingRequest()
        }
    }

    fun setZoom(ratio: Float) {
        handler.post {
            zoomRatio = ratio
            sendRepeatingRequest()
        }
    }

    /** Focus and expose on a point of the picture, x and y from 0 to 1 (top left = 0,0). */
    fun focusAt(x: Float, y: Float) {
        handler.post {
            focusPoint = x.coerceIn(0f, 1f) to y.coerceIn(0f, 1f)
            sendRepeatingRequest()
        }
    }

    private fun sendRepeatingRequest() {
        val camera = device ?: return
        val s = session ?: return
        val chars = manager.getCameraCharacteristics(camera.id)
        val request = camera.createCaptureRequest(CAPTURE_TEMPLATE).apply {
            outputs.forEach { addTarget(it) }
            fpsRange?.let { set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
            set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
            applyLowLatencyProcessing(chars)
            if (torchOn) set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
            applyZoom(chars)
            applyFocusPoint(chars)
        }
        try {
            s.setRepeatingRequest(request.build(), null, handler)
        } catch (e: IllegalStateException) {
            // Session closed by a newer one: that session sends its own request.
        } catch (e: android.hardware.camera2.CameraAccessException) {
            onFailure("Camera access lost", null)
        }
    }

    /**
     * High-quality noise reduction and edge enhancement may blend several frames, which holds
     * pictures back in the camera pipeline. FAST keeps them single-frame; skip a mode the
     * camera does not list.
     */
    private fun CaptureRequest.Builder.applyLowLatencyProcessing(characteristics: CameraCharacteristics) {
        val noiseModes = characteristics.get(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES)
        if (noiseModes?.contains(CaptureRequest.NOISE_REDUCTION_MODE_FAST) == true) {
            set(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_FAST)
        }
        val edgeModes = characteristics.get(CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES)
        if (edgeModes?.contains(CaptureRequest.EDGE_MODE_FAST) == true) {
            set(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_FAST)
        }
        set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF)
    }

    private fun CaptureRequest.Builder.applyZoom(characteristics: CameraCharacteristics) {
        if (Build.VERSION.SDK_INT >= 30 &&
            characteristics.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE) != null
        ) {
            set(CaptureRequest.CONTROL_ZOOM_RATIO, zoomRatio)
            return
        }
        if (zoomRatio <= 1f) return
        val array = characteristics.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return
        set(CaptureRequest.SCALER_CROP_REGION, centerCrop(array, zoomRatio))
    }

    /**
     * Metering regions are in active-array coordinates. The visible picture is the centre
     * 1/zoom of the array, cropped further to the output aspect ratio (16:9 out of a 4:3 sensor).
     */
    private fun CaptureRequest.Builder.applyFocusPoint(characteristics: CameraCharacteristics) {
        val (x, y) = focusPoint ?: return
        val array = characteristics.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return
        val visible = centerCrop(array, zoomRatio.coerceAtLeast(1f))
        val outputHeight = (visible.width() * 9 / 16).coerceAtMost(visible.height())
        val top = visible.top + (visible.height() - outputHeight) / 2
        val cx = visible.left + (x * visible.width()).toInt()
        val cy = top + (y * outputHeight).toInt()
        val half = visible.width() / 20
        val rect = Rect(cx - half, cy - half, cx + half, cy + half).apply { intersect(array) }
        val region = arrayOf(MeteringRectangle(rect, MeteringRectangle.METERING_WEIGHT_MAX - 1))
        if ((characteristics.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF) ?: 0) > 0) {
            set(CaptureRequest.CONTROL_AF_REGIONS, region)
        }
        if ((characteristics.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE) ?: 0) > 0) {
            set(CaptureRequest.CONTROL_AE_REGIONS, region)
        }
    }

    private fun centerCrop(array: Rect, zoom: Float): Rect {
        val w = (array.width() / zoom).toInt()
        val h = (array.height() / zoom).toInt()
        val left = (array.width() - w) / 2
        val top = (array.height() - h) / 2
        return Rect(left, top, left + w, top + h)
    }

    fun close() {
        session?.close()
        session = null
        device?.close()
        device = null
    }

    companion object {
        // RECORD over PREVIEW: on the Galaxy A05 both measured ~113 ms capture-to-encoded,
        // and RECORD is tuned for video quality.
        private const val CAPTURE_TEMPLATE = CameraDevice.TEMPLATE_RECORD

        /** Our own code for onDisconnected (another app took the camera). */
        const val ERROR_DISCONNECTED = -1
    }
}
