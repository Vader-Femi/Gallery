package com.femi.gallery.presentation.selection

import com.femi.gallery.domain.model.Album
import com.femi.gallery.domain.model.AlbumPaths
import com.femi.gallery.domain.model.BuiltWriteRequest
import com.femi.gallery.domain.model.LockedCopies
import com.femi.gallery.domain.model.MediaDetails
import com.femi.gallery.domain.model.MediaRef
import com.femi.gallery.domain.model.SelectionDetails
import com.femi.gallery.domain.model.SelectionSummary
import com.femi.gallery.domain.model.SpecialAlbums
import com.femi.gallery.domain.model.TimelineGranularity
import com.femi.gallery.domain.model.TimelineSection
import com.femi.gallery.domain.model.WriteChunkQueue
import com.femi.gallery.domain.model.WriteLimits
import com.femi.gallery.domain.model.WriteRequest
import com.femi.gallery.domain.search.SearchCriteria
import com.femi.gallery.domain.usecase.CopyMediaUseCase
import com.femi.gallery.domain.usecase.DeleteLockedUseCase
import com.femi.gallery.domain.usecase.GetAllMediaRefsUseCase
import com.femi.gallery.domain.usecase.GetMediaDetailsUseCase
import com.femi.gallery.domain.usecase.GetMediaItemsByIdsUseCase
import com.femi.gallery.domain.usecase.GetPhotoTextUseCase
import com.femi.gallery.domain.usecase.GetSectionMediaRefsUseCase
import com.femi.gallery.domain.usecase.LockMediaUseCase
import com.femi.gallery.domain.usecase.MoveMediaUseCase
import com.femi.gallery.domain.usecase.RequestDeleteUseCase
import com.femi.gallery.domain.usecase.RequestFavoriteUseCase
import com.femi.gallery.domain.usecase.RequestTrashUseCase
import com.femi.gallery.domain.usecase.RequestWriteAccessUseCase
import com.femi.gallery.domain.usecase.UnlockMediaUseCase
import androidx.compose.runtime.Stable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Collections
import javax.inject.Inject

enum class WriteKind {
    Trash, Favorite, Unfavorite, Restore, DeleteForever,
    /** Moved into the Locked folder (originals deleted through the system dialogs). */
    Lock,
    /** Moved out of the Locked folder back into the gallery. */
    Unlock,
    /** Deleted from the Locked folder. */
    DeleteLocked,
    /** Permission to change the files is being requested; the move itself follows. */
    Move,
    Moved,
    Copied,
    Renamed,
    /** Something went wrong before any dialog could be shown. */
    Failed,
}

/** Whether the album picker is choosing where to move or where to copy. */
enum class PickerMode { Move, Copy }

/** The items waiting for the user to pick a destination album. */
class AlbumPickerRequest(val mode: PickerMode, val refs: List<MediaRef>)

/** Final outcome of a stepped write batch, deciding the toast and whether selection should close. */
class WriteOutcome(
    val kind: WriteKind,
    val itemCount: Int,
    val showToast: Boolean,
    val callOnSuccess: Boolean,
)

/** Progress of an in-flight batch write/delete/lock/move/copy operation. */
data class BatchProgress(
    val kind: WriteKind,
    val done: Int = 0,
    val total: Int = 0,
    val cancellable: Boolean = true,
)

/**
 * Drives a multi-chunk write operation one chunk at a time so huge selections (or emptying a
 * massive recycle bin) show the first dialog immediately and recover cleanly from partial
 * cancellations or Binder size errors.
 */
interface WriteStepper {
    val totalCount: Int
    val approvedCount: Int
    suspend fun next(): WriteRequest?
    fun onApproved()
    fun onLaunchFailed(): Boolean
    suspend fun finish(cancelled: Boolean): WriteOutcome
}

private class ChunkedWriteStepper(
    uris: List<String>,
    private val buildRequests: suspend (List<String>) -> List<WriteRequest>,
    private val onFinish: suspend (approvedUris: List<String>, cancelled: Boolean) -> WriteOutcome,
) : WriteStepper {
    private val queue = WriteChunkQueue(
        uris = uris,
        batchSize = WriteLimits.BATCH_SIZE,
        buildChunkRequests = { chunk ->
            buildRequests(chunk).map { req ->
                BuiltWriteRequest(req.uris.ifEmpty { chunk }, req)
            }
        },
    )
    private var finished = false

    override val totalCount: Int = uris.size
    override val approvedCount: Int get() = queue.approvedCount

    override suspend fun next(): WriteRequest? = queue.next()?.request

    override fun onApproved() = queue.markApproved()

    override fun onLaunchFailed(): Boolean = queue.retrySmallerOnLaunchFailure()

    override suspend fun finish(cancelled: Boolean): WriteOutcome {
        if (finished) return WriteOutcome(WriteKind.Failed, 0, showToast = false, callOnSuccess = false)
        finished = true
        return onFinish(queue.approved(), cancelled)
    }
}

/**
 * One user action: the system confirmation dialogs to show in order (possibly none, for work
 * that needs no confirmation) and what to do if the user declines one of them.
 */
class WriteBatch(
    val kind: WriteKind,
    val itemCount: Int,
    val requests: List<WriteRequest>,
    /** Called with the index of the declined dialog, e.g. to undo a half-finished lock. */
    val onDeclined: ((requestIndex: Int) -> Unit)? = null,
    /** Called once every dialog was approved; used for work that must wait for the permission. */
    val onApproved: (() -> Unit)? = null,
    /** Optional lazy stepper for chunked operations. */
    val stepper: WriteStepper? = null,
)

/**
 * Selection state plus the actions that can be applied to it (or to any list of items, which
 * is how the viewer uses it). Screens collect [batches] and launch the system dialogs.
 */
@Stable
class MediaSelectionController(
    private val scope: CoroutineScope,
    private val bucketId: Long?,
    private val getAllRefs: GetAllMediaRefsUseCase,
    private val getSectionRefs: GetSectionMediaRefsUseCase,
    private val requestTrash: RequestTrashUseCase,
    private val requestFavorite: RequestFavoriteUseCase,
    private val requestDelete: RequestDeleteUseCase,
    private val lockMedia: LockMediaUseCase,
    private val unlockMedia: UnlockMediaUseCase,
    private val deleteLockedMedia: DeleteLockedUseCase,
    private val requestWriteAccess: RequestWriteAccessUseCase,
    private val moveMedia: MoveMediaUseCase,
    private val copyMedia: CopyMediaUseCase,
    private val getItemsByIds: GetMediaItemsByIdsUseCase,
    private val getMediaDetails: GetMediaDetailsUseCase,
    private val getPhotoText: GetPhotoTextUseCase,
    /** The active search, so "Select all" only selects matching items. */
    private val currentSearch: () -> SearchCriteria? = { null },
) {
    private val selection = SelectionManager()
    val state = selection.state

    private val channel = Channel<WriteBatch>(Channel.BUFFERED)
    val batches: Flow<WriteBatch> = channel.receiveAsFlow()

    private val _picker = MutableStateFlow<AlbumPickerRequest?>(null)

    /** Set while the user is choosing a destination album for a move or copy. */
    val picker: StateFlow<AlbumPickerRequest?> = _picker.asStateFlow()

    private val _details = MutableStateFlow<SelectionDetails?>(null)
    val details: StateFlow<SelectionDetails?> = _details.asStateFlow()
    private var detailsJob: Job? = null

    private val selectionMutex = Mutex()
    private val inFlightSections = Collections.synchronizedSet(HashSet<Pair<TimelineGranularity, Long>>())
    private val sectionJobs = Collections.synchronizedSet(HashSet<Job>())
    private var selectAllJob: Job? = null

    private val _busy = MutableStateFlow(false)
    /** True while a batch write/delete operation is preparing or awaiting user confirmation. */
    val isBusy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _writeProgress = MutableStateFlow<BatchProgress?>(null)
    /** Progress while preparing or finalizing a batch write/delete/move/copy/lock operation. */
    val writeProgress: StateFlow<BatchProgress?> = _writeProgress.asStateFlow()
    private var activeWriteJob: Job? = null

    private val _shareRequest = MutableStateFlow<List<String>?>(null)
    /** Set when the user requests to share the current selection. */
    val shareRequest: StateFlow<List<String>?> = _shareRequest.asStateFlow()

    fun begin(ref: MediaRef) = selection.begin(ref)

    fun toggle(ref: MediaRef) = selection.toggle(ref)

    /** Adds [refs] to the current selection (enters selection mode if needed). */
    fun addAll(refs: List<MediaRef>) = selection.addAll(refs)

    /** Sets the drag-selected range during drag selection, preserving [baseSelected]. */
    fun setDragRange(
        baseSelected: Map<Long, MediaRef>,
        rangeRefs: List<MediaRef>,
        deselect: Boolean = false
    ) = selection.setDragRange(baseSelected, rangeRefs, deselect)

    /** Removes all items whose ids are in [ids] from the selection. */
    fun removeAll(ids: Set<Long>) = selection.removeAll(ids)

    fun clear() {
        hideDetails()
        _shareRequest.value = null
        selectAllJob?.cancel()
        selectAllJob = null
        sectionJobs.toList().forEach { it.cancel() }
        sectionJobs.clear()
        inFlightSections.clear()
        selection.clear()
    }

    fun shareSelected() {
        val uris = state.value.selected.values.map { it.uri }
        if (uris.isNotEmpty()) _shareRequest.value = uris
    }

    fun dismissShareRequest() {
        _shareRequest.value = null
    }

    fun cancelActiveWrite() {
        activeWriteJob?.cancel()
    }

    fun showSelectedDetails() {
        val ids = state.value.ids.toList()
        if (ids.isEmpty()) return
        detailsJob?.cancel()
        detailsJob = scope.launch {
            val items = getItemsByIds(ids, bucketId)
            if (items.isEmpty()) {
                _details.value = null
                return@launch
            }
            if (items.size == 1) {
                val item = items.first()
                _details.value = SelectionDetails.Single(MediaDetails(item))
                val base = getMediaDetails(item)
                val text = if (bucketId == SpecialAlbums.LOCKED) null else getPhotoText(item.id)
                _details.value = SelectionDetails.Single(base.copy(detectedText = text))
            } else {
                val summary = SelectionSummary.from(items) ?: return@launch
                _details.value = SelectionDetails.Multiple(summary)
            }
        }
    }

    fun hideDetails() {
        detailsJob?.cancel()
        _details.value = null
    }

    fun selectAll() {
        selectAllJob?.cancel()
        selectAllJob = scope.launch {
            selectionMutex.withLock {
                selection.selectAll(getAllRefs(bucketId, currentSearch()))
            }
        }
    }

    fun toggleSection(
        section: TimelineSection,
        granularity: TimelineGranularity,
        loadedFallback: List<MediaRef> = emptyList(),
    ) {
        val key = granularity to section.epochDay
        if (!inFlightSections.add(key)) return
        val job = scope.launch {
            try {
                selectionMutex.withLock {
                    val refs = getSectionRefs(
                        epochDay = section.epochDay,
                        granularity = granularity,
                        bucketId = bucketId,
                        search = currentSearch(),
                    ).ifEmpty { loadedFallback }
                    if (refs.isEmpty()) return@withLock
                    val selectedIds = state.value.ids
                    if (refs.all { it.id in selectedIds }) {
                        selection.removeSection(granularity, section.epochDay, refs.mapTo(HashSet()) { it.id })
                    } else {
                        selection.addSection(granularity, section.epochDay, refs)
                    }
                }
            } finally {
                inFlightSections.remove(key)
            }
        }
        if (job.isActive) {
            sectionJobs.add(job)
            job.invokeOnCompletion { sectionJobs.remove(job) }
        }
    }

    fun trashSelected() = trash(state.value.selected.values)

    fun restoreSelected() = restore(state.value.selected.values)

    fun deleteForeverSelected() = deleteForever(state.value.selected.values)

    fun lockSelected() = lock(state.value.selected.values)

    fun unlockSelected() = unlock(state.value.selected.values)

    fun deleteLockedSelected() = deleteLocked(state.value.selected.values)

    fun toggleFavoriteSelected() = toggleFavorite(state.value.selected.values)

    fun moveSelectedToAlbum() = askForAlbum(PickerMode.Move, state.value.selected.values)

    fun copySelectedToAlbum() = askForAlbum(PickerMode.Copy, state.value.selected.values)

    private fun askForAlbum(mode: PickerMode, refs: Collection<MediaRef>) {
        if (refs.isNotEmpty()) _picker.value = AlbumPickerRequest(mode, refs.toList())
    }

    fun dismissPicker() {
        _picker.value = null
    }

    /** The user picked (or created) an album folder: carry out the pending move or copy. */
    fun choosePath(relativePath: String) {
        val request = _picker.value ?: return
        _picker.value = null
        when (request.mode) {
            PickerMode.Move -> moveTo(request.refs, relativePath)
            PickerMode.Copy -> copyTo(request.refs, relativePath)
        }
    }

    /** Moves items into the folder; Android first asks permission to change files other apps created. */
    fun moveTo(refs: Collection<MediaRef>, relativePath: String) {
        if (refs.isEmpty()) return
        val uris = refs.map { it.uri }
        launchBusyWrite(BatchProgress(WriteKind.Move, 0, uris.size)) {
            sendSteppedWrite(
                kind = WriteKind.Move,
                uris = uris,
                buildRequests = { requestWriteAccess(it) },
                onComplete = { approved, cancelled ->
                    when {
                        approved.isNotEmpty() -> {
                            val moved = moveInChunks(approved, relativePath, WriteKind.Moved)
                            if (moved > 0) WriteOutcome(WriteKind.Moved, moved, showToast = true, callOnSuccess = true)
                            else WriteOutcome(WriteKind.Failed, 0, showToast = true, callOnSuccess = false)
                        }
                        cancelled -> WriteOutcome(WriteKind.Move, 0, showToast = false, callOnSuccess = false)
                        else -> WriteOutcome(WriteKind.Failed, 0, showToast = true, callOnSuccess = false)
                    }
                },
            )
        }
    }

    fun copyTo(refs: Collection<MediaRef>, relativePath: String) {
        if (refs.isEmpty()) return
        val uris = refs.map { it.uri }
        launchBusyWrite(BatchProgress(WriteKind.Copied, 0, uris.size)) {
            var copied = 0
            var done = 0
            for (chunk in uris.chunked(PROGRESS_CHUNK_SIZE)) {
                currentCoroutineContext().ensureActive()
                copied += copyMedia(chunk, relativePath)
                done += chunk.size
                _writeProgress.value = BatchProgress(WriteKind.Copied, done, uris.size)
            }
            reportMove(WriteKind.Copied, copied)
            false
        }
    }

    /**
     * Renames an album by moving everything in it to the renamed folder. The rename only changes
     * the folder name; the album keeps its place (Pictures, DCIM, ...).
     */
    fun renameAlbum(album: Album, newName: String) {
        val name = AlbumPaths.sanitizeName(newName)
        if (name == null || !AlbumPaths.canRename(album.relativePath)) {
            scope.launch { channel.send(WriteBatch(WriteKind.Failed, 0, emptyList())) }
            return
        }
        val newPath = AlbumPaths.renamed(album.relativePath, name)
        if (newPath == album.relativePath) return
        launchBusyWrite(BatchProgress(WriteKind.Renamed)) {
            val uris = getAllRefs(album.bucketId).map { it.uri }
            if (uris.isEmpty()) return@launchBusyWrite false
            sendSteppedWrite(
                kind = WriteKind.Move,
                uris = uris,
                buildRequests = { requestWriteAccess(it) },
                onComplete = { approved, cancelled ->
                    when {
                        !cancelled && approved.isNotEmpty() -> {
                            val moved = moveInChunks(approved, newPath, WriteKind.Renamed)
                            if (moved > 0) WriteOutcome(WriteKind.Renamed, moved, showToast = true, callOnSuccess = true)
                            else WriteOutcome(WriteKind.Failed, 0, showToast = true, callOnSuccess = false)
                        }
                        cancelled -> WriteOutcome(WriteKind.Move, 0, showToast = false, callOnSuccess = false)
                        else -> WriteOutcome(WriteKind.Failed, 0, showToast = true, callOnSuccess = false)
                    }
                },
            )
        }
    }

    private suspend fun moveInChunks(
        uris: List<String>,
        relativePath: String,
        kind: WriteKind,
    ): Int {
        var moved = 0
        var done = 0
        _writeProgress.value = BatchProgress(kind, 0, uris.size, cancellable = false)
        for (chunk in uris.chunked(PROGRESS_CHUNK_SIZE)) {
            moved += moveMedia(chunk, relativePath)
            done += chunk.size
            _writeProgress.value = BatchProgress(kind, done, uris.size, cancellable = false)
        }
        return moved
    }

    private suspend fun reportMove(kind: WriteKind, count: Int) {
        channel.send(WriteBatch(if (count > 0) kind else WriteKind.Failed, count, emptyList()))
    }

    fun trash(refs: Collection<MediaRef>) {
        if (refs.isEmpty()) return
        val uris = refs.map { it.uri }
        launchBusyWrite(BatchProgress(WriteKind.Trash, 0, uris.size)) {
            sendSteppedWrite(WriteKind.Trash, uris, buildRequests = { requestTrash(it, true) })
        }
    }

    /** Takes items out of the trash. */
    fun restore(refs: Collection<MediaRef>) {
        if (refs.isEmpty()) return
        val uris = refs.map { it.uri }
        launchBusyWrite(BatchProgress(WriteKind.Restore, 0, uris.size)) {
            sendSteppedWrite(WriteKind.Restore, uris, buildRequests = { requestTrash(it, false) })
        }
    }

    /** Permanently deletes items; cannot be undone. */
    fun deleteForever(refs: Collection<MediaRef>) {
        if (refs.isEmpty()) return
        val uris = refs.map { it.uri }
        launchBusyWrite(BatchProgress(WriteKind.DeleteForever, 0, uris.size)) {
            sendSteppedWrite(WriteKind.DeleteForever, uris, buildRequests = { requestDelete(it) })
        }
    }

    /** Permanently deletes everything currently in the recycle bin. */
    fun emptyBin() {
        launchBusyWrite(BatchProgress(WriteKind.DeleteForever)) {
            val refs = getAllRefs(SpecialAlbums.TRASH)
            if (refs.isEmpty()) return@launchBusyWrite false
            sendSteppedWrite(WriteKind.DeleteForever, refs.map { it.uri }, buildRequests = { requestDelete(it) })
        }
    }

    /**
     * Moves items into the Locked folder: copies them to private storage first, then asks the
     * system to delete the originals. If the user declines or stops partway, only the copies whose
     * originals were not deleted are removed again.
     */
    fun lock(refs: Collection<MediaRef>) {
        if (refs.isEmpty()) return
        val uris = refs.map { it.uri }
        launchBusyWrite(BatchProgress(WriteKind.Lock, 0, uris.size)) {
            val copies = ArrayList<com.femi.gallery.domain.model.LockedCopy>(uris.size)
            try {
                var done = 0
                for (chunk in uris.chunked(PROGRESS_CHUNK_SIZE)) {
                    currentCoroutineContext().ensureActive()
                    copies.addAll(lockMedia(chunk))
                    done += chunk.size
                    _writeProgress.value = BatchProgress(WriteKind.Lock, done, uris.size)
                }
            } catch (e: CancellationException) {
                if (copies.isNotEmpty()) {
                    withContext(NonCancellable) {
                        deleteLockedMedia(copies.map { it.lockedId })
                    }
                }
                throw e
            }
            if (copies.isEmpty()) {
                channel.send(WriteBatch(WriteKind.Failed, refs.size, emptyList()))
                return@launchBusyWrite false
            }
            sendSteppedWrite(
                kind = WriteKind.Lock,
                uris = copies.map { it.originalUri },
                buildRequests = { requestDelete(it) },
                onComplete = { approved, cancelled ->
                    val orphanedCopies = LockedCopies.orphanedIds(copies, approved)
                    if (orphanedCopies.isNotEmpty()) {
                        _writeProgress.value = BatchProgress(WriteKind.Lock, cancellable = false)
                        deleteLockedMedia(orphanedCopies)
                    }
                    when {
                        approved.isNotEmpty() -> WriteOutcome(WriteKind.Lock, approved.size, showToast = true, callOnSuccess = true)
                        cancelled -> WriteOutcome(WriteKind.Lock, 0, showToast = false, callOnSuccess = false)
                        else -> WriteOutcome(WriteKind.Failed, 0, showToast = true, callOnSuccess = false)
                    }
                },
            )
        }
    }

    /** Moves items from the Locked folder back into the gallery. */
    fun unlock(refs: Collection<MediaRef>) {
        if (refs.isEmpty()) return
        val ids = refs.map { it.id }
        launchBusyWrite(BatchProgress(WriteKind.Unlock, 0, ids.size)) {
            var restored = 0
            var done = 0
            for (chunk in ids.chunked(PROGRESS_CHUNK_SIZE)) {
                currentCoroutineContext().ensureActive()
                restored += unlockMedia(chunk)
                done += chunk.size
                _writeProgress.value = BatchProgress(WriteKind.Unlock, done, ids.size)
            }
            val kind = if (restored > 0) WriteKind.Unlock else WriteKind.Failed
            channel.send(WriteBatch(kind, restored, emptyList()))
            false
        }
    }

    /** Permanently deletes items from the Locked folder. */
    fun deleteLocked(refs: Collection<MediaRef>) {
        if (refs.isEmpty()) return
        val ids = refs.map { it.id }
        launchBusyWrite(BatchProgress(WriteKind.DeleteLocked, 0, ids.size)) {
            var done = 0
            for (chunk in ids.chunked(PROGRESS_CHUNK_SIZE)) {
                currentCoroutineContext().ensureActive()
                deleteLockedMedia(chunk)
                done += chunk.size
                _writeProgress.value = BatchProgress(WriteKind.DeleteLocked, done, ids.size)
            }
            channel.send(WriteBatch(WriteKind.DeleteLocked, ids.size, emptyList()))
            false
        }
    }

    /** Favorites everything unless it's all favorites already, in which case it unfavorites. */
    fun toggleFavorite(refs: Collection<MediaRef>) {
        if (refs.isEmpty()) return
        val makeFavorite = refs.any { !it.isFavorite }
        val kind = if (makeFavorite) WriteKind.Favorite else WriteKind.Unfavorite
        val uris = refs.map { it.uri }
        launchBusyWrite(BatchProgress(kind, 0, uris.size)) {
            sendSteppedWrite(kind, uris, buildRequests = { requestFavorite(it, makeFavorite) })
        }
    }

    /** Requests system write permission for [uris], then runs [onApproved] or [onDeclined]. */
    fun requestWrite(uris: List<String>, onApproved: () -> Unit, onDeclined: (() -> Unit)? = null) {
        if (uris.isEmpty()) {
            onApproved()
            return
        }
        scope.launch {
            try {
                val requests = requestWriteAccess(uris)
                if (requests.isEmpty()) {
                    onDeclined?.invoke()
                    channel.send(WriteBatch(WriteKind.Failed, uris.size, emptyList()))
                } else {
                    channel.send(
                        WriteBatch(
                            kind = WriteKind.Move,
                            itemCount = uris.size,
                            requests = requests,
                            onApproved = onApproved,
                            onDeclined = { onDeclined?.invoke() },
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onDeclined?.invoke()
                channel.send(WriteBatch(WriteKind.Failed, uris.size, emptyList()))
            }
        }
    }

    private fun launchBusyWrite(
        initialProgress: BatchProgress? = null,
        block: suspend () -> Boolean,
    ) {
        if (_busy.value) return
        _busy.value = true
        _writeProgress.value = initialProgress
        activeWriteJob = scope.launch {
            var handedOff = false
            try {
                handedOff = block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                channel.send(WriteBatch(WriteKind.Failed, 0, emptyList()))
            } finally {
                activeWriteJob = null
                if (!handedOff) {
                    _writeProgress.value = null
                    _busy.value = false
                }
            }
        }
    }

    private suspend fun sendSteppedWrite(
        kind: WriteKind,
        uris: List<String>,
        buildRequests: suspend (List<String>) -> List<WriteRequest>,
        onComplete: suspend (approvedUris: List<String>, cancelled: Boolean) -> WriteOutcome = { approved, cancelled ->
            when {
                approved.isNotEmpty() -> WriteOutcome(kind, approved.size, showToast = true, callOnSuccess = true)
                cancelled -> WriteOutcome(kind, 0, showToast = false, callOnSuccess = false)
                else -> WriteOutcome(WriteKind.Failed, 0, showToast = true, callOnSuccess = false)
            }
        },
    ): Boolean {
        _writeProgress.value = BatchProgress(kind, 0, uris.size)
        val stepper = ChunkedWriteStepper(
            uris = uris,
            buildRequests = buildRequests,
            onFinish = { approved, cancelled ->
                try {
                    _writeProgress.value = null
                    onComplete(approved, cancelled)
                } finally {
                    _writeProgress.value = null
                    _busy.value = false
                }
            },
        )
        channel.send(
            WriteBatch(
                kind = kind,
                itemCount = uris.size,
                requests = emptyList(),
                stepper = stepper,
            ),
        )
        return true
    }

    private companion object {
        const val PROGRESS_CHUNK_SIZE = 20
    }
}

/** Builds controllers with all their use cases, so ViewModels only inject this one class. */
class MediaSelectionControllerFactory @Inject constructor(
    private val getAllRefs: GetAllMediaRefsUseCase,
    private val getSectionRefs: GetSectionMediaRefsUseCase,
    private val requestTrash: RequestTrashUseCase,
    private val requestFavorite: RequestFavoriteUseCase,
    private val requestDelete: RequestDeleteUseCase,
    private val lockMedia: LockMediaUseCase,
    private val unlockMedia: UnlockMediaUseCase,
    private val deleteLocked: DeleteLockedUseCase,
    private val requestWriteAccess: RequestWriteAccessUseCase,
    private val moveMedia: MoveMediaUseCase,
    private val copyMedia: CopyMediaUseCase,
    private val getItemsByIds: GetMediaItemsByIdsUseCase,
    private val getMediaDetails: GetMediaDetailsUseCase,
    private val getPhotoText: GetPhotoTextUseCase,
) {
    fun create(
        scope: CoroutineScope,
        bucketId: Long?,
        currentSearch: () -> SearchCriteria? = { null },
    ) = MediaSelectionController(
        scope = scope,
        bucketId = bucketId,
        getAllRefs = getAllRefs,
        getSectionRefs = getSectionRefs,
        requestTrash = requestTrash,
        requestFavorite = requestFavorite,
        requestDelete = requestDelete,
        lockMedia = lockMedia,
        unlockMedia = unlockMedia,
        deleteLockedMedia = deleteLocked,
        requestWriteAccess = requestWriteAccess,
        moveMedia = moveMedia,
        copyMedia = copyMedia,
        getItemsByIds = getItemsByIds,
        getMediaDetails = getMediaDetails,
        getPhotoText = getPhotoText,
        currentSearch = currentSearch,
    )
}
