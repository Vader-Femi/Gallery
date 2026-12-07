package com.femi.gallery.presentation.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.femi.gallery.ui.theme.GalleryTheme
import com.femi.gallery.domain.edit.CropCorner
import com.femi.gallery.domain.edit.CropEdge
import com.femi.gallery.domain.edit.CropHitTest
import com.femi.gallery.domain.edit.CropTouch
import com.femi.gallery.domain.edit.ZoomMath
import com.femi.gallery.domain.edit.CropRect
import kotlin.math.min

/** How close to a corner a finger must be to take it. The zoom layer uses the same distance to know who owns a finger. */
internal val CropGrabRadius = 32.dp

/**
 * The crop box drawn over the photo: dimmed outside, a grid inside, handles on the corners and the sides. Drag a corner
 * to resize, a side to change one direction, or the inside to move. It is drawn in screen space on top of the zoomed
 * photo, so the handles and lines keep their size when zoomed; where the photo is comes from [viewport], and a drag is converted back to fractions of the photo
 * by the size of the photo on screen. [onDragEnd] ends the drag, which is one step for Undo.
 */
@Composable
fun CropOverlay(
    viewport: EditorViewportState,
    crop: CropRect,
    onDragCorner: (CropCorner, dx: Float, dy: Float) -> Unit,
    onDragEdge: (CropEdge, dx: Float, dy: Float) -> Unit,
    onMove: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentCrop by rememberUpdatedState(crop)
    val currentOnDragCorner by rememberUpdatedState(onDragCorner)
    val currentOnDragEdge by rememberUpdatedState(onDragEdge)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val density = LocalDensity.current
    val grabRadius = with(density) { CropGrabRadius.toPx() }

    Canvas(
        modifier = modifier.pointerInput(Unit) {
            var target: CropTouch? = null
            detectDragGestures(
                onDragStart = { offset ->
                    val box = ZoomMath.cropBox(viewport.screenFrame(), currentCrop)
                    target = CropHitTest.at(offset.x, offset.y, box, grabRadius)
                },
                onDragEnd = {
                    target = null
                    currentOnDragEnd()
                },
                onDragCancel = {
                    target = null
                    currentOnDragEnd()
                },
            ) { change, drag ->
                change.consume()
                val frame = viewport.screenFrame()
                if (frame.width > 0f && frame.height > 0f) {
                    val dx = drag.x / frame.width
                    val dy = drag.y / frame.height
                    when (val current = target) {
                        is CropTouch.Corner -> currentOnDragCorner(current.corner, dx, dy)
                        is CropTouch.Edge -> currentOnDragEdge(current.edge, dx, dy)
                        CropTouch.Move -> currentOnMove(dx, dy)
                        null -> Unit
                    }
                }
            }
        },
    ) {
        val image = viewport.screenFrame()
        val box = ZoomMath.cropBox(image, currentCrop)
        val dim = Color.Black.copy(alpha = 0.6f)

        // Dim everything outside the crop box (what is off screen is clipped by the viewport).
        drawRect(dim, Offset(image.left, image.top), Size(image.width, box.top - image.top))
        drawRect(dim, Offset(image.left, box.bottom), Size(image.width, image.bottom - box.bottom))
        drawRect(dim, Offset(image.left, box.top), Size(box.left - image.left, box.height))
        drawRect(dim, Offset(box.right, box.top), Size(image.right - box.right, box.height))

        // Border and rule-of-thirds grid.
        drawRect(Color.White, Offset(box.left, box.top), Size(box.width, box.height), style = Stroke(width = 2.dp.toPx()))
        val grid = Color.White.copy(alpha = 0.5f)
        for (i in 1..2) {
            val x = box.left + box.width * i / 3f
            val y = box.top + box.height * i / 3f
            drawLine(grid, Offset(x, box.top), Offset(x, box.bottom), strokeWidth = 1.dp.toPx())
            drawLine(grid, Offset(box.left, y), Offset(box.right, y), strokeWidth = 1.dp.toPx())
        }

        // Side handles: a short bar in the middle of each side (left out when the box is too small to have room for it).
        val barLength = minOf(28.dp.toPx(), box.width / 3f, box.height / 3f)
        val barThickness = 5.dp.toPx()
        if (barLength >= 12.dp.toPx()) {
            val radius = CornerRadius(barThickness / 2f, barThickness / 2f)
            val middleX = box.left + box.width / 2f
            val middleY = box.top + box.height / 2f
            drawRoundRect(Color.White, Offset(middleX - barLength / 2f, box.top - barThickness / 2f), Size(barLength, barThickness), radius)
            drawRoundRect(Color.White, Offset(middleX - barLength / 2f, box.bottom - barThickness / 2f), Size(barLength, barThickness), radius)
            drawRoundRect(Color.White, Offset(box.left - barThickness / 2f, middleY - barLength / 2f), Size(barThickness, barLength), radius)
            drawRoundRect(Color.White, Offset(box.right - barThickness / 2f, middleY - barLength / 2f), Size(barThickness, barLength), radius)
        }

        // Corner handles.
        CropCorner.entries.forEach { corner ->
            drawCircle(
                Color.White,
                radius = 8.dp.toPx(),
                center = Offset(CropHitTest.cornerX(box, corner), CropHitTest.cornerY(box, corner)),
            )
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
                onDragCorner = { _, _, _ -> },
                onDragEdge = { _, _, _ -> },
                onMove = { _, _ -> },
                onDragEnd = {},
                modifier = Modifier.size(300.dp),
            )
        }
    }
}
