package com.femi.gallery.presentation.common

/** Where a row sits in a segmented list: the corners of its shape depend on it. */
enum class SegmentPosition { Only, First, Middle, Last }

/**
 * The position of row [index] among [count] rows. A segmented list is a run of cards with a thin gap between them: the
 * outer corners of the whole run are round, the corners that face a neighbour are nearly square, so the run reads
 * as one group made of parts. Pure, so the rule is tested.
 */
fun segmentPosition(index: Int, count: Int): SegmentPosition = when {
    count <= 1 -> SegmentPosition.Only
    index <= 0 -> SegmentPosition.First
    index >= count - 1 -> SegmentPosition.Last
    else -> SegmentPosition.Middle
}
