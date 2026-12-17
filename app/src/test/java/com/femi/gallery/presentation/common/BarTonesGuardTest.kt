package com.femi.gallery.presentation.common

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A guard on the source text: every bar of the app (top bars, viewer, editor and trim bars, the floating
 * Pictures / Albums toolbar, the selection toolbar) takes its tone from the one definition in BarTones.kt.
 * They once sat a tone apart (the floating toolbar was surfaceContainerLow, the top bars surfaceContainer).
 */
class BarTonesGuardTest {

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

    private val barFiles = listOf(
        "presentation/common/HugeTopAppBar.kt",
        "presentation/viewer/ViewerBars.kt",
        "presentation/editor/EditorScreen.kt",
        "presentation/trim/TrimScreen.kt",
        "presentation/navigation/FloatingNavigationBar.kt",
        "presentation/selection/SelectionBars.kt",
        "presentation/map/MapScreen.kt",
    )

    @Test
    fun theToneIsDefinedOnceAndTheScrolledToneIsOneHigher() {
        val tones = source("presentation/common/BarTones.kt")
        assertTrue(tones.contains("val ColorScheme.surfaceContainerBar: Color get() = surfaceContainerLow"))
        assertTrue(tones.contains("val ColorScheme.surfaceContainerBarScrolled: Color get() = surfaceContainer\n"))
    }

    @Test
    fun everyBarUsesTheSharedTone() {
        for (file in barFiles) {
            val text = source(file)
            assertTrue("$file must use surfaceContainerBar", text.contains("surfaceContainerBar"))
            assertTrue("$file must import it", text.contains("import com.femi.gallery.presentation.common.surfaceContainerBar") || file.contains("common/"))
        }
    }

    @Test
    fun noBarPaintsItsOwnPlainTone() {
        // A bar background or container colour that names surfaceContainer or surfaceContainerLow directly would drift.
        val plain = Regex("""(background|containerColor|color)\s*[(=]\s*MaterialTheme\.colorScheme\.surfaceContainer(Low)?\s*[,)]""")
        for (file in barFiles) {
            val hits = plain.findAll(source(file)).map { it.value }.toList()
            assertEquals("$file paints a bar in a plain tone: $hits", 0, hits.size)
        }
    }

    @Test
    fun theFloatingToolbarsMatchTheTopBars() {
        assertTrue(source("presentation/selection/SelectionBars.kt").contains("standardFloatingToolbarColors"))
        val top = source("presentation/common/HugeTopAppBar.kt")
        assertTrue(top.contains("containerColor = MaterialTheme.colorScheme.surfaceContainerBar,"))
        assertFalse(top.contains("scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh"))
    }
}
