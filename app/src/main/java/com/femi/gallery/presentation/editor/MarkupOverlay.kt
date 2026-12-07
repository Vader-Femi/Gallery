package com.femi.gallery.presentation.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalViewConfiguration
import com.femi.gallery.core.graphics.MarkupRenderer
import com.femi.gallery.domain.edit.MarkupItem
import com.femi.gallery.domain.edit.MarkupMath
import com.femi.gallery.domain.edit.MarkupPoint
import com.femi.gallery.domain.edit.MarkupStroke

/**
 * Draws the markup on the photo and, when [interactive], takes the touches for it: in [MarkupMode.Draw] a finger draws a
 * line; otherwise a finger on a text or sticker chooses it and moves it, two fingers on the chosen item scale and turn
 * it, and a tap on nothing lets go of it. It covers the same bounds as the photo; the photo itself is fitted inside,
 * like the preview.
 *
 * It sits inside the zoomed layer of [EditorViewport], so positions and movements reach it already converted to its own
 * (unzoomed) pixels; [zoom] (the current scale, a lambda so that zooming does not recompose this) is only used to keep the touch slop the same on screen. When the viewport takes a gesture
 * (a second finger on the photo, or a drag on empty space) the events arrive consumed, and a gesture of this overlay
 * stops: a line being drawn is dropped, not committed. [onEndGesture] says that a move or a drag of an item is over.
 */
@Composable
fun MarkupOverlay(
    imageWidth: Int,
    imageHeight: Int,
    items: List<MarkupItem>,
    selectedId: Long?,
    interactive: Boolean,
    mode: MarkupMode,
    penColor: Int,
    penWidth: Float,
    highlighter: Boolean,
    onCommitStroke: (points: List<MarkupPoint>) -> Unit,
    onSelect: (Long?) -> Unit,
    onBeginGesture: () -> Unit,
    onTransform: (id: Long, dx: Float, dy: Float, zoom: Float, rotation: Float) -> Unit,
    onEndGesture: () -> Unit,
    modifier: Modifier = Modifier,
    zoom: () -> Float = { 1f },
) {
    var drawing by remember { mutableStateOf<List<MarkupPoint>>(emptyList()) }
    val currentItems by rememberUpdatedState(items)
    val currentSelected by rememberUpdatedState(selectedId)
    val currentOnCommit by rememberUpdatedState(onCommitStroke)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnBegin by rememberUpdatedState(onBeginGesture)
    val currentOnTransform by rememberUpdatedState(onTransform)
    val currentOnEnd by rememberUpdatedState(onEndGesture)
    val currentZoom by rememberUpdatedState(zoom)
    val slop = LocalViewConfiguration.current.touchSlop

    val touch = when {
        !interactive -> Modifier
        mode == MarkupMode.Draw -> Modifier.pointerInput(imageWidth, imageHeight) {
            // The line starts under the first touch, with no slop to cross, however far the photo is zoomed in. A tap
            // is a line of one point, which is drawn as a dot. A second finger cancels it: that is a pinch.
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                val image = fitRect(size.width.toFloat(), size.height.toFloat(), imageWidth, imageHeight)
                var points = listOfNotNull(toPoint(down.position, image.left, image.top, image.width, image.height))
                drawing = points
                var cancelled = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null || event.changes.any { it.isConsumed } || event.changes.count { it.pressed } > 1) {
                        cancelled = true
                        break
                    }
                    toPoint(change.position, image.left, image.top, image.width, image.height)?.let { points = points + it }
                    drawing = points
                    if (!change.pressed) break
                    change.consume()
                }
                drawing = emptyList()
                if (!cancelled && points.isNotEmpty()) currentOnCommit(points)
            }
        }

        else -> Modifier.pointerInput(imageWidth, imageHeight, slop) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                val image = fitRect(size.width.toFloat(), size.height.toFloat(), imageWidth, imageHeight)
                val point = toPoint(down.position, image.left, image.top, image.width, image.height)
                val hit = point?.let { MarkupMath.itemAt(currentItems, it.x, it.y, image.width, image.height) }
                if (hit != null && hit != currentSelected) currentOnSelect(hit)
                var begun = false
                var moved = false
                var travelled = Offset.Zero
                // Whether two fingers are on the chosen item, decided once when the second finger arrives: only
                // then do they scale and turn it. Anywhere else they zoom the photo (the viewport's job).
                var pinchOnItem: Boolean? = null
                try {
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        // The viewport took this gesture: a drag on empty space, or two fingers off the item.
                        if (event.changes.any { it.isConsumed }) return@awaitEachGesture
                        val pressed = event.changes.count { it.pressed }
                        val pan = event.calculatePan()
                        val zoomChange = event.calculateZoom()
                        val rotation = event.calculateRotation()
                        travelled += pan
                        // The slop is measured on screen: a movement here is smaller when the photo is zoomed in.
                        if (travelled.getDistance() * currentZoom() > slop) moved = true
                        if (pressed > 1 && pinchOnItem == null) {
                            val middle = event.calculateCentroid(useCurrent = true)
                            val chosen = currentItems.filter { it.id == currentSelected }
                            val middlePoint = toPoint(middle, image.left, image.top, image.width, image.height)
                            pinchOnItem = middlePoint != null && chosen.isNotEmpty() &&
                                MarkupMath.itemAt(chosen, middlePoint.x, middlePoint.y, image.width, image.height) != null
                        }
                        val id = if (pressed > 1) currentSelected.takeIf { pinchOnItem == true } else hit
                        val changed = pan != Offset.Zero || zoomChange != 1f || rotation != 0f
                        if (id != null && (moved || pressed > 1) && changed) {
                            if (!begun) {
                                begun = true
                                currentOnBegin()
                            }
                            currentOnTransform(id, pan.x / image.width, pan.y / image.height, zoomChange, rotation)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                    if (hit == null && !moved) currentOnSelect(null)
                } finally {
                    if (begun) currentOnEnd()
                }
            }
        }
    }

    Canvas(modifier = modifier.then(touch)) {
        val image = fitRect(size.width, size.height, imageWidth, imageHeight)
        val shown = if (drawing.isEmpty()) {
            items
        } else {
            items + MarkupStroke(Long.MAX_VALUE, drawing, penColor, penWidth, highlighter)
        }
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            native.save()
            native.translate(image.left, image.top)
            MarkupRenderer.draw(native, image.width, image.height, shown, if (interactive) selectedId else null)
            native.restore()
        }
    }
}

/** A touch position as a point on the photo (fractions), or null when it is outside it. */
private fun toPoint(offset: Offset, left: Float, top: Float, width: Float, height: Float): MarkupPoint? {
    if (width <= 0f || height <= 0f) return null
    val x = (offset.x - left) / width
    val y = (offset.y - top) / height
    return if (x in 0f..1f && y in 0f..1f) MarkupPoint(x, y) else null
}
