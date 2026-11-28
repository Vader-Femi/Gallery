package com.femi.gallery.domain.usecase

import com.femi.gallery.domain.model.MediaItem
import com.femi.gallery.domain.repository.MediaRepository
import javax.inject.Inject

class GetMediaItemsByIdsUseCase @Inject constructor(
    private val repository: MediaRepository,
) {
    suspend operator fun invoke(ids: List<Long>, bucketId: Long? = null): List<MediaItem> =
        repository.getItemsByIds(ids, bucketId)
}
