package com.phonecam.app.stream

/** How a [StreamServer] turns encoded frames into bytes on the wire. */
interface StreamFraming {
    /** Bytes sent once when a viewer connects, or null. */
    fun streamHeader(): ByteArray?

    /** Bytes for one picture. [payload] is the frame data, SPS/PPS already prepended to key frames. */
    fun frame(encoded: EncodedFrame, payload: ByteArray): ByteArray
}

/** PCAM v2 stream header and packets (see `docs/protocol.md`), read by the OBS plugin. The
 * handshake before them is [PcamHandshake]. */
class PcamFraming(
    private val width: Int,
    private val height: Int,
    private val fps: Int,
) : StreamFraming {
    override fun streamHeader(): ByteArray = PcamProtocol.streamHeader(width, height, fps)

    override fun frame(encoded: EncodedFrame, payload: ByteArray): ByteArray =
        PcamProtocol.packet(encoded.ptsUs, payload, encoded.isKeyFrame, isConfig = false)
}

/** Plain H.264 Annex-B, readable by ffplay for debugging. */
object RawAnnexBFraming : StreamFraming {
    override fun streamHeader(): ByteArray? = null

    override fun frame(encoded: EncodedFrame, payload: ByteArray): ByteArray = payload
}
