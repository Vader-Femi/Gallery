package com.femi.gallery.presentation.selection

import androidx.paging.compose.LazyPagingItems
import com.femi.gallery.domain.model.MediaItem
import com.femi.gallery.domain.model.MediaRef
import com.femi.gallery.domain.model.TimelineGranularity
import com.femi.gallery.domain.model.TimelineSection
import com.femi.gallery.domain.model.toRef
import kotlin.math.max
import kotlin.math.min

/**
 * Toggles selection of all items in [section] across the whole library (including pages not
 * yet loaded into [items]), falling back to the loaded items in [items] if needed.
 */
fun toggleSectionSelection(
    section: TimelineSection,
    granularity: TimelineGranularity,
    items: LazyPagingItems<MediaItem>,
    controller: MediaSelectionController,
) {
    controller.toggleSection(section, granularity, loadedSectionRefs(section, items))
}

/**
 * Overload for callers such as the photo picker that delegate section toggling directly.
 */
fun toggleSectionSelection(
    section: TimelineSection,
    granularity: TimelineGranularity,
    items: LazyPagingItems<MediaItem>,
    onToggle: (TimelineSection, TimelineGranularity, List<MediaRef>) -> Unit,
) {
    onToggle(section, granularity, loadedSectionRefs(section, items))
}

/** Returns whether every item in [section] is currently selected, including unloaded pages. */
fun SelectionManager.State.isSectionSelected(
    section: TimelineSection,
    granularity: TimelineGranularity,
    items: LazyPagingItems<MediaItem>,
): Boolean = isSectionSelected(section, granularity) { idx ->
    if (idx in 0 until items.itemCount) items.peek(idx)?.id else null
}

private fun loadedSectionRefs(
    section: TimelineSection,
    items: LazyPagingItems<MediaItem>,
): List<MediaRef> =
    (section.startIndex until section.startIndex + section.count).mapNotNull { i ->
        if (i in 0 until items.itemCount) items.peek(i)?.toRef() else null
    }

/**
 * Modifies the media selection in the index range between [startIndex] and [endIndex] inclusive,
 * preserving [baseSelected] while dynamically adding or removing range items.
 */
fun selectMediaRange(
    startIndex: Int,
    endIndex: Int,
    items: LazyPagingItems<MediaItem>,
    controller: MediaSelectionController,
    baseSelected: Map<Long, MediaRef> = emptyMap(),
    deselect: Boolean = false,
) {
    val refs = getMediaRangeRefs(startIndex, endIndex, items)
    controller.setDragRange(baseSelected, refs, deselect)
}

/**
 * Overload of [selectMediaRange] for [SelectionManager].
 */
fun selectMediaRange(
    startIndex: Int,
    endIndex: Int,
    items: LazyPagingItems<MediaItem>,
    manager: SelectionManager,
    baseSelected: Map<Long, MediaRef> = emptyMap(),
    deselect: Boolean = false,
) {
    val refs = getMediaRangeRefs(startIndex, endIndex, items)
    manager.setDragRange(baseSelected, refs, deselect)
}

fun getMediaRangeRefs(
    startIndex: Int,
    endIndex: Int,
    items: LazyPagingItems<MediaItem>,
): List<MediaRef> {
    val low = max(0, min(startIndex, endIndex))
    val high = min(items.itemCount - 1, max(startIndex, endIndex))
    if (low > high) return emptyList()
    return (low..high).mapNotNull { i -> items.peek(i)?.toRef() }
}