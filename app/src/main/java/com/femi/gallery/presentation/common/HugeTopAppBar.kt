package com.femi.gallery.presentation.common

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.femi.gallery.R
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.lerp

/**
 * A prominent, large top app bar used across screens to give titles room and improve
 * one-handed reachability, matching Material 3 Expressive large header design.
 *
 * Fix 10: Removed manual font-size lerp. [LargeTopAppBar] already collapses from
 * headlineMedium → titleLarge via its built-in scroll behaviour; the manual lerp was
 * fighting that logic and producing a non-standard result.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HugeTopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    scrollBehavior: TopAppBarScrollBehavior? = null,
    // False while the bar is hidden (selection mode): then the status bar area stays the page colour.
    paintsStatusBar: Boolean = true,
    colors: TopAppBarColors = TopAppBarDefaults.topAppBarColors(
        // A tonal band over the flat list (the way Docs does it), one tone higher once content scrolls under it. The same tone as the floating toolbar (BarTones).
        containerColor = MaterialTheme.colorScheme.surfaceContainerBar,
        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerBarScrolled,
    ),
) {
    // The status bar area above the bar gets the bar's own tone, one band (see ChromeState.statusBarTone). The same
    // colour the bar shows: it blends between the two tones as the title collapses.
    val chrome = LocalChromeState.current
    val toneOwner = remember { Any() }
    val collapsed = (scrollBehavior?.state?.collapsedFraction ?: 0f).coerceIn(0f, 1f)
    val tone = lerp(colors.containerColor, colors.scrolledContainerColor, FastOutLinearInEasing.transform(collapsed))
    SideEffect {
        if (paintsStatusBar) chrome.setStatusBarTone(toneOwner, tone) else chrome.clearStatusBarTone(toneOwner)
    }
    DisposableEffect(toneOwner) { onDispose { chrome.clearStatusBarTone(toneOwner) } }

    LargeTopAppBar(
        title = {
            Text(
                text = title,
                // Let LargeTopAppBar drive style via Typography tokens (headlineMedium
                // when expanded, titleLarge when collapsed) — no manual interpolation needed.
                style = MaterialTheme.typography.headlineMedium,
                maxLines = if (onBack != null) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        navigationIcon = {
            if (onBack != null) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.padding(start = 12.dp),
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.viewer_back),
                        )
                    }
                }
            }
        },
        actions = actions,
        scrollBehavior = scrollBehavior,
        colors = colors,
        modifier = modifier,
        windowInsets = WindowInsets(0, 0, 0, 0),
    )
}
