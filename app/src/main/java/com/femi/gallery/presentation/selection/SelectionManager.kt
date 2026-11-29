package com.femi.gallery.presentation.selection

import androidx.compose.runtime.Stable
import com.femi.gallery.domain.model.MediaRef
import com.femi.gallery.domain.model.TimelineGranularity
import com.femi.gallery.domain.model.TimelineSection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate

/** Which photos are selected, and whether the screen is in selection mode at all. */
class SelectionManager {

    @Stable
    data class State(
        val active: Boolean = false,
        val selected: Map<Long, MediaRef> = emptyMap(),
        val completeSections: Map<Pair<TimelineGranularity, Long>, Set<Long>> = emptyMap(),
        val allItemIds: Set<Long>? = null,
    ) {
        val count: Int get() = selected.size
        val ids: Set<Long> get() = selected.keys

        fun isSectionSelected(
            section: TimelineSection,
            granularity: TimelineGranularity,
            loadedIdAt: (Int) -> Long?,
        ): Boolean {
            if (section.count <= 0) return false
            val selectedIds = selected.keys
            if (selectedIds.isEmpty()) return false
            if (allItemIds != null && selectedIds.containsAll(allItemIds)) return true

            val sectionIds = completeSections[granularity to section.epochDay]
            if (sectionIds != null) {
                return selectedIds.containsAll(sectionIds)
            }

            val date = LocalDate.ofEpochDay(section.epochDay)
            val enclosingKeys = when (granularity) {
                TimelineGranularity.Day -> listOf(
                    TimelineGranularity.Month to date.withDayOfMonth(1).toEpochDay(),
                    TimelineGranularity.Year to date.withDayOfYear(1).toEpochDay(),
                )
                TimelineGranularity.Month -> listOf(
                    TimelineGranularity.Year to date.withDayOfYear(1).toEpochDay(),
                )
                TimelineGranularity.Year -> emptyList()
            }
            for (key in enclosingKeys) {
                val parentIds = completeSections[key]
                if (parentIds != null && selectedIds.containsAll(parentIds)) return true
            }

            return (section.startIndex until section.startIndex + section.count).all { idx ->
                val id = loadedIdAt(idx)
                id != null && id in selectedIds
            }
        }
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** Long-press: enters selection mode (if needed) with [ref] selected. */
    fun begin(ref: MediaRef) = _state.update { it.copy(active = true, selected = it.selected + (ref.id to ref)) }

    fun toggle(ref: MediaRef) = _state.update { current ->
        val next = if (ref.id in current.selected) current.selected - ref.id else current.selected + (ref.id to ref)
        current.copy(selected = next)
    }

    fun selectAll(refs: List<MediaRef>) {
        val idSet = refs.mapTo(HashSet(refs.size)) { it.id }
        _state.update {
            it.copy(
                active = true,
                selected = refs.associateBy { ref -> ref.id },
                completeSections = emptyMap(),
                allItemIds = idSet,
            )
        }
    }

    /** Adds [refs] to the current selection without removing what is already selected. */
    fun addAll(refs: List<MediaRef>) {
        _state.update { it.copy(active = true, selected = it.selected + refs.associateBy { ref -> ref.id }) }
    }

    /** Adds every item in a timeline section and remembers its full id set for header checkmarks. */
    fun addSection(granularity: TimelineGranularity, epochDay: Long, refs: List<MediaRef>) {
        if (refs.isEmpty()) return
        val sectionIds = refs.mapTo(HashSet(refs.size)) { it.id }
        _state.update {
            it.copy(
                active = true,
                selected = it.selected + refs.associateBy { ref -> ref.id },
                completeSections = it.completeSections + ((granularity to epochDay) to sectionIds),
            )
        }
    }

    /** Sets the selection state to [baseSelected] modified by [rangeRefs]. */
    fun setDragRange(
        baseSelected: Map<Long, MediaRef>,
        rangeRefs: List<MediaRef>,
        deselect: Boolean = false,
    ) {
        val newMap = if (deselect) {
            val removeIds = rangeRefs.map { it.id }.toSet()
            baseSelected.filterKeys { it !in removeIds }
        } else {
            baseSelected + rangeRefs.associateBy { it.id }
        }
        _state.update { it.copy(active = true, selected = newMap) }
    }

    /** Removes every id in [ids] from the current selection. Stays in selection mode. */
    fun removeAll(ids: Set<Long>) {
        _state.update { it.copy(selected = it.selected - ids) }
    }

    /** Removes every item in a timeline section from the current selection. Stays in selection mode. */
    fun removeSection(granularity: TimelineGranularity, epochDay: Long, ids: Set<Long>) {
        _state.update {
            it.copy(
                selected = it.selected - ids,
                completeSections = it.completeSections - (granularity to epochDay),
            )
        }
    }

    fun clear() {
        _state.value = State()
    }
}