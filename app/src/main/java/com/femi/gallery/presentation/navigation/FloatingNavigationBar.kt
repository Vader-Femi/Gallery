package com.femi.gallery.presentation.navigation

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.femi.gallery.R
import com.femi.gallery.ui.theme.GalleryTheme
import com.femi.gallery.presentation.common.surfaceContainerBar

/**
 * A floating navigation bar with Pictures and Albums in a pill (icon + text)
 * and Search & Menu as side-by-side circular icon buttons.
 * Supports horizontal layout for compact screens (phones) and vertical rail layout for large screens (tablets).
 */
@Composable
fun FloatingNavigationBar(
    destinations: List<GalleryDestination>,
    currentDestinationSelected: (GalleryDestination) -> Boolean,
    onDestinationClick: (GalleryDestination) -> Unit,
    onSearchClick: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSearchSelected: Boolean = false,
    isMenuSelected: Boolean = false,
    isVertical: Boolean = false,
    alwaysShowLabel: Boolean = true,
) {
    val isInspectionMode = androidx.compose.ui.platform.LocalInspectionMode.current
    var isVisible by remember { mutableStateOf(isInspectionMode) }

    // A tick for changing tab, a lighter click for search and menu; tapping the tab you are on is silent.
    val haptic = LocalHapticFeedback.current
    val destinationClick: (GalleryDestination) -> Unit = { destination ->
        if (!currentDestinationSelected(destination)) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        onDestinationClick(destination)
    }
    val searchClick: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
        onSearchClick()
    }
    val menuClick: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
        onMenuClick()
    }

    LaunchedEffect(Unit) {
        isVisible = true
    }

    val enterTransition = if (isVertical) {
        slideInHorizontally(
            initialOffsetX = { -it },
            animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        ) + fadeIn(animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec())
    } else {
        slideInVertically(
            initialOffsetY = { it },
            animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        ) + fadeIn(animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec())
    }

    AnimatedVisibility(
        visible = isVisible,
        enter = enterTransition,
        modifier = modifier,
    ) {
        val searchButtonColor by animateColorAsState(
            targetValue = if (isSearchSelected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else if (isVertical) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surfaceContainerBar
            },
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "searchButtonColor",
        )
        val searchIconTint by animateColorAsState(
            targetValue = if (isSearchSelected) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "searchIconTint",
        )
        val menuButtonColor by animateColorAsState(
            targetValue = if (isMenuSelected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerBar
            },
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "menuButtonColor",
        )
        val menuIconTint by animateColorAsState(
            targetValue = if (isMenuSelected) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "menuIconTint",
        )

        if (isVertical) {
            // Tablet / large-screen vertical Navigation Rail on the left
            Column(
                modifier = Modifier
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(start = 16.dp, top = 16.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerBar,
                    tonalElevation = 6.dp,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .width(84.dp)
                        .wrapContentHeight(),
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 16.dp, horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        destinations.forEach { destination ->
                            val isSelected = currentDestinationSelected(destination)
                            VerticalNavigationItem(
                                destination = destination,
                                isSelected = isSelected,
                                onClick = { destinationClick(destination) },
                            )
                        }

                        HorizontalDivider(
                            modifier = Modifier
                                .width(40.dp)
                                .padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )

                        // Search button with AI badge
                        Box(contentAlignment = Alignment.TopEnd) {
                            Surface(
                                onClick = searchClick,
                                shape = CircleShape,
                                color = searchButtonColor,
                                tonalElevation = 2.dp,
                                modifier = Modifier.size(52.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Search,
                                        contentDescription = stringResource(R.string.search_open),
                                        tint = searchIconTint,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                            AiBadgeIcon(
                                modifier = Modifier
                                    .offset(x = 2.dp, y = (-2).dp)
                                    .size(14.dp)
                            )
                        }

                        Surface(
                            onClick = menuClick,
                            shape = CircleShape,
                            color = menuButtonColor,
                            tonalElevation = 2.dp,
                            modifier = Modifier.size(52.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Menu,
                                    contentDescription = stringResource(R.string.nav_menu),
                                    tint = menuIconTint,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Phone horizontal floating bar at bottom
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp, start = 16.dp, end = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Pictures and Albums pill (icon + text)
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerBar,
                    tonalElevation = 6.dp,
                    shadowElevation = 8.dp,
                    modifier = Modifier.wrapContentWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        destinations.forEach { destination ->
                            val isSelected = currentDestinationSelected(destination)
                            FloatingNavigationItem(
                                destination = destination,
                                isSelected = isSelected,
                                alwaysShowLabel = alwaysShowLabel,
                                onClick = { destinationClick(destination) },
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Search and Menu icon-only buttons side by side
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Search button with AI badge
                    Box(contentAlignment = Alignment.TopEnd) {
                        Surface(
                            onClick = searchClick,
                            shape = CircleShape,
                            color = searchButtonColor,
                            tonalElevation = 6.dp,
                            shadowElevation = 8.dp,
                            modifier = Modifier.size(56.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = stringResource(R.string.search_open),
                                    tint = searchIconTint,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                        AiBadgeIcon(
                            modifier = Modifier
                                .offset(x = (-10).dp, y = (12).dp)
                                .size(14.dp)
                        )
                    }

                    Surface(
                        onClick = menuClick,
                        shape = CircleShape,
                        color = menuButtonColor,
                        tonalElevation = 6.dp,
                        shadowElevation = 8.dp,
                        modifier = Modifier.size(56.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Menu,
                                contentDescription = stringResource(R.string.nav_menu),
                                tint = menuIconTint,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VerticalNavigationItem(
    destination: GalleryDestination,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val indicatorColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            Color.Transparent
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "indicatorColor",
    )
    val iconColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "iconColor",
    )
    val textColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "textColor",
    )

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(width = 56.dp, height = 32.dp)
                .background(color = indicatorColor, shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isSelected) destination.selectedIcon else destination.unselectedIcon,
                contentDescription = stringResource(destination.label),
                tint = iconColor,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(destination.label),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = textColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun FloatingNavigationItem(
    destination: GalleryDestination,
    isSelected: Boolean,
    alwaysShowLabel: Boolean,
    onClick: () -> Unit,
) {
    val backgroundColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            Color.Transparent
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "backgroundColor",
    )

    val contentColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "contentColor",
    )

    Surface(
        selected = isSelected,
        onClick = onClick,
        shape = CircleShape,
        color = backgroundColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (isSelected) {
                Icon(
                    imageVector = destination.selectedIcon,
                    contentDescription = stringResource(destination.label),
                )
            }
            AnimatedVisibility(
                visible = isSelected || alwaysShowLabel,
                enter = fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) +
                        expandHorizontally(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
                exit = fadeOut(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) +
                        shrinkHorizontally(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isSelected) {
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = stringResource(destination.label),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Preview(name = "Phone Navigation Bar - Light", showBackground = true)
@Preview(name = "Phone Navigation Bar - Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun FloatingNavigationBarPreview() {
    GalleryTheme(dynamicColor = false) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            FloatingNavigationBar(
                destinations = GalleryDestination.entries,
                currentDestinationSelected = { it == GalleryDestination.Pictures },
                onDestinationClick = {},
                onSearchClick = {},
                onMenuClick = {},
                isVertical = false,
            )
        }
    }
}

@Preview(name = "Tablet Navigation Rail", showBackground = true, widthDp = 120, heightDp = 600)
@Composable
private fun FloatingNavigationBarVerticalPreview() {
    GalleryTheme(dynamicColor = false) {
        FloatingNavigationBar(
            destinations = GalleryDestination.entries,
            currentDestinationSelected = { it == GalleryDestination.Pictures },
            onDestinationClick = {},
            onSearchClick = {},
            onMenuClick = {},
            isVertical = true,
        )
    }
}
