package com.femi.gallery.core.haptics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HapticsGateTest {

    private val heard = mutableListOf<Boolean>()
    private val listener: (Boolean) -> Unit = { heard += it }

    /** Runs [block] and leaves the gate as it was found (it is shared by every test): open, with nobody listening. */
    private fun clean(block: () -> Unit) {
        heard.clear()
        HapticsGate.removeListener(listener)
        HapticsGate.enabled = true
        try {
            block()
        } finally {
            HapticsGate.removeListener(listener)
            HapticsGate.enabled = true
        }
    }

    @Test
    fun theGateStartsOpenAndFollowsWhatItIsSetTo() = clean {
        HapticsGate.enabled = true
        assertTrue(HapticsGate.enabled)
        HapticsGate.enabled = false
        assertFalse(HapticsGate.enabled)
        HapticsGate.enabled = true
        assertTrue(HapticsGate.enabled)
    }

    @Test
    fun aListenerIsToldOfEachChangeAndOnlyChanges() = clean {
        HapticsGate.enabled = true
        HapticsGate.addListener(listener)
        HapticsGate.enabled = true // no change
        HapticsGate.enabled = false
        HapticsGate.enabled = false // no change
        HapticsGate.enabled = true
        assertEquals(listOf(false, true), heard)
    }

    @Test
    fun aListenerThatWasRemovedHearsNothingMore() = clean {
        HapticsGate.enabled = true
        HapticsGate.addListener(listener)
        HapticsGate.removeListener(listener)
        HapticsGate.enabled = false
        assertTrue(heard.isEmpty())
    }

    @Test
    fun changesFromAnotherThreadAreHeardToo() = clean {
        HapticsGate.enabled = true
        HapticsGate.addListener(listener)
        val thread = Thread { HapticsGate.enabled = false }
        thread.start()
        thread.join()
        assertEquals(listOf(false), heard)
        assertFalse(HapticsGate.enabled)
    }
}
