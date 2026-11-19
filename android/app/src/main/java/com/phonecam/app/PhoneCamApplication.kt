package com.phonecam.app

import android.app.Application
import android.content.Context
import com.phonecam.app.settings.SettingsRepository
import com.phonecam.app.stream.CameraCatalog
import com.phonecam.app.stream.StreamController
import com.phonecam.app.stream.StreamNotification

/**
 * Manual dependency injection: one container of app-wide objects, built once. Enough for an
 * app this size; Hilt would add codegen and build time for no gain here.
 */
class AppContainer(context: Context) {
    val settingsRepository = SettingsRepository(context)
    val streamController = StreamController(context)
    val cameraCatalog = CameraCatalog(context)
}

class PhoneCamApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        StreamNotification.createChannel(this)
    }
}
