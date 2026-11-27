package com.phonecam.app.settings

import java.security.SecureRandom

/** The 6-digit code the user types once in the OBS source (PCAM v2, `docs/protocol.md`). */
object PairingCode {
    const val LENGTH = 6
    private val random = SecureRandom()

    fun generate(): String = random.nextInt(1_000_000).toString().padStart(LENGTH, '0')

    fun isValid(code: String?): Boolean = code != null && code.length == LENGTH && code.all { it in '0'..'9' }

    /** "482913" -> "482 913": easier to read aloud and to copy by eye. */
    fun display(code: String): String = code.chunked(3).joinToString(" ")
}
