package com.femi.gallery.domain.usecase

import com.femi.gallery.domain.model.MediaRef
import com.femi.gallery.domain.model.TimelineGranularity
import com.femi.gallery.domain.repository.MediaRepository
import com.femi.gallery.domain.search.SearchCriteria
import javax.inject.Inject

/** Every photo and video in a single timeline section (day, month, or year). */
class GetSectionMediaRefsUseCase @Inject constructor(
    private val repository: MediaRepository,
) {
    suspend operator fun invoke(
        epochDay: Long,
        granularity: TimelineGranularity,
        bucketId: Long? = null,
        search: SearchCriteria? = null,
    ): List<MediaRef> = repository.getSectionRefs(epochDay, granularity, bucketId, search)
}
