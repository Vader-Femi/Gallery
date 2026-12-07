package com.femi.gallery.presentation.trim

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.femi.gallery.R
import com.femi.gallery.domain.video.TrimMath
import com.femi.gallery.domain.video.TrimRange
import com.femi.gallery.ui.theme.GalleryTheme
import kotlin.math.roundToInt

private val HandleWidth = 16.dp
private val TouchSize = 48.dp
private val BarHeight = 48.dp
private val TrackHeight = 32.dp
private const val StepMs = 1_000L

/**
 * The bar under the video: the whole length of the video as a rounded track, the kept part highlighted, two handles to
 * drag (each with a 48 dp touch area and accessibility actions that move it by one second) and a thin line for the
 * playing position. The handle under the finger grows a little on a spring, with a tick as it is grabbed (through
 * the haptics gate).
 */
@Composable
fun TrimRangeBar(
    durationMs: Long,
    range: TrimRange,
    positionMs: Long,
    onStartChange: (Long) -> Unit,
    onEndChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentRange by rememberUpdatedState(range)
    val currentDuration by rememberUpdatedState(durationMs)
    val onStart by rememberUpdatedState(onStartChange)
    val onEnd by rememberUpdatedState(onEndChange)

    BoxWithConstraints(modifier = modifier.fillMaxWidth().height(TouchSize)) {
        val density = LocalDensity.current
        // The handles sit inside the bar: a handle at 0 starts at the left edge, one at 100 % ends at the right edge.
        val travelPx = with(density) { (maxWidth - HandleWidth).toPx() }.coerceAtLeast(1f)
        fun xFor(ms: Long): Int = (TrimMath.msToFraction(ms, durationMs) * travelPx).roundToInt()
        fun msFor(deltaPx: Float): Long = (deltaPx / travelPx * currentDuration).toLong()

        val startX = xFor(range.startMs)
        val endX = xFor(range.endMs)
        val handleHalf = with(density) { HandleWidth.toPx() / 2 }

        // The track, the kept part and the playing position.
        Box(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(TrackHeight)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(12.dp)),
        )
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .offset { IntOffset((startX + handleHalf).roundToInt(), 0) }
                .width(with(density) { (endX - startX).coerceAtLeast(0).toDp() })
                .height(TrackHeight)
                .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(4.dp)),
        )
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .offset { IntOffset((xFor(positionMs) + handleHalf).roundToInt() - 1, 0) }
                .width(3.dp)
                .height(BarHeight - 8.dp)
                .background(MaterialTheme.colorScheme.onSurface, RoundedCornerShape(2.dp)),
        )

        val startLabel = stringResource(R.string.trim_start_handle)
        val endLabel = stringResource(R.string.trim_end_handle)
        val earlier = stringResource(R.string.trim_move_earlier)
        val later = stringResource(R.string.trim_move_later)

        Handle(
            x = startX,
            description = startLabel,
            state = TrimMath.format(range.startMs, tenths = true),
            moveEarlier = earlier,
            moveLater = later,
            onDrag = { delta -> onStart(currentRange.startMs + msFor(delta)) },
            onStep = { direction -> onStart(currentRange.startMs + direction * StepMs) },
        )
        Handle(
            x = endX,
            description = endLabel,
            state = TrimMath.format(range.endMs, tenths = true),
            moveEarlier = earlier,
            moveLater = later,
            onDrag = { delta -> onEnd(currentRange.endMs + msFor(delta)) },
            onStep = { direction -> onEnd(currentRange.endMs + direction * StepMs) },
        )
    }
}

@Composable
private fun Handle(
    x: Int,
    description: String,
    state: String,
    moveEarlier: String,
    moveLater: String,
    onDrag: (deltaPx: Float) -> Unit,
    onStep: (direction: Int) -> Unit,
) {
    val drag by rememberUpdatedState(onDrag)
    val haptic = LocalHapticFeedback.current
    var dragging by remember { mutableStateOf(false) }
    // The visible handle grows while it is held; its touch area (and so its position) does not change.
    val width by animateDpAsState(
        targetValue = if (dragging) HandleWidth + 6.dp else HandleWidth,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "trim handle width",
    )
    Box(
        modifier = Modifier
            // A 48 dp wide touch area centred on the 16 dp handle.
            .offset { IntOffset(x - ((TouchSize - HandleWidth).toPx() / 2).roundToInt(), 0) }
            .size(TouchSize)
            .semantics {
                contentDescription = description
                stateDescription = state
                customActions = listOf(
                    CustomAccessibilityAction(moveEarlier) { onStep(-1); true },
                    CustomAccessibilityAction(moveLater) { onStep(1); true },
                )
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragging = true
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false },
                ) { change, dragAmount ->
                    change.consume()
                    drag(dragAmount)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                // A spring can overshoot below zero, and a size cannot be negative.
                .width(width.coerceAtLeast(0.dp))
                .height(BarHeight)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(percent = 50)),
            contentAlignment = Alignment.Center,
        ) {
            // The grip: a short line, in the colour that sits on the handle.
            Box(
                Modifier
                    .width(2.dp)
                    .height(16.dp)
                    .background(MaterialTheme.colorScheme.onPrimary, RoundedCornerShape(1.dp)),
            )
        }
    }
}

@Preview(name = "Trim Range Bar", showBackground = true)
@Composable
private fun TrimRangeBarPreview() {
    GalleryTheme(dynamicColor = false) {
        Box(modifier = Modifier.padding(16.dp)) {
            TrimRangeBar(
                durationMs = 60_000L,
                range = TrimRange(startMs = 15_000L, endMs = 45_000L),
                positionMs = 25_000L,
                onStartChange = {},
                onEndChange = {},
            )
        }
    }
}
