package com.femi.gallery.presentation.editor

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.femi.gallery.ui.theme.GalleryTheme
import com.femi.gallery.domain.edit.CropCorner
import com.femi.gallery.domain.edit.CropEdge
import com.femi.gallery.domain.edit.CropHitTest
import com.femi.gallery.domain.edit.CropTouch
import com.femi.gallery.domain.edit.CropViewMath
import com.femi.gallery.domain.edit.ZoomMath
import com.femi.gallery.domain.edit.CropRect
import kotlin.math.min

/** How close to a corner a finger must be to take it. The zoom layer uses the same distance to know who owns a finger. */
internal val CropGrabRadius = 32.dp

/**
 * The crop box drawn over the photo: dimmed outside, a grid inside, handles on the corners and the sides. Drag a corner
 * to resize or a side to change one direction. A finger inside the box is not the box's: it moves the photo under the
 * box (see [EditorViewport]). It is drawn in screen space on top of the zoomed photo, so the handles and lines keep
 * their size when zoomed; where the photo is comes from [viewport], and a drag is converted back to fractions of the
 * photo by the size of the photo on screen. A drag stops at the edge of the screen: the callbacks get the part of the
 * photo that is on screen as their last argument, so a handle is never dragged where it cannot be reached. When the
 * drag ends, the viewport brings the box and the photo together (the box as large as the screen allows).
 * [onDragEnd] ends the drag, which is one step for Undo.
 */
@Composable
fun CropOverlay(
    viewport: EditorViewportState,
    crop: CropRect,
    onDragCorner: (CropCorner, dx: Float, dy: Float, bounds: CropRect) -> Unit,
    onDragEdge: (CropEdge, dx: Float, dy: Float, bounds: CropRect) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentCrop by rememberUpdatedState(crop)
    val currentOnDragCorner by rememberUpdatedState(onDragCorner)
    val currentOnDragEdge by rememberUpdatedState(onDragEdge)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val density = LocalDensity.current
    val grabRadius = with(density) { CropGrabRadius.toPx() }
    val haptic = LocalHapticFeedback.current
    val activeColor = MaterialTheme.colorScheme.primary

    // The handle (or the whole box) under the finger: it gets the theme colour and grows a little on a spring.
    var active by remember { mutableStateOf<CropTouch?>(null) }
    val lift by animateFloatAsState(
        targetValue = if (active != null) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "crop handle lift",
    )

    Canvas(
        modifier = modifier.pointerInput(Unit) {
            var target: CropTouch? = null
            detectDragGestures(
                onDragStart = { offset ->
                    val box = ZoomMath.cropBox(viewport.screenFrame(), currentCrop)
                    val hit = CropHitTest.at(offset.x, offset.y, box, grabRadius)
                    // The inside of the box is not a handle: there a finger moves the photo (the viewport does that).
                    target = if (hit == CropTouch.Move) null else hit
                    active = target
                    if (target != null) {
                        viewport.beginCropInteraction()
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                },
                onDragEnd = {
                    if (target != null) {
                        currentOnDragEnd()
                        viewport.endCropInteraction()
                    }
                    target = null
                    active = null
                },
                onDragCancel = {
                    if (target != null) {
                        currentOnDragEnd()
                        viewport.endCropInteraction()
                    }
                    target = null
                    active = null
                },
            ) { change, drag ->
                change.consume()
                val frame = viewport.screenFrame()
                if (frame.width > 0f && frame.height > 0f) {
                    val dx = drag.x / frame.width
                    val dy = drag.y / frame.height
                    val bounds = CropViewMath.visibleCrop(frame, viewport.containerWidth, viewport.containerHeight)
                    when (val current = target) {
                        is CropTouch.Corner -> currentOnDragCorner(current.corner, dx, dy, bounds)
                        is CropTouch.Edge -> currentOnDragEdge(current.edge, dx, dy, bounds)
                        else -> Unit
                    }
                }
            }
        },
    ) {
        val image = viewport.screenFrame()
        val box = ZoomMath.cropBox(image, currentCrop)
        val dim = Color.Black.copy(alpha = 0.6f)

        // Dim everything outside the crop box. Zoomed in, the photo reaches far past the screen: only what is on it is dimmed.
        clipRect(0f, 0f, size.width, size.height) {
            drawRect(dim, Offset(image.left, image.top), Size(image.width, box.top - image.top))
            drawRect(dim, Offset(image.left, box.bottom), Size(image.width, image.bottom - box.bottom))
            drawRect(dim, Offset(image.left, box.top), Size(box.left - image.left, box.height))
            drawRect(dim, Offset(box.right, box.top), Size(image.right - box.right, box.height))
        }

        val touched = active
        val grabbed = lift.coerceIn(0f, 1.5f)

        // Border and rule-of-thirds grid.
        drawRect(Color.White, Offset(box.left, box.top), Size(box.width, box.height), style = Stroke(width = 2.dp.toPx()))
        val grid = Color.White.copy(alpha = 0.5f)
        for (i in 1..2) {
            val x = box.left + box.width * i / 3f
            val y = box.top + box.height * i / 3f
            drawLine(grid, Offset(x, box.top), Offset(x, box.bottom), strokeWidth = 1.dp.toPx())
            drawLine(grid, Offset(box.left, y), Offset(box.right, y), strokeWidth = 1.dp.toPx())
        }

        // Side handles: a short rounded bar in the middle of each side (left out when the box is too small for it).
        val barLength = minOf(28.dp.toPx(), box.width / 3f, box.height / 3f)
        if (barLength >= 12.dp.toPx()) {
            val middleX = box.left + box.width / 2f
            val middleY = box.top + box.height / 2f
            CropEdge.entries.forEach { edge ->
                val on = touched == CropTouch.Edge(edge)
                val thickness = 5.dp.toPx() * (1f + 0.4f * (if (on) grabbed else 0f))
                val length = barLength * (1f + 0.25f * (if (on) grabbed else 0f))
                val color = if (on) activeColor else Color.White
                val radius = CornerRadius(thickness / 2f, thickness / 2f)
                if (edge.horizontal) {
                    val x = if (edge.isStart) box.left else box.right
                    drawRoundRect(color, Offset(x - thickness / 2f, middleY - length / 2f), Size(thickness, length), radius)
                } else {
                    val y = if (edge.isStart) box.top else box.bottom
                    drawRoundRect(color, Offset(middleX - length / 2f, y - thickness / 2f), Size(length, thickness), radius)
                }
            }
        }

        // Corner handles: an L with rounded ends on each corner, inside the box.
        val arm = minOf(22.dp.toPx(), box.width / 3f, box.height / 3f)
        CropCorner.entries.forEach { corner ->
            val on = touched == CropTouch.Corner(corner)
            val stroke = 4.dp.toPx() * (1f + 0.5f * (if (on) grabbed else 0f))
            val length = arm * (1f + 0.3f * (if (on) grabbed else 0f))
            val color = if (on) activeColor else Color.White
            val x = CropHitTest.cornerX(box, corner)
            val y = CropHitTest.cornerY(box, corner)
            val towardX = if (corner.isLeft) 1f else -1f
            val towardY = if (corner.isTop) 1f else -1f
            drawLine(color, Offset(x, y), Offset(x + towardX * length, y), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(color, Offset(x, y), Offset(x, y + towardY * length), strokeWidth = stroke, cap = StrokeCap.Round)
        }
    }
}

/** Where a photo of the given size is drawn when fitted and centered in the container. */
internal fun fitRect(containerWidth: Float, containerHeight: Float, imageWidth: Int, imageHeight: Int): Rect {
    val scale = min(containerWidth / imageWidth, containerHeight / imageHeight)
    val width = imageWidth * scale
    val height = imageHeight * scale
    val left = (containerWidth - width) / 2f
    val top = (containerHeight - height) / 2f
    return Rect(left, top, left + width, top + height)
}

@Preview(name = "Crop Overlay", showBackground = true, widthDp = 300, heightDp = 300)
@Composable
private fun CropOverlayPreview() {
    GalleryTheme(dynamicColor = false) {
        Box(
            modifier = Modifier
                .size(300.dp)
                .background(Color.DarkGray)
        ) {
            val viewport = rememberEditorViewport()
            LaunchedEffect(Unit) {
                viewport.setContainer(300f, 300f)
                viewport.setPhoto(1000, 1000)
            }
            CropOverlay(
                viewport = viewport,
                crop = CropRect(left = 0.15f, top = 0.15f, right = 0.85f, bottom = 0.85f),
                onDragCorner = { _, _, _, _ -> },
                onDragEdge = { _, _, _, _ -> },
                onDragEnd = {},
                modifier = Modifier.size(300.dp),
            )
        }
    }
}
