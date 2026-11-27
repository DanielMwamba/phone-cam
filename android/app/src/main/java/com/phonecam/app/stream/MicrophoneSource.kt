package com.phonecam.app.stream

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTimestamp
import android.media.MediaRecorder
import android.os.Process
import android.util.Log
import kotlin.concurrent.thread

/** What the microphone sends: PCM signed 16-bit little-endian, announced in the PCAM header. */
data class AudioSpec(val sampleRate: Int = 48_000, val channels: Int = 1) {
    val bytesPerFrame: Int get() = 2 * channels
}

/**
 * Reads the phone microphone in ~10 ms chunks on its own thread and hands each chunk to
 * [onChunk] as an [EncodedFrame] (isAudio), stamped with the capture time of its first sample
 * on the camera's clock, so the PC can line the sound up with the picture.
 *
 * @param cameraClockIsBootTime true when the camera stamps frames with elapsedRealtime
 *   (SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME), false for CLOCK_MONOTONIC (System.nanoTime).
 * @param cameraClockNanos the camera clock itself, used when the audio driver gives no timestamp.
 */
class MicrophoneSource(
    val spec: AudioSpec,
    private val cameraClockIsBootTime: Boolean,
    private val cameraClockNanos: () -> Long,
    private val onChunk: (EncodedFrame) -> Unit,
) {
    @Volatile private var running = false
    private var worker: Thread? = null

    /** False when the microphone cannot be opened (busy, or no permission): stream without sound. */
    @SuppressLint("MissingPermission") // the caller checks RECORD_AUDIO before creating us
    fun start(): Boolean {
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val channelMask = if (spec.channels == 2) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO
        val minBuffer = AudioRecord.getMinBufferSize(spec.sampleRate, channelMask, encoding)
        if (minBuffer <= 0) return false
        val record = try {
            // CAMCORDER: the input tuned for video recording (mic facing the camera direction).
            AudioRecord(MediaRecorder.AudioSource.CAMCORDER, spec.sampleRate, channelMask, encoding, maxOf(minBuffer, chunkBytes * 4))
        } catch (e: RuntimeException) {
            Log.w(TAG, "Cannot open the microphone", e)
            return false
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return false
        }
        running = true
        record.startRecording()
        worker = thread(name = "audio-capture") {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            try {
                captureLoop(record)
            } finally {
                record.stop()
                record.release()
            }
        }
        return true
    }

    private val chunkFrames get() = spec.sampleRate / CHUNKS_PER_SECOND
    private val chunkBytes get() = chunkFrames * spec.bytesPerFrame

    private fun captureLoop(record: AudioRecord) {
        val timebase = if (cameraClockIsBootTime) AudioTimestamp.TIMEBASE_BOOTTIME else AudioTimestamp.TIMEBASE_MONOTONIC
        val stamp = AudioTimestamp()
        var framesRead = 0L
        while (running) {
            val chunk = ByteArray(chunkBytes)
            var filled = 0
            while (filled < chunk.size && running) {
                val n = record.read(chunk, filled, chunk.size - filled)
                if (n < 0) {
                    Log.w(TAG, "AudioRecord.read failed: $n")
                    return
                }
                filled += n
            }
            if (!running) return
            val firstFrame = framesRead
            framesRead += chunkFrames

            // The driver tells when frame N reached the converter; extrapolate to our first frame.
            // Without it, assume the chunk just finished: now minus its duration.
            val captureNanos = if (record.getTimestamp(stamp, timebase) == AudioRecord.SUCCESS) {
                stamp.nanoTime + (firstFrame - stamp.framePosition) * 1_000_000_000L / spec.sampleRate
            } else {
                cameraClockNanos() - chunkFrames * 1_000_000_000L / spec.sampleRate
            }
            onChunk(EncodedFrame(chunk, captureNanos / 1000, isConfig = false, isKeyFrame = false, isAudio = true))
        }
    }

    fun stop() {
        running = false
        worker?.join(500)
        worker = null
    }

    private companion object {
        const val TAG = "MicrophoneSource"
        const val CHUNKS_PER_SECOND = 100 // 10 ms: small enough not to add delay, few enough packets
    }
}
