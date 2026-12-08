@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.femi.gallery.presentation.viewer

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import com.femi.gallery.R
import com.femi.gallery.domain.player.PlaybackSpeeds
import com.femi.gallery.domain.player.PlayerTime
import com.femi.gallery.domain.player.RepeatToggle
import com.femi.gallery.domain.player.SeekMath
import com.femi.gallery.presentation.common.ExpressiveChip
import com.femi.gallery.presentation.common.ExpressivePlayPauseButton
import com.femi.gallery.presentation.common.springyPress
import kotlinx.coroutines.delay

/**
 * What the controls show of the player, kept up to date: the position and buffered position (polled while [active],
 * so nothing runs while the controls are hidden), the length, the speed, the repeat mode and the tracks (all from the
 * player's own events).
 */
@Stable
internal class PlayerUiState(private val player: Player) {
    var positionMs by mutableLongStateOf(0L)
        private set
    var bufferedMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var speed by mutableFloatStateOf(1f)
        private set
    var repeatMode by mutableStateOf(Player.REPEAT_MODE_OFF)
        private set
    var tracks by mutableStateOf(Tracks.EMPTY)
        private set

    val hasSubtitles: Boolean get() = tracks.groups.any { it.type == C.TRACK_TYPE_TEXT && it.length > 0 }
    val hasAudioChoice: Boolean get() = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.sumOf { it.length } > 1

    fun refresh() {
        positionMs = player.currentPosition.coerceAtLeast(0L)
        bufferedMs = player.bufferedPosition.coerceAtLeast(0L)
        durationMs = player.duration.takeIf { it != C.TIME_UNSET }?.coerceAtLeast(0L) ?: 0L
        speed = player.playbackParameters.speed
        repeatMode = player.repeatMode
        tracks = player.currentTracks
    }

    /** Shows [ms] as the position without waiting for the player (while the bar is being dragged). */
    fun showPosition(ms: Long) {
        positionMs = ms
    }
}

@Composable
internal fun rememberPlayerUiState(player: Player, active: Boolean, scrubbing: Boolean): PlayerUiState {
    val state = remember(player) { PlayerUiState(player).also { it.refresh() } }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) = state.refresh()
            override fun onRepeatModeChanged(repeatMode: Int) = state.refresh()
            override fun onTracksChanged(tracks: Tracks) = state.refresh()
            override fun onPlaybackStateChanged(playbackState: Int) = state.refresh()
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    // The position moves on its own: polled only while the controls are on screen, and not while a finger is
    // dragging the bar (then the position is the finger's).
    LaunchedEffect(player, active, scrubbing) {
        state.refresh()
        while (active && !scrubbing) {
            delay(PositionPollMs)
            state.refresh()
        }
    }
    return state
}

private const val PositionPollMs = 100L

/**
 * The control panel of the player: a floating tonal panel over the video with the seek bar and the times, then the
 * rewind, play or pause, and forward buttons, and speed, repeat, audio and subtitles. [onInteraction] says that a
 * finger used the panel, so that the controls do not hide under it. Narrow screens put the extra buttons on a row of
 * their own under the transport.
 */
@Composable
internal fun PlayerControlsPanel(
    ui: PlayerUiState,
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onScrubbingChange: (Boolean) -> Unit,
    onToggleRepeat: () -> Unit,
    onSpeed: () -> Unit,
    onSubtitles: () -> Unit,
    onAudio: () -> Unit,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var scrubbing by remember { mutableStateOf(false) }
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            // Takes the touches that are not on a button, so that they do not reach the video under the panel.
            .pointerInput(Unit) { detectTapGestures { onInteraction() } },
    ) {
        BoxWithConstraints {
            val wide = maxWidth >= WideLayoutWidth
            Column(
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PlayerSeekBar(
                    positionMs = ui.positionMs,
                    bufferedMs = ui.bufferedMs,
                    durationMs = ui.durationMs,
                    onScrubStart = {
                        scrubbing = true
                        onScrubbingChange(true)
                        onInteraction()
                    },
                    onScrub = { ms -> ui.showPosition(ms) },
                    onScrubEnd = { ms ->
                        scrubbing = false
                        onScrubbingChange(false)
                        if (ms != null) onSeekTo(ms)
                    },
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = PlayerTime.format(ui.positionMs),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (scrubbing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = PlayerTime.format(ui.durationMs),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (wide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            RepeatButton(ui.repeatMode, onToggleRepeat, onInteraction)
                            SpeedChip(ui.speed, onSpeed, onInteraction)
                        }
                        Transport(ui, isPlaying, onPlayPause, onSeekTo, onInteraction)
                        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                            TrackButtons(ui, onSubtitles, onAudio, onInteraction)
                        }
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        Transport(ui, isPlaying, onPlayPause, onSeekTo, onInteraction)
                    }
                    Spacer(Modifier.size(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            RepeatButton(ui.repeatMode, onToggleRepeat, onInteraction)
                            SpeedChip(ui.speed, onSpeed, onInteraction)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            TrackButtons(ui, onSubtitles, onAudio, onInteraction)
                        }
                    }
                }
            }
        }
    }
}

private val WideLayoutWidth = 520.dp

/** Back ten seconds, play or pause, forward ten seconds. */
@Composable
private fun Transport(
    ui: PlayerUiState,
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onInteraction: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(
            icon = Icons.Rounded.Replay10,
            description = stringResource(R.string.player_rewind),
            onClick = {
                onInteraction()
                onSeekTo(SeekMath.step(ui.positionMs, -SeekMath.STEP_MS, ui.durationMs))
            },
        )
        ExpressivePlayPauseButton(
            isPlaying = isPlaying,
            enabled = true,
            onClick = {
                onInteraction()
                onPlayPause()
            },
            size = 72.dp,
        )
        RoundButton(
            icon = Icons.Rounded.Forward10,
            description = stringResource(R.string.player_forward),
            onClick = {
                onInteraction()
                onSeekTo(SeekMath.step(ui.positionMs, SeekMath.STEP_MS, ui.durationMs))
            },
        )
    }
}

@Composable
private fun RepeatButton(repeatMode: Int, onToggle: () -> Unit, onInteraction: () -> Unit) {
    val on = RepeatToggle.isRepeating(repeatMode)
    RoundButton(
        icon = if (on) Icons.Rounded.RepeatOne else Icons.Outlined.Repeat,
        description = stringResource(if (on) R.string.player_repeat_on else R.string.player_repeat_off),
        selected = on,
        onClick = {
            onInteraction()
            onToggle()
        },
    )
}

@Composable
private fun SpeedChip(speed: Float, onSpeed: () -> Unit, onInteraction: () -> Unit) {
    // Filled when the speed is not the normal one, so that it is easy to see why a video is fast or slow.
    ExpressiveChip(
        label = PlaybackSpeeds.label(PlaybackSpeeds.options[PlaybackSpeeds.nearestIndex(speed)]),
        selected = speed != 1f,
        onClick = {
            onInteraction()
            onSpeed()
        },
    )
}

@Composable
private fun TrackButtons(ui: PlayerUiState, onSubtitles: () -> Unit, onAudio: () -> Unit, onInteraction: () -> Unit) {
    if (ui.hasSubtitles) {
        RoundButton(
            icon = Icons.Outlined.ClosedCaption,
            description = stringResource(R.string.player_subtitles),
            onClick = {
                onInteraction()
                onSubtitles()
            },
        )
    }
    if (ui.hasAudioChoice) {
        RoundButton(
            icon = Icons.Outlined.Audiotrack,
            description = stringResource(R.string.player_audio_track),
            onClick = {
                onInteraction()
                onAudio()
            },
        )
    }
}

/** A round tonal button with the spring press and a click through the gate; filled when [selected]. */
@Composable
private fun RoundButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
            onClick()
        },
        interactionSource = interaction,
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        modifier = modifier.size(48.dp).springyPress(interaction),
    ) {
        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
            Icon(imageVector = icon, contentDescription = description, modifier = Modifier.size(24.dp))
        }
    }
}
