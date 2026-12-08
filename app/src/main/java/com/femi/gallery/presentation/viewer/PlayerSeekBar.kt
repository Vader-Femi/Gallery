package com.femi.gallery.presentation.viewer

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.femi.gallery.R
import com.femi.gallery.domain.player.PlayerTime
import com.femi.gallery.domain.player.SeekMath
import kotlin.math.max

private val BarTouchHeight = 48.dp
private val RestingTrack = 8.dp
private val ScrubbingTrack = 16.dp

/**
 * The seek bar of the player: a rounded track with what is buffered and what is played, and a pill handle. It
 * thickens under the finger on a spring, with a tick as it is grabbed (through the haptics gate). A touch anywhere on
 * it jumps there, and dragging moves along it. [onScrubStart] and [onScrub] report the position under the finger;
 * [onScrubEnd] gets the position to seek to, or null when the gesture was taken away from the bar.
 */
@Composable
internal fun PlayerSeekBar(
    positionMs: Long,
    bufferedMs: Long,
    durationMs: Long,
    onScrubStart: () -> Unit,
    onScrub: (Long) -> Unit,
    onScrubEnd: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val currentDuration by rememberUpdatedState(durationMs)
    val currentStart by rememberUpdatedState(onScrubStart)
    val currentScrub by rememberUpdatedState(onScrub)
    val currentEnd by rememberUpdatedState(onScrubEnd)
    var scrubFraction by remember { mutableStateOf<Float?>(null) }

    val shownFraction = scrubFraction ?: SeekMath.fraction(positionMs, durationMs)
    val bufferedFraction = SeekMath.fraction(bufferedMs, durationMs)
    val trackHeight by animateDpAsState(
        targetValue = if (scrubFraction != null) ScrubbingTrack else RestingTrack,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "seek track",
    )
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val bufferedColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
    val playedColor = MaterialTheme.colorScheme.primary

    val description = stringResource(R.string.player_seek_bar)
    val position = stringResource(R.string.player_position_of, PlayerTime.format(positionMs), PlayerTime.format(durationMs))

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(BarTouchHeight)
            .semantics {
                contentDescription = description
                stateDescription = position
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val width = size.width.toFloat()
                    var fraction = SeekMath.fractionAt(down.position.x, width)
                    var committed = false
                    scrubFraction = fraction
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    currentStart()
                    currentScrub(SeekMath.positionAt(fraction, currentDuration))
                    down.consume()
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            fraction = SeekMath.fractionAt(change.position.x, width)
                            scrubFraction = fraction
                            currentScrub(SeekMath.positionAt(fraction, currentDuration))
                            if (!change.pressed) {
                                committed = true
                                break
                            }
                            change.consume()
                        }
                    } finally {
                        scrubFraction = null
                        currentEnd(if (committed) SeekMath.positionAt(fraction, currentDuration) else null)
                    }
                }
            },
    ) {
        val width = size.width
        val track = trackHeight.coerceAtLeast(0.dp).toPx() // a spring can overshoot below zero
        val top = (size.height - track) / 2f
        val corner = CornerRadius(track / 2f, track / 2f)
        val handleWidth = 4.dp.toPx()
        val gap = 6.dp.toPx()

        drawRoundRect(trackColor, Offset(0f, top), Size(width, track), corner)
        if (bufferedFraction > 0f) {
            drawRoundRect(bufferedColor, Offset(0f, top), Size(max(track, width * bufferedFraction), track), corner)
        }
        val handleX = width * shownFraction
        // The played part stops short of the handle, leaving a gap, as in the expressive slider.
        val playedWidth = handleX - gap
        if (playedWidth > 0f) {
            drawRoundRect(playedColor, Offset(0f, top), Size(max(track, playedWidth), track), corner)
        }
        val handleHeight = track + 16.dp.toPx()
        val handleLeft = (handleX - handleWidth / 2f).coerceIn(0f, width - handleWidth)
        drawRoundRect(
            color = playedColor,
            topLeft = Offset(handleLeft, (size.height - handleHeight) / 2f),
            size = Size(handleWidth, handleHeight),
            cornerRadius = CornerRadius(handleWidth / 2f, handleWidth / 2f),
        )
    }
}
