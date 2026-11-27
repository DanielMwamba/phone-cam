package com.phonecam.app.stream

import android.util.Log
import java.io.DataInputStream
import java.net.Socket

/** Runs on a new connection before it may replace the current viewer. */
fun interface ConnectionGate {
    /** True lets the viewer in. Runs on its own thread; the socket has a read timeout. */
    fun admit(socket: Socket): Boolean
}

/**
 * PCAM v2 handshake (`docs/protocol.md`): hello, then the pairing code check for Wi-Fi
 * clients. USB clients (localhost, through `adb forward`) skip the code.
 *
 * @param code read at each connection, so a new code applies right away.
 */
class PcamHandshake(
    private val code: () -> String,
    private val guard: PairingGuard = PairingGuard(),
) : ConnectionGate {

    override fun admit(socket: Socket): Boolean {
        val out = socket.getOutputStream()
        if (socket.inetAddress.isLoopbackAddress) {
            out.write(PcamProtocol.hello(nonce = null))
            return true
        }

        val nonce = PairingAuth.newNonce()
        out.write(PcamProtocol.hello(nonce))
        val response = ByteArray(PairingAuth.RESPONSE_SIZE)
        // Read the answer even when locked: closing with unread bytes makes TCP send a reset,
        // and the PC could lose the "locked" byte and show a vague network error instead.
        DataInputStream(socket.getInputStream()).readFully(response)

        val status = when {
            guard.isLocked() -> PcamProtocol.PAIRING_LOCKED
            PairingAuth.verify(code(), nonce, response) -> PcamProtocol.PAIRING_OK.also { guard.onSuccess() }
            else -> PcamProtocol.PAIRING_WRONG_CODE.also { guard.onFailure() }
        }
        out.write(status)
        if (status != PcamProtocol.PAIRING_OK) {
            Log.i(TAG, "Refused ${socket.inetAddress.hostAddress}: status $status")
        }
        return status == PcamProtocol.PAIRING_OK
    }

    private companion object {
        const val TAG = "PcamHandshake"
    }
}
