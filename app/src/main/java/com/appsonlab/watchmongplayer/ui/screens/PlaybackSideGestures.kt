package com.appsonlab.watchmongplayer.ui.screens

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs

internal enum class PlaybackGesture { CONTRAST, VOLUME, SEEK }

internal fun adjustedVideoZoom(current: Float, factor: Float): Float =
    if (factor.isFinite() && factor > 0f) (current * factor).coerceIn(.5f, 3f) else current

internal fun Modifier.playbackSideGestures(
    enableZoom: Boolean,
    locked: Boolean,
    onTap: () -> Unit,
    onZoom: (Float) -> Unit,
    onBegin: (PlaybackGesture) -> Unit,
    onChange: (PlaybackGesture, Float) -> Unit,
    onFinish: (PlaybackGesture) -> Unit
): Modifier = composed {
    val tap by rememberUpdatedState(onTap)
    val zoom by rememberUpdatedState(onZoom)
    val begin by rememberUpdatedState(onBegin)
    val change by rememberUpdatedState(onChange)
    val finish by rememberUpdatedState(onFinish)
    pointerInput(enableZoom, locked) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
            var tapCandidate = true
            if (locked) down.consume()
            val point = down.position
            val inVerticalBand = point.y >= size.height * 0.10f && point.y <= size.height * 0.88f
            val verticalSide = when {
                !inVerticalBand -> null
                point.x <= size.width * 0.42f -> PlaybackGesture.CONTRAST
                point.x >= size.width * 0.58f -> PlaybackGesture.VOLUME
                else -> null
            }
            var activeGesture: PlaybackGesture? = null
            var pinching = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val touches = event.changes.count { it.pressed }
                    if (touches >= 2 || event.changes.any { (it.position - point).getDistance() > viewConfiguration.touchSlop }) {
                        tapCandidate = false
                    }
                    if (locked) event.changes.forEach { it.consume() }
                    if (touches == 0) {
                        if (tapCandidate) tap()
                        break
                    }
                    if (locked) continue
                    if (enableZoom && touches >= 2) {
                        activeGesture?.let { finish(it); activeGesture = null }
                        pinching = true
                        val factor = event.calculateZoom()
                        if (factor != 1f) zoom(factor)
                        event.changes.forEach { it.consume() }
                        continue
                    }
                    if (pinching) {
                        event.changes.forEach { it.consume() }
                        continue
                    }
                    val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!pointer.pressed || touches != 1) break
                    val delta = pointer.position - point
                    if (activeGesture == null && (abs(delta.x) > viewConfiguration.touchSlop || abs(delta.y) > viewConfiguration.touchSlop)) {
                        activeGesture = if (abs(delta.x) > abs(delta.y)) {
                            PlaybackGesture.SEEK
                        } else {
                            verticalSide
                        }
                        activeGesture?.let { begin(it) }
                    }
                    val current = activeGesture
                    if (current != null) {
                        pointer.consume()
                        val normalized = if (current == PlaybackGesture.SEEK) {
                            (delta.x / size.width.coerceAtLeast(1).toFloat()).coerceIn(-1f, 1f)
                        } else {
                            (-delta.y / (size.height * 0.65f).coerceAtLeast(1f)).coerceIn(-1f, 1f)
                        }
                        change(current, normalized)
                    }
                }
            } finally {
                activeGesture?.let { finish(it) }
            }
        }
    }
}
