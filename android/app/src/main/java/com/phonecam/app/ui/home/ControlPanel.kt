package com.phonecam.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.unit.dp
import com.phonecam.app.R
import com.phonecam.app.settings.Lens
import com.phonecam.app.stream.Link
import com.phonecam.app.stream.StreamError
import com.phonecam.app.stream.StreamPhase

/**
 * Right side of Home. One focal point per phase: the Start button when stopped, the address
 * while waiting for OBS, the connected PC while live. The main action stays at the bottom;
 * the rest scrolls when the font is large.
 */
@Composable
fun ControlPanel(
    state: HomeUiState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onOpenSettings: () -> Unit,
    onAddressCopied: () -> Unit,
    onRegeneratePairingCode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stream = state.stream
    Column(modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPill(stream)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.cd_settings))
            }
        }
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (stream.phase) {
                StreamPhase.STOPPED -> StoppedContent(state)
                StreamPhase.ERROR -> ErrorContent(stream.error)
                StreamPhase.STARTING, StreamPhase.WAITING ->
                    WaitingContent(state, onAddressCopied, onRegeneratePairingCode)
                StreamPhase.LIVE -> LiveContent(state)
            }
        }
        Spacer(Modifier.height(12.dp))
        if (state.isRunning) {
            OutlinedButton(onClick = onStop, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.action_stop_streaming), style = MaterialTheme.typography.titleMedium)
            }
        } else {
            Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                val label = if (stream.phase == StreamPhase.ERROR) R.string.action_try_again else R.string.action_start
                Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun StoppedContent(state: HomeUiState) {
    Text(stringResource(R.string.home_stopped_title), style = MaterialTheme.typography.titleMedium)
    Text(
        stringResource(R.string.home_stopped_body),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val s = state.settings
    StatRow(
        listOf(
            stringResource(R.string.value_resolution, s.resolution.height) to stringResource(R.string.stat_resolution),
            stringResource(R.string.value_fps, s.fps) to stringResource(R.string.stat_frame_rate),
            stringResource(if (s.lens == Lens.BACK) R.string.lens_back else R.string.lens_front) to
                stringResource(R.string.stat_camera),
        ),
    )
}

@Composable
private fun ErrorContent(error: StreamError?) {
    val message = when (error) {
        StreamError.CAMERA_BUSY -> R.string.error_camera_busy
        StreamError.CAMERA_DISABLED -> R.string.error_camera_disabled
        StreamError.CAMERA_FAILED, null -> R.string.error_camera_failed
    }
    Text(stringResource(message), style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun WaitingContent(state: HomeUiState, onAddressCopied: () -> Unit, onRegeneratePairingCode: () -> Unit) {
    val address = state.stream.localAddress
    if (address != null) {
        AddressBlock(address, state.stream.port, onAddressCopied)
        state.pairingCode?.let { PairingCodeBlock(it, onRegeneratePairingCode, Modifier.padding(top = 4.dp)) }
    } else {
        Hint(Icons.Outlined.Wifi, AnnotatedString(stringResource(R.string.home_no_network)))
    }
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    Hint(Icons.Outlined.Usb, AnnotatedString.fromHtml(stringResource(R.string.home_usb_hint)))
}

@Composable
private fun LiveContent(state: HomeUiState) {
    val stream = state.stream
    val viewer = stream.viewer
    Overline(stringResource(R.string.home_connected_pc))
    if (viewer != null) {
        val usb = viewer.link == Link.USB
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                if (usb) Icons.Outlined.Usb else Icons.Outlined.Wifi,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                if (usb) stringResource(R.string.home_viewer_usb) else stringResource(R.string.home_viewer_network, viewer.address),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    stream.format?.let { f ->
        StatRow(
            listOf(
                stringResource(R.string.value_resolution, f.height) to stringResource(R.string.stat_resolution),
                stringResource(R.string.value_fps, f.fps) to stringResource(R.string.stat_frame_rate),
                stringResource(R.string.value_mbps, f.bitrateMbps) to stringResource(R.string.stat_bitrate),
            ),
            Modifier.padding(top = 8.dp),
        )
    }
    Spacer(Modifier.height(8.dp))
    Hint(Icons.Outlined.Lock, AnnotatedString(stringResource(R.string.home_lock_hint)))
}

@Composable
private fun StatRow(stats: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    // FlowRow: with a large system font the third stat moves to a new line instead of wrapping.
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        stats.forEach { (value, label) ->
            Column {
                Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
                Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Hint(icon: ImageVector, text: AnnotatedString) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
