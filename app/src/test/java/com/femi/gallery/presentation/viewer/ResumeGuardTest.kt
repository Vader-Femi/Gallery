package com.femi.gallery.presentation.viewer

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A guard on the source text for the "continue where you left off" feature, whose rules are easy to break from the
 * outside: nothing from the Locked folder is ever remembered, a file opened from another app is not remembered, the
 * player reports where it stopped while it still exists, and the setting is ask by default with all three choices. The
 * rules themselves are tested in ResumeTest.
 */
class ResumeGuardTest {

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
    fun nothingFromTheLockedFolderIsRememberedOrOffered() {
        val model = source("presentation/viewer/ViewerViewModel.kt")
        val decision = model.substringAfter("suspend fun resumeDecision(").substringBefore("fun answerResume(")
        assertTrue("the Locked folder never asks and never resumes", decision.contains("if (isLocked) return"))
        assertTrue("the first thing the decision does is that check", decision.indexOf("if (isLocked) return") < decision.indexOf("videoResume.saved("))
        val save = model.substringAfter("fun saveVideoProgress(").substringBefore("/** Position of the tapped item")
        assertTrue("nothing from the Locked folder is written down", save.contains("if (!isLocked)"))
    }

    @Test
    fun aFileOpenedFromAnotherAppIsNotRemembered() {
        assertFalse(source("presentation/viewer/ExternalViewerScreen.kt").contains("onProgress"))
        assertTrue("only the viewer passes the progress callback", source("presentation/viewer/ViewerScreen.kt").contains("onProgress = { position, duration -> viewModel.saveVideoProgress("))
    }

    @Test
    fun thePlayerSaysWhereItStoppedBeforeItIsReleased() {
        val player = source("presentation/viewer/VideoPlayerScreen.kt")
        val release = player.substringAfter("player.removeListener(listener)").substringBefore("player.release()")
        assertTrue("the position is reported in the same place that releases the player, first", release.contains("reportProgress()"))
        assertTrue("and while it plays, every few seconds", player.contains("delay(ProgressReportMs)"))
        val repository = source("data/repository/VideoResumeRepositoryImpl.kt")
        assertTrue("a write started as the screen closes is not lost with the screen", repository.contains("scope.launch") && repository.contains("@param:ApplicationScope"))
    }

    @Test
    fun theSettingAsksByDefaultAndOffersAllThreeChoices() {
        val settings = source("data/repository/SettingsRepositoryImpl.kt")
        assertTrue("ask is the default", settings.contains("?: ResumeMode.Ask.name") && settings.contains("catch (_: Exception) { ResumeMode.Ask }"))
        val screen = source("presentation/settings/SettingsScreen.kt")
        for (mode in listOf("ResumeMode.Ask to", "ResumeMode.Continue to", "ResumeMode.StartOver to")) {
            assertTrue("the settings screen offers $mode", screen.contains(mode))
        }
        assertEquals("the choice is the expressive toggle group, in the video group", 1, Regex("""settings_resume_title""").findAll(screen).count())
    }

    @Test
    fun theDialogMakesAnAnswerTheSettingOnlyWhenAskedAndSaysSo() {
        val dialog = source("presentation/viewer/ResumeDialog.kt")
        assertTrue("a 'don't ask again' chip", dialog.contains("R.string.resume_dont_ask") && dialog.contains("ExpressiveChip("))
        assertTrue("both answers carry it", dialog.contains("onChoose(true, dontAskAgain)") && dialog.contains("onChoose(false, dontAskAgain)"))
        val viewer = source("presentation/viewer/ViewerScreen.kt")
        assertTrue("and it tells the person where to change it", viewer.contains("if (dontAskAgain) Toast.makeText(context, R.string.resume_remembered_toast"))
        val model = source("presentation/viewer/ViewerViewModel.kt")
        assertTrue("nothing is saved unless it was asked for", model.substringAfter("fun answerResume(").substringBefore("}").contains("if (!dontAskAgain) return"))
    }

    @Test
    fun theSavedPositionsStayTidyAndSmall() {
        val repository = source("data/repository/VideoResumeRepositoryImpl.kt")
        assertTrue("positions of deleted videos are dropped, once each run, before the first write", repository.contains("pruneDeletedOnce()") && repository.indexOf("pruneDeletedOnce()") < repository.indexOf("dataStore.edit { preferences ->\n                val entries"))
        assertTrue("an empty answer from the media store is not taken as 'everything is gone'", repository.contains("if (existing.isEmpty()) return"))
        assertTrue("a barely changed position is not written again", repository.contains("ResumeStore.isSignificantChange("))
        assertTrue("the player does not report more often than every 15 seconds", source("presentation/viewer/VideoPlayerScreen.kt").contains("ProgressReportMs = 15_000L"))
        assertTrue("and the list has a cap", source("domain/player/ResumeStore.kt").contains("const val MAX_ENTRIES = 200"))
    }
}
