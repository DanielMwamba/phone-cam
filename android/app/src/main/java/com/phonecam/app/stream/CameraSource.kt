package com.phonecam.app.stream

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.MediaCodec
import android.os.Handler
import android.os.SystemClock
import android.util.Range
import android.util.Size
import android.view.Surface

/**
 * Camera2 wrapper: the back camera draws into two surfaces at once,
 * the on-screen preview and the encoder input. No frame ever goes through Kotlin code.
 */
class CameraSource(context: Context, private val handler: Handler) {
    private val manager = context.getSystemService(CameraManager::class.java)
    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null

    val backCameraId: String by lazy {
        manager.cameraIdList.firstOrNull {
            manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) ==
                CameraCharacteristics.LENS_FACING_BACK
        } ?: manager.cameraIdList.first()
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

    private fun pickFpsRange(cameraId: String, fps: Int): Range<Int>? {
        val ranges = manager.getCameraCharacteristics(cameraId)
            .get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            ?: return null
        // A fixed range (30-30) keeps frame timing steady; otherwise any range ending at fps.
        return ranges.firstOrNull { it.lower == fps && it.upper == fps }
            ?: ranges.filter { it.upper == fps }.maxByOrNull { it.lower }
    }

    @SuppressLint("MissingPermission") // checked by MainActivity before calling
    fun open(cameraId: String, surfaces: List<Surface>, fps: Int, onFailure: (String) -> Unit) {
        manager.openCamera(cameraId, object : CameraDevice.StateCallback() {
            override fun onOpened(camera: CameraDevice) {
                device = camera
                startSession(camera, surfaces, pickFpsRange(cameraId, fps), onFailure)
            }

            override fun onDisconnected(camera: CameraDevice) {
                camera.close()
                device = null
            }

            override fun onError(camera: CameraDevice, error: Int) {
                camera.close()
                device = null
                onFailure("Camera error $error")
            }
        }, handler)
    }

    @Suppress("DEPRECATION") // list-based createCaptureSession is fine down to API 26
    private fun startSession(
        camera: CameraDevice,
        surfaces: List<Surface>,
        fpsRange: Range<Int>?,
        onFailure: (String) -> Unit,
    ) {
        camera.createCaptureSession(surfaces, object : CameraCaptureSession.StateCallback() {
            override fun onConfigured(s: CameraCaptureSession) {
                session = s
                val request = camera.createCaptureRequest(CAPTURE_TEMPLATE).apply {
                    surfaces.forEach { addTarget(it) }
                    fpsRange?.let { set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                    applyLowLatencyProcessing(manager.getCameraCharacteristics(camera.id))
                }
                s.setRepeatingRequest(request.build(), null, handler)
            }

            override fun onConfigureFailed(s: CameraCaptureSession) {
                onFailure("Camera session configuration failed")
            }
        }, handler)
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
    }
}
