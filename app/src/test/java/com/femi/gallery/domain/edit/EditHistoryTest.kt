package com.femi.gallery.domain.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditHistoryTest {

    private fun state(brightness: Float) = EditState(brightness = brightness)

    @Test
    fun startsEmpty() {
        val history = EditHistory()
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)
        assertNull(history.undo(state(0f)))
        assertNull(history.redo(state(0f)))
    }

    @Test
    fun undoGoesBackAndRedoForwardAgain() {
        val history = EditHistory()
        history.record(state(0f)) // 0 -> 0.2
        history.record(state(0.2f)) // 0.2 -> 0.5
        val current = state(0.5f)

        val first = history.undo(current)
        assertEquals(state(0.2f), first)
        val second = history.undo(first!!)
        assertEquals(state(0f), second)
        assertFalse(history.canUndo)
        assertTrue(history.canRedo)

        assertEquals(state(0.2f), history.redo(second!!))
        assertEquals(state(0.5f), history.redo(state(0.2f)))
        assertFalse(history.canRedo)
        assertTrue(history.canUndo)
    }

    @Test
    fun aNewChangeDropsWhatWasUndone() {
        val history = EditHistory()
        history.record(state(0f))
        history.undo(state(0.2f))
        assertTrue(history.canRedo)
        history.record(state(0f))
        assertFalse(history.canRedo)
    }

    @Test
    fun recordingTheSameStateTwiceIsOneStep() {
        val history = EditHistory()
        history.record(state(0f))
        history.record(state(0f))
        assertEquals(state(0f), history.undo(state(0.3f)))
        assertFalse(history.canUndo)
    }

    @Test
    fun theOldestStepsFallOffAtTheLimit() {
        val history = EditHistory(limit = 3)
        for (i in 1..5) history.record(state(i.toFloat()))
        var current = state(6f)
        val seen = mutableListOf<Float>()
        while (true) {
            val previous = history.undo(current) ?: break
            seen += previous.brightness
            current = previous
        }
        assertEquals(listOf(5f, 4f, 3f), seen)
    }

    @Test
    fun clearForgetsEverything() {
        val history = EditHistory()
        history.record(state(0f))
        history.undo(state(1f))
        history.clear()
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)
    }
}
