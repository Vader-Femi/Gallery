package com.femi.gallery.domain.edit

/**
 * When a slider is worth a tick under the finger: as it passes the middle of a range that runs to both sides of zero
 * (brightness, contrast and so on: the "unchanged" spot), and as it reaches either end of the range.
 */
object SliderDetents {

    /** Whether moving a slider from [from] to [to] passes or reaches such a spot. */
    fun crossed(from: Float, to: Float, range: ClosedFloatingPointRange<Float>): Boolean {
        if (from == to) return false
        val bothSides = range.start < 0f && range.endInclusive > 0f
        val throughMiddle = bothSides && ((from < 0f && to >= 0f) || (from > 0f && to <= 0f))
        val reachedStart = to <= range.start && from > range.start
        val reachedEnd = to >= range.endInclusive && from < range.endInclusive
        return throughMiddle || reachedStart || reachedEnd
    }
}
