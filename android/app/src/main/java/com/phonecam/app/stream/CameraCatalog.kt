package com.phonecam.app.stream

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.MediaCodec
import android.util.Size
import com.phonecam.app.settings.Lens
import com.phonecam.app.settings.Resolution
import com.phonecam.app.settings.StreamSettings

/** What this phone's cameras can do, read without opening them (for Settings). */
class CameraCatalog(context: Context) {
    private val manager = context.getSystemService(CameraManager::class.java)

    fun cameraId(lens: Lens): String? {
        val facing = when (lens) {
            Lens.BACK -> CameraCharacteristics.LENS_FACING_BACK
            Lens.FRONT -> CameraCharacteristics.LENS_FACING_FRONT
        }
        return manager.cameraIdList.firstOrNull {
            manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == facing
        }
    }

    fun availableLenses(): List<Lens> = Lens.entries.filter { cameraId(it) != null }

    /** Frame rates from [StreamSettings.FPS_CHOICES] the camera can deliver at a steady rate. */
    fun fpsChoices(lens: Lens): List<Int> {
        val id = cameraId(lens) ?: return listOf(30)
        val ranges = manager.getCameraCharacteristics(id)
            .get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES).orEmpty()
        return StreamSettings.FPS_CHOICES.filter { fps -> ranges.any { it.upper == fps } }
            .ifEmpty { listOf(30) }
    }

    fun resolutions(lens: Lens): List<Resolution> {
        val id = cameraId(lens) ?: return Resolution.entries
        val sizes = manager.getCameraCharacteristics(id)
            .get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?.getOutputSizes(MediaCodec::class.java)?.toSet().orEmpty()
        return Resolution.entries.filter { Size(it.width, it.height) in sizes }.ifEmpty { Resolution.entries }
    }
}
