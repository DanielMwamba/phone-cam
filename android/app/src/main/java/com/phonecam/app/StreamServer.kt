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

    private val queue = ArrayBlockingQueue<ByteArray>(MAX_QUEUED_FRAMES)

    @Volatile private var running = false
    @Volatile private var client: Socket? = null
    @Volatile private var waitingForKeyFrame = true
    @Volatile private var codecConfig: ByteArray? = null
    private var serverSocket: ServerSocket? = null

    val framesSent = AtomicLong()
    val bytesSent = AtomicLong()
    val framesDropped = AtomicLong()

    val hasClient: Boolean get() = client != null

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
            client?.closeQuietly()
            queue.clear()
            waitingForKeyFrame = true
            client = socket
            listener.onClientConnected(socket.inetAddress.hostAddress ?: "?")
            listener.onKeyFrameNeeded()
            thread(name = "stream-send") { sendLoop(socket) }
        }
    }

    private fun sendLoop(socket: Socket) {
        try {
            val out = socket.getOutputStream()
            codecConfig?.let { out.write(it) } // SPS/PPS first so the decoder can start
            while (running && client === socket) {
                val frame = queue.poll(200, TimeUnit.MILLISECONDS) ?: continue
                out.write(frame)
                framesSent.incrementAndGet()
                bytesSent.addAndGet(frame.size.toLong())
            }
        } catch (e: IOException) {
            Log.i(TAG, "Viewer gone: ${e.message}")
        } finally {
            if (client === socket) {
                client = null
                listener.onClientDisconnected()
            }
            socket.closeQuietly()
        }
    }

    /** Called from the encoder thread for every output buffer. */
    fun offer(data: ByteArray, isConfig: Boolean, isKeyFrame: Boolean) {
        if (isConfig) {
            codecConfig = data
            if (client != null) queue.offer(data)
            return
        }
        if (client == null) return
        if (waitingForKeyFrame) {
            if (!isKeyFrame) return
            waitingForKeyFrame = false
        }
        if (!queue.offer(data)) {
            queue.clear()
            waitingForKeyFrame = true
            framesDropped.incrementAndGet()
            listener.onKeyFrameNeeded()
        }
    }

    fun stop() {
        running = false
        try {
            serverSocket?.close()
        } catch (_: IOException) {
        }
        client?.closeQuietly()
        client = null
        queue.clear()
    }

    private fun Socket.closeQuietly() {
        try {
            close()
        } catch (_: IOException) {
        }
    }

    companion object {
        private const val TAG = "StreamServer"
        private const val MAX_QUEUED_FRAMES = 6 // ~200 ms at 30 fps
    }
}
