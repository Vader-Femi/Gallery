package com.femi.gallery.presentation.editor

import android.graphics.Bitmap
import android.content.ContentUris
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.femi.gallery.R
import com.femi.gallery.domain.edit.CropCorner
import com.femi.gallery.domain.edit.PhotoRegions
import com.femi.gallery.domain.edit.RegionMath
import com.femi.gallery.domain.edit.CropEdge
import com.femi.gallery.domain.edit.CropMath
import com.femi.gallery.domain.edit.CropRect
import com.femi.gallery.domain.edit.EditFilter
import com.femi.gallery.domain.edit.EditHistory
import com.femi.gallery.domain.edit.EditState
import com.femi.gallery.domain.edit.MarkupItem
import com.femi.gallery.domain.edit.MarkupMath
import com.femi.gallery.domain.edit.MarkupPalette
import com.femi.gallery.domain.edit.MarkupPoint
import com.femi.gallery.domain.edit.MarkupSticker
import com.femi.gallery.domain.edit.MarkupStroke
import com.femi.gallery.domain.edit.MarkupText
import com.femi.gallery.domain.usecase.ApplyEditEffectsUseCase
import com.femi.gallery.domain.usecase.ApplyEditGeometryUseCase
import com.femi.gallery.domain.usecase.CanRevertOriginalUseCase
import com.femi.gallery.domain.usecase.IsRawPhotoUseCase
import com.femi.gallery.domain.usecase.OpenPhotoRegionsUseCase
import com.femi.gallery.domain.usecase.LoadEditPreviewUseCase
import com.femi.gallery.domain.usecase.ReplaceOriginalUseCase
import com.femi.gallery.domain.usecase.RequestWriteOriginalUseCase
import com.femi.gallery.domain.usecase.RevertOriginalUseCase
import com.femi.gallery.domain.usecase.SaveEditedCopyUseCase
import com.femi.gallery.presentation.common.GridThumbnails
import com.femi.gallery.presentation.selection.WriteBatch
import com.femi.gallery.presentation.selection.WriteKind
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class EditorTool { Crop, Adjust, Filters, Markup }

/** What a touch on the photo does while the markup tool is open. */
enum class MarkupMode { Draw, Text, Sticker }

/** Shapes the crop box can be locked to. */
enum class CropAspect(@StringRes val label: Int, private val fixedRatio: Float?) {
    Free(R.string.crop_free, null),
    Original(R.string.crop_original, null),
    Square(R.string.crop_square, 1f),
    Ratio4x3(R.string.crop_4_3, 4f / 3f),
    Ratio3x4(R.string.crop_3_4, 3f / 4f),
    Ratio16x9(R.string.crop_16_9, 16f / 9f),
    Ratio9x16(R.string.crop_9_16, 9f / 16f);

    /** Width / height the crop must have, or null when it can be any shape. */
    fun ratio(imageWidth: Int, imageHeight: Int): Float? = when (this) {
        Free -> null
        Original -> imageWidth.toFloat() / imageHeight
        else -> fixedRatio
    }
}

/** A part of the photo read at full size, and where it goes on the picture (fractions of the picture on screen). */
class SharpPatch(val bitmap: Bitmap, val shown: CropRect)

data class EditorUiState(
    /** The photo with rotation and flips applied; the crop tool shows this one. */
    val oriented: Bitmap? = null,
    /** [oriented] with the crop applied; the other tools show this one. */
    val cropped: Bitmap? = null,
    /** [cropped] with sharpen and vignette applied; null when neither is used. */
    val effects: Bitmap? = null,
    /** The photo as it was opened, shown while the person presses and holds on it. */
    val original: Bitmap? = null,
    val showOriginal: Boolean = false,
    val edit: EditState = EditState(),
    /** The open tool, or null when none is open (then the photo has all the room). */
    val tool: EditorTool? = null,
    val aspect: CropAspect = CropAspect.Free,
    val loading: Boolean = true,
    val loadFailed: Boolean = false,
    val saving: Boolean = false,
    val markupMode: MarkupMode = MarkupMode.Draw,
    val penColor: Int = MarkupPalette.Red,
    val penWidth: Float = MarkupMath.DEFAULT_PEN_WIDTH,
    val highlighter: Boolean = false,
    /** The text or sticker that moves, turns and scales with the fingers; null when none is chosen. */
    val selectedMarkupId: Long? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    /** The photo was replaced by an edit before, and the original it replaced is still kept. */
    val canRevert: Boolean = false,
    /** A camera raw file (DNG and the like): saved as a copy only, never written over. */
    val isRaw: Boolean = false,
    /** Cropping, turning or straightening would remove the markup: the person is asked first. */
    val confirmClearMarkup: Boolean = false,
)

sealed interface EditorEvent {
    data object Saved : EditorEvent
    data object SaveFailed : EditorEvent
    data object Reverted : EditorEvent
    data object RevertFailed : EditorEvent
}

@HiltViewModel
class EditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val loadPreview: LoadEditPreviewUseCase,
    private val openPhotoRegions: OpenPhotoRegionsUseCase,
    private val isRawPhoto: IsRawPhotoUseCase,
    private val applyGeometry: ApplyEditGeometryUseCase,
    private val applyEffects: ApplyEditEffectsUseCase,
    private val saveCopy: SaveEditedCopyUseCase,
    private val replaceOriginal: ReplaceOriginalUseCase,
    private val requestWrite: RequestWriteOriginalUseCase,
    private val canRevertOriginal: CanRevertOriginalUseCase,
    private val revertOriginalUseCase: RevertOriginalUseCase,
) : ViewModel() {

    private val uri: String = checkNotNull(savedStateHandle.get<String>(URI_ARG))

    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    private val _events = Channel<EditorEvent>(Channel.BUFFERED)
    val events: Flow<EditorEvent> = _events.receiveAsFlow()

    private val _batches = Channel<WriteBatch>(Channel.BUFFERED)
    val batches: Flow<WriteBatch> = _batches.receiveAsFlow()

    private var source: Bitmap? = null

    /** The photo opened for reading sharp parts of it at full size; null until it is open, or when it cannot be. */
    private var regions: PhotoRegions? = null
    private var geometryJob: Job? = null
    private var effectsJob: Job? = null

    /** Undo and Redo for everything in [EditState]: colours, crop, turns, filter and markup. */
    private val history = EditHistory()

    /** The state from before a change that is still going on (a drag), so that the whole drag is one step. */
    private var groupBase: EditState? = null

    /** What to do once the person has agreed that the markup is removed. */
    private var afterClearingMarkup: (() -> Unit)? = null

    init {
        loadPhoto()
        viewModelScope.launch { regions = runCatching { openPhotoRegions(uri) }.getOrNull() }
        viewModelScope.launch {
            val raw = runCatching { isRawPhoto(uri) }.getOrDefault(false)
            _state.update { it.copy(isRaw = raw) }
        }
        viewModelScope.launch {
            val can = runCatching { canRevertOriginal(uri) }.getOrDefault(false)
            _state.update { it.copy(canRevert = can) }
        }
    }

    private fun loadPhoto() {
        viewModelScope.launch {
            val bitmap = loadPreview(uri, PREVIEW_SIZE)
            if (bitmap == null) {
                _state.update { it.copy(loading = false, loadFailed = true) }
            } else {
                source = bitmap
                _state.update { it.copy(original = bitmap, oriented = bitmap, cropped = bitmap, loading = false) }
            }
        }
    }

    /** Opens [tool]'s strip, or closes the open strip when [tool] is null. */
    fun selectTool(tool: EditorTool?) {
        if (tool == EditorTool.Crop && _state.value.tool != EditorTool.Crop) {
            guardMarkup { selectToolNow(tool) }
        } else {
            selectToolNow(tool)
        }
    }

    private fun selectToolNow(tool: EditorTool?) {
        val leavingCrop = _state.value.tool == EditorTool.Crop && tool != EditorTool.Crop
        _state.update { it.copy(tool = tool, selectedMarkupId = null) }
        if (leavingCrop) refreshGeometry()
    }

    // ---- undo and redo --------------------------------------------------------------------

    /** A change that goes on over many calls (a slider, a drag) starts here; [commitChange] ends it as one step. */
    private fun beginChange() {
        if (groupBase == null) groupBase = _state.value.edit
    }

    /** Ends the change that [beginChange] started: one step for Undo, unless nothing came of it. */
    fun commitChange() {
        val base = groupBase ?: return
        groupBase = null
        if (base != _state.value.edit) history.record(base)
        syncHistoryFlags()
    }

    /** A change that is over in one call. */
    private inline fun discreteChange(change: () -> Unit) {
        beginChange()
        change()
        commitChange()
    }

    private fun syncHistoryFlags() = _state.update { it.copy(canUndo = history.canUndo, canRedo = history.canRedo) }

    fun undo() {
        commitChange()
        val current = _state.value.edit
        val previous = history.undo(current) ?: return
        showHistoryState(current, previous)
    }

    fun redo() {
        commitChange()
        val current = _state.value.edit
        val next = history.redo(current) ?: return
        showHistoryState(current, next)
    }

    private fun showHistoryState(old: EditState, new: EditState) {
        _state.update { state ->
            state.copy(
                edit = new,
                selectedMarkupId = state.selectedMarkupId?.takeIf { id -> new.markup.any { it.id == id } },
                canUndo = history.canUndo,
                canRedo = history.canRedo,
            )
        }
        val geometryChanged = old.rotationTurns != new.rotationTurns ||
            old.straightenAngle != new.straightenAngle ||
            old.flipHorizontal != new.flipHorizontal ||
            old.flipVertical != new.flipVertical ||
            old.crop != new.crop
        if (geometryChanged) {
            refreshGeometry()
        } else if (old.sharpen != new.sharpen || old.vignette != new.vignette) {
            refreshEffects()
        }
    }

    /** Press and hold on the photo shows it as it was opened; letting go brings the edits back. */
    fun setShowOriginal(show: Boolean) = _state.update { it.copy(showOriginal = show && !it.saving) }

    // ---- geometry -------------------------------------------------------------------------

    fun rotate(clockwise: Boolean) = changeGeometry(continuous = false) {
        it.copy(rotationTurns = (it.rotationTurns + if (clockwise) 1 else 3) % 4)
    }

    fun flipHorizontal() = changeGeometry(continuous = false) { it.copy(flipHorizontal = !it.flipHorizontal) }

    /** Turning the picture trims its corners, so the crop box starts over (as it does for rotate and flip). */
    fun setStraighten(angle: Float) = changeGeometry(continuous = true) { it.copy(straightenAngle = angle) }

    private fun changeGeometry(continuous: Boolean, change: (EditState) -> EditState) = guardMarkup {
        beginChange()
        changeGeometryNow(change)
        if (!continuous) commitChange()
    }

    private fun changeGeometryNow(change: (EditState) -> EditState) {
        _state.update { it.copy(edit = change(it.edit).copy(crop = CropRect.Full), aspect = CropAspect.Free) }
        refreshGeometry()
    }

    private fun refreshGeometry() {
        val photo = source ?: return
        geometryJob?.cancel()
        geometryJob = viewModelScope.launch {
            val edit = _state.value.edit
            val oriented = applyGeometry(photo, edit, includeCrop = false)
            val cropped = applyGeometry(photo, edit, includeCrop = true)
            _state.update { it.copy(oriented = oriented, cropped = cropped, effects = null) }
            refreshEffects()
        }
    }

    // ---- crop -----------------------------------------------------------------------------

    fun selectAspect(aspect: CropAspect) {
        val oriented = _state.value.oriented ?: return
        val ratio = aspect.ratio(oriented.width, oriented.height)
        discreteChange {
            _state.update {
                val crop = if (ratio == null) it.edit.crop else CropMath.fitAspect(oriented.width, oriented.height, ratio)
                it.copy(aspect = aspect, edit = it.edit.copy(crop = crop))
            }
        }
    }

    /** [bounds]: the part of the photo that is on screen, so that a handle is never dragged out of reach. */
    fun dragCropCorner(corner: CropCorner, dx: Float, dy: Float, bounds: CropRect) {
        val oriented = _state.value.oriented ?: return
        beginChange()
        _state.update {
            val ratio = it.aspect.ratio(oriented.width, oriented.height)
            val crop = CropMath.dragCorner(it.edit.crop, corner, dx, dy, oriented.width, oriented.height, ratio, bounds)
            it.copy(edit = it.edit.copy(crop = crop))
        }
    }

    fun dragCropEdge(edge: CropEdge, dx: Float, dy: Float, bounds: CropRect) {
        val oriented = _state.value.oriented ?: return
        beginChange()
        _state.update {
            val ratio = it.aspect.ratio(oriented.width, oriented.height)
            val crop = CropMath.dragEdge(it.edit.crop, edge, dx, dy, oriented.width, oriented.height, ratio, bounds)
            it.copy(edit = it.edit.copy(crop = crop))
        }
    }

    /**
     * The photo was pinched or moved under the crop box: the crop is whatever the box shows now. One step for Undo
     * ([commitChange] at the end of the gesture), like a drag of a handle.
     */
    fun setCropByPhoto(crop: CropRect) {
        beginChange()
        _state.update { it.copy(edit = it.edit.copy(crop = crop)) }
    }

    // ---- adjustments and filters ----------------------------------------------------------

    fun setBrightness(value: Float) = changeContinuously { it.copy(brightness = value) }

    fun setContrast(value: Float) = changeContinuously { it.copy(contrast = value) }

    fun setSaturation(value: Float) = changeContinuously { it.copy(saturation = value) }

    fun setWarmth(value: Float) = changeContinuously { it.copy(warmth = value) }

    fun setSharpen(value: Float) {
        changeContinuously { it.copy(sharpen = value) }
        refreshEffects()
    }

    fun setVignette(value: Float) {
        changeContinuously { it.copy(vignette = value) }
        refreshEffects()
    }

    fun setFilter(filter: EditFilter) = discreteChange { updateEdit { it.copy(filter = filter) } }

    /** Renders sharpen and vignette onto the cropped preview; a newer slider position replaces an older one. */
    private fun refreshEffects() {
        val base = _state.value.cropped ?: return
        val edit = _state.value.edit
        effectsJob?.cancel()
        if (edit.sharpen <= 0f && edit.vignette <= 0f) {
            _state.update { it.copy(effects = null) }
            return
        }
        effectsJob = viewModelScope.launch {
            val rendered = applyEffects(base, edit)
            _state.update { if (it.cropped === base) it.copy(effects = rendered) else it }
        }
    }

    private fun updateEdit(change: (EditState) -> EditState) {
        _state.update { it.copy(edit = change(it.edit)) }
    }

    /** A slider moves: every call changes the edit, and [commitChange] (when the finger lifts) makes it one step. */
    private fun changeContinuously(change: (EditState) -> EditState) {
        beginChange()
        updateEdit(change)
    }

    fun reset() {
        discreteChange {
            _state.update { it.copy(edit = EditState(), aspect = CropAspect.Free, selectedMarkupId = null) }
        }
        refreshGeometry()
    }

    // ---- markup: drawings, text and stickers ----------------------------------------------

    /**
     * Markup is placed on the finished photo, so cropping, turning or straightening afterwards would put it in the
     * wrong place: the person is asked, and [action] runs once they agree and the markup is gone.
     */
    private fun guardMarkup(action: () -> Unit) {
        if (_state.value.edit.markup.isEmpty()) {
            action()
        } else {
            afterClearingMarkup = action
            _state.update { it.copy(confirmClearMarkup = true) }
        }
    }

    fun confirmClearingMarkup() {
        val action = afterClearingMarkup
        afterClearingMarkup = null
        // Clearing the markup and the change it made room for are one step: Undo brings both back.
        beginChange()
        _state.update { it.copy(edit = it.edit.copy(markup = emptyList()), confirmClearMarkup = false, selectedMarkupId = null) }
        if (action != null) action() else commitChange()
    }

    fun cancelClearingMarkup() {
        afterClearingMarkup = null
        _state.update { it.copy(confirmClearMarkup = false) }
    }

    fun setMarkupMode(mode: MarkupMode) = _state.update { it.copy(markupMode = mode, selectedMarkupId = null) }

    fun setPenColor(color: Int) {
        val selected = _state.value.selectedMarkupId
        val target = _state.value.edit.markup.firstOrNull { it.id == selected }
        if (target is MarkupText) {
            discreteChange { replaceMarkup(target.copy(colorArgb = color)) }
        }
        _state.update { it.copy(penColor = color) }
    }

    fun setPenWidth(fraction: Float) = _state.update { it.copy(penWidth = fraction) }

    fun setHighlighter(on: Boolean) = _state.update { it.copy(highlighter = on) }

    /** A finger-drawn line of [points] (fractions of the photo) is finished. */
    fun commitStroke(points: List<MarkupPoint>, photoWidth: Float, photoHeight: Float) {
        if (points.isEmpty()) return
        val current = _state.value
        val simplified = MarkupMath.simplify(points, STROKE_MIN_DISTANCE, photoWidth, photoHeight)
        val stroke = MarkupStroke(
            id = MarkupMath.nextId(current.edit.markup),
            points = simplified,
            colorArgb = current.penColor,
            widthFraction = current.penWidth,
            highlighter = current.highlighter,
        )
        discreteChange { setMarkup(current.edit.markup + stroke) }
    }

    fun addText(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val current = _state.value
        val item = MarkupText(
            id = MarkupMath.nextId(current.edit.markup),
            text = trimmed,
            center = MarkupPoint(0.5f, 0.5f),
            sizeFraction = MarkupMath.DEFAULT_TEXT_SIZE,
            colorArgb = current.penColor,
        )
        discreteChange { setMarkup(current.edit.markup + item) }
        _state.update { it.copy(selectedMarkupId = item.id) }
    }

    /** Changes the words of the text [id]; an empty text removes it. */
    fun editText(id: Long, text: String) {
        val item = _state.value.edit.markup.firstOrNull { it.id == id } as? MarkupText ?: return
        val trimmed = text.trim()
        discreteChange {
            if (trimmed.isEmpty()) deleteMarkup(id) else replaceMarkup(item.copy(text = trimmed))
        }
    }

    fun addSticker(emoji: String) {
        val current = _state.value
        val item = MarkupSticker(
            id = MarkupMath.nextId(current.edit.markup),
            emoji = emoji,
            center = MarkupPoint(0.5f, 0.5f),
            sizeFraction = MarkupMath.DEFAULT_STICKER_SIZE,
        )
        discreteChange { setMarkup(current.edit.markup + item) }
        _state.update { it.copy(selectedMarkupId = item.id) }
    }

    fun selectMarkup(id: Long?) = _state.update { it.copy(selectedMarkupId = id) }

    /** A finger starts moving the selected item: what follows, until [commitChange], is one step for Undo. */
    fun beginMarkupGesture() = beginChange()

    /** Moves, scales and turns the item [id] (fractions of the photo, a factor, degrees). */
    fun transformItem(id: Long, dx: Float, dy: Float, zoom: Float, rotationDegrees: Float) {
        val item = _state.value.edit.markup.firstOrNull { it.id == id } ?: return
        replaceMarkup(MarkupMath.transform(item, dx, dy, zoom, rotationDegrees))
    }

    /** Sets the size of the selected text or sticker from the slider. */
    fun setSelectedSize(fraction: Float) {
        val current = _state.value
        val size = fraction.coerceIn(MarkupMath.MIN_SIZE, MarkupMath.MAX_SIZE)
        when (val item = current.edit.markup.firstOrNull { it.id == current.selectedMarkupId }) {
            is MarkupText -> { beginChange(); replaceMarkup(item.copy(sizeFraction = size)) }
            is MarkupSticker -> { beginChange(); replaceMarkup(item.copy(sizeFraction = size)) }
            else -> Unit
        }
    }

    fun deleteSelected() {
        _state.value.selectedMarkupId?.let { id -> discreteChange { deleteMarkup(id) } }
    }

    private fun deleteMarkup(id: Long) {
        setMarkup(_state.value.edit.markup.filterNot { it.id == id })
        _state.update { if (it.selectedMarkupId == id) it.copy(selectedMarkupId = null) else it }
    }

    private fun setMarkup(items: List<MarkupItem>) = _state.update { it.copy(edit = it.edit.copy(markup = items)) }

    private fun replaceMarkup(item: MarkupItem) =
        setMarkup(_state.value.edit.markup.map { if (it.id == item.id) item else it })

    // ---- saving ---------------------------------------------------------------------------

    fun saveAsCopy() {
        val current = _state.value
        if (current.saving || current.edit.isUnchanged) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val saved = saveCopy(uri, current.edit)
            _state.update { it.copy(saving = false) }
            _events.send(if (saved) EditorEvent.Saved else EditorEvent.SaveFailed)
        }
    }

    fun saveReplacingOriginal() {
        val current = _state.value
        if (current.saving || current.edit.isUnchanged) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                val requests = requestWrite(uri)
                if (requests.isEmpty()) {
                    performReplace()
                } else {
                    _batches.send(
                        WriteBatch(
                            kind = WriteKind.Move, // Using Move just as a generic "requires permission" kind, or we could use a custom one if Edit existed, but Move shows no toast for success message.
                            itemCount = 1,
                            requests = requests,
                            onDeclined = { _state.update { it.copy(saving = false) } },
                            onApproved = { performReplace() }
                        )
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(saving = false) }
                _events.send(EditorEvent.SaveFailed)
            }
        }
    }

    private fun performReplace() {
        val current = _state.value
        viewModelScope.launch {
            val saved = replaceOriginal(uri, current.edit)
            _state.update { it.copy(saving = false) }
            _events.send(if (saved) EditorEvent.Saved else EditorEvent.SaveFailed)
        }
    }

    // ---- sharp patches when zoomed in ----------------------------------------------------------

    /**
     * A sharp patch of the photo for [wanted] (the part on screen, as fractions of the picture), read from the full-size
     * file, or null when that is not possible or would gain nothing (see [RegionMath]). [targetLongest] is the longest
     * side of the screen's area in pixels. Meant for a picture with no crop box open and with edits a patch can match
     * ([RegionMath.isEligible]); the caller asks again when the edits change.
     */
    suspend fun sharpPatch(wanted: CropRect, targetLongest: Int): SharpPatch? {
        val opened = regions ?: return null
        val state = _state.value
        val shown = state.oriented ?: return null
        if (!RegionMath.isEligible(state.edit)) return null
        val plan = RegionMath.plan(
            wanted = wanted,
            crop = state.edit.crop,
            edit = state.edit,
            exifOrientation = opened.exifOrientation,
            rawWidth = opened.width,
            rawHeight = opened.height,
            targetLongest = targetLongest,
            previewLongest = maxOf(shown.width, shown.height),
        ) ?: return null
        val bitmap = opened.read(plan) ?: return null
        return SharpPatch(bitmap, plan.shown)
    }

    override fun onCleared() {
        regions?.close()
        regions = null
        super.onCleared()
    }

    // ---- revert to the original ----------------------------------------------------------------

    /**
     * Puts back the photo that an earlier edit replaced (the same as the viewer's Revert to original), asking for
     * permission to change the file first. The edits not yet saved are dropped, and the editor starts again on the
     * restored photo.
     */
    fun revertToOriginal() {
        val current = _state.value
        if (current.saving || !current.canRevert) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                val requests = requestWrite(uri)
                if (requests.isEmpty()) {
                    performRevert()
                } else {
                    _batches.send(
                        WriteBatch(
                            kind = WriteKind.Move, // only "this needs permission"; it shows no toast of its own
                            itemCount = 1,
                            requests = requests,
                            onDeclined = { _state.update { it.copy(saving = false) } },
                            onApproved = { performRevert() },
                        ),
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(saving = false) }
                _events.send(EditorEvent.RevertFailed)
            }
        }
    }

    private fun performRevert() {
        viewModelScope.launch {
            val restored = runCatching { revertOriginalUseCase(uri) }.getOrDefault(false)
            if (!restored) {
                _state.update { it.copy(saving = false) }
                _events.send(EditorEvent.RevertFailed)
                return@launch
            }
            // The grid's thumbnail of this photo is out of date now.
            runCatching { ContentUris.parseId(Uri.parse(uri)) }.getOrNull()?.let { GridThumbnails.forget(it) }
            geometryJob?.cancel()
            effectsJob?.cancel()
            history.clear()
            groupBase = null
            source = null
            _state.value = EditorUiState()
            loadPhoto()
            _events.send(EditorEvent.Reverted)
        }
    }

    companion object {
        const val URI_ARG = "uri"

        /** Longest side of the on-screen preview; the saved photo is rendered from the original. */
        private const val PREVIEW_SIZE = 2048

        /** Points of a drawn line closer together than this (a fraction of the shorter side) are dropped. */
        private const val STROKE_MIN_DISTANCE = 0.004f
    }
}
