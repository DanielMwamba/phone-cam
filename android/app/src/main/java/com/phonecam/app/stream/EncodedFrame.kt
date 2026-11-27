package com.phonecam.app.stream

/**
 * One media packet: an output buffer of the video encoder, or a chunk of microphone PCM.
 *
 * @property data H.264 Annex-B bytes (start codes included), or PCM samples when [isAudio].
 * @property ptsUs presentation time in microseconds, from the camera clock.
 * @property isConfig codec configuration (SPS/PPS), not a picture.
 * @property isKeyFrame a picture a decoder can start from.
 * @property isAudio microphone PCM (see [MicrophoneSource]).
 */
class EncodedFrame(
    val data: ByteArray,
    val ptsUs: Long,
    val isConfig: Boolean,
    val isKeyFrame: Boolean,
    val isAudio: Boolean = false,
)
