@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.femi.gallery.presentation.viewer

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import com.femi.gallery.R
import com.femi.gallery.domain.player.PlaybackSpeeds
import com.femi.gallery.domain.player.TrackLabel
import com.femi.gallery.presentation.common.ExpressiveBottomSheet
import com.femi.gallery.presentation.common.ExpressiveChip
import com.femi.gallery.presentation.common.SheetHeader
import com.femi.gallery.presentation.common.springyPress
import java.util.Locale
import androidx.compose.ui.platform.LocalLocale

/** Playback speed: one chip for each speed, the one in use filled. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SpeedSheet(player: Player, speed: Float, onDismiss: () -> Unit) {
    ExpressiveBottomSheet(onDismissRequest = onDismiss) {
        SheetHeader(title = stringResource(R.string.player_speed), icon = Icons.Outlined.Speed)
        FlowRow(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val chosen = PlaybackSpeeds.nearestIndex(speed)
            PlaybackSpeeds.options.forEachIndexed { index, option ->
                ExpressiveChip(
                    label = PlaybackSpeeds.label(option),
                    selected = index == chosen,
                    onClick = {
                        player.setPlaybackSpeed(option)
                        onDismiss()
                    },
                )
            }
        }
    }
}

/** What a row of a track list stands for. */
private class TrackOption(val label: String, val selected: Boolean, val choose: () -> Unit)

/** The audio tracks of the video, one row each; the one playing has a check. */
@Composable
internal fun AudioTrackSheet(player: Player, tracks: Tracks, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var number = 0
    val options = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.flatMap { group ->
        (0 until group.length).filter { group.isTrackSupported(it) }.map { index ->
            val format = group.getTrackFormat(index)
            number++
            TrackOption(
                label = TrackLabel.name(format.label, format.language, LocalLocale.current.platformLocale, stringResource(R.string.player_track_unknown, number)),
                selected = group.isTrackSelected(index),
                choose = {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, index))
                        .build()
                },
            )
        }
    }
    TrackSheet(title = stringResource(R.string.player_audio_track), icon = Icons.Outlined.Audiotrack, options = options, onDismiss = onDismiss)
}

/** The subtitles of the video, and Off at the top; the one showing has a check. */
@Composable
internal fun SubtitleSheet(player: Player, tracks: Tracks, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var number = 0
    val textGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
    val disabled = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
    val anySelected = textGroups.any { group -> (0 until group.length).any { group.isTrackSelected(it) } }
    val off = TrackOption(
        label = stringResource(R.string.player_subtitles_off),
        selected = disabled || !anySelected,
        choose = {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        },
    )
    val options = listOf(off) + textGroups.flatMap { group ->
        (0 until group.length).filter { group.isTrackSupported(it) }.map { index ->
            val format = group.getTrackFormat(index)
            number++
            TrackOption(
                label = TrackLabel.name(format.label, format.language, LocalLocale.current.platformLocale, stringResource(R.string.player_track_unknown, number)),
                selected = !disabled && group.isTrackSelected(index),
                choose = {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, index))
                        .build()
                },
            )
        }
    }
    TrackSheet(title = stringResource(R.string.player_subtitles), icon = Icons.Outlined.ClosedCaption, options = options, onDismiss = onDismiss)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackSheet(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, options: List<TrackOption>, onDismiss: () -> Unit) {
    ExpressiveBottomSheet(onDismissRequest = onDismiss) {
        SheetHeader(title = title, icon = icon)
        LazyColumn(
            modifier = Modifier.navigationBarsPadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(options) { option ->
                TrackRow(option) {
                    option.choose()
                    onDismiss()
                }
            }
        }
    }
}

@Composable
private fun TrackRow(option: TrackOption, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onClick()
        },
        interactionSource = interaction,
        shape = RoundedCornerShape(20.dp),
        color = if (option.selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = if (option.selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().springyPress(interaction).semantics { selected = option.selected },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = option.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            if (option.selected) Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(20.dp))
        }
    }
}
