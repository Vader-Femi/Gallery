@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.femi.gallery.presentation.viewer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeDown
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.femi.gallery.R
import com.femi.gallery.domain.player.PlayerTime
import com.femi.gallery.domain.player.SeekMath
import com.femi.gallery.domain.player.SwipeText
import com.femi.gallery.domain.player.VolumeMath
import com.femi.gallery.presentation.common.ExpressivePillButton

/*
 * What the video player shows over the video besides its control panel: the displays that follow a swipe (seeking and
 * volume), the Unlock button and the notices. All are drawn in the dark form of the theme (the caller wraps them in
 * AlwaysDarkTheme) as tonal surfaces, like the controls, with no colour of their own.
 */

/** The card the swipe displays sit on. */
@Composable
private fun HudCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
        content = content,
    )
}

/** A round icon on a tonal disc. */
@Composable
private fun IconDisc(icon: ImageVector, container: Color, content: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(44.dp).clip(CircleShape).background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = content, modifier = Modifier.size(24.dp))
    }
}

/** A thin rounded bar filled up to [fraction]. */
@Composable
private fun HudBar(fraction: Float, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(8.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .clip(RoundedCornerShape(percent = 50))
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

/** While a horizontal swipe seeks: where it would land, how far that moved, and a bar of how far through the video. */
@Composable
internal fun SwipeSeekHud(targetMs: Long, deltaMs: Long, durationMs: Long, modifier: Modifier = Modifier) {
    HudCard(modifier) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            IconDisc(
                icon = if (deltaMs >= 0) Icons.Filled.FastForward else Icons.Filled.FastRewind,
                container = MaterialTheme.colorScheme.primaryContainer,
                content = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${PlayerTime.format(targetMs)} / ${PlayerTime.format(durationMs)}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        Text(
                            text = SwipeText.delta(deltaMs),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                HudBar(fraction = SeekMath.fraction(targetMs, durationMs), modifier = Modifier.width(200.dp))
            }
        }
    }
}

/** A thin rounded bar that fills upward to [fraction]: the volume bar, standing up like the swipe that sets it. */
@Composable
private fun VerticalHudBar(fraction: Float, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .width(10.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(fraction.coerceIn(0f, 1f))
                .clip(RoundedCornerShape(percent = 50))
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

/**
 * While a vertical swipe changes the volume: a tall card, as the swipe is tall: the percent on top, a bar that fills
 * upward, and the speaker icon (off, low or high) at the bottom. It sits at the edge of the screen, centred up and down.
 */
@Composable
internal fun SwipeVolumeHud(volume: Int, maxVolume: Int, modifier: Modifier = Modifier) {
    HudCard(modifier) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "${VolumeMath.percent(volume, maxVolume)}%",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(48.dp),
            )
            VerticalHudBar(fraction = VolumeMath.fraction(volume, maxVolume), modifier = Modifier.height(160.dp))
            IconDisc(
                icon = when (VolumeMath.level(volume, maxVolume)) {
                    VolumeMath.Level.Off -> Icons.AutoMirrored.Outlined.VolumeOff
                    VolumeMath.Level.Low -> Icons.AutoMirrored.Outlined.VolumeDown
                    VolumeMath.Level.High -> Icons.AutoMirrored.Outlined.VolumeUp
                },
                container = MaterialTheme.colorScheme.primaryContainer,
                content = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

/** The way out of the locked state: a tonal pill with a spring press and the "off" click. */
@Composable
internal fun UnlockButton(onUnlock: () -> Unit, modifier: Modifier = Modifier) {
    ExpressivePillButton(
        onClick = onUnlock,
        tonal = true,
        haptic = HapticFeedbackType.ToggleOff,
        modifier = modifier,
    ) {
        Icon(imageVector = Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(20.dp))
        Text(text = stringResource(R.string.player_unlock), style = MaterialTheme.typography.labelLarge)
    }
}

/** A message in the middle of the video: [error] gives it the error colours. */
@Composable
internal fun PlayerNotice(icon: ImageVector, text: String, modifier: Modifier = Modifier, error: Boolean = false) {
    HudCard(modifier.padding(horizontal = 32.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            IconDisc(
                icon = icon,
                container = if (error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                content = if (error) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(text = text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f, fill = false))
        }
    }
}
