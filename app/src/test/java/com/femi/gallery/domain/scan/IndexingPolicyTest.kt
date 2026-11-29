package com.femi.gallery.domain.scan

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IndexingPolicyTest {

    @Test
    fun nightWindowSpansTenPmToSixAm() {
        assertFalse(IndexingPolicy.isInNightWindow(LocalTime.of(21, 59)))
        assertTrue(IndexingPolicy.isInNightWindow(LocalTime.of(22, 0)))
        assertTrue(IndexingPolicy.isInNightWindow(LocalTime.of(23, 59)))
        assertTrue(IndexingPolicy.isInNightWindow(LocalTime.of(0, 0)))
        assertTrue(IndexingPolicy.isInNightWindow(LocalTime.of(5, 59)))
        assertFalse(IndexingPolicy.isInNightWindow(LocalTime.of(6, 0)))
        assertFalse(IndexingPolicy.isInNightWindow(LocalTime.of(14, 30)))
    }

    @Test
    fun delayUntilNextNightWindowIsZeroInsideWindowAndExactOutside() {
        val day = LocalDate.of(2026, 11, 29)
        assertEquals(0L, IndexingPolicy.delayUntilNextNightWindowMs(LocalDateTime.of(day, LocalTime.of(22, 15))))
        assertEquals(0L, IndexingPolicy.delayUntilNextNightWindowMs(LocalDateTime.of(day, LocalTime.of(3, 0))))
        assertEquals(
            2L * 60 * 60 * 1000,
            IndexingPolicy.delayUntilNextNightWindowMs(LocalDateTime.of(day, LocalTime.of(20, 0))),
        )
        assertEquals(
            16L * 60 * 60 * 1000,
            IndexingPolicy.delayUntilNextNightWindowMs(LocalDateTime.of(day, LocalTime.of(6, 0))),
        )
    }

    @Test
    fun remainingNightWindowHandlesMidnightRollover() {
        val day = LocalDate.of(2026, 11, 29)
        assertEquals(0L, IndexingPolicy.remainingNightWindowMs(LocalDateTime.of(day, LocalTime.of(12, 0))))
        assertEquals(
            8L * 60 * 60 * 1000,
            IndexingPolicy.remainingNightWindowMs(LocalDateTime.of(day, LocalTime.of(22, 0))),
        )
        assertEquals(
            2L * 60 * 60 * 1000,
            IndexingPolicy.remainingNightWindowMs(LocalDateTime.of(day, LocalTime.of(4, 0))),
        )
    }

    @Test
    fun canRunAutomaticallyRespectsPauseScheduleChargingAndNight() {
        val noon = LocalTime.of(12, 0)
        val night = LocalTime.of(23, 30)

        assertFalse(IndexingPolicy.canRunAutomatically(paused = true, IndexingSchedule.Anytime, isCharging = true, now = night))
        assertTrue(IndexingPolicy.canRunAutomatically(paused = false, IndexingSchedule.Anytime, isCharging = false, now = noon))

        assertFalse(IndexingPolicy.canRunAutomatically(paused = false, IndexingSchedule.WhileCharging, isCharging = false, now = night))
        assertTrue(IndexingPolicy.canRunAutomatically(paused = false, IndexingSchedule.WhileCharging, isCharging = true, now = noon))

        assertFalse(IndexingPolicy.canRunAutomatically(paused = false, IndexingSchedule.AtNightWhileCharging, isCharging = true, now = noon))
        assertFalse(IndexingPolicy.canRunAutomatically(paused = false, IndexingSchedule.AtNightWhileCharging, isCharging = false, now = night))
        assertTrue(IndexingPolicy.canRunAutomatically(paused = false, IndexingSchedule.AtNightWhileCharging, isCharging = true, now = night))
    }

    @Test
    fun migrateLegacyPreservesPreviousIntent() {
        assertEquals(false to IndexingSchedule.Anytime, IndexingPolicy.migrateLegacy(backgroundScan = true, scanOnlyWhileCharging = false))
        assertEquals(false to IndexingSchedule.WhileCharging, IndexingPolicy.migrateLegacy(backgroundScan = true, scanOnlyWhileCharging = true))
        assertEquals(true to IndexingSchedule.Anytime, IndexingPolicy.migrateLegacy(backgroundScan = false, scanOnlyWhileCharging = false))
        assertEquals(true to IndexingSchedule.WhileCharging, IndexingPolicy.migrateLegacy(backgroundScan = false, scanOnlyWhileCharging = true))
    }
}
