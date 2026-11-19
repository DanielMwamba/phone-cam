package com.phonecam.app.ui.home

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Two-finger pinch zoom. The ratio is accumulated locally during the gesture, starting from
 * [zoom] at touch-down: the camera state only comes back a frame later, so multiplying by it at
 * each event would lose part of the pinch. One finger is left alone (tap to focus still works).
 */
fun Modifier.pinchToZoom(
    zoom: Float,
    range: ClosedFloatingPointRange<Float>,
    onZoom: (Float) -> Unit,
): Modifier = composed {
    val startZoom by rememberUpdatedState(zoom)
    val zoomRange by rememberUpdatedState(range)
    val onZoomChange by rememberUpdatedState(onZoom)
    pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var current = startZoom
            do {
                val event = awaitPointerEvent()
                if (event.changes.count { it.pressed } >= 2) {
                    val factor = event.calculateZoom()
                    if (factor != 1f) {
                        current = (current * factor).coerceIn(zoomRange)
                        onZoomChange(current)
                        event.changes.forEach { it.consume() }
                    }
                }
            } while (event.changes.any { it.pressed })
        }
    }
}
