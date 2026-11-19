package com.phonecam.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.phonecam.app.ui.home.HomeScreen
import com.phonecam.app.ui.permission.PermissionScreen
import com.phonecam.app.ui.settings.SettingsScreen

private enum class Screen { HOME, SETTINGS }

/**
 * Root: permission gate, then Home <-> Settings. Two destinations do not justify the
 * Navigation library; a saved enum plus BackHandler does the job.
 */
@Composable
fun PhoneCamApp() {
    val context = LocalContext.current
    var cameraGranted by remember { mutableStateOf(hasCameraPermission(context)) }
    // The user may grant or revoke it in the system settings while we are in the background.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { cameraGranted = hasCameraPermission(context) }

    if (!cameraGranted) {
        PermissionScreen(onCameraGranted = { cameraGranted = true })
        return
    }

    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    BackHandler(enabled = screen == Screen.SETTINGS) { screen = Screen.HOME }
    AnimatedContent(targetState = screen, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") {
        when (it) {
            Screen.HOME -> HomeScreen(onOpenSettings = { screen = Screen.SETTINGS })
            Screen.SETTINGS -> SettingsScreen(onBack = { screen = Screen.HOME })
        }
    }
}

private fun hasCameraPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
