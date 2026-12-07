package com.femi.gallery.presentation.selection

import android.app.Activity
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.femi.gallery.R
import com.femi.gallery.domain.model.WriteRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Shows the system confirmation dialogs for every [WriteBatch] emitted by [batches], one after
 * another. [onSuccess] runs once the batch completes (all dialogs approved, partial progress made
 * before stopping, or none needed), e.g. to leave selection mode.
 */
@Composable
fun WriteRequestHandler(
    batches: Flow<WriteBatch>,
    onSuccess: () -> Unit,
    onProgress: (BatchProgress?) -> Unit = {},
    onSystemDialog: (Boolean) -> Unit = {},
    onActiveBatchJob: (Job?) -> Unit = {},
) {
    val context = LocalContext.current
    val latestOnSuccess by rememberUpdatedState(onSuccess)
    val latestOnProgress by rememberUpdatedState(onProgress)
    val latestOnSystemDialog by rememberUpdatedState(onSystemDialog)
    val latestOnActiveBatchJob by rememberUpdatedState(onActiveBatchJob)
    var pendingResult by remember { mutableStateOf<CompletableDeferred<Int>?>(null) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        pendingResult?.complete(result.resultCode)
        pendingResult = null
    }

    suspend fun launchAndAwait(request: WriteRequest): Int {
        val deferred = CompletableDeferred<Int>()
        pendingResult = deferred
        latestOnSystemDialog(true)
        return try {
            launcher.launch(IntentSenderRequest.Builder(request.intentSender).build())
            deferred.await()
        } finally {
            if (pendingResult === deferred) pendingResult = null
            latestOnSystemDialog(false)
        }
    }

    LaunchedEffect(batches) {
        batches.collect { batch ->
            val job = this@LaunchedEffect.launch {
                val stepper = batch.stepper
                if (stepper != null) {
                    runSteppedBatch(
                        context = context,
                        kind = batch.kind,
                        stepper = stepper,
                        launch = ::launchAndAwait,
                        onProgress = latestOnProgress,
                        onSuccess = latestOnSuccess,
                    )
                } else {
                    runStaticBatch(
                        context = context,
                        batch = batch,
                        launch = ::launchAndAwait,
                        onSuccess = latestOnSuccess,
                    )
                }
            }
            latestOnActiveBatchJob(job)
            try {
                job.join()
            } finally {
                latestOnActiveBatchJob(null)
            }
        }
    }
}

private suspend fun runSteppedBatch(
    context: Context,
    kind: WriteKind,
    stepper: WriteStepper,
    launch: suspend (WriteRequest) -> Int,
    onProgress: (BatchProgress?) -> Unit,
    onSuccess: () -> Unit,
) {
    var cancelled = false
    var completed = false
    try {
        while (true) {
            onProgress(BatchProgress(kind, stepper.approvedCount, stepper.totalCount, cancellable = true))
            val request = stepper.next() ?: break
            val resultCode = try {
                launch(request)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (stepper.onLaunchFailed()) continue else break
            }
            if (resultCode == Activity.RESULT_OK) {
                stepper.onApproved()
            } else {
                cancelled = true
                break
            }
        }
        onProgress(null)
        val outcome = withContext(NonCancellable) {
            stepper.finish(cancelled = cancelled)
        }
        completed = true
        if (outcome.showToast) {
            Toast.makeText(
                context,
                successMessage(context, outcome.kind, outcome.itemCount),
                Toast.LENGTH_SHORT,
            ).show()
        }
        if (outcome.callOnSuccess) {
            onSuccess()
        }
    } finally {
        onProgress(null)
        if (!completed) {
            withContext(NonCancellable) {
                stepper.finish(cancelled = true)
            }
        }
    }
}

private suspend fun runStaticBatch(
    context: Context,
    batch: WriteBatch,
    launch: suspend (WriteRequest) -> Int,
    onSuccess: () -> Unit,
) {
    when {
        batch.kind == WriteKind.Failed ->
            Toast.makeText(context, successMessage(context, batch.kind, batch.itemCount), Toast.LENGTH_SHORT).show()
        // Work that needed no confirmation dialog is already done.
        batch.requests.isEmpty() -> {
            Toast.makeText(context, successMessage(context, batch.kind, batch.itemCount), Toast.LENGTH_SHORT).show()
            onSuccess()
        }
        else -> {
            var declinedAt: Int? = null
            for (index in batch.requests.indices) {
                val resultCode = try {
                    launch(batch.requests[index])
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    Activity.RESULT_CANCELED
                }
                if (resultCode != Activity.RESULT_OK) {
                    declinedAt = index
                    break
                }
            }
            if (declinedAt != null) {
                batch.onDeclined?.invoke(declinedAt)
            } else {
                val afterApproval = batch.onApproved
                if (afterApproval != null) {
                    // The real work (and its result message) comes next.
                    afterApproval()
                } else {
                    Toast.makeText(context, successMessage(context, batch.kind, batch.itemCount), Toast.LENGTH_SHORT).show()
                    onSuccess()
                }
            }
        }
    }
}

private fun successMessage(context: Context, kind: WriteKind, itemCount: Int): String = when (kind) {
    WriteKind.Trash -> context.resources.getQuantityString(R.plurals.toast_trashed, itemCount, itemCount)
    WriteKind.Favorite -> context.getString(R.string.toast_favorited)
    WriteKind.Unfavorite -> context.getString(R.string.toast_unfavorited)
    WriteKind.Restore -> context.resources.getQuantityString(R.plurals.toast_restored, itemCount, itemCount)
    WriteKind.DeleteForever -> context.resources.getQuantityString(R.plurals.toast_deleted_forever, itemCount, itemCount)
    WriteKind.Lock -> context.resources.getQuantityString(R.plurals.toast_locked, itemCount, itemCount)
    WriteKind.Unlock -> context.resources.getQuantityString(R.plurals.toast_unlocked, itemCount, itemCount)
    WriteKind.DeleteLocked -> context.resources.getQuantityString(R.plurals.toast_deleted_locked, itemCount, itemCount)
    WriteKind.Move -> ""
    WriteKind.Moved -> context.resources.getQuantityString(R.plurals.toast_moved, itemCount, itemCount)
    WriteKind.Copied -> context.resources.getQuantityString(R.plurals.toast_copied, itemCount, itemCount)
    WriteKind.Renamed -> context.getString(R.string.toast_album_renamed)
    WriteKind.Failed -> context.getString(R.string.toast_failed)
}
