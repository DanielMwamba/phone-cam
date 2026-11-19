package com.phonecam.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.phonecam.app.R
import com.phonecam.app.stream.StreamPhase
import com.phonecam.app.stream.StreamState
import com.phonecam.app.ui.theme.LocalStatusColors
import com.phonecam.app.ui.theme.VideoColors

/**
 * The "tally light": dot + words, never colour alone. A polite live region, so TalkBack says
 * "Live in OBS" when the PC connects.
 */
@Composable
fun StatusPill(state: StreamState, modifier: Modifier = Modifier) {
    val status = LocalStatusColors.current
    val scheme = MaterialTheme.colorScheme
    val (container, content, dot) = when (state.phase) {
        StreamPhase.LIVE -> Triple(status.liveContainer, status.onLiveContainer, status.live)
        StreamPhase.WAITING, StreamPhase.STARTING -> Triple(status.waitContainer, status.onWaitContainer, status.wait)
        StreamPhase.ERROR -> Triple(scheme.errorContainer, scheme.onErrorContainer, scheme.error)
        StreamPhase.STOPPED -> Triple(scheme.surfaceContainerHighest, scheme.onSurfaceVariant, scheme.onSurfaceVariant)
    }
    Pill(
        text = stringResource(phaseLabel(state)),
        container = container,
        content = content,
        dot = dot,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** Compact "Live" pill drawn on the video (fixed dark scrim, same in every theme). */
@Composable
fun VideoLivePill(modifier: Modifier = Modifier) {
    Pill(
        text = stringResource(R.string.status_live_short),
        container = VideoColors.scrim,
        content = VideoColors.content,
        dot = VideoColors.liveDot,
        modifier = modifier,
    )
}

private fun phaseLabel(state: StreamState): Int = when (state.phase) {
    StreamPhase.STOPPED -> R.string.status_stopped
    StreamPhase.STARTING -> R.string.status_starting
    StreamPhase.WAITING -> R.string.status_waiting
    StreamPhase.LIVE -> if (state.viewer?.isObs == false) R.string.status_live_raw else R.string.status_live
    StreamPhase.ERROR -> R.string.status_error
}

@Composable
private fun Pill(text: String, container: Color, content: Color, dot: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .height(32.dp)
            .clip(CircleShape)
            .background(container)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dot),
        )
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1, softWrap = false)
    }
}
