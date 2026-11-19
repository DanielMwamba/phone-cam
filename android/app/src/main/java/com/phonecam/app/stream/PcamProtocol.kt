package com.phonecam.app.stream

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Encoder for the PCAM v1 wire format. The spec lives in `docs/protocol.md`. */
object PcamProtocol {
    const val VERSION = 1
    const val CODEC_H264 = 1
    const val STREAM_HEADER_SIZE = 16
    const val PACKET_HEADER_SIZE = 12
    const val MAX_PAYLOAD_SIZE = (1 shl 30) - 1

    private val MAGIC = byteArrayOf('P'.code.toByte(), 'C'.code.toByte(), 'A'.code.toByte(), 'M'.code.toByte())
    private const val FLAG_KEY_FRAME = 1 shl 31
    private const val FLAG_CONFIG = 1 shl 30

    fun streamHeader(width: Int, height: Int, fps: Int): ByteArray =
        ByteBuffer.allocate(STREAM_HEADER_SIZE).order(ByteOrder.BIG_ENDIAN)
            .put(MAGIC)
            .put(VERSION.toByte())
            .put(CODEC_H264.toByte())
            .putShort(width.toShort())
            .putShort(height.toShort())
            .putShort(fps.toShort())
            .putInt(0) // reserved
            .array()

    fun packet(ptsUs: Long, payload: ByteArray, isKeyFrame: Boolean, isConfig: Boolean): ByteArray {
        require(payload.size <= MAX_PAYLOAD_SIZE) { "Payload too large: ${payload.size} bytes" }
        var flagsAndSize = payload.size
        if (isKeyFrame) flagsAndSize = flagsAndSize or FLAG_KEY_FRAME
        if (isConfig) flagsAndSize = flagsAndSize or FLAG_CONFIG
        return ByteBuffer.allocate(PACKET_HEADER_SIZE + payload.size).order(ByteOrder.BIG_ENDIAN)
            .putLong(ptsUs)
            .putInt(flagsAndSize)
            .put(payload)
            .array()
    }
}
