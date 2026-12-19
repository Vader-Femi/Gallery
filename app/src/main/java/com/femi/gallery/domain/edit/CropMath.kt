package com.femi.gallery.domain.edit

import kotlin.math.max
import kotlin.math.min

enum class CropCorner(val isLeft: Boolean, val isTop: Boolean) {
    TopLeft(true, true),
    TopRight(false, true),
    BottomLeft(true, false),
    BottomRight(false, false),
}

/** One side of the crop box: [horizontal] sides (left, right) move sideways, the others (top, bottom) up and down. */
enum class CropEdge(val horizontal: Boolean, val isStart: Boolean) {
    Left(true, true),
    Right(true, false),
    Top(false, true),
    Bottom(false, false),
}

/** Geometry for the crop tool. Rectangles are fractions of the image, see [CropRect]. */
object CropMath {

    /** The crop can't get smaller than this fraction of the image in either direction. */
    const val MIN_SIZE = 0.1f

    /**
     * The largest centered crop with the given width/height [aspect]; null means no restriction,
     * which is the whole image.
     */
    fun fitAspect(imageWidth: Int, imageHeight: Int, aspect: Float?): CropRect {
        if (aspect == null || imageWidth <= 0 || imageHeight <= 0) return CropRect.Full
        val imageAspect = imageWidth.toFloat() / imageHeight
        val width: Float
        val height: Float
        if (aspect > imageAspect) {
            width = 1f
            height = imageAspect / aspect
        } else {
            height = 1f
            width = aspect / imageAspect
        }
        val left = (1f - width) / 2f
        val top = (1f - height) / 2f
        return CropRect(left, top, left + width, top + height)
    }

    /** Slides the whole crop by a fraction of the image, keeping it inside the image. */
    fun move(rect: CropRect, dx: Float, dy: Float): CropRect {
        val newLeft = (rect.left + dx).coerceIn(0f, 1f - rect.width)
        val newTop = (rect.top + dy).coerceIn(0f, 1f - rect.height)
        return CropRect(newLeft, newTop, newLeft + rect.width, newTop + rect.height)
    }

    /**
     * Drags one corner by ([dx], [dy]) while the opposite corner stays put. With an [aspect]
     * (width/height in pixels) the crop keeps that shape. The crop stays inside [bounds] (the whole photo by default; the
     * crop tool passes the part of the photo that is on screen, so that a handle never leaves the screen).
     */
    fun dragCorner(
        rect: CropRect,
        corner: CropCorner,
        dx: Float,
        dy: Float,
        imageWidth: Int,
        imageHeight: Int,
        aspect: Float? = null,
        bounds: CropRect = CropRect.Full,
    ): CropRect {
        val anchorX = if (corner.isLeft) rect.right else rect.left
        val anchorY = if (corner.isTop) rect.bottom else rect.top
        val dirX = if (corner.isLeft) -1f else 1f
        val dirY = if (corner.isTop) -1f else 1f
        val roomX = max(0f, if (corner.isLeft) anchorX - bounds.left else bounds.right - anchorX)
        val roomY = max(0f, if (corner.isTop) anchorY - bounds.top else bounds.bottom - anchorY)

        val draggedX = (if (corner.isLeft) rect.left else rect.right) + dx
        val draggedY = (if (corner.isTop) rect.top else rect.bottom) + dy
        var width = ((draggedX - anchorX) * dirX).coerceIn(min(MIN_SIZE, roomX), roomX)
        var height = ((draggedY - anchorY) * dirY).coerceIn(min(MIN_SIZE, roomY), roomY)

        if (aspect != null && imageWidth > 0 && imageHeight > 0) {
            val pixelWidth = width * imageWidth
            val pixelHeight = height * imageHeight
            if (pixelWidth / max(pixelHeight, 1e-6f) > aspect) {
                width = pixelHeight * aspect / imageWidth
            } else {
                height = pixelWidth / aspect / imageHeight
            }
            // Shrink (never grow past the image) so both sides fit in the room available.
            val shrink = min(1f, min(roomX / width, roomY / height))
            width *= shrink
            height *= shrink
            // And grow back up to the minimum size if the drag made it too small.
            val grow = max(1f, max(MIN_SIZE / width, MIN_SIZE / height))
            val maxGrow = min(roomX / width, roomY / height)
            val factor = min(grow, maxGrow)
            width *= factor
            height *= factor
        }

        val left = if (corner.isLeft) anchorX - width else anchorX
        val top = if (corner.isTop) anchorY - height else anchorY
        return CropRect(left, top, left + width, top + height)
    }

    /**
     * Drags one side by ([dx], [dy]) (only the part along the side counts) while the opposite side stays put. Free,
     * only that side moves. With an [aspect] (width/height in pixels) the other direction follows to keep the shape,
     * growing or shrinking evenly around its own middle and never leaving the image (or [bounds]).
     */
    fun dragEdge(
        rect: CropRect,
        edge: CropEdge,
        dx: Float,
        dy: Float,
        imageWidth: Int,
        imageHeight: Int,
        aspect: Float? = null,
        bounds: CropRect = CropRect.Full,
    ): CropRect {
        val shape = aspect != null && imageWidth > 0 && imageHeight > 0
        val dir = if (edge.isStart) -1f else 1f
        if (edge.horizontal) {
            val anchor = if (edge.isStart) rect.right else rect.left
            val room = max(0f, if (edge.isStart) anchor - bounds.left else bounds.right - anchor)
            val dragged = (if (edge.isStart) rect.left else rect.right) + dx
            var size = ((dragged - anchor) * dir).coerceIn(min(MIN_SIZE, room), room)
            var top = rect.top
            var bottom = rect.bottom
            if (shape) {
                // Height as a fraction of the image for each unit of width, to keep the pixel shape.
                val heightPerWidth = imageWidth / aspect!! / imageHeight
                val middle = (rect.top + rect.bottom) / 2f
                val maxSize = max(0f, 2f * min(middle - bounds.top, bounds.bottom - middle) / heightPerWidth)
                size = size.coerceAtMost(maxSize)
                size = max(size, min(MIN_SIZE / heightPerWidth, min(room, maxSize)))
                val height = size * heightPerWidth
                top = middle - height / 2f
                bottom = middle + height / 2f
            }
            val left = if (edge.isStart) anchor - size else anchor
            return CropRect(left, top, left + size, bottom)
        }
        val anchor = if (edge.isStart) rect.bottom else rect.top
        val room = max(0f, if (edge.isStart) anchor - bounds.top else bounds.bottom - anchor)
        val dragged = (if (edge.isStart) rect.top else rect.bottom) + dy
        var size = ((dragged - anchor) * dir).coerceIn(min(MIN_SIZE, room), room)
        var left = rect.left
        var right = rect.right
        if (shape) {
            val widthPerHeight = imageHeight * aspect!! / imageWidth
            val middle = (rect.left + rect.right) / 2f
            val maxSize = max(0f, 2f * min(middle - bounds.left, bounds.right - middle) / widthPerHeight)
            size = size.coerceAtMost(maxSize)
            size = max(size, min(MIN_SIZE / widthPerHeight, min(room, maxSize)))
            val width = size * widthPerHeight
            left = middle - width / 2f
            right = middle + width / 2f
        }
        val top = if (edge.isStart) anchor - size else anchor
        return CropRect(left, top, right, top + size)
    }
}
