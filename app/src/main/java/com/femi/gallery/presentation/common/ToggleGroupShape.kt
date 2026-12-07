package com.femi.gallery.presentation.common

/** The four corner radii of one button of a connected toggle group (in dp, the same unit as the sizes given). */
data class ToggleCorners(val topStart: Float, val topEnd: Float, val bottomEnd: Float, val bottomStart: Float)

/**
 * The corners of button [index] among [count] in a connected toggle group. The buttons sit side by side with a thin gap:
 * the outer ends of the group are fully round ([outer]), the corners that face a neighbour are nearly square
 * ([inner]), so the run reads as one group made of parts; the selected button is a full pill ([outer] on every corner),
 * which is what makes the choice stand out and what animates as the selection moves. Pure, so it is tested.
 */
fun toggleCorners(index: Int, count: Int, selected: Boolean, outer: Float, inner: Float): ToggleCorners {
    if (selected || count <= 1) return ToggleCorners(outer, outer, outer, outer)
    return when (segmentPosition(index, count)) {
        SegmentPosition.First -> ToggleCorners(topStart = outer, topEnd = inner, bottomEnd = inner, bottomStart = outer)
        SegmentPosition.Last -> ToggleCorners(topStart = inner, topEnd = outer, bottomEnd = outer, bottomStart = inner)
        SegmentPosition.Middle -> ToggleCorners(inner, inner, inner, inner)
        SegmentPosition.Only -> ToggleCorners(outer, outer, outer, outer)
    }
}
