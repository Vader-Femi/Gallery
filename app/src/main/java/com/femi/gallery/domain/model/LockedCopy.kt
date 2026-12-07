package com.femi.gallery.domain.model

/** A photo or video that was copied into the Locked folder; [originalUri] is still in the gallery. */
data class LockedCopy(
    val lockedId: Long,
    val originalUri: String,
)

object LockedCopies {
    /**
     * Returns the ids of [copies] whose original URIs are NOT in [approvedUris] (matched
     * one-for-one), so only unapproved copies are removed when a lock batch stops partway.
     */
    fun orphanedIds(copies: List<LockedCopy>, approvedUris: List<String>): List<Long> {
        if (copies.isEmpty()) return emptyList()
        if (approvedUris.isEmpty()) return copies.map { it.lockedId }
        val remaining = approvedUris.groupingBy { it }.eachCount().toMutableMap()
        return buildList {
            for (copy in copies) {
                val count = remaining[copy.originalUri] ?: 0
                if (count > 0) {
                    remaining[copy.originalUri] = count - 1
                } else {
                    add(copy.lockedId)
                }
            }
        }
    }
}
