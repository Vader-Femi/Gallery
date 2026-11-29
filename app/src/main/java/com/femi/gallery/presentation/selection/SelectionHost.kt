package com.femi.gallery.presentation.selection

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.femi.gallery.R
import com.femi.gallery.domain.model.SelectionDetails
import com.femi.gallery.domain.model.ShareLimits
import com.femi.gallery.presentation.common.ExpressiveAlertDialog
import com.femi.gallery.presentation.common.ExpressiveDialogButton
import com.femi.gallery.presentation.common.ExpressiveProgressDialog
import com.femi.gallery.presentation.common.PrivateShareException
import com.femi.gallery.presentation.common.buildShareChooserIntent
import com.femi.gallery.presentation.common.createShareZip
import com.femi.gallery.presentation.common.isPrivateSharingEnabled
import com.femi.gallery.presentation.common.launchShareIntent
import com.femi.gallery.presentation.common.preparePrivateShare
import com.femi.gallery.presentation.common.resolveShareMimeType
import com.femi.gallery.presentation.viewer.DetailsSheet
import com.femi.gallery.presentation.viewer.MultiDetailsSheet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

private sealed interface ShareProgressMode {
    data object Zip : ShareProgressMode
    data object Preparing : ShareProgressMode
    data class Batch(val batch: Int, val total: Int) : ShareProgressMode
}

private data class ShareProgressUi(
    val mode: ShareProgressMode,
    val done: Int,
    val total: Int,
)

private data class NextBatchPrompt(
    val sharedBatch: Int,
    val totalBatches: Int,
    val nextCount: Int,
    val decision: CompletableDeferred<Boolean>,
)

/**
 * Everything a screen needs to run selection actions: the system confirmation dialogs, the
 * album picker for move and copy, the info sheet for selected items, and large-share / batch
 * progress dialogs. [onSuccess] runs after an action finished (e.g. to leave selection mode).
 */
@Composable
fun SelectionHost(
    controller: MediaSelectionController,
    onSuccess: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var stepProgress by remember { mutableStateOf<BatchProgress?>(null) }
    var inSystemDialog by remember { mutableStateOf(false) }
    var activeBatchJob by remember { mutableStateOf<Job?>(null) }
    val writeProgress by controller.writeProgress.collectAsStateWithLifecycle()

    WriteRequestHandler(
        batches = controller.batches,
        onSuccess = onSuccess,
        onProgress = { stepProgress = it },
        onSystemDialog = { inSystemDialog = it },
        onActiveBatchJob = { activeBatchJob = it },
    )

    val shareProgressFlow = remember { MutableStateFlow<ShareProgressUi?>(null) }
    val shareProgress by shareProgressFlow.collectAsStateWithLifecycle()
    var shareJob by remember { mutableStateOf<Job?>(null) }
    var pendingLargeShare by remember { mutableStateOf<List<Uri>?>(null) }
    var nextBatchPrompt by remember { mutableStateOf<NextBatchPrompt?>(null) }
    var pendingShareResult by remember { mutableStateOf<CompletableDeferred<Unit>?>(null) }

    val shareLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        pendingShareResult?.complete(Unit)
        pendingShareResult = null
    }

    suspend fun launchAndAwaitShare(intent: Intent) {
        val deferred = CompletableDeferred<Unit>()
        pendingShareResult = deferred
        try {
            shareLauncher.launch(intent)
            deferred.await()
        } finally {
            if (pendingShareResult === deferred) pendingShareResult = null
        }
    }

    val shareRequest by controller.shareRequest.collectAsStateWithLifecycle()
    LaunchedEffect(shareRequest) {
        val rawUris = shareRequest ?: return@LaunchedEffect
        controller.dismissShareRequest()
        val uris = rawUris.map { it.toUri() }
        if (uris.isEmpty()) return@LaunchedEffect

        val privateSharing = withContext(Dispatchers.IO) { isPrivateSharingEnabled(context) }
        if (privateSharing == null) {
            Toast.makeText(context, R.string.private_share_failed, Toast.LENGTH_LONG).show()
            return@LaunchedEffect
        }

        if (uris.size > ShareLimits.BATCH_SIZE) {
            pendingLargeShare = uris
        } else {
            shareJob?.cancel()
            shareJob = scope.launch {
                runSingleShare(
                    context = context,
                    uris = uris,
                    privateSharing = privateSharing,
                    progressFlow = shareProgressFlow,
                )
            }
        }
    }

    pendingLargeShare?.let { uris ->
        LargeShareDialog(
            itemCount = uris.size,
            onShareZip = {
                pendingLargeShare = null
                shareJob?.cancel()
                shareJob = scope.launch {
                    runZipShare(
                        context = context,
                        uris = uris,
                        progressFlow = shareProgressFlow,
                    )
                }
            },
            onShareBatches = {
                pendingLargeShare = null
                shareJob?.cancel()
                shareJob = scope.launch {
                    runBatchedShare(
                        context = context,
                        uris = uris,
                        progressFlow = shareProgressFlow,
                        launchAndAwait = ::launchAndAwaitShare,
                        onNextBatchPrompt = { nextBatchPrompt = it },
                    )
                }
            },
            onDismiss = { pendingLargeShare = null },
        )
    }

    nextBatchPrompt?.let { prompt ->
        NextShareBatchDialog(
            prompt = prompt,
            onDecision = { continueNext ->
                nextBatchPrompt = null
                prompt.decision.complete(continueNext)
            },
        )
    }

    val activeWrite = if (!inSystemDialog) (stepProgress ?: writeProgress) else null
    val hasProgress = shareProgress != null || activeWrite != null
    val isZipShare = shareProgress?.mode is ShareProgressMode.Zip
    val showProgressDialog by produceState(initialValue = false, key1 = hasProgress, key2 = isZipShare) {
        if (!hasProgress) {
            value = false
        } else if (isZipShare) {
            value = true
        } else {
            delay(PROGRESS_SHOW_DELAY_MS.milliseconds)
            value = true
        }
    }

    if (showProgressDialog) {
        val currentShare = shareProgress
        if (currentShare != null) {
            val title = when (val mode = currentShare.mode) {
                ShareProgressMode.Zip -> stringResource(R.string.share_zip_progress_title)
                ShareProgressMode.Preparing -> stringResource(R.string.share_preparing_title)
                is ShareProgressMode.Batch -> stringResource(
                    R.string.share_batch_progress_title,
                    mode.batch,
                    mode.total,
                )
            }
            val message = if (currentShare.total > 0) {
                stringResource(R.string.progress_count, currentShare.done, currentShare.total)
            } else {
                stringResource(R.string.batch_progress_preparing)
            }
            ExpressiveProgressDialog(
                icon = Icons.Outlined.Share,
                title = title,
                message = message,
                done = currentShare.done,
                total = currentShare.total,
                onCancel = { shareJob?.cancel() },
            )
        } else if (activeWrite != null) {
            val message = if (activeWrite.total > 0) {
                stringResource(R.string.progress_count, activeWrite.done, activeWrite.total)
            } else {
                stringResource(R.string.batch_progress_preparing)
            }
            ExpressiveProgressDialog(
                icon = writeKindIcon(activeWrite.kind),
                title = stringResource(writeKindTitleRes(activeWrite.kind)),
                message = message,
                done = activeWrite.done,
                total = activeWrite.total,
                destructive = activeWrite.kind == WriteKind.DeleteForever || activeWrite.kind == WriteKind.DeleteLocked,
                onCancel = if (activeWrite.cancellable) {
                    {
                        activeBatchJob?.cancel()
                        controller.cancelActiveWrite()
                    }
                } else {
                    null
                },
            )
        }
    }

    val picker by controller.picker.collectAsStateWithLifecycle()
    picker?.let { request ->
        AlbumPickerSheet(
            mode = request.mode,
            onChoose = controller::choosePath,
            onDismiss = controller::dismissPicker,
        )
    }

    val details by controller.details.collectAsStateWithLifecycle()
    when (val current = details) {
        is SelectionDetails.Single -> DetailsSheet(
            details = current.details,
            onDismiss = controller::hideDetails,
        )
        is SelectionDetails.Multiple -> MultiDetailsSheet(
            summary = current.summary,
            onDismiss = controller::hideDetails,
        )
        null -> Unit
    }
}

@Composable
private fun LargeShareDialog(
    itemCount: Int,
    onShareZip: () -> Unit,
    onShareBatches: () -> Unit,
    onDismiss: () -> Unit,
) {
    ExpressiveAlertDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Outlined.Share,
        title = { Text(stringResource(R.string.share_large_title, itemCount)) },
        text = { Text(stringResource(R.string.share_large_message, ShareLimits.BATCH_SIZE)) },
        confirmButton = {
            ExpressiveDialogButton(onClick = onShareZip) {
                Text(stringResource(R.string.share_large_zip))
            }
        },
        dismissButton = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ExpressiveDialogButton(onClick = onDismiss) {
                    Text(stringResource(R.string.picker_cancel))
                }
                ExpressiveDialogButton(onClick = onShareBatches) {
                    Text(stringResource(R.string.share_large_batches))
                }
            }
        },
    )
}

@Composable
private fun NextShareBatchDialog(
    prompt: NextBatchPrompt,
    onDecision: (Boolean) -> Unit,
) {
    ExpressiveAlertDialog(
        onDismissRequest = { onDecision(false) },
        icon = Icons.Outlined.Share,
        title = {
            Text(stringResource(R.string.share_batch_next_title, prompt.sharedBatch, prompt.totalBatches))
        },
        text = { Text(stringResource(R.string.share_batch_next_message, prompt.nextCount)) },
        confirmButton = {
            ExpressiveDialogButton(onClick = { onDecision(true) }) {
                Text(stringResource(R.string.share_batch_next_confirm))
            }
        },
        dismissButton = {
            ExpressiveDialogButton(onClick = { onDecision(false) }) {
                Text(stringResource(R.string.picker_cancel))
            }
        },
    )
}

private suspend fun runSingleShare(
    context: Context,
    uris: List<Uri>,
    privateSharing: Boolean,
    progressFlow: MutableStateFlow<ShareProgressUi?>,
) {
    try {
        if (privateSharing) {
            progressFlow.value = ShareProgressUi(ShareProgressMode.Preparing, 0, uris.size)
            val prepared = preparePrivateShare(context, uris) { done, total ->
                progressFlow.value = ShareProgressUi(ShareProgressMode.Preparing, done, total)
            }
            progressFlow.value = null
            launchShareIntent(context, prepared.uris, prepared.mimeType)
        } else {
            progressFlow.value = ShareProgressUi(ShareProgressMode.Preparing, 0, 0)
            val mime = resolveShareMimeType(context, uris)
            progressFlow.value = null
            launchShareIntent(context, uris, mime)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: PrivateShareException) {
        Toast.makeText(context, R.string.private_share_failed, Toast.LENGTH_LONG).show()
    } catch (_: Exception) {
        Toast.makeText(context, R.string.toast_failed, Toast.LENGTH_SHORT).show()
    } finally {
        progressFlow.value = null
    }
}

private suspend fun runZipShare(
    context: Context,
    uris: List<Uri>,
    progressFlow: MutableStateFlow<ShareProgressUi?>,
) {
    val privateSharing = withContext(Dispatchers.IO) { isPrivateSharingEnabled(context) }
    if (privateSharing == null) {
        Toast.makeText(context, R.string.private_share_failed, Toast.LENGTH_LONG).show()
        return
    }
    progressFlow.value = ShareProgressUi(ShareProgressMode.Zip, 0, uris.size)
    try {
        val zipUri = createShareZip(context, uris, privateSharing) { done, total ->
            progressFlow.value = ShareProgressUi(ShareProgressMode.Zip, done, total)
        }
        progressFlow.value = null
        launchShareIntent(context, listOf(zipUri), "application/zip")
    } catch (e: CancellationException) {
        throw e
    } catch (_: PrivateShareException) {
        Toast.makeText(context, R.string.private_share_failed, Toast.LENGTH_LONG).show()
    } catch (_: Exception) {
        Toast.makeText(context, R.string.share_zip_failed, Toast.LENGTH_LONG).show()
    } finally {
        progressFlow.value = null
    }
}

private suspend fun runBatchedShare(
    context: Context,
    uris: List<Uri>,
    progressFlow: MutableStateFlow<ShareProgressUi?>,
    launchAndAwait: suspend (Intent) -> Unit,
    onNextBatchPrompt: (NextBatchPrompt?) -> Unit,
) {
    val privateSharing = withContext(Dispatchers.IO) { isPrivateSharingEnabled(context) }
    if (privateSharing == null) {
        Toast.makeText(context, R.string.private_share_failed, Toast.LENGTH_LONG).show()
        return
    }
    val chunks = uris.chunked(ShareLimits.BATCH_SIZE)
    try {
        for ((index, chunk) in chunks.withIndex()) {
            currentCoroutineContext().ensureActive()
            val batchNumber = index + 1
            val totalBatches = chunks.size
            val intent = if (privateSharing) {
                progressFlow.value = ShareProgressUi(
                    mode = ShareProgressMode.Batch(batchNumber, totalBatches),
                    done = 0,
                    total = chunk.size,
                )
                val prepared = preparePrivateShare(context, chunk) { done, total ->
                    progressFlow.value = ShareProgressUi(
                        mode = ShareProgressMode.Batch(batchNumber, totalBatches),
                        done = done,
                        total = total,
                    )
                }
                progressFlow.value = null
                buildShareChooserIntent(context, prepared.uris, prepared.mimeType)
            } else {
                progressFlow.value = ShareProgressUi(
                    mode = ShareProgressMode.Batch(batchNumber, totalBatches),
                    done = 0,
                    total = 0,
                )
                val mime = resolveShareMimeType(context, chunk)
                progressFlow.value = null
                buildShareChooserIntent(context, chunk, mime)
            }
            launchAndAwait(intent)
            if (batchNumber < totalBatches) {
                val nextCount = chunks[index + 1].size
                val deferred = CompletableDeferred<Boolean>()
                onNextBatchPrompt(
                    NextBatchPrompt(
                        sharedBatch = batchNumber,
                        totalBatches = totalBatches,
                        nextCount = nextCount,
                        decision = deferred,
                    ),
                )
                val continueNext = try {
                    deferred.await()
                } finally {
                    onNextBatchPrompt(null)
                }
                if (!continueNext) break
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: PrivateShareException) {
        Toast.makeText(context, R.string.private_share_failed, Toast.LENGTH_LONG).show()
    } catch (_: Exception) {
        Toast.makeText(context, R.string.toast_failed, Toast.LENGTH_SHORT).show()
    } finally {
        progressFlow.value = null
        onNextBatchPrompt(null)
    }
}

private fun writeKindIcon(kind: WriteKind): ImageVector = when (kind) {
    WriteKind.Trash -> Icons.Outlined.Delete
    WriteKind.Restore -> Icons.Outlined.RestoreFromTrash
    WriteKind.DeleteForever, WriteKind.DeleteLocked -> Icons.Outlined.DeleteForever
    WriteKind.Favorite, WriteKind.Unfavorite -> Icons.Outlined.FavoriteBorder
    WriteKind.Lock -> Icons.Outlined.Lock
    WriteKind.Unlock -> Icons.Outlined.LockOpen
    WriteKind.Move, WriteKind.Moved -> Icons.AutoMirrored.Outlined.DriveFileMove
    WriteKind.Copied -> Icons.Outlined.ContentCopy
    WriteKind.Renamed -> Icons.Outlined.Edit
    WriteKind.Failed -> Icons.Outlined.Warning
}

private fun writeKindTitleRes(kind: WriteKind): Int = when (kind) {
    WriteKind.Trash -> R.string.batch_progress_trash
    WriteKind.Restore -> R.string.batch_progress_restore
    WriteKind.DeleteForever -> R.string.batch_progress_delete_forever
    WriteKind.Favorite, WriteKind.Unfavorite -> R.string.batch_progress_favorite
    WriteKind.Lock -> R.string.batch_progress_lock
    WriteKind.Unlock -> R.string.batch_progress_unlock
    WriteKind.DeleteLocked -> R.string.batch_progress_delete_locked
    WriteKind.Move, WriteKind.Moved -> R.string.batch_progress_move
    WriteKind.Copied -> R.string.batch_progress_copy
    WriteKind.Renamed -> R.string.batch_progress_rename
    WriteKind.Failed -> R.string.batch_progress_preparing
}

private const val PROGRESS_SHOW_DELAY_MS = 120L
