package com.femi.gallery.presentation.common

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.FabPosition
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * The backdrop of a screen: the theme's background with two soft glows of the wallpaper's colours, a primary one
 * from the top left and a tertiary one from the lower right, instead of one flat colour. Opaque (the background is
 * painted first), so screens that slide over each other still hide one another, and drawn once for the screen, not
 * again while its content scrolls. The glows are stronger on a light background and kept low on a dark one, which
 * stays dark and only takes a tint.
 */
@Composable
fun Modifier.expressiveBackdrop(): Modifier {
    val scheme = MaterialTheme.colorScheme
    val base = scheme.background
    val primaryGlow = scheme.primaryContainer
    val tertiaryGlow = scheme.tertiaryContainer
    val dark = base.luminance() < 0.5f
    val primaryAlpha = if (dark) PRIMARY_GLOW_DARK else PRIMARY_GLOW_LIGHT
    val tertiaryAlpha = if (dark) TERTIARY_GLOW_DARK else TERTIARY_GLOW_LIGHT
    return this.drawBehind {
        drawRect(base)
        drawRect(
            Brush.radialGradient(
                colors = listOf(primaryGlow.copy(alpha = primaryAlpha), Color.Transparent),
                center = Offset.Zero,
                radius = size.maxDimension * 0.95f,
            ),
        )
        drawRect(
            Brush.radialGradient(
                colors = listOf(tertiaryGlow.copy(alpha = tertiaryAlpha), Color.Transparent),
                center = Offset(size.width, size.height * 0.85f),
                radius = size.maxDimension * 0.85f,
            ),
        )
    }
}

private const val PRIMARY_GLOW_LIGHT = 0.55f
private const val TERTIARY_GLOW_LIGHT = 0.45f
private const val PRIMARY_GLOW_DARK = 0.32f
private const val TERTIARY_GLOW_DARK = 0.26f

/**
 * A [Scaffold] on the expressive backdrop: the same parameters, but the container is transparent and the screen paints
 * the backdrop itself. Every screen that was a plain Scaffold uses this, so they all share one look.
 */
@Composable
fun ExpressiveScaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    floatingActionButtonPosition: FabPosition = FabPosition.End,
    contentColor: Color = MaterialTheme.colorScheme.onBackground,
    contentWindowInsets: WindowInsets = ScaffoldDefaults.contentWindowInsets,
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        modifier = modifier.expressiveBackdrop(),
        topBar = topBar,
        bottomBar = bottomBar,
        snackbarHost = snackbarHost,
        floatingActionButton = floatingActionButton,
        floatingActionButtonPosition = floatingActionButtonPosition,
        containerColor = Color.Transparent,
        contentColor = contentColor,
        contentWindowInsets = contentWindowInsets,
        content = content,
    )
}
