package com.femi.gallery.presentation.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A cookie with soft bumps (see [scallopRadius]): the friendly blob behind an icon. */
class ScallopedShape(private val lobes: Int = 9, private val depth: Double = 0.1) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val centre = Offset(size.width / 2f, size.height / 2f)
        val radius = minOf(size.width, size.height) / 2f
        val steps = 180
        val path = Path()
        for (step in 0..steps) {
            val angle = 2.0 * PI * step / steps
            val r = radius * scallopRadius(angle, lobes, depth).toFloat()
            val x = centre.x + r * cos(angle).toFloat()
            val y = centre.y + r * sin(angle).toFloat()
            if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

/**
 * The picture of an empty screen: an [icon] on a tonal scalloped shape, which settles into place with a small spring when
 * it first appears (once, not looping, so it costs nothing while the screen stays empty).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EmptyIllustration(icon: ImageVector, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 120.dp) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val scale by animateFloatAsState(
        targetValue = if (shown) 1f else 0.6f,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "empty scale",
    )
    val turn by animateFloatAsState(
        targetValue = if (shown) 0f else -25f,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "empty turn",
    )
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationZ = turn
            }
            .background(MaterialTheme.colorScheme.primaryContainer, ScallopedShape()),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(size * 0.45f),
        )
    }
}

/**
 * What a screen with nothing to show says. With an [icon] it is the picture above and the text under it; without, only
 * the text (for the slideshow, which is dark). [fillSpace] is false when it sits among other things and not on a screen of
 * its own.
 */
@Composable
fun EmptyState(
    text: String,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    icon: ImageVector? = null,
    fillSpace: Boolean = true,
) {
    Box(
        modifier = if (fillSpace) modifier.fillMaxSize() else modifier,
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
            modifier = Modifier.padding(32.dp),
        ) {
            if (icon != null) EmptyIllustration(icon)
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                color = textColor,
                textAlign = TextAlign.Center,
            )
        }
    }
}
