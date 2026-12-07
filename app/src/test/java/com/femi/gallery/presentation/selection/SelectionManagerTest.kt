package com.femi.gallery.presentation.selection

import com.femi.gallery.domain.model.MediaRef
import com.femi.gallery.domain.model.TimelineGranularity
import com.femi.gallery.domain.model.TimelineSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SelectionManagerTest {

    private fun ref(id: Long) = MediaRef(id, "content://media/external/images/media/$id", isFavorite = false)

    @Test
    fun beginEntersSelectionModeWithTheItem() {
        val manager = SelectionManager()
        manager.begin(ref(1))
        assertTrue(manager.state.value.active)
        assertEquals(setOf(1L), manager.state.value.ids)
    }

    @Test
    fun toggleAddsAndRemovesButStaysActive() {
        val manager = SelectionManager()
        manager.begin(ref(1))
        manager.toggle(ref(2))
        assertEquals(setOf(1L, 2L), manager.state.value.ids)
        manager.toggle(ref(1))
        manager.toggle(ref(2))
        assertEquals(0, manager.state.value.count)
        assertTrue(manager.state.value.active)
    }

    @Test
    fun selectAllReplacesSelection() {
        val manager = SelectionManager()
        manager.begin(ref(9))
        manager.selectAll(listOf(ref(1), ref(2), ref(3)))
        assertEquals(setOf(1L, 2L, 3L), manager.state.value.ids)
    }

    @Test
    fun clearLeavesSelectionMode() {
        val manager = SelectionManager()
        manager.begin(ref(1))
        manager.clear()
        assertFalse(manager.state.value.active)
        assertEquals(0, manager.state.value.count)
    }

    @Test
    fun addAllAddsWithoutReplacingExisting() {
        val manager = SelectionManager()
        manager.begin(ref(1))
        manager.addAll(listOf(ref(2), ref(3)))
        assertTrue(manager.state.value.active)
        assertEquals(setOf(1L, 2L, 3L), manager.state.value.ids)
    }

    @Test
    fun removeAllRemovesSpecifiedIdsAndStaysActive() {
        val manager = SelectionManager()
        manager.addAll(listOf(ref(1), ref(2), ref(3), ref(4)))
        manager.removeAll(setOf(2L, 4L))
        assertTrue(manager.state.value.active)
        assertEquals(setOf(1L, 3L), manager.state.value.ids)
    }

    @Test
    fun addSectionSelectsUnloadedItemsAndMarksSectionSelected() {
        val manager = SelectionManager()
        val day = LocalDate.of(2026, 10, 15).toEpochDay()
        val section = TimelineSection(epochDay = day, startIndex = 0, count = 200)
        val refs = (1L..200L).map(::ref)

        manager.addSection(TimelineGranularity.Day, day, refs)

        assertTrue(manager.state.value.active)
        assertEquals(200, manager.state.value.count)
        // Simulate Paging having unloaded placeholders past index 59.
        assertTrue(
            manager.state.value.isSectionSelected(section, TimelineGranularity.Day) { idx ->
                if (idx < 60) (idx + 1L) else null
            },
        )
    }

    @Test
    fun deselectingSingleItemClearsSectionSelectedEvenWhenRestUnloaded() {
        val manager = SelectionManager()
        val day = LocalDate.of(2026, 10, 15).toEpochDay()
        val section = TimelineSection(epochDay = day, startIndex = 0, count = 200)
        manager.addSection(TimelineGranularity.Day, day, (1L..200L).map(::ref))

        manager.toggle(ref(1))
        assertFalse(
            manager.state.value.isSectionSelected(section, TimelineGranularity.Day) { idx ->
                if (idx < 60) (idx + 1L) else null
            },
        )

        manager.toggle(ref(1))
        assertTrue(
            manager.state.value.isSectionSelected(section, TimelineGranularity.Day) { idx ->
                if (idx < 60) (idx + 1L) else null
            },
        )
    }

    @Test
    fun removeSectionDeselectsSectionAndClearsCheckmark() {
        val manager = SelectionManager()
        val day = LocalDate.of(2026, 10, 15).toEpochDay()
        val section = TimelineSection(epochDay = day, startIndex = 0, count = 100)
        manager.addSection(TimelineGranularity.Day, day, (1L..100L).map(::ref))

        manager.removeSection(TimelineGranularity.Day, day, (1L..100L).toSet())

        assertTrue(manager.state.value.active)
        assertEquals(0, manager.state.value.count)
        assertFalse(manager.state.value.isSectionSelected(section, TimelineGranularity.Day) { null })
    }

    @Test
    fun selectingMonthMarksChildDaysAsSelectedWhenZoomedIn() {
        val manager = SelectionManager()
        val monthStart = LocalDate.of(2026, 10, 1).toEpochDay()
        val childDay = LocalDate.of(2026, 10, 15).toEpochDay()
        val childSection = TimelineSection(epochDay = childDay, startIndex = 0, count = 150)

        manager.addSection(TimelineGranularity.Month, monthStart, (1L..300L).map(::ref))

        assertTrue(manager.state.value.isSectionSelected(childSection, TimelineGranularity.Day) { null })

        manager.toggle(ref(1))
        assertFalse(manager.state.value.isSectionSelected(childSection, TimelineGranularity.Day) { null })
    }

    @Test
    fun selectAllMarksSectionsSelectedEvenWhenUnloaded() {
        val manager = SelectionManager()
        val day = LocalDate.of(2026, 10, 15).toEpochDay()
        val section = TimelineSection(epochDay = day, startIndex = 0, count = 120)

        manager.selectAll((1L..120L).map(::ref))

        assertTrue(manager.state.value.isSectionSelected(section, TimelineGranularity.Day) { null })
    }
}
