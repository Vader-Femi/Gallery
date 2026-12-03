package com.femi.gallery.presentation.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * A choice among a few short options as connected buttons (the way the list and grid switch of Google Docs is): they sit
 * side by side with a thin gap, the chosen one is a filled pill with a check, the others are tonal and square where they meet
 * a neighbour. As the choice moves, the corners of the buttons morph on a spring, a tick is felt, and the button under the
 * finger gets a little smaller.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveToggleGroup(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(ButtonHeight),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { index, label ->
            ToggleSegment(
                label = label,
                index = index,
                count = options.size,
                selected = index == selectedIndex,
                onClick = {
                    if (index != selectedIndex) {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(index)
                    }
                },
            )
        }
    }
}

private val ButtonHeight = 48.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RowScope.ToggleSegment(
    label: String,
    index: Int,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val radius = ButtonHeight.value / 2f
    val corners = toggleCorners(index, count, selected, outer = radius, inner = INNER_CORNER)
    val corner = MaterialTheme.motionScheme.fastSpatialSpec<androidx.compose.ui.unit.Dp>()
    // A spring can overshoot below zero, and a corner cannot be negative.
    val topStart by animateDpAsState(corners.topStart.dp, corner, label = "top start")
    val topEnd by animateDpAsState(corners.topEnd.dp, corner, label = "top end")
    val bottomEnd by animateDpAsState(corners.bottomEnd.dp, corner, label = "bottom end")
    val bottomStart by animateDpAsState(corners.bottomStart.dp, corner, label = "bottom start")
    val container by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "container",
    )
    val content by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "content",
    )
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(
            topStart = topStart.coerceAtLeast(0.dp),
            topEnd = topEnd.coerceAtLeast(0.dp),
            bottomEnd = bottomEnd.coerceAtLeast(0.dp),
            bottomStart = bottomStart.coerceAtLeast(0.dp),
        ),
        color = container,
        contentColor = content,
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .springyPress(interaction),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AnimatedVisibility(
                    visible = selected,
                    enter = fadeIn() + expandHorizontally(),
                    exit = fadeOut() + shrinkHorizontally(),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(18.dp),
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private const val INNER_CORNER = 4f
