package com.femi.gallery.presentation.viewer

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A guard on the source text, not a behaviour test: the full-screen video player's buttons share the app's expressive
 * feel (a spring press, a click that follows the "Expressive haptics" setting). Its top buttons are Compose and its
 * transport and bottom buttons are views from an XML layout, which these tests cannot run. If one fails after an edit,
 * a button may have lost its feedback: read the failure before changing the test.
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

    private fun player() = file("java/com/femi/gallery/presentation/viewer/VideoPlayerScreen.kt").readText()

    @Test
    fun theTopButtonsHaveTheSpringPressAndAClick() {
        val text = player()
        val start = text.indexOf("private fun PlayerTopButton(")
        assertTrue("PlayerTopButton not found", start >= 0)
        val button = text.substring(start)
        assertTrue("the top buttons need springyPress", button.contains("springyPress("))
        assertTrue("their click must go through LocalHapticFeedback (the gate)", button.contains("LocalHapticFeedback.current"))
    }

    @Test
    fun theViewButtonsClickOnlyWhenTheHapticGateIsOn() {
        val text = player()
        assertTrue("the views' click helper was removed", text.contains("fun android.view.View.clickOnButtons()"))
        assertTrue("it must be attached to the player", text.contains("clickOnButtons()\n"))
        val uses = Regex("""performHapticFeedback\(android\.view\.HapticFeedbackConstants""").findAll(text).count()
        // The check sits on the line above the call, inside the same if.
        val gated = Regex("""HapticsGate\.enabled\)? ?\{?\s*view\.performHapticFeedback\(android\.view""").findAll(text).count()
        assertEquals("every view haptic must check HapticsGate.enabled", uses, gated)
    }

    @Test
    fun theTransportAndBottomButtonsPressLikeTheOthers() {
        val layout = file("res/layout/exo_player_control_view.xml").readText()
        for (id in listOf(
            "exo_repeat_toggle", "exo_subtitle", "exo_playback_speed", "exo_audio_track", "exo_fullscreen",
            "exo_overflow_show", "exo_rew_with_amount", "exo_play_pause", "exo_ffwd_with_amount",
        )) {
            val at = layout.indexOf("android:id=\"@id/$id\"")
            assertTrue("$id not found in the control layout", at >= 0)
            val tag = layout.substring(at, layout.indexOf("/>", at))
            assertTrue("$id needs the pressed animator", tag.contains("android:stateListAnimator=\"@animator/expressive_press\""))
        }
        assertTrue(file("res/animator/expressive_press.xml").exists())
    }

    @Test
    fun theLockedFolderRuleIsStillInPlace() {
        // Patch 148 touched the buttons next to it: the sound-only button must still be the one and only use.
        val uses = Regex("""onClick\s*=\s*switchToBackgroundAudio""").findAll(player()).count()
        assertEquals(1, uses)
        assertFalse(player().contains("allowBackground = true"))
    }
}
