package com.femi.gallery.presentation.common

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A guard on the source text for the "Expressive haptics" switch. Every haptic goes through LocalHapticFeedback, which
 * [ProvideExpressiveHaptics] replaces by a gated one at the top of the app. A dialog, a bottom sheet or a menu is a
 * window of its own, and its root may hand its content the system's haptics instead, so each of them puts the gate in
 * again. If a screen opens such a window straight from Compose, its content ignores the switch: that is the bug this
 * guard keeps out (the switch was off and things still vibrated).
 */
class WindowHapticsGuardTest {

    private val root: File by lazy {
        var dir: File? = File(".").absoluteFile
        while (dir != null) {
            for (candidate in listOf("src/main/java/com/femi/gallery", "app/src/main/java/com/femi/gallery")) {
                val found = File(dir, candidate)
                if (found.isDirectory) return@lazy found
            }
            dir = dir.parentFile
        }
        error("source root not found")
    }

    private fun source(relative: String) = File(root, relative).readText()

    @Test
    fun noScreenOpensAWindowStraightFromCompose() {
        val allowed = setOf("presentation/common/ExpressiveSheet.kt", "presentation/common/ExpressiveDialog.kt", "presentation/common/Haptics.kt")
        val windows = Regex("""(^|[^A-Za-z.])(ModalBottomSheet|AlertDialog|BasicAlertDialog|DropdownMenu|ExposedDropdownMenu|Popup|Dialog)\(""")
        val offenders = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { file -> file.relativeTo(root).invariantSeparatorsPath !in allowed }
            .filter { windows.containsMatchIn(it.readText()) }
            .map { it.relativeTo(root).invariantSeparatorsPath }
            .toList()
        assertEquals("these files open a window without the haptics gate: use ExpressiveAlertDialog, ExpressiveBottomSheet or GatedDropdownMenu: $offenders", emptyList<String>(), offenders)
    }

    @Test
    fun theWrappersPutTheGateBackInsideTheirWindow() {
        val sheet = source("presentation/common/ExpressiveSheet.kt")
        assertTrue("the sheet's content", sheet.contains("GatedHapticsInWindow { scope.content() }"))
        val dialog = source("presentation/common/ExpressiveDialog.kt")
        for (slot in listOf("confirmButton", "dismissButton", "title", "text")) {
            assertTrue("the dialog's $slot", Regex("""GatedHapticsInWindow \{[^}]*${slot}|GatedHapticsInWindow \{ slot\(\) \}|GatedHapticsInWindow \{\s*CompositionLocalProvider""").containsMatchIn(dialog))
        }
        assertEquals("a dialog has four slots in the gate (confirm, dismiss, title, text)", 4, Regex("""GatedHapticsInWindow \{""").findAll(dialog).count())
        val haptics = source("presentation/common/Haptics.kt")
        assertTrue("a menu", haptics.contains("GatedHapticsInWindow { content() }"))
    }

    @Test
    fun theSwitchAlsoTurnsOffAndroidsOwnHapticFlagOfTheWindow() {
        val haptics = source("presentation/common/Haptics.kt")
        assertTrue("the app's window", haptics.contains("view.isHapticFeedbackEnabled = enabled"))
        assertTrue("and each other window", haptics.contains("view.isHapticFeedbackEnabled = HapticsGate.enabled"))
        assertTrue("an already gated feedback is not wrapped twice", haptics.contains("if (current is GatedHapticFeedback)"))
    }
}
