package com.femi.gallery.domain.edit

import kotlin.math.hypot

/** What a finger that goes down on the crop box takes hold of. */
sealed interface CropTouch {
    data class Corner(val corner: CropCorner) : CropTouch
    data class Edge(val edge: CropEdge) : CropTouch
    data object Move : CropTouch
}

/**
 * Which part of the crop box a touch is on. The crop overlay uses it to start a drag, and the zoom layer around the
 * photo uses the same function to know whether a finger belongs to the crop box (then the box moves) or to the photo
 * (then the photo moves), so the two can never disagree.
 */
object CropHitTest {

    /**
     * The nearest corner within [grabRadius] pixels, else the side the touch is within [grabRadius] of (along that
     * side), else [CropTouch.Move] inside the box, else null. A side's reach is at most a third of the box, so that
     * a small box can still be moved by its middle.
     */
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
        val sideReach = minOf(grabRadius, box.width / 3f)
        val endReach = minOf(grabRadius, box.height / 3f)
        val withinHeight = y >= box.top && y <= box.bottom
        val withinWidth = x >= box.left && x <= box.right
        var edge: CropEdge? = null
        var edgeDistance = Float.MAX_VALUE
        fun consider(candidate: CropEdge, distance: Float, reach: Float, along: Boolean) {
            if (along && distance <= reach && distance < edgeDistance) {
                edge = candidate
                edgeDistance = distance
            }
        }
        consider(CropEdge.Left, kotlin.math.abs(x - box.left), sideReach, withinHeight)
        consider(CropEdge.Right, kotlin.math.abs(x - box.right), sideReach, withinHeight)
        consider(CropEdge.Top, kotlin.math.abs(y - box.top), endReach, withinWidth)
        consider(CropEdge.Bottom, kotlin.math.abs(y - box.bottom), endReach, withinWidth)
        edge?.let { return CropTouch.Edge(it) }
        return if (box.contains(x, y)) CropTouch.Move else null
    }

    fun cornerX(box: PhotoFrame, corner: CropCorner): Float = if (corner.isLeft) box.left else box.right

    fun cornerY(box: PhotoFrame, corner: CropCorner): Float = if (corner.isTop) box.top else box.bottom
}
