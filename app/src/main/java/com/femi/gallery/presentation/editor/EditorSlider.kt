package com.femi.gallery.presentation.editor

import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.femi.gallery.domain.edit.SliderDetents

/**
 * The editor's slider: the Material 3 slider with a tick under the finger (through the haptics gate) when it passes
 * the "unchanged" spot in the middle of a range that runs both ways, or reaches either end. [SliderDetents] decides
 * when. [onValueChangeFinished] is where a drag becomes one step for Undo.
 */
@Composable
internal fun EditorSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    val shown = value.coerceIn(range.start, range.endInclusive)
    Slider(
        value = shown,
        onValueChange = { new ->
            if (SliderDetents.crossed(shown, new, range)) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onValueChange(new)
        },
        onValueChangeFinished = onValueChangeFinished,
        valueRange = range,
        modifier = modifier,
    )
}
