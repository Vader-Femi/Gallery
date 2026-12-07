package com.femi.gallery.presentation.picker

import com.femi.gallery.domain.repository.SettingsRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.femi.gallery.domain.model.MediaItem
import com.femi.gallery.domain.model.MediaRef
import com.femi.gallery.domain.model.PickerFilter
import com.femi.gallery.domain.model.TimelineGranularity
import com.femi.gallery.domain.model.TimelineSection
import com.femi.gallery.domain.usecase.GetPagedMediaUseCase
import com.femi.gallery.domain.usecase.GetSectionMediaRefsUseCase
import com.femi.gallery.domain.usecase.ObserveTimelineUseCase
import com.femi.gallery.presentation.pictures.TimelineZoomState
import com.femi.gallery.presentation.selection.SelectionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Collections
import javax.inject.Inject

/** The library as seen by an app that asked the user to pick photos or videos. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PickerViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    getPagedMedia: GetPagedMediaUseCase,
    observeTimeline: ObserveTimelineUseCase,
    private val getSectionRefs: GetSectionMediaRefsUseCase,
) : ViewModel() {

    private val filter = MutableStateFlow(PickerFilter.All)

    val media: Flow<PagingData<MediaItem>> = filter
        .flatMapLatest { getPagedMedia(search = it.toCriteria()) }
        .cachedIn(viewModelScope)

    val timeline = TimelineZoomState(
        scope = viewModelScope,
        daySections = filter.flatMapLatest { observeTimeline(search = it.toCriteria()) },
        settingsRepository = settingsRepository,
    )

    /** What the user has ticked when the other app allows several results. */
    val selection = SelectionManager()

    private val sectionMutex = Mutex()
    private val inFlightSections = Collections.synchronizedSet(HashSet<Pair<TimelineGranularity, Long>>())

    fun setFilter(value: PickerFilter) {
        filter.value = value
    }

    fun toggleSection(
        section: TimelineSection,
        granularity: TimelineGranularity,
        loadedFallback: List<MediaRef> = emptyList(),
    ) {
        val key = granularity to section.epochDay
        if (!inFlightSections.add(key)) return
        viewModelScope.launch {
            try {
                sectionMutex.withLock {
                    val refs = getSectionRefs(
                        epochDay = section.epochDay,
                        granularity = granularity,
                        search = filter.value.toCriteria(),
                    ).ifEmpty { loadedFallback }
                    if (refs.isEmpty()) return@withLock
                    val selectedIds = selection.state.value.ids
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
    }
}
