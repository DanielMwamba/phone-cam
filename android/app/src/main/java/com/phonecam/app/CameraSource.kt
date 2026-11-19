package com.phonecam.app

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
                val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                    surfaces.forEach { addTarget(it) }
                    fpsRange?.let { set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                }
                s.setRepeatingRequest(request.build(), null, handler)
            }

            override fun onConfigureFailed(s: CameraCaptureSession) {
                onFailure("Camera session configuration failed")
            }
        }, handler)
    }

    fun close() {
        session?.close()
        session = null
        device?.close()
        device = null
    }
}
