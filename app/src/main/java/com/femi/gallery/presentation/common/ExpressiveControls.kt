package com.femi.gallery.presentation.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * Small expressive controls for the strips of the editor (and anything else that wants a chip or a pill button): spring
 * press, corners that morph on a spring, colours that ease, and a tick through the haptics gate (LocalHapticFeedback).
 */

private val ChipHeight = 40.dp
private val ChipCorner = 12.dp

/**
 * A choice to switch on or off, or one of a few: a tonal chip that becomes a filled pill when it is chosen. Replaces
 * the plain Material filter chip.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val corner by animateDpAsState(
        targetValue = if (selected) ChipHeight / 2 else ChipCorner,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec<Dp>(),
        label = "chip corner",
    )
    val container by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "chip container",
    )
    val content by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "chip content",
    )
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onClick()
        },
        interactionSource = interaction,
        // A spring can overshoot below zero, and a corner cannot be negative.
        shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
        color = container,
        contentColor = content,
        modifier = modifier
            .defaultMinSize(minHeight = ChipHeight)
            .springyPress(interaction)
            .semantics { this.selected = selected },
    ) {
        Row(
            modifier = Modifier.defaultMinSize(minHeight = ChipHeight).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(text = label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * A button as a pill: filled (the main action) or [tonal], with the spring press and a click through the gate. Replaces
 * the plain Material button where the editor wants one.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressivePillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tonal: Boolean = false,
    haptic: HapticFeedbackType = HapticFeedbackType.ContextClick,
    content: @Composable RowScope.() -> Unit,
) {
    val feedback = LocalHapticFeedback.current
    val containerTarget = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
        tonal -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.primary
    }
    val contentTarget = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        tonal -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onPrimary
    }
    val container by animateColorAsState(containerTarget, MaterialTheme.motionScheme.fastEffectsSpec(), label = "pill container")
    val contentColor by animateColorAsState(contentTarget, MaterialTheme.motionScheme.fastEffectsSpec(), label = "pill content")
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = {
            feedback.performHapticFeedback(haptic)
            onClick()
        },
        enabled = enabled,
        interactionSource = interaction,
        shape = RoundedCornerShape(percent = 50),
        color = container,
        contentColor = contentColor,
        modifier = modifier.defaultMinSize(minHeight = 40.dp).springyPress(interaction),
    ) {
        Row(
            modifier = Modifier.defaultMinSize(minHeight = 40.dp).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            content = content,
        )
    }
}
