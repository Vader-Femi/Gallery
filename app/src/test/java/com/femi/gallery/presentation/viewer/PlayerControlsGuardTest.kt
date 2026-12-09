package com.femi.gallery.presentation.viewer

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A guard on the source text, not a behaviour test: the full-screen video player's controls are Compose over a
 * PlayerView whose own controller is turned off, in the app's expressive style (tonal surfaces on the dark form of the
 * theme, a spring press, clicks that follow the "Expressive haptics" setting). If one fails after an edit, a rule may
 * have been broken: read the failure before changing the test. The maths is tested in PlayerMathTest.
 */
class PlayerControlsGuardTest {

    private fun file(relative: String): File {
        var dir: File? = File(".").absoluteFile
        while (dir != null) {
            for (root in listOf("src/main", "app/src/main")) {
                val file = File(dir, "$root/$relative")
                if (file.exists()) return file
            }
            dir = dir.parentFile
        }
        error("File not found: $relative")
    }

    private fun exists(relative: String): Boolean = try { file(relative).exists() } catch (_: IllegalStateException) { false }

    private fun viewer(name: String) = file("java/com/femi/gallery/presentation/viewer/$name").readText()

    private val player get() = viewer("VideoPlayerScreen.kt")
    private val panel get() = viewer("PlayerControls.kt")
    private val seekBar get() = viewer("PlayerSeekBar.kt")
    private val sheets get() = viewer("PlayerSheets.kt")
    private val overlays get() = viewer("PlayerOverlays.kt")

    @Test
    fun thePlayersOwnControllerIsGoneAndNeverBuilt() {
        val layout = file("res/layout/full_player_view.xml").readText()
        assertTrue("the player view must turn its controller off", layout.contains("app:use_controller=\"false\""))
        assertTrue("the full-screen player keeps a surface view", layout.contains("app:surface_type=\"surface_view\""))
        assertTrue("the player is made from that layout", player.contains("R.layout.full_player_view"))
        assertFalse("no PlayerView made in code (that would build the controller)", player.contains("PlayerView(ctx)"))
        for (gone in listOf("res/layout/exo_player_control_view.xml", "res/animator/expressive_press.xml", "res/values/styles.xml")) {
            assertFalse("$gone belonged to the old controller", exists(gone))
        }
        assertFalse("the XML controller's click helper is gone", player.contains("clickOnButtons"))
        assertFalse("the controller's show and hide are not used any more", player.contains("showController") || player.contains("hideController"))
    }

    @Test
    fun theControlsAreDarkTonalAndHideAndShowFromOnePlace() {
        assertTrue("the controls are on the dark form of the theme", player.contains("AlwaysDarkTheme {"))
        assertTrue("the panel is only there when the controls are shown (not locked, not in PiP)", player.contains("val controlsShown = controlsVisible && !isLocked && !isInPip"))
        assertTrue("the auto-hide follows the pure policy", player.contains("ControlsPolicy.shouldAutoHide("))
        assertTrue("the top buttons are the same ones as the viewer's", player.contains("ViewerIconButton("))
        assertFalse("the old translucent top button is gone", player.contains("PlayerTopButton"))
        assertTrue("the panel is a tonal surface", panel.contains("surfaceContainer"))
    }

    @Test
    fun theNewControlsPressAndClickLikeTheOthers() {
        for ((name, text) in listOf("PlayerControls.kt" to panel, "PlayerSeekBar.kt" to seekBar, "PlayerSheets.kt" to sheets)) {
            assertTrue("$name: clicks go through LocalHapticFeedback (the gate)", text.contains("LocalHapticFeedback.current"))
            assertFalse("$name: no direct view haptics", text.contains("view.performHapticFeedback"))
            assertFalse("$name: no hard-coded colour", Regex("""Color\(0x""").containsMatchIn(text))
            assertFalse("$name: no Color.White, Black, Gray or DarkGray", Regex("""Color\.(White|Black|Gray|DarkGray)""").containsMatchIn(text))
            for (plain in listOf("IconButton", "Button", "TextButton", "FilterChip", "Slider")) {
                val hits = Regex("""(^|[^A-Za-z])$plain\(""").findAll(text).count()
                assertEquals("$name uses a plain $plain: use the expressive controls", 0, hits)
            }
            if (text.contains("animateDpAsState(")) {
                assertTrue("$name: a spring can overshoot below zero, clamp with coerceAtLeast(0.dp)", text.contains("coerceAtLeast(0.dp)"))
            }
        }
        assertTrue("the round buttons spring", panel.contains("springyPress("))
        assertTrue("the track rows spring", sheets.contains("springyPress("))
        assertTrue("play and pause is the shared morphing button", panel.contains("ExpressivePlayPauseButton("))
    }

    @Test
    fun theControlsDoNotRunWhileTheyAreHidden() {
        assertTrue("the position is only polled while the controls are on screen", panel.contains("while (active && !scrubbing)"))
        assertTrue("the panel keeps the touches that are not on a button from the video under it", panel.contains("detectTapGestures"))
    }

    @Test
    fun theSheetsUseTheExpressiveSheet() {
        assertEquals("every sheet is the app's expressive sheet", 2, Regex("""ExpressiveBottomSheet\(""").findAll(sheets).count())
        assertFalse(sheets.contains("ModalBottomSheet("))
    }

    @Test
    fun theLockedFolderRuleIsStillInPlace() {
        // The sound-only button must still be the one and only use, and Locked must never allow background playback.
        val uses = Regex("""onClick\s*=\s*switchToBackgroundAudio""").findAll(player).count()
        assertEquals(1, uses)
        assertFalse(player.contains("allowBackground = true"))
    }

    @Test
    fun theSwipeDisplaysTheUnlockButtonAndTheNoticesAreInTheSameDarkTonalStyle() {
        val darkStart = player.indexOf("AlwaysDarkTheme {")
        assertTrue(darkStart >= 0)
        for (use in listOf("SwipeSeekHud(", "SwipeVolumeHud(", "UnlockButton(", "PlayerNotice(")) {
            val at = player.indexOf(use)
            assertTrue("$use must be used", at >= 0)
            assertTrue("$use must be inside the dark theme block", at > darkStart)
        }
        assertFalse("no old black translucent surfaces in the screen", Regex("""Color\.(White|Black)""").containsMatchIn(player) || Regex("""Color\(0x""").containsMatchIn(player))
        assertFalse("no hard-coded colour in the overlays", Regex("""Color\.(White|Black|Gray|DarkGray)""").containsMatchIn(overlays) || Regex("""Color\(0x""").containsMatchIn(overlays))
        assertTrue("the unlock button is the expressive pill, with the click it always had", overlays.contains("ExpressivePillButton(") && overlays.contains("HapticFeedbackType.ToggleOff"))
        for (plain in listOf("IconButton", "Button", "TextButton", "FilterChip", "Slider")) {
            assertEquals("PlayerOverlays.kt uses a plain $plain", 0, Regex("""(^|[^A-Za-z])$plain\(""").findAll(overlays).count())
        }
        assertTrue("the notices have an error form", overlays.contains("errorContainer"))
    }

    @Test
    fun theVolumeDisplayStandsUpLikeTheSwipeThatSetsIt() {
        val volume = overlays.substringAfter("internal fun SwipeVolumeHud(").substringBefore("/** The way out of the locked state")
        assertTrue("the volume bar is vertical", overlays.contains("VerticalHudBar(") && volume.contains("VerticalHudBar("))
        assertTrue("the card is a column, not a row", volume.contains("Column(") && !volume.contains("Row("))
        val use = player.substringAfter("visible = swipeVolumeInfo != null").substringBefore("SwipeVolumeHud(")
        assertTrue("and it sits at the side, centred up and down", use.contains("Alignment.CenterEnd"))
    }
}
