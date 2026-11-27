package com.phonecam.app.settings

/** Video resolutions offered to the user. The encoder and the PCAM header use these sizes. */
enum class Resolution(val width: Int, val height: Int, val label: String) {
    HD_720(1280, 720, "720p"),
    FULL_HD_1080(1920, 1080, "1080p"),
}

enum class Lens { BACK, FRONT }

/** What the user chose in Settings. Read by the streaming service at each start. */
data class StreamSettings(
    val resolution: Resolution = Resolution.FULL_HD_1080,
    val fps: Int = 30,
    val bitrateMbps: Int = 10,
    val lens: Lens = Lens.BACK,
    val showLatency: Boolean = false,
    val keepScreenOn: Boolean = true,
    /** Send the phone microphone with the video (needs RECORD_AUDIO). */
    val microphone: Boolean = true,
) {
    companion object {
        /** 2-20 Mbps: under 2 Mbps 1080p turns to mush, over 20 Mbps 2.4 GHz Wi-Fi stutters. */
        val BITRATE_RANGE_MBPS = 2..20
        val FPS_CHOICES = listOf(15, 24, 30, 60)
    }
}
