package com.phonecam.app.stream

/**
 * One output buffer of the video encoder.
 *
 * @property data H.264 Annex-B bytes (start codes included).
 * @property ptsUs presentation time in microseconds, from the camera clock.
 * @property isConfig codec configuration (SPS/PPS), not a picture.
 * @property isKeyFrame a picture a decoder can start from.
 */
class EncodedFrame(
    val data: ByteArray,
    val ptsUs: Long,
    val isConfig: Boolean,
    val isKeyFrame: Boolean,
)
