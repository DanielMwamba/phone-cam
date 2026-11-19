package com.phonecam.app.stream

import java.net.Inet4Address
import java.net.NetworkInterface

/** The phone's IPv4 address on the local network (Wi-Fi or its own hotspot). */
object NetworkAddress {
    /** Interfaces that face the PC; mobile data (rmnet, ccmni) never reaches it. */
    private val LOCAL_PREFIXES = listOf("wlan", "ap", "swlan", "eth", "rndis", "usb")

    fun localIpv4(): String? = try {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && LOCAL_PREFIXES.any(it.name::startsWith) }
            .sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .firstNotNullOfOrNull { it.hostAddress }
    } catch (e: java.net.SocketException) {
        null
    }

    fun isLoopback(address: String): Boolean = address == "127.0.0.1" || address == "::1"
}
