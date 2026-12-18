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

    @Test
    fun theStatusBarAreaIsPaintedInTheToneOfTheTopBar() {
        val chrome = source("presentation/common/ChromeState.kt")
        assertTrue("the tone is state the app can read", chrome.contains("var statusBarTone by mutableStateOf<Color?>(null)"))
        assertTrue("only the owner may clear the tone", chrome.contains("statusBarToneOwner === owner"))

        val top = source("presentation/common/HugeTopAppBar.kt")
        assertTrue("the bar reports the tone it shows", top.contains("chrome.setStatusBarTone(toneOwner, tone)"))
        assertTrue("the bar blends the tones like the library does", top.contains("FastOutLinearInEasing.transform(collapsed)"))
        assertTrue("the bar clears its tone when it leaves", top.contains("chrome.clearStatusBarTone(toneOwner)"))

        val app = source("presentation/GalleryApp.kt")
        assertTrue("the app paints the status bar area", app.contains("windowInsetsTopHeight(WindowInsets.statusBars)") && app.contains(".background(statusBarTone)"))
        assertTrue("not over the full-screen editor, trim and slideshow", app.contains("statusBarTone != null && !isFullScreen"))
    }

    @Test
    fun aScreenThatHidesItsTopBarAlsoStopsPaintingTheStatusBar() {
        // Selection mode fades the bar out (alpha 0): the status bar area must go back to the page colour with it.
        val screens = listOf(
            "presentation/place/PlaceScreen.kt", "presentation/videos/VideosScreen.kt", "presentation/images/ImagesScreen.kt",
            "presentation/stories/StoryScreen.kt", "presentation/pictures/PicturesScreen.kt", "presentation/albums/AlbumScreen.kt",
        )
        for (file in screens) {
            val text = source(file)
            if (text.contains("graphicsLayer { alpha = 0f }")) {
                assertTrue("$file hides the bar but still paints the status bar", text.contains("paintsStatusBar = !selectionState.active"))
            }
        }
    }
}
