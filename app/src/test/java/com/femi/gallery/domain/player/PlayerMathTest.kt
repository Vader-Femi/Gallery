package com.femi.gallery.domain.player

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerMathTest {

    @Test
    fun timesAreWrittenAsMinutesAndSecondsOrWithHours() {
        assertEquals("00:00", PlayerTime.format(0))
        assertEquals("00:05", PlayerTime.format(5_400))
        assertEquals("12:34", PlayerTime.format(754_000))
        assertEquals("1:02:03", PlayerTime.format(3_723_000))
        assertEquals("00:00", PlayerTime.format(-4_000))
    }

    @Test
    fun theBarShowsHowFarThroughTheVideoWeAre() {
        assertEquals(0.25f, SeekMath.fraction(15_000, 60_000), 0.0001f)
        assertEquals(0f, SeekMath.fraction(5_000, 0), 0f)
        assertEquals(1f, SeekMath.fraction(90_000, 60_000), 0f)
        assertEquals(0f, SeekMath.fraction(-5, 60_000), 0f)
    }

    @Test
    fun aTouchOnTheBarIsAPositionAndBack() {
        assertEquals(30_000L, SeekMath.positionAt(0.5f, 60_000))
        assertEquals(60_000L, SeekMath.positionAt(7f, 60_000))
        assertEquals(0L, SeekMath.positionAt(-1f, 60_000))
        assertEquals(0L, SeekMath.positionAt(0.5f, 0))
        assertEquals(0.25f, SeekMath.fractionAt(250f, 1000f), 0f)
        assertEquals(1f, SeekMath.fractionAt(1500f, 1000f), 0f)
        assertEquals(0f, SeekMath.fractionAt(-20f, 1000f), 0f)
        assertEquals(0f, SeekMath.fractionAt(20f, 0f), 0f)
        for (fraction in listOf(0f, 0.1f, 0.5f, 0.99f)) {
            val back = SeekMath.fraction(SeekMath.positionAt(fraction, 600_000), 600_000)
            assertEquals(fraction, back, 0.001f)
        }
    }

    @Test
    fun theStepButtonsStayInsideTheVideo() {
        assertEquals(40_000L, SeekMath.step(50_000, -SeekMath.STEP_MS, 120_000))
        assertEquals(0L, SeekMath.step(4_000, -SeekMath.STEP_MS, 120_000))
        assertEquals(120_000L, SeekMath.step(115_000, SeekMath.STEP_MS, 120_000))
        assertEquals(60_000L, SeekMath.step(50_000, SeekMath.STEP_MS, 0))
        assertEquals(0L, SeekMath.step(4_000, -SeekMath.STEP_MS, 0))
    }

    @Test
    fun theControlsOnlyHideByThemselvesWhileNothingIsHappeningOnThem() {
        assertTrue(ControlsPolicy.shouldAutoHide(isPlaying = true, scrubbing = false, sheetOpen = false))
        assertFalse("paused", ControlsPolicy.shouldAutoHide(isPlaying = false, scrubbing = false, sheetOpen = false))
        assertFalse("scrubbing", ControlsPolicy.shouldAutoHide(isPlaying = true, scrubbing = true, sheetOpen = false))
        assertFalse("a sheet is open", ControlsPolicy.shouldAutoHide(isPlaying = true, scrubbing = false, sheetOpen = true))
        assertEquals(3_000L, ControlsPolicy.AUTO_HIDE_MS)
    }

    @Test
    fun speedsAreLabelledAndTheNearestOneIsFound() {
        assertEquals(listOf("0.25x", "0.5x", "0.75x", "1x", "1.25x", "1.5x", "2x"), PlaybackSpeeds.options.map(PlaybackSpeeds::label))
        assertEquals(3, PlaybackSpeeds.nearestIndex(1f))
        assertEquals(6, PlaybackSpeeds.nearestIndex(2f))
        assertEquals(4, PlaybackSpeeds.nearestIndex(1.2f))
        assertEquals(0, PlaybackSpeeds.nearestIndex(0.1f))
    }

    @Test
    fun repeatSwitchesBetweenOffAndOn() {
        assertEquals(RepeatToggle.ONE, RepeatToggle.next(RepeatToggle.OFF))
        assertEquals(RepeatToggle.OFF, RepeatToggle.next(RepeatToggle.ONE))
        assertEquals("the player's own repeat-all counts as on", RepeatToggle.OFF, RepeatToggle.next(2))
        assertTrue(RepeatToggle.isRepeating(2))
        assertFalse(RepeatToggle.isRepeating(RepeatToggle.OFF))
    }

    @Test
    fun aTrackIsNamedByItsLabelThenItsLanguageThenAFallback() {
        val english = Locale.ENGLISH
        assertEquals("Director's commentary", TrackLabel.name("  Director's commentary ", "fr", english, "Track 2"))
        assertEquals("French", TrackLabel.name(null, "fr", english, "Track 2"))
        assertEquals("English", TrackLabel.name("", "en-GB", english, "Track 2"))
        assertEquals("Track 2", TrackLabel.name(null, "und", english, "Track 2"))
        assertEquals("Track 2", TrackLabel.name(null, null, english, "Track 2"))
        assertEquals("Track 2", TrackLabel.name("   ", "", english, "Track 2"))
    }

    @Test
    fun aSwipeIsShownInWholeSeconds() {
        assertEquals("+12s", SwipeText.delta(12_400))
        assertEquals("-5s", SwipeText.delta(-5_900))
        assertEquals("0s", SwipeText.delta(400))
        assertEquals("0s", SwipeText.delta(-400))
        assertEquals("0s", SwipeText.delta(0))
    }

    @Test
    fun theVolumeIsShownInPercentWithTheRightSpeakerIcon() {
        assertEquals(0, VolumeMath.percent(0, 15))
        assertEquals(40, VolumeMath.percent(6, 15))
        assertEquals(100, VolumeMath.percent(15, 15))
        assertEquals(100, VolumeMath.percent(20, 15))
        assertEquals(0, VolumeMath.percent(5, 0))
        assertEquals(0.4f, VolumeMath.fraction(6, 15), 0.0001f)
        assertEquals(VolumeMath.Level.Off, VolumeMath.level(0, 15))
        assertEquals(VolumeMath.Level.Low, VolumeMath.level(3, 15))
        assertEquals(VolumeMath.Level.High, VolumeMath.level(8, 15))
        assertEquals(VolumeMath.Level.High, VolumeMath.level(15, 15))
    }
}
