package com.femi.gallery.presentation.viewer

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A guard on the source text of VideoPlaybackService (it is Media3 service code, which these tests cannot run) for a
 * crash that happened: pause a video, leave the app (it stops, and no picture-in-picture starts), come back, play and
 * leave again. Leaving the first time released the media session that the screen still held and reused, and the
 * second time picture-in-picture gave that dead session to the service, which crashed in addSession with "session is
 * already released". The rule: a session is released only by whoever owns it. A session handed over with its player
 * (sound-only playback) is the service's; the one a screen made and still holds is the screen's.
 */
class PlaybackServiceGuardTest {

    private val service: String by lazy {
        var dir: File? = File(".").absoluteFile
        var text: String? = null
        while (dir != null && text == null) {
            for (root in listOf("src/main/java", "app/src/main/java")) {
                val file = File(dir, "$root/com/femi/gallery/playback/VideoPlaybackService.kt")
                if (file.exists()) text = file.readText()
            }
            dir = dir.parentFile
        }
        text ?: error("VideoPlaybackService.kt not found")
    }

    @Test
    fun stoppingFromTheAppOnlyReleasesASessionThatWasHandedOverWithItsPlayer() {
        val stop = service.substringAfter("fun stopForegroundPlayback(").substringBefore("private var isForeground")
        val releases = Regex("""stoppedSession\?\.release\(\)""").findAll(stop).toList()
        assertEquals("one release of the session", 1, releases.size)
        assertTrue(
            "it must only happen for a session that came with its player: if (stoppedPlayer != null) stoppedSession?.release()",
            stop.contains("if (stoppedPlayer != null) stoppedSession?.release()"),
        )
    }

    @Test
    fun theServiceOnlyReleasesTheSessionsItOwns() {
        val release = service.substringAfter("private fun releaseServed()").substringBefore("private fun serve(")
        assertEquals("one release of the session in releaseServed", 1, Regex("""session\.release\(\)""").findAll(release).count())
        val owned = release.substringAfter("if (retainedPlayer === session.player) {").substringBefore("} else {")
        assertTrue("that release is inside the branch for a session that came with its player", owned.contains("session.release()"))
        val notOwned = release.substringAfter("} else {")
        assertTrue("a session that is not ours is only paused, not released", notOwned.contains("pause()") && !notOwned.contains("release()"))
    }

    @Test
    fun aReleasedSessionNeverCrashesTheService() {
        val serve = service.substringAfter("private fun serve(").substringBefore("private fun cleanup")
        assertTrue("addSession is guarded against a released session", serve.contains("catch (_: IllegalArgumentException)"))
        assertTrue("a session that cannot be served is forgotten", serve.contains("activeSession = null"))
        val start = service.substringAfter("ACTION_START_FOREGROUND -> {").substringBefore("ACTION_STOP -> {")
        assertTrue("onStartCommand goes through serve()", start.contains("serve(session)"))
        assertTrue("and still starts a foreground notification when there is nothing to serve", start.contains("startForeground("))
    }
}
