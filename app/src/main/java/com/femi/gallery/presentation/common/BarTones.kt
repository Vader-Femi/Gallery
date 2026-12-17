package com.femi.gallery.presentation.common

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color

/**
 * The one tone of every bar in the app: the top bars, the viewer, editor and trim bars, the floating
 * Pictures / Albums toolbar and the selection toolbar. One place, so they cannot drift apart again
 * (they once sat a tone apart: the floating toolbar was surfaceContainerLow, the top bars surfaceContainer).
 */
val ColorScheme.surfaceContainerBar: Color get() = surfaceContainerLow

/** The same bar once content scrolls under it: one tone higher. */
val ColorScheme.surfaceContainerBarScrolled: Color get() = surfaceContainer
