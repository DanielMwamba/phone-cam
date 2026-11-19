package com.phonecam.app.ui.home

import android.graphics.SurfaceTexture
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.phonecam.app.R
import com.phonecam.app.stream.StreamPhase
import com.phonecam.app.ui.theme.OverlayTextStyle
import com.phonecam.app.ui.theme.VideoColors
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Left side of Home (or the whole screen in full-screen mode): the 16:9 picture centred in black,
 * camera controls in the letterbox above and below it (fixed dark scrims, the picture is never
 * themed), tap to focus, pinch to zoom. In full screen the controls fade out after a few seconds
 * and come back on any tap.
 */
@Composable
fun VideoArea(
    state: HomeUiState,
    fullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onTextureAvailable: (SurfaceTexture) -> Unit,
    onTextureDestroyed: (SurfaceTexture) -> Unit,
    onTorch: (Boolean) -> Unit,
    onSwitchLens: () -> Unit,
    onZoom: (Float) -> Unit,
    onFocus: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val stream = state.stream
    // Bumped on every touch: restarts the auto-hide timer and shows the controls again.
    var lastTouch by remember { mutableLongStateOf(0L) }
    var controlsVisible by remember { mutableStateOf(true) }
    val touched = { lastTouch = System.nanoTime() }
    LaunchedEffect(fullscreen, lastTouch) {
        controlsVisible = true
        if (fullscreen) {
            delay(CONTROLS_TIMEOUT_MS)
            controlsVisible = false
        }
    }
    // Zoom readout ("2.3x") shown while the zoom changes, gone a second after.
    var zoomReadout by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(zoomReadout) {
        if (zoomReadout != null) {
            delay(1_000)
            zoomReadout = null
        }
    }
    val zoomTo = { ratio: Float ->
        touched()
        zoomReadout = ratio
        onZoom(ratio)
    }

    Box(
        modifier
            .background(VideoColors.background)
            .windowInsetsPadding(
                // Alone on screen in full screen: keep clear of the cutout and bars on every side.
                if (fullscreen) WindowInsets.safeDrawing else WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical),
            )
            .then(
                if (state.isRunning) {
                    Modifier
                        .pinchToZoom(stream.camera.zoom, stream.camera.zoomRange, zoomTo)
                        .pointerInput(Unit) { detectTapGestures { touched() } }
                } else {
                    Modifier
                },
            ),
    ) {
        Box(
            Modifier
                .align(Alignment.Center)
                // No fillMaxWidth: aspectRatio alone fits the largest 16:9 box (full height in
                // full screen on a 20:9 phone) instead of stretching the picture.
                .aspectRatio(16f / 9f),
        ) {
            // Always composed, so the texture is ready the moment a session starts.
            CameraPreview(onTextureAvailable, onTextureDestroyed, Modifier.fillMaxSize())
            if (state.isRunning) {
                FocusLayer(
                    onFocus = { x, y ->
                        touched()
                        onFocus(x, y)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                if (state.settings.showLatency) {
                    LatencyOverlay(stream, Modifier.align(Alignment.BottomStart).padding(12.dp))
                }
            } else {
                CameraOff(Modifier.fillMaxSize())
            }
        }
        zoomReadout?.let { ratio ->
            Text(
                text = "%.1f×".format(ratio),
                style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                color = VideoColors.content,
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(CircleShape)
                    .background(VideoColors.scrim)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopStart),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnimatedVisibility(stream.phase == StreamPhase.LIVE, enter = fadeIn(), exit = fadeOut()) {
                    VideoLivePill(Modifier.padding(start = 4.dp))
                }
                Spacer(Modifier.weight(1f))
                if (state.isRunning && stream.camera.torchAvailable) TorchButton(stream.camera.torchOn, onTorch)
                if (state.isRunning && state.canSwitchLens) {
                    IconButton(onClick = onSwitchLens, colors = videoIconColors()) {
                        Icon(Icons.Outlined.Cameraswitch, stringResource(R.string.cd_switch_camera))
                    }
                }
                if (state.isRunning || fullscreen) {
                    IconButton(onClick = onToggleFullscreen, colors = videoIconColors()) {
                        Icon(
                            if (fullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                            stringResource(if (fullscreen) R.string.cd_exit_fullscreen else R.string.cd_fullscreen),
                        )
                    }
                }
            }
        }
        val stops = state.zoomStops
        if (state.isRunning && stops.size > 1) {
            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp),
            ) {
                ZoomBar(stops = stops, current = stream.camera.zoom, onZoom = zoomTo)
            }
        }
    }
}

private const val CONTROLS_TIMEOUT_MS = 3_000L

@Composable
private fun videoIconColors() = IconButtonDefaults.iconButtonColors(
    containerColor = VideoColors.scrim,
    contentColor = VideoColors.content,
)

@Composable
private fun TorchButton(on: Boolean, onTorch: (Boolean) -> Unit) {
    FilledIconToggleButton(
        checked = on,
        onCheckedChange = onTorch,
        colors = IconButtonDefaults.filledIconToggleButtonColors(
            containerColor = VideoColors.scrim,
            contentColor = VideoColors.content,
            checkedContainerColor = VideoColors.content,
            checkedContentColor = VideoColors.background,
        ),
    ) {
        Icon(
            if (on) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff,
            contentDescription = stringResource(if (on) R.string.cd_torch_on else R.string.cd_torch_off),
        )
    }
}

/** Zoom presets as on-video chips: one pill of scrim, the selected stop in white. */
@Composable
private fun ZoomBar(stops: List<Float>, current: Float, onZoom: (Float) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(CircleShape)
            .background(VideoColors.scrim)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        stops.forEach { stop ->
            val selected = kotlin.math.abs(stop - current) < 0.05f
            val label = if (stop % 1f == 0f) "${stop.toInt()}×" else "$stop×"
            val description = stringResource(R.string.cd_zoom, label)
            Box(
                Modifier
                    .size(width = 48.dp, height = 40.dp)
                    .clip(CircleShape)
                    .background(if (selected) VideoColors.content else VideoColors.scrim.copy(alpha = 0f))
                    .semantics {
                        role = Role.RadioButton
                        this.selected = selected
                        contentDescription = description
                    }
                    .pointerInput(stop) { detectTapGestures { onZoom(stop) } },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = androidx.compose.material3.MaterialTheme.typography.labelLarge,
                    color = if (selected) VideoColors.background else VideoColors.content,
                )
            }
        }
    }
}

/** Tap to focus: a 72dp ring where the user tapped, for a second. */
@Composable
private fun FocusLayer(onFocus: (Float, Float) -> Unit, modifier: Modifier = Modifier) {
    var ring by remember { mutableStateOf<Offset?>(null) }
    val ringSize = 72.dp
    val half = with(LocalDensity.current) { (ringSize / 2).toPx() }
    LaunchedEffect(ring) {
        if (ring != null) {
            delay(1_000)
            ring = null
        }
    }
    Box(
        modifier.pointerInput(Unit) {
            detectTapGestures { tap ->
                ring = tap
                onFocus(tap.x / size.width, tap.y / size.height)
            }
        },
    ) {
        ring?.let { at ->
            Box(
                Modifier
                    .offset { IntOffset((at.x - half).roundToInt(), (at.y - half).roundToInt()) }
                    .size(ringSize)
                    .border(2.dp, VideoColors.content, RoundedCornerShape(8.dp)),
            )
        }
    }
}

@Composable
private fun LatencyOverlay(stream: com.phonecam.app.stream.StreamState, modifier: Modifier = Modifier) {
    val stats = stream.stats ?: return
    val avg = stats.captureToEncodedMs ?: return
    Text(
        text = stringResource(
            R.string.latency_overlay,
            avg.roundToInt(),
            (stats.captureToEncodedMaxMs ?: avg).roundToInt(),
            stats.mbps,
            stats.fps,
            stats.dropped,
        ),
        style = OverlayTextStyle,
        color = VideoColors.content,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(VideoColors.scrim)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
private fun CameraOff(modifier: Modifier = Modifier) {
    Column(
        modifier.background(VideoColors.background),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Outlined.VideocamOff, contentDescription = null, tint = VideoColors.content.copy(alpha = 0.7f))
        Text(
            stringResource(R.string.home_camera_off),
            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            color = VideoColors.content.copy(alpha = 0.7f),
        )
    }
}
