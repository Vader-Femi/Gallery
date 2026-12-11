package com.femi.gallery.presentation.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.femi.gallery.domain.edit.ZoomMath
import kotlin.math.roundToInt

/**
 * A part of the photo read at full size, drawn over the preview where it belongs, so that a zoomed-in photo is sharp
 * where it is looked at. It sits in the zoomed layer, so it moves and scales with the photo, and it gets the same
 * colour filter as the preview, so that the edits show the same on both. [photoWidth] and [photoHeight] are the size
 * of the preview underneath: the patch is placed on the picture as that preview is, fitted in the layer.
 */
@Composable
internal fun SharpPatchLayer(
    patch: SharpPatch,
    photoWidth: Int,
    photoHeight: Int,
    colorFilter: ColorFilter,
    modifier: Modifier = Modifier,
) {
    val image = remember(patch) { patch.bitmap.asImageBitmap() }
    Canvas(modifier = modifier.fillMaxSize()) {
        val fit = ZoomMath.fitFrame(size.width, size.height, photoWidth, photoHeight)
        if (fit.width <= 0f || fit.height <= 0f) return@Canvas
        val shown = patch.shown
        val left = fit.left + shown.left * fit.width
        val top = fit.top + shown.top * fit.height
        val width = (shown.right - shown.left) * fit.width
        val height = (shown.bottom - shown.top) * fit.height
        // Rounding the file's pixels outwards can put a hair of the patch past the picture: cut it off.
        clipRect(left = fit.left, top = fit.top, right = fit.right, bottom = fit.bottom) {
            drawImage(
                image = image,
                dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                dstSize = IntSize(width.roundToInt().coerceAtLeast(1), height.roundToInt().coerceAtLeast(1)),
                colorFilter = colorFilter,
                filterQuality = FilterQuality.Medium,
            )
        }
    }
}
