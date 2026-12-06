package com.femi.gallery.presentation.viewer

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A guard on the source text, not a behaviour test: the viewer's bars and buttons share one expressive look (tonal,
 * opaque bars; pill buttons with a spring press and a haptic through the gate; a rounded menu). The wiring is Compose,
 * which these tests cannot run, and an unrelated edit could quietly bring the plain Material look back. The bars must
 * also stay opaque: the Locked gate and the viewer backgrounds are opaque on purpose.
 */
class ViewerBarsGuardTest {

    private fun source(relative: String): String {
        var dir: File? = File(".").absoluteFile
        while (dir != null) {
            for (root in listOf("src/main/java", "app/src/main/java")) {
                val file = File(dir, "$root/com/femi/gallery/$relative")
                if (file.exists()) return file.readText()
            }
            dir = dir.parentFile
        }
        error("Source file not found: $relative")
    }

    @Test
    fun theViewerScreenHasNoPlainIconButtonOrMenu() {
        val screen = source("presentation/viewer/ViewerScreen.kt")
        for (plain in listOf("IconButton(", "DropdownMenu(", "DropdownMenuItem(")) {
            val hits = Regex("""(^|[^A-Za-z])${Regex.escape(plain)}""").findAll(screen).count()
            assertEquals("ViewerScreen.kt uses a plain $plain: use ViewerIconButton or ViewerActionBar", 0, hits)
        }
    }

    @Test
    fun theBarsAreTonalAndOpaque() {
        val bars = source("presentation/viewer/ViewerBars.kt")
        val backgrounds = Regex("""\.background\([^)]*\)""").findAll(bars).map { it.value }.toList()
        assertTrue("the bars must paint a background", backgrounds.size >= 2)
        for (background in backgrounds) {
            assertTrue("a bar must be surfaceContainer, got: $background", background.contains("surfaceContainer"))
            assertFalse("a bar must be opaque, got: $background", background.contains("alpha"))
        }
    }

    @Test
    fun theBarsFollowTheThemeAndTheHapticGate() {
        val bars = source("presentation/viewer/ViewerBars.kt")
        assertFalse("no hard-coded colour in the bars (dark mode)", Regex("""Color\(0x""").containsMatchIn(bars))
        assertFalse("no Color.White or Color.Black in the bars", Regex("""Color\.(White|Black)""").containsMatchIn(bars))
        assertTrue("haptics must come from LocalHapticFeedback (the gate)", bars.contains("LocalHapticFeedback.current"))
        assertFalse("no direct view haptics, they would bypass the gate", bars.contains("view.performHapticFeedback"))
        assertTrue("the buttons have the spring press", bars.contains("springyPress("))
    }

    @Test
    fun theOverflowMenuIsRounded() {
        val bars = source("presentation/viewer/ViewerBars.kt")
        val start = bars.indexOf("DropdownMenu(")
        assertTrue("the overflow menu was not found", start >= 0)
        val menu = bars.substring(start, minOf(bars.length, start + 400)) // its parameters
        assertTrue("the overflow menu needs a rounded shape", menu.contains("shape = RoundedCornerShape"))
        assertTrue("the overflow menu needs a tonal container", menu.contains("containerColor = MaterialTheme.colorScheme"))
    }
}
