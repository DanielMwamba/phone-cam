package com.phonecam.app.ui.permission

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.phonecam.app.R

/**
 * First launch: says why each permission is needed before the system dialogs. Asks for the
 * camera and, on Android 13+, notifications (the foreground-service notification is the only
 * control with the screen locked). If the camera is refused for good, offers the app settings.
 */
@Composable
fun PermissionScreen(onCameraGranted: () -> Unit) {
    val activity = LocalActivity.current
    val context = LocalContext.current
    var deniedForGood by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.CAMERA] == true) {
            onCameraGranted()
        } else {
            // No rationale after a refusal = "don't ask again": only the settings can fix it.
            deniedForGood = activity?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == false
        }
    }
    val permissions = buildList {
        add(Manifest.permission.CAMERA)
        add(Manifest.permission.RECORD_AUDIO) // optional: refused = video without sound
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()

    Surface(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(48.dp, Alignment.CenterHorizontally),
        ) {
            Box(
                Modifier
                    .size(200.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (deniedForGood) Icons.Outlined.VideocamOff else Icons.Outlined.Videocam,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(88.dp),
                )
            }
            Column(
                Modifier.widthIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (deniedForGood) {
                    Text(stringResource(R.string.permission_denied_title), style = MaterialTheme.typography.headlineSmall)
                    Text(
                        stringResource(R.string.permission_denied_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                            )
                        },
                        modifier = Modifier.padding(top = 12.dp).height(56.dp),
                    ) { Text(stringResource(R.string.permission_open_settings)) }
                } else {
                    Text(stringResource(R.string.permission_title), style = MaterialTheme.typography.headlineSmall)
                    Reason(Icons.Outlined.Videocam, stringResource(R.string.permission_camera))
                    Reason(Icons.Outlined.Mic, stringResource(R.string.permission_microphone))
                    if (Build.VERSION.SDK_INT >= 33) {
                        Reason(Icons.Outlined.NotificationsActive, stringResource(R.string.permission_notifications))
                    }
                    Reason(Icons.Outlined.Wifi, stringResource(R.string.permission_local))
                    Button(
                        onClick = { launcher.launch(permissions) },
                        modifier = Modifier.padding(top = 12.dp).height(56.dp),
                    ) { Text(stringResource(R.string.permission_allow)) }
                }
            }
        }
    }
}

@Composable
private fun Reason(icon: ImageVector, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
