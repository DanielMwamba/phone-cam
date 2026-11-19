package com.phonecam.app.stream

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager

/**
 * Locks held while streaming.
 *
 * - Wi-Fi LOW_LATENCY: Android's Wi-Fi power save puts the radio to sleep between packets,
 *   which added tens of ms of jitter (ping 60 -> 25 ms). Android only honours it while the
 *   app is in front with the screen on; with the screen off the radio may save power again.
 * - Partial wake lock: keeps the CPU running the encoder and sockets with the screen off.
 */
class StreamLocks(context: Context) {
    private val appContext = context.applicationContext
    private var wifiLock: WifiManager.WifiLock? = null
    private var wakeLock: PowerManager.WakeLock? = null

    fun acquire() {
        if (wifiLock?.isHeld != true) {
            val wifi = appContext.getSystemService(WifiManager::class.java)
            @Suppress("DEPRECATION")
            val mode = if (Build.VERSION.SDK_INT >= 29) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wifi?.createWifiLock(mode, "PhoneCam:stream")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }
        if (wakeLock?.isHeld != true) {
            val power = appContext.getSystemService(PowerManager::class.java)
            wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PhoneCam:stream").apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    fun release() {
        wifiLock?.release()
        wifiLock = null
        wakeLock?.release()
        wakeLock = null
    }
}
