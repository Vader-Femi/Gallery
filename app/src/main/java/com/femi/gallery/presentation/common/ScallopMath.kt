package com.femi.gallery.presentation.common

import kotlin.math.PI
import kotlin.math.cos

/**
 * The distance of the edge of a scalloped shape (a round cookie with [lobes] soft bumps, such as the shapes of
 * Material 3 Expressive) from its centre, as a fraction of its radius, at [angleRadians]. It runs between 1 at the tip of a
 * bump and `1 - depth` between two bumps, and repeats every `2 * PI / lobes`. Pure, so the shape is tested.
 */
fun scallopRadius(angleRadians: Double, lobes: Int, depth: Double): Double =
    1.0 - depth / 2.0 + (depth / 2.0) * cos(lobes * angleRadians)

/** The angle between two neighbouring bumps. */
fun scallopPeriod(lobes: Int): Double = 2.0 * PI / lobes
