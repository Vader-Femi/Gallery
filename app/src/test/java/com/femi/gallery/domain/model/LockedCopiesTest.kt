package com.femi.gallery.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LockedCopiesTest {

    private val copies = (1L..5L).map { LockedCopy(lockedId = it * 10, originalUri = "uri_$it") }

    @Test
    fun allCopiesAreOrphanedWhenNothingApproved() {
        assertEquals(listOf(10L, 20L, 30L, 40L, 50L), LockedCopies.orphanedIds(copies, emptyList()))
    }

    @Test
    fun noOrphansWhenEveryCopyApproved() {
        val approved = (1..5).map { "uri_$it" }
        assertTrue(LockedCopies.orphanedIds(copies, approved).isEmpty())
    }

    @Test
    fun tracksExactOrphansAcrossBisectedAndSkippedItems() {
        val approved = listOf("uri_1", "uri_2", "uri_4")
        assertEquals(listOf(30L, 50L), LockedCopies.orphanedIds(copies, approved))
    }
}
