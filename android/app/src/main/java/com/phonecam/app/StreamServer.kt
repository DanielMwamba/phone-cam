package com.phonecam.app

import android.util.Log
import java.io.IOException
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/**
 * TCP server on the phone. The PC connects (ffplay now, the OBS plugin later) and receives
 * a raw H.264 Annex-B stream. One viewer at a time: a new connection replaces the old one.
 *
 * Latency guard: frames wait in a small queue. If the network falls behind and the queue
 * fills, we drop everything and restart from the next key frame instead of letting delay
 * pile up (TCP would otherwise keep every late frame and the image would drift seconds behind).
 */
class StreamServer(
    private val port: Int,
    private val listener: Listener,
) {
    interface Listener {
        fun onClientConnected(address: String)
        fun onClientDisconnected()
        fun onKeyFrameNeeded()
    }

    /**
     * One connected viewer with its OWN queue. A shared queue let the old sender thread,
     * still blocked in poll(), steal the first key frame meant for the new viewer.
     */
    private class Session(val socket: Socket) {
        val queue = ArrayBlockingQueue<ByteArray>(MAX_QUEUED_FRAMES)
        @Volatile var waitingForKeyFrame = true
    }

    @Volatile private var running = false
    @Volatile private var session: Session? = null
    @Volatile private var codecConfig: ByteArray? = null
    private var serverSocket: ServerSocket? = null

    val framesSent = AtomicLong()
    val bytesSent = AtomicLong()
    val framesDropped = AtomicLong()

    val hasClient: Boolean get() = session != null

    fun start() {
        running = true
        thread(name = "stream-accept") { acceptLoop() }
    }

    private fun acceptLoop() {
        val server = try {
            ServerSocket(port).apply { reuseAddress = true }
        } catch (e: IOException) {
            Log.e(TAG, "Cannot listen on port $port", e)
            return
        }
        serverSocket = server
        while (running) {
            val socket = try {
                server.accept()
            } catch (e: IOException) {
                break
            }
            socket.tcpNoDelay = true // send each frame now, do not wait to fill a packet
            val newSession = Session(socket)
            session?.socket?.closeQuietly()
            session = newSession
            listener.onClientConnected(socket.inetAddress.hostAddress ?: "?")
            listener.onKeyFrameNeeded()
            thread(name = "stream-send") { sendLoop(newSession) }
        }
    }

    private fun sendLoop(s: Session) {
        try {
            val out = s.socket.getOutputStream()
            while (running && session === s) {
                val frame = s.queue.poll(200, TimeUnit.MILLISECONDS) ?: continue
                out.write(frame)
                framesSent.incrementAndGet()
                bytesSent.addAndGet(frame.size.toLong())
            }
        } catch (e: IOException) {
            Log.i(TAG, "Viewer gone: ${e.message}")
        } finally {
            if (session === s) {
                session = null
                listener.onClientDisconnected()
            }
            s.socket.closeQuietly()
        }
    }

    /** Called from the encoder thread for every output buffer. */
    fun offer(encoded: EncodedFrame) {
        if (encoded.isConfig) {
            codecConfig = encoded.data
            return
        }
        val s = session ?: return
        if (s.waitingForKeyFrame) {
            if (!encoded.isKeyFrame) return
            s.waitingForKeyFrame = false
        }
        // Every key frame carries SPS/PPS, so a decoder can always start from it.
        // Some encoders (Samsung's included) ignore KEY_PREPEND_HEADER_TO_SYNC_FRAMES.
        val frame = if (encoded.isKeyFrame) withCodecConfig(encoded.data) else encoded.data
        if (!s.queue.offer(frame)) {
            s.queue.clear()
            s.waitingForKeyFrame = true
            framesDropped.incrementAndGet()
            listener.onKeyFrameNeeded()
        }
    }

    private fun withCodecConfig(keyFrame: ByteArray): ByteArray {
        val config = codecConfig ?: return keyFrame
        if (firstNalType(keyFrame) == NAL_SPS) return keyFrame
        return config + keyFrame
    }

    /** NAL unit type right after the first Annex-B start code (00 00 01 or 00 00 00 01). */
    private fun firstNalType(data: ByteArray): Int {
        val headerIndex = when {
            data.size > 4 && data[0] == 0.toByte() && data[1] == 0.toByte() &&
                data[2] == 0.toByte() && data[3] == 1.toByte() -> 4
            data.size > 3 && data[0] == 0.toByte() && data[1] == 0.toByte() &&
                data[2] == 1.toByte() -> 3
            else -> return -1
        }
        return data[headerIndex].toInt() and 0x1F
    }

    fun stop() {
        running = false
        try {
            serverSocket?.close()
        } catch (_: IOException) {
        }
        session?.socket?.closeQuietly()
        session = null
    }

    companion object {
        private const val TAG = "StreamServer"
        private const val MAX_QUEUED_FRAMES = 6 // ~200 ms at 30 fps
        private const val NAL_SPS = 7

        private fun Socket.closeQuietly() {
            try {
                close()
            } catch (_: IOException) {
            }
        }
    }
}
