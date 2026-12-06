package com.femi.gallery.domain.edit

import kotlin.math.hypot

/** What a finger that goes down on the crop box takes hold of. */
sealed interface CropTouch {
    data class Corner(val corner: CropCorner) : CropTouch
    data object Move : CropTouch
}

/**
 * Which part of the crop box a touch is on. The crop overlay uses it to start a drag, and the zoom layer around the
 * photo uses the same function to know whether a finger belongs to the crop box (then the box moves) or to the photo
 * (then the photo moves), so the two can never disagree.
 */
object CropHitTest {

    /** The nearest corner within [grabRadius] pixels, else [CropTouch.Move] inside the box, else null. */
    fun at(x: Float, y: Float, box: PhotoFrame, grabRadius: Float): CropTouch? {
        var nearest: CropCorner? = null
        var best = Float.MAX_VALUE
        for (corner in CropCorner.entries) {
            val distance = hypot(x - cornerX(box, corner), y - cornerY(box, corner))
            if (distance < best) {
                best = distance
                nearest = corner
            }
        }
        if (nearest != null && best <= grabRadius) return CropTouch.Corner(nearest)
        return if (box.contains(x, y)) CropTouch.Move else null
    }

    fun cornerX(box: PhotoFrame, corner: CropCorner): Float = if (corner.isLeft) box.left else box.right

    fun cornerY(box: PhotoFrame, corner: CropCorner): Float = if (corner.isTop) box.top else box.bottom
}
