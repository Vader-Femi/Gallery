package com.femi.gallery.presentation.trim

import android.view.LayoutInflater
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.femi.gallery.R
import com.femi.gallery.playback.PlayerFactory
import com.femi.gallery.domain.video.TrimFailure
import com.femi.gallery.domain.video.TrimMath
import kotlinx.coroutines.delay
import com.femi.gallery.presentation.common.ExpressiveAlertDialog
import com.femi.gallery.presentation.common.ExpressiveDialogButton
import com.femi.gallery.presentation.common.ExpressivePillButton
import com.femi.gallery.presentation.common.ExpressivePlayPauseButton
import com.femi.gallery.presentation.common.ExpressiveToggleGroup
import com.femi.gallery.presentation.viewer.ViewerIconButton
import androidx.compose.material.icons.outlined.Info
import com.femi.gallery.presentation.common.surfaceContainerBar

/**
 * Trims a video: a preview that plays only the kept part, a bar with two handles, and "Save trimmed copy", which
 * exports the part as a new video next to the original (the original is never changed).
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun TrimScreen(
    onClose: () -> Unit,
    onReady: () -> Unit = {},
    viewModel: TrimViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val exporting = state.export is TrimExport.Running

    val player = remember(viewModel.uri) {
        PlayerFactory.create(context).apply {
            setMediaItem(MediaItem.fromUri(viewModel.uri))
            playWhenReady = false
            prepare()
        }
    }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }

    // The viewer stays up over this screen while it opens and fades away once the first frame is on screen (see
    // ViewerSession.finishHandOverToEditor); the bars come in at the same moment, so the two cross-fade.
    val currentOnReady by rememberUpdatedState(onReady)
    var barsIn by remember { mutableStateOf(false) }
    val barsProgress by animateFloatAsState(
        targetValue = if (barsIn) 1f else 0f,
        animationSpec = tween(durationMillis = 320),
        label = "trim bars",
    )
    // A video that never shows a frame must not keep the viewer up for good.
    LaunchedEffect(Unit) {
        delay(HandOverTimeoutMs)
        barsIn = true
        currentOnReady()
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && player.duration != androidx.media3.common.C.TIME_UNSET) {
                    viewModel.onDuration(player.duration)
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onRenderedFirstFrame() {
                barsIn = true
                currentOnReady()
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    // The preview plays only the kept part: at the end handle it stops and goes back to the start handle.
    val range by rememberUpdatedState(state.range)
    LaunchedEffect(player, state.speed) {
        player.playbackParameters = androidx.media3.common.PlaybackParameters(state.speed)
    }
    LaunchedEffect(player, state.isMuted) {
        player.volume = if (state.isMuted) 0f else 1f
    }
    LaunchedEffect(player) {
        while (true) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            if (player.isPlaying && state.isReady && positionMs >= range.endMs) {
                player.pause()
                player.seekTo(range.startMs)
            }
            delay(PositionIntervalMs)
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { player.pause() }

    // An export runs in this screen, so the phone must not fall asleep while it works.
    val view = LocalView.current
    DisposableEffect(exporting) {
        view.keepScreenOn = exporting
        onDispose { view.keepScreenOn = false }
    }

    // The result of an export.
    LaunchedEffect(state.export) {
        val export = state.export
        if (export is TrimExport.Done) {
            Toast.makeText(context, context.getString(R.string.trim_done, export.name), Toast.LENGTH_LONG).show()
            onClose()
        }
    }
    (state.export as? TrimExport.Failed)?.let { failed ->
        ExpressiveAlertDialog(
            icon = Icons.Outlined.Info,
            onDismissRequest = viewModel::dismissFailure,
            title = { Text(stringResource(R.string.trim_failed_title)) },
            text = { Text(stringResource(failureMessage(failed.reason))) },
            confirmButton = { ExpressiveDialogButton(onClick = viewModel::dismissFailure) { Text(stringResource(R.string.trim_ok)) } },
        )
    }

    BackHandler(enabled = exporting) { viewModel.cancel() }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.fillMaxSize()) {
            // A tonal opaque bar like the viewer's and the editor's; it owns the status-bar inset.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = barsProgress
                        translationY = -(1f - barsProgress) * 24.dp.toPx()
                    }
                    .background(MaterialTheme.colorScheme.surfaceContainerBar)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                ViewerIconButton(
                    icon = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.trim_close),
                    onClick = { if (exporting) viewModel.cancel() else onClose() },
                )
                Text(
                    text = stringResource(R.string.trim_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).padding(start = 4.dp),
                )
                ViewerIconButton(
                    icon = if (state.isMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                    contentDescription = stringResource(if (state.isMuted) R.string.trim_unmute else R.string.trim_mute),
                    onClick = viewModel::toggleMute,
                    enabled = state.isReady && !exporting,
                    containerColor = if (state.isMuted) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = if (state.isMuted) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ViewerIconButton(
                    icon = Icons.AutoMirrored.Outlined.RotateRight,
                    contentDescription = stringResource(R.string.trim_rotate),
                    onClick = viewModel::rotateClockwise,
                    enabled = state.isReady && !exporting,
                )
            }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    // The black behind a video is the theme's scrim colour (black), not a colour of its own.
                    .background(MaterialTheme.colorScheme.scrim)
                    .clipToBounds(),
                contentAlignment = Alignment.Center,
            ) {
                val isSwapped = state.rotationDegrees % 180 != 0
                val scale = if (isSwapped && maxWidth > 0.dp && maxHeight > 0.dp) {
                    val ratioW = maxWidth / maxHeight
                    val ratioH = maxHeight / maxWidth
                    minOf(1f, minOf(ratioW, ratioH))
                } else {
                    1f
                }
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = state.rotationDegrees.toFloat()
                            scaleX = scale
                            scaleY = scale
                        },
                    factory = { ctx ->
                        (LayoutInflater.from(ctx).inflate(R.layout.viewer_player_view, null, false) as PlayerView).apply {
                            this.player = player
                        }
                    },
                    update = { it.player = player },
                )
            }

            // The controls: a tonal opaque bar that owns the navigation-bar inset.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = barsProgress
                        translationY = (1f - barsProgress) * 24.dp.toPx()
                    }
                    .background(MaterialTheme.colorScheme.surfaceContainerBar)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (state.isReady) {
                    TrimRangeBar(
                        durationMs = state.durationMs,
                        range = state.range,
                        positionMs = positionMs,
                        onStartChange = { ms ->
                            viewModel.setStart(ms)
                            player.seekTo(ms.coerceIn(0L, state.durationMs))
                        },
                        onEndChange = { ms ->
                            viewModel.setEnd(ms)
                            player.seekTo(ms.coerceIn(0L, state.durationMs))
                        },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(TrimMath.format(state.range.startMs, tenths = true), style = MaterialTheme.typography.labelLarge)
                        InfoPill(stringResource(R.string.trim_length, TrimMath.format(state.range.lengthMs, tenths = true)))
                        Text(TrimMath.format(state.range.endMs, tenths = true), style = MaterialTheme.typography.labelLarge)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.trim_speed),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        ExpressiveToggleGroup(
                            options = TrimMath.SupportedSpeeds.map(TrimMath::speedLabel),
                            selectedIndex = TrimMath.SupportedSpeeds.indexOf(state.speed).coerceAtLeast(0),
                            onSelect = { index -> viewModel.setSpeed(TrimMath.SupportedSpeeds[index]) },
                            modifier = Modifier.width(220.dp),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ExpressivePlayPauseButton(
                        isPlaying = isPlaying,
                        enabled = state.isReady && !exporting,
                        onClick = {
                            if (isPlaying) {
                                player.pause()
                            } else {
                                // From the start handle when the position is outside the kept part.
                                if (player.currentPosition !in state.range.startMs until state.range.endMs) {
                                    player.seekTo(state.range.startMs)
                                }
                                player.play()
                            }
                        },
                    )
                    val isTrimmed = !state.range.isWholeVideo(state.durationMs)
                    ExpressivePillButton(
                        enabled = state.canSave,
                        onClick = {
                            player.pause()
                            viewModel.save()
                        },
                        modifier = Modifier.weight(1f).height(56.dp),
                    ) {
                        Text(
                            stringResource(if (isTrimmed) R.string.trim_save else R.string.trim_save_copy),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }

        if (state.export is TrimExport.Running) {
            ExportProgress(percent = (state.export as TrimExport.Running).percent, onCancel = viewModel::cancel)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExportProgress(percent: Int, onCancel: () -> Unit) {
    // The percent comes in jumps; the wave follows it smoothly.
    val progress by animateFloatAsState(
        targetValue = percent / 100f,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "export progress",
    )
    ExpressiveAlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.trim_exporting, percent)) },
        text = {
            LinearWavyProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = { ExpressiveDialogButton(onClick = onCancel) { Text(stringResource(R.string.picker_cancel)) } },
    )
}

private fun failureMessage(reason: TrimFailure): Int = when (reason) {
    TrimFailure.SourceUnreadable -> R.string.trim_failed_source
    TrimFailure.NotEnoughSpace -> R.string.trim_failed_space
    TrimFailure.Unsupported -> R.string.trim_failed_unsupported
    TrimFailure.Other -> R.string.trim_failed_other
}

private const val PositionIntervalMs = 50L

/** How long the viewer may stay up over this screen waiting for the first frame. */
private const val HandOverTimeoutMs = 1_500L
