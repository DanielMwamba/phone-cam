package com.phonecam.app.stream

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Encoder for the PCAM v2 wire format. The spec lives in `docs/protocol.md`. */
object PcamProtocol {
    const val VERSION = 2
    const val CODEC_H264 = 1
    const val HELLO_SIZE = 8 + PairingAuth.NONCE_SIZE
    const val AUTH_NONE = 0
    const val AUTH_PAIRING_CODE = 1
    const val PAIRING_OK = 0
    const val PAIRING_WRONG_CODE = 1
    const val PAIRING_LOCKED = 2
    const val STREAM_HEADER_SIZE = 16
    const val PACKET_HEADER_SIZE = 12
    const val MAX_PAYLOAD_SIZE = (1 shl 29) - 1
    const val AUDIO_NONE = 0
    const val AUDIO_PCM_S16LE = 1

    private val MAGIC = byteArrayOf('P'.code.toByte(), 'C'.code.toByte(), 'A'.code.toByte(), 'M'.code.toByte())
    private const val FLAG_KEY_FRAME = 1 shl 31
    private const val FLAG_CONFIG = 1 shl 30
    private const val FLAG_AUDIO = 1 shl 29

    /** First bytes on a connection. [nonce] is null when no pairing code is asked (USB). */
    fun hello(nonce: ByteArray?): ByteArray =
        ByteBuffer.allocate(HELLO_SIZE).order(ByteOrder.BIG_ENDIAN)
            .put(MAGIC)
            .put(VERSION.toByte())
            .put((if (nonce != null) AUTH_PAIRING_CODE else AUTH_NONE).toByte())
            .putShort(0) // reserved
            .put(nonce ?: ByteArray(PairingAuth.NONCE_SIZE))
            .array()

    /** [audio] is null when the stream has no sound (microphone off or refused). */
    fun streamHeader(width: Int, height: Int, fps: Int, audio: AudioSpec?): ByteArray =
        ByteBuffer.allocate(STREAM_HEADER_SIZE).order(ByteOrder.BIG_ENDIAN)
            .put(MAGIC)
            .put(VERSION.toByte())
            .put(CODEC_H264.toByte())
            .putShort(width.toShort())
            .putShort(height.toShort())
            .putShort(fps.toShort())
            .put((if (audio != null) AUDIO_PCM_S16LE else AUDIO_NONE).toByte())
            .put((audio?.channels ?: 0).toByte())
            .putShort((audio?.sampleRate ?: 0).toShort()) // 48000 fits: read back as unsigned
            .array()

    fun packet(ptsUs: Long, payload: ByteArray, isKeyFrame: Boolean, isConfig: Boolean, isAudio: Boolean = false): ByteArray {
        require(payload.size <= MAX_PAYLOAD_SIZE) { "Payload too large: ${payload.size} bytes" }
        var flagsAndSize = payload.size
        if (isKeyFrame) flagsAndSize = flagsAndSize or FLAG_KEY_FRAME
        if (isConfig) flagsAndSize = flagsAndSize or FLAG_CONFIG
        if (isAudio) flagsAndSize = flagsAndSize or FLAG_AUDIO
        return ByteBuffer.allocate(PACKET_HEADER_SIZE + payload.size).order(ByteOrder.BIG_ENDIAN)
            .putLong(ptsUs)
            .putInt(flagsAndSize)
            .put(payload)
            .array()
    }
}
