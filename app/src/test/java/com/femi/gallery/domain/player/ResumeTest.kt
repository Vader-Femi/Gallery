package com.femi.gallery.domain.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResumeTest {

    private val length = 600_000L

    @Test
    fun aPositionInTheMiddleIsSaved() {
        assertEquals(ProgressAction.Save(123_000), ResumePolicy.onProgress(123_000, length))
        assertEquals(ProgressAction.Save(5_000), ResumePolicy.onProgress(5_000, length))
        assertEquals(ProgressAction.Save(594_999), ResumePolicy.onProgress(594_999, length))
    }

    @Test
    fun theEndMeansFinishedSoItIsForgotten() {
        assertEquals(ProgressAction.Clear, ResumePolicy.onProgress(595_000, length))
        assertEquals(ProgressAction.Clear, ResumePolicy.onProgress(length, length))
    }

    @Test
    fun theFirstSecondsAndAnUnknownLengthChangeNothing() {
        assertEquals(ProgressAction.Ignore, ResumePolicy.onProgress(0, length))
        assertEquals(ProgressAction.Ignore, ResumePolicy.onProgress(4_999, length))
        assertEquals(ProgressAction.Ignore, ResumePolicy.onProgress(50_000, 0))
        assertEquals(ProgressAction.Ignore, ResumePolicy.onProgress(50_000, -1))
    }

    @Test
    fun aVeryShortVideoIsNeverSavedHalfWay() {
        assertEquals(ProgressAction.Ignore, ResumePolicy.onProgress(3_000, 8_000))
        assertEquals(ProgressAction.Clear, ResumePolicy.onProgress(5_000, 8_000))
    }

    @Test
    fun theSettingDecidesWhetherToAskContinueOrStartOver() {
        assertEquals(ResumeDecision.Ask(90_000, 0), ResumePolicy.decide(ResumeMode.Ask, 90_000, 0))
        assertEquals(ResumeDecision.Play(90_000), ResumePolicy.decide(ResumeMode.Continue, 90_000, 0))
        assertEquals(ResumeDecision.Play(0), ResumePolicy.decide(ResumeMode.StartOver, 90_000, 0))
    }

    @Test
    fun nothingSavedOrAlreadyPartWayInMeansNoQuestion() {
        for (mode in ResumeMode.entries) {
            assertEquals("$mode, nothing saved", ResumeDecision.Play(0), ResumePolicy.decide(mode, null, 0))
            assertEquals("$mode, watching already", ResumeDecision.Play(42_000), ResumePolicy.decide(mode, 90_000, 42_000))
        }
        assertEquals("a few seconds in does not count as watching", ResumeDecision.Ask(90_000, 3_000), ResumePolicy.decide(ResumeMode.Ask, 90_000, 3_000))
    }

    @Test
    fun theDefaultIsToAsk() {
        assertEquals(ResumeMode.Ask, ResumeMode.entries.first())
    }

    @Test
    fun entriesSurviveAWriteAndARead() {
        val entries = listOf(ResumeEntry("content://media/external/video/media/7", 123_456, 1_700_000_000_000), ResumeEntry("a b\tc", 5_000, 2))
        val decoded = ResumeStore.decode(ResumeStore.encode(entries))
        assertEquals("a key with a tab in it is the last field and keeps everything after the second tab", entries[0], decoded[0])
        assertEquals(ResumeEntry("a b\tc", 5_000, 2), decoded[1])
    }

    @Test
    fun damagedLinesAreSkippedAndTheRestSurvive() {
        val text = "garbage\n100\t5\tgood\nabc\t5\tbad\n-4\t5\tnegative\n100\t5\t\n200\t6\talso-good"
        assertEquals(listOf("good", "also-good"), ResumeStore.decode(text).map { it.key })
        assertTrue(ResumeStore.decode(null).isEmpty())
        assertTrue(ResumeStore.decode("").isEmpty())
    }

    @Test
    fun aNewPositionReplacesTheOldOneAndComesFirst() {
        var entries = ResumeStore.put(emptyList(), "a", 10_000, 1)
        entries = ResumeStore.put(entries, "b", 20_000, 2)
        entries = ResumeStore.put(entries, "a", 30_000, 3)
        assertEquals(listOf("a", "b"), entries.map { it.key })
        assertEquals(30_000L, ResumeStore.find(entries, "a")?.positionMs)
        assertNull(ResumeStore.find(entries, "zzz"))
    }

    @Test
    fun theOldestEntriesFallOffAtTheCap() {
        var entries = emptyList<ResumeEntry>()
        for (i in 1..(ResumeStore.MAX_ENTRIES + 5)) entries = ResumeStore.put(entries, "v$i", 10_000L * i, i.toLong())
        assertEquals(ResumeStore.MAX_ENTRIES, entries.size)
        assertEquals("v${ResumeStore.MAX_ENTRIES + 5}", entries.first().key)
        assertNull(ResumeStore.find(entries, "v1"))
    }

    @Test
    fun removingForgetsOnlyThatVideo() {
        val entries = ResumeStore.put(ResumeStore.put(emptyList(), "a", 10_000, 1), "b", 20_000, 2)
        assertEquals(listOf("b"), ResumeStore.remove(entries, "a").map { it.key })
        assertEquals(entries, ResumeStore.remove(entries, "zzz"))
    }

    @Test
    fun aGalleryVideoKeyHasItsMediaId() {
        assertEquals(123L, ResumeKeys.videoId("content://media/external/video/media/123"))
        assertEquals(7L, ResumeKeys.videoId("content://media/external_primary/video/media/7?foo=bar"))
        assertNull(ResumeKeys.videoId("content://media/external/images/media/123"))
        assertNull(ResumeKeys.videoId("content://com.other.provider/video/clip.mp4"))
        assertNull(ResumeKeys.videoId("content://media/external/video/media/abc"))
        assertNull(ResumeKeys.videoId(""))
    }

    @Test
    fun entriesOfVideosThatAreGoneAreDroppedAndUnknownKeysAreLeftAlone() {
        val entries = listOf(
            ResumeEntry("content://media/external/video/media/1", 10_000, 1),
            ResumeEntry("content://media/external/video/media/2", 20_000, 2),
            ResumeEntry("something else", 30_000, 3),
        )
        val kept = ResumeStore.withoutDeleted(entries, existingIds = setOf(2L))
        assertEquals(listOf("content://media/external/video/media/2", "something else"), kept.map { it.key })
        assertEquals(entries, ResumeStore.withoutDeleted(entries, setOf(1L, 2L, 3L)))
    }

    @Test
    fun aPositionThatBarelyMovedIsNotWrittenAgain() {
        assertTrue(ResumeStore.isSignificantChange(null, 40_000))
        assertTrue(ResumeStore.isSignificantChange(40_000, 42_000))
        assertTrue(ResumeStore.isSignificantChange(40_000, 10_000))
        assertTrue(!ResumeStore.isSignificantChange(40_000, 41_999))
        assertTrue(!ResumeStore.isSignificantChange(40_000, 40_000))
        assertTrue(!ResumeStore.isSignificantChange(40_000, 38_500))
    }
}
