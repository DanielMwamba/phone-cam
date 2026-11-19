package com.phonecam.app.stream

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.Surface
import kotlin.concurrent.thread

/**
 * Hardware H.264 encoder fed by a Surface (the camera draws straight into it, no CPU copy).
 * Output is Annex-B (start codes included), so bytes can go to the socket as they are.
 *
 * Low-latency choices: no B-frames (a B-frame needs a future frame, so it adds delay),
 * one key frame per second (a new viewer waits at most 1 s), CBR so the Wi-Fi load is steady.
 */
class H264Encoder(
    val width: Int,
    val height: Int,
    private val bitrate: Int,
    private val fps: Int,
    private val onFrame: (EncodedFrame) -> Unit,
) {
    private val codec = MediaCodec.createEncoderByType(MIME)
    val inputSurface: Surface

    @Volatile private var running = false
    private var drainThread: Thread? = null

    init {
        try {
            codec.configure(buildFormat(lowLatency = true), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        } catch (e: Exception) {
            // Some vendor encoders reject optional keys: retry with the bare minimum.
            Log.w(TAG, "Low-latency format rejected, falling back", e)
            codec.reset()
            codec.configure(buildFormat(lowLatency = false), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        }
        inputSurface = codec.createInputSurface()
    }

    private fun buildFormat(lowLatency: Boolean): MediaFormat =
        MediaFormat.createVideoFormat(MIME, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            if (!lowLatency) return@apply

            val caps = codec.codecInfo.getCapabilitiesForType(MIME).encoderCapabilities
            if (caps?.isBitrateModeSupported(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR) == true) {
                setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR)
            }
            setInteger(MediaFormat.KEY_PRIORITY, 0) // 0 = realtime
            if (Build.VERSION.SDK_INT >= 29) {
                setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
                // SPS/PPS in front of every key frame: a viewer can join mid-stream.
                setInteger(MediaFormat.KEY_PREPEND_HEADER_TO_SYNC_FRAMES, 1)
            }
            if (Build.VERSION.SDK_INT >= 30) {
                setInteger(MediaFormat.KEY_LATENCY, 1) // hand out each frame as soon as it is encoded
            }
        }

    fun start() {
        codec.start()
        running = true
        drainThread = thread(name = "encoder-drain") { drain() }
    }

    private fun drain() {
        val info = MediaCodec.BufferInfo()
        while (running) {
            val index = try {
                codec.dequeueOutputBuffer(info, 10_000)
            } catch (e: IllegalStateException) {
                break
            }
            if (index < 0) continue

            val buffer = codec.getOutputBuffer(index)
            if (buffer != null && info.size > 0) {
                buffer.position(info.offset)
                buffer.limit(info.offset + info.size)
                val data = ByteArray(info.size)
                buffer.get(data)
                onFrame(
                    EncodedFrame(
                        data = data,
                        ptsUs = info.presentationTimeUs,
                        isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0,
                        isKeyFrame = info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0,
                    ),
                )
            }
            codec.releaseOutputBuffer(index, false)
        }
    }

    /** Ask for a key frame now (a new viewer connected, or frames were dropped). */
    fun requestKeyFrame() {
        if (!running) return
        try {
            codec.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) })
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Key frame request failed", e)
        }
    }

    fun stop() {
        running = false
        drainThread?.join(500)
        try {
            codec.stop()
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Encoder stop failed", e)
        }
        codec.release()
        inputSurface.release()
    }

    companion object {
        private const val TAG = "H264Encoder"
        private const val MIME = MediaFormat.MIMETYPE_VIDEO_AVC
    }
}
