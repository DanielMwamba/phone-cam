package com.phonecam.app.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * Stream settings on disk (Jetpack DataStore): async, survives process death, observable as a
 * Flow so the UI updates as soon as a value changes.
 */
class SettingsRepository(context: Context) {
    private val store = context.applicationContext.settingsStore

    val settings: Flow<StreamSettings> = store.data.map { it.toSettings() }

    suspend fun current(): StreamSettings = settings.first()

    suspend fun setResolution(value: Resolution) = store.edit { it[RESOLUTION] = value.name }

    suspend fun setFps(value: Int) = store.edit { it[FPS] = value }

    suspend fun setBitrateMbps(value: Int) = store.edit {
        it[BITRATE_MBPS] = value.coerceIn(StreamSettings.BITRATE_RANGE_MBPS)
    }

    suspend fun setLens(value: Lens) = store.edit { it[LENS] = value.name }

    suspend fun setShowLatency(value: Boolean) = store.edit { it[SHOW_LATENCY] = value }

    suspend fun setKeepScreenOn(value: Boolean) = store.edit { it[KEEP_SCREEN_ON] = value }

    private fun Preferences.toSettings(): StreamSettings {
        val defaults = StreamSettings()
        return StreamSettings(
            resolution = this[RESOLUTION]?.let { name -> Resolution.entries.firstOrNull { it.name == name } }
                ?: defaults.resolution,
            fps = this[FPS] ?: defaults.fps,
            bitrateMbps = this[BITRATE_MBPS] ?: defaults.bitrateMbps,
            lens = this[LENS]?.let { name -> Lens.entries.firstOrNull { it.name == name } } ?: defaults.lens,
            showLatency = this[SHOW_LATENCY] ?: defaults.showLatency,
            keepScreenOn = this[KEEP_SCREEN_ON] ?: defaults.keepScreenOn,
        )
    }

    private companion object {
        val RESOLUTION = stringPreferencesKey("resolution")
        val FPS = intPreferencesKey("fps")
        val BITRATE_MBPS = intPreferencesKey("bitrate_mbps")
        val LENS = stringPreferencesKey("lens")
        val SHOW_LATENCY = booleanPreferencesKey("show_latency")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
    }
}
