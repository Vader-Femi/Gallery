package com.femi.gallery.domain.model

sealed interface SelectionDetails {
    data class Single(val details: MediaDetails) : SelectionDetails
    data class Multiple(val summary: SelectionSummary) : SelectionDetails
}

data class SelectionSummary(
    val totalCount: Int,
    val photoCount: Int,
    val videoCount: Int,
    val totalSizeBytes: Long,
    val earliestDateMillis: Long,
    val latestDateMillis: Long,
    val totalVideoDurationMillis: Long,
    val folders: List<String>,
) {
    companion object {
        fun from(items: List<MediaItem>): SelectionSummary? {
            if (items.isEmpty()) return null
            var photoCount = 0
            var videoCount = 0
            var totalSizeBytes = 0L
            var earliestDateMillis = Long.MAX_VALUE
            var latestDateMillis = Long.MIN_VALUE
            var totalVideoDurationMillis = 0L
            val folderCounts = LinkedHashMap<String, Int>()

            for (item in items) {
                if (item.isVideo) {
                    videoCount++
                    if (item.durationMillis > 0L) {
                        totalVideoDurationMillis += item.durationMillis
                    }
                } else {
                    photoCount++
                }
                if (item.sizeBytes > 0L) {
                    totalSizeBytes += item.sizeBytes
                }
                if (item.dateTakenMillis < earliestDateMillis) {
                    earliestDateMillis = item.dateTakenMillis
                }
                if (item.dateTakenMillis > latestDateMillis) {
                    latestDateMillis = item.dateTakenMillis
                }
                val folder = item.relativePath.trimEnd('/')
                if (folder.isNotEmpty()) {
                    folderCounts[folder] = (folderCounts[folder] ?: 0) + 1
                }
            }

            val folders = folderCounts.entries
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .map { it.key }

            return SelectionSummary(
                totalCount = items.size,
                photoCount = photoCount,
                videoCount = videoCount,
                totalSizeBytes = totalSizeBytes,
                earliestDateMillis = earliestDateMillis,
                latestDateMillis = latestDateMillis,
                totalVideoDurationMillis = totalVideoDurationMillis,
                folders = folders,
            )
        }
    }
}
