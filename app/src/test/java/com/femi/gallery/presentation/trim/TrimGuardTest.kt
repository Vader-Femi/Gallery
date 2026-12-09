package com.femi.gallery.presentation.trim

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A guard on the source text (the trim screen is Compose, which these tests cannot run) for the rules of its
 * expressive style: tonal opaque bars that own the system-bar insets, the expressive buttons and speed switch, no
 * colour of its own, haptics through the gate, no negative springing sizes, and the viewer fading into the screen
 * instead of flying into the grid.
 */
class TrimGuardTest {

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

    private val screen get() = source("presentation/trim/TrimScreen.kt")
    private val bar get() = source("presentation/trim/TrimRangeBar.kt")
    private val controls get() = source("presentation/trim/TrimControls.kt")
    private val playButton get() = source("presentation/common/ExpressivePlayPauseButton.kt")

    @Test
    fun theBarsAreTonalOpaqueAndOwnTheInsets() {
        val backgrounds = Regex("""\.background\([^)]*\)""").findAll(screen).map { it.value }.filterNot { it.contains("scrim") }.toList()
        assertTrue("the top and the bottom bar must paint a background, found ${backgrounds.size}", backgrounds.size >= 2)
        for (background in backgrounds) {
            assertTrue("a bar must be surfaceContainer, got: $background", background.contains("surfaceContainer"))
            assertFalse("a bar must be opaque, got: $background", background.contains("alpha"))
        }
        assertTrue("the top bar owns the status-bar inset", screen.contains("WindowInsets.statusBars"))
        assertTrue("the bottom bar owns the navigation-bar inset", screen.contains("WindowInsets.navigationBars"))
        assertFalse("no padding of the whole column that would leave the bars floating", screen.contains("statusBarsPadding()") || screen.contains("navigationBarsPadding()"))
    }

    @Test
    fun theScreenUsesTheExpressiveControlsNotThePlainMaterialOnes() {
        for (plain in listOf("IconButton", "FilledIconButton", "Button", "TextButton", "SegmentedButton", "SingleChoiceSegmentedButtonRow")) {
            val hits = Regex("""(^|[^A-Za-z])$plain\(""").findAll(screen).count()
            assertEquals("TrimScreen.kt uses a plain $plain: use ViewerIconButton, ExpressivePillButton, ExpressivePlayPauseButton or ExpressiveToggleGroup", 0, hits)
        }
        assertTrue(screen.contains("ExpressiveToggleGroup(") && screen.contains("ExpressivePillButton(") && screen.contains("ExpressivePlayPauseButton("))
    }

    @Test
    fun nothingIsColouredByHandAndHapticsGoThroughTheGate() {
        for ((name, text) in listOf("TrimScreen.kt" to screen, "TrimRangeBar.kt" to bar, "TrimControls.kt" to controls, "ExpressivePlayPauseButton.kt" to playButton)) {
            assertFalse("$name: no hard-coded colour", Regex("""Color\(0x""").containsMatchIn(text))
            assertFalse("$name: no Color.White, Black, Gray or DarkGray", Regex("""Color\.(White|Black|Gray|DarkGray)""").containsMatchIn(text))
            assertFalse("$name: no direct view haptics, they would bypass the gate", text.contains("view.performHapticFeedback"))
        }
        assertTrue("the handles tick when grabbed", bar.contains("LocalHapticFeedback.current") && bar.contains("performHapticFeedback"))
        assertTrue("play and pause clicks through the gate", playButton.contains("LocalHapticFeedback.current"))
    }

    @Test
    fun springingSizesAndCornersAreNeverNegative() {
        for ((name, text) in listOf("TrimRangeBar.kt" to bar, "ExpressivePlayPauseButton.kt" to playButton)) {
            assertTrue("$name animates a size or a corner on a spring", text.contains("animateDpAsState("))
            assertTrue("$name: a spring can overshoot below zero, clamp with coerceAtLeast(0.dp)", text.contains("coerceAtLeast(0.dp)"))
        }
    }

    @Test
    fun theViewerFadesIntoTheTrimScreenInsteadOfFlyingToTheGrid() {
        val app = source("presentation/GalleryApp.kt")
        val onTrim = app.substringAfter("onTrim = { uri ->").substringBefore("},")
        assertTrue("Trim hands over to the trim screen", onTrim.contains("beginHandOverToEditor()"))
        assertFalse("Trim must not fly the video into its grid cell", onTrim.contains(".close()"))
        assertTrue("the screen says when its first frame is on screen", screen.contains("onRenderedFirstFrame") && screen.contains("currentOnReady()"))
        assertTrue("and never keeps the viewer up for good", screen.contains("HandOverTimeoutMs"))
        val nav = source("presentation/navigation/GalleryNavHost.kt")
        assertTrue("the nav host connects it to the viewer", nav.substringAfter("composable<GalleryRoutes.Trim>").contains("onReady = viewerSession::finishHandOverToEditor"))
        assertTrue("the grid keeps counting the viewer as showing while trimming", app.contains("hasRoute<GalleryRoutes.Trim>()"))
    }

    @Test
    fun theExportProgressIsTheWavyIndicatorFollowingThePercentSmoothly() {
        val export = screen.substringAfter("private fun ExportProgress(").substringBefore("private fun failureMessage")
        assertTrue("the expressive wavy indicator", export.contains("LinearWavyProgressIndicator("))
        assertFalse("not the plain linear one", Regex("""(^|[^A-Za-z])LinearProgressIndicator\(""").containsMatchIn(screen))
        assertTrue("the wave follows the percent on a spring, not in jumps", export.contains("animateFloatAsState("))
    }
}
