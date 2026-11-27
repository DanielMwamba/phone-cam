package com.phonecam.app.stream

import android.os.SystemClock
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Challenge-response: the PC proves it knows the code without sending it. */
object PairingAuth {
    const val NONCE_SIZE = 16
    const val RESPONSE_SIZE = 32
    private val CONTEXT = "PCAM-PAIR".toByteArray(Charsets.US_ASCII)
    private val random = SecureRandom()

    fun newNonce(): ByteArray = ByteArray(NONCE_SIZE).also(random::nextBytes)

    fun expectedResponse(code: String, nonce: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(code.toByteArray(Charsets.US_ASCII), "HmacSHA256"))
        mac.update(CONTEXT)
        return mac.doFinal(nonce)
    }

    /** Constant-time compare, so the answer time does not leak how many bytes matched. */
    fun verify(code: String, nonce: ByteArray, response: ByteArray): Boolean =
        MessageDigest.isEqual(expectedResponse(code, nonce), response)
}

/**
 * Slows down code guessing: after [maxFailures] wrong codes in a row, every Wi-Fi client is
 * refused for [lockMillis]. A correct code resets the count. Thread-safe.
 */
class PairingGuard(
    private val maxFailures: Int = 5,
    private val lockMillis: Long = 60_000,
    private val now: () -> Long = SystemClock::elapsedRealtime,
) {
    private var failures = 0
    private var lockedUntil = 0L

    @Synchronized
    fun isLocked(): Boolean = now() < lockedUntil

    @Synchronized
    fun onSuccess() {
        failures = 0
    }

    @Synchronized
    fun onFailure() {
        failures++
        if (failures >= maxFailures) {
            failures = 0
            lockedUntil = now() + lockMillis
        }
    }
}
