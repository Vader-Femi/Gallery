package com.femi.gallery.domain.edit

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * One of the eight ways to turn and flip a rectangle (quarter turns and mirrors), as a 2x2 matrix on coordinates
 * measured from the middle of the picture (x to the right, y down): x' = [a]x + [b]y, y' = [c]x + [d]y. Every matrix
 * has only 0, 1 and -1 in it, so a rectangle stays a rectangle.
 */
data class Symmetry(val a: Int, val b: Int, val c: Int, val d: Int) {
    /** This one applied after [first]. */
    fun after(first: Symmetry) = Symmetry(
        a = a * first.a + b * first.c,
        b = a * first.b + b * first.d,
        c = c * first.a + d * first.c,
        d = c * first.b + d * first.d,
    )

    /** The way back (these matrices are their own transpose-inverse). */
    fun inverse() = Symmetry(a, c, b, d)

    /** A rectangle with these corners (centred coordinates, left < right) after the turn, as left, top, right, bottom. */
    fun apply(left: Double, top: Double, right: Double, bottom: Double): DoubleArray {
        val x1 = a * left + b * top
        val y1 = c * left + d * top
        val x2 = a * right + b * bottom
        val y2 = c * right + d * bottom
        return doubleArrayOf(min(x1, x2), min(y1, y2), max(x1, x2), max(y1, y2))
    }

    companion object {
        val Identity = Symmetry(1, 0, 0, 1)
        private val QuarterTurn = Symmetry(0, -1, 1, 0) // clockwise on the screen
        val FlipHorizontal = Symmetry(-1, 0, 0, 1)
        val FlipVertical = Symmetry(1, 0, 0, -1)

        fun turns(count: Int): Symmetry {
            var result = Identity
            repeat(((count % 4) + 4) % 4) { result = QuarterTurn.after(result) }
            return result
        }

        /**
         * What the file's EXIF orientation does to its pixels to make the picture upright, for the values 1 to 8 (anything
         * else is taken as upright already).
         */
        fun fromExif(orientation: Int): Symmetry = when (orientation) {
            2 -> FlipHorizontal
            3 -> turns(2)
            4 -> FlipVertical
            5 -> Symmetry(0, 1, 1, 0) // transpose
            6 -> turns(1)
            7 -> Symmetry(0, -1, -1, 0) // transverse
            8 -> turns(3)
            else -> Identity
        }

        /** What the editor does to the upright photo: turns first, then the flips (see BitmapEditor.orient). */
        fun ofEdit(edit: EditState): Symmetry {
            var result = turns(edit.rotationTurns)
            if (edit.flipHorizontal) result = FlipHorizontal.after(result)
            if (edit.flipVertical) result = FlipVertical.after(result)
            return result
        }
    }
}

/** What to read from the photo file for a sharp patch, and how to turn it so that it fits the picture on screen. */
data class RegionPlan(
    /** The part of the file to read, in the file's own pixels (before any turning). */
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    /** Read every this-many pixels as one (a power of two). */
    val sampleSize: Int,
    /** The turn that makes what was read fit the picture on screen: x' = a*x + b*y, y' = c*x + d*y. */
    val turn: Symmetry,
    /** Where the patch lands on the picture on screen, as fractions of it (what was read, not quite what was asked for). */
    val shown: CropRect,
)

/**
 * The maths of "sharp patches": when the editor is zoomed in, its 2048 px preview runs out of pixels, so the part of
 * the photo that is on screen is read again from the full-size file and drawn over the preview. This works out which
 * pixels of the file that is, with the file's EXIF orientation, the editor's turns and flips and the crop all undone,
 * how much to shrink the read, and whether it is worth doing at all. Pure Kotlin, so every case is tested.
 */
object RegionMath {
    /** The part of the picture that is on screen is read with this much extra around it, so that a small move needs no new read. */
    const val MARGIN = 0.2

    private const val MAX_PIXELS = 12_000_000L
    private const val MIN_SIDE = 16

    /** The patch has to be at least this much sharper than the preview to be worth reading. */
    private const val WORTH_FACTOR = 1.3

    /**
     * Patches cover only what the editor can turn, flip and crop exactly: straighten (an angle that is not a quarter
     * turn), sharpen and vignette change the picture in ways a patch read from the file would not match.
     */
    fun isEligible(edit: EditState): Boolean = edit.straightenAngle == 0f && edit.sharpen <= 0f && edit.vignette <= 0f

    /**
     * The part of the picture on screen as fractions of the picture ([visible] is the screen's part of it, from
     * [ZoomMath.toPhotoPoint], which may stick out of 0..1), cut to the picture and widened by the [MARGIN].
     */
    fun wanted(visibleLeft: Float, visibleTop: Float, visibleRight: Float, visibleBottom: Float): CropRect? {
        val width = visibleRight - visibleLeft
        val height = visibleBottom - visibleTop
        if (width <= 0f || height <= 0f) return null
        val left = (visibleLeft - width * MARGIN).coerceIn(0.0, 1.0).toFloat()
        val top = (visibleTop - height * MARGIN).coerceIn(0.0, 1.0).toFloat()
        val right = (visibleRight + width * MARGIN).coerceIn(0.0, 1.0).toFloat()
        val bottom = (visibleBottom + height * MARGIN).coerceIn(0.0, 1.0).toFloat()
        if (right <= left || bottom <= top) return null
        return CropRect(left, top, right, bottom)
    }

    /**
     * What to read for the part [wanted] of the picture (fractions of what the screen shows, so after the crop), or null
     * when nothing is gained. [rawWidth] and [rawHeight] are the file's pixels as stored, [exifOrientation] its EXIF
     * orientation, [targetLongest] the longest side of the screen's area in pixels and [previewLongest] the longest side
     * of the preview that is already there.
     */
    fun plan(
        wanted: CropRect,
        crop: CropRect,
        edit: EditState,
        exifOrientation: Int,
        rawWidth: Int,
        rawHeight: Int,
        targetLongest: Int,
        previewLongest: Int,
    ): RegionPlan? {
        if (rawWidth <= 0 || rawHeight <= 0 || targetLongest <= 0 || previewLongest <= 0) return null
        // From the picture on screen back to the upright photo (before the crop), in fractions.
        val upright = CropRect(
            left = crop.left + wanted.left * crop.width,
            top = crop.top + wanted.top * crop.height,
            right = crop.left + wanted.right * crop.width,
            bottom = crop.top + wanted.bottom * crop.height,
        )
        val turn = Symmetry.ofEdit(edit).after(Symmetry.fromExif(exifOrientation))
        val back = turn.inverse().apply(
            upright.left - 0.5, upright.top - 0.5, upright.right - 0.5, upright.bottom - 0.5,
        )
        // Pixels of the file; the rectangle is rounded outwards, so that nothing wanted is missing.
        val left = floor((back[0] + 0.5) * rawWidth).toInt().coerceIn(0, rawWidth - 1)
        val top = floor((back[1] + 0.5) * rawHeight).toInt().coerceIn(0, rawHeight - 1)
        val right = ceil((back[2] + 0.5) * rawWidth).toInt().coerceIn(left + 1, rawWidth)
        val bottom = ceil((back[3] + 0.5) * rawHeight).toInt().coerceIn(top + 1, rawHeight)
        val width = right - left
        val height = bottom - top
        if (width < MIN_SIDE || height < MIN_SIDE) return null

        var sample = 1
        val longest = max(width, height)
        while (longest / sample > targetLongest * 2 || (width / sample).toLong() * (height / sample) > MAX_PIXELS) sample *= 2

        // Is the patch sharper than the preview by enough to bother? (Both as pixels for each pixel of the file.)
        val previewDensity = previewLongest.toDouble() / max(rawWidth, rawHeight)
        if (1.0 / sample < previewDensity * WORTH_FACTOR) return null

        // Where what is read lands on the picture on screen: forward again from the pixels that were really chosen.
        val forward = turn.apply(
            left.toDouble() / rawWidth - 0.5, top.toDouble() / rawHeight - 0.5,
            right.toDouble() / rawWidth - 0.5, bottom.toDouble() / rawHeight - 0.5,
        )
        val shown = CropRect(
            left = ((forward[0] + 0.5 - crop.left) / crop.width).toFloat(),
            top = ((forward[1] + 0.5 - crop.top) / crop.height).toFloat(),
            right = ((forward[2] + 0.5 - crop.left) / crop.width).toFloat(),
            bottom = ((forward[3] + 0.5 - crop.top) / crop.height).toFloat(),
        )
        return RegionPlan(left, top, right, bottom, sample, turn, shown)
    }

    /** How far apart two fractions may be to count as the same place (used by tests and by callers that compare plans). */
    fun sameSpot(a: Float, b: Float, tolerance: Float = 0.002f): Boolean = abs(a - b) <= tolerance
}
