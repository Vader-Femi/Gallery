package com.femi.gallery.domain.scan

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IndexingPolicyTest {

    @Test
    fun defaultsUseNightWhileChargingAndManualResume() {
        assertEquals(IndexingSchedule.AtNightWhileCharging, IndexingPolicy.DEFAULT_SCHEDULE)
        assertEquals(IndexingResumeMode.UntilITurnItOn, IndexingPolicy.DEFAULT_RESUME_MODE)
    }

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
    fun computeResumeAtMillisHandlesAllModesAndPastTenPm() {
        val day = LocalDate.of(2026, 11, 29)
        val morning = ZonedDateTime.of(day, LocalTime.of(9, 10), ZoneOffset.UTC)
        val lateNight = ZonedDateTime.of(day, LocalTime.of(22, 30), ZoneOffset.UTC)

        assertNull(IndexingPolicy.computeResumeAtMillis(IndexingResumeMode.UntilITurnItOn, morning))
        assertEquals(
            ZonedDateTime.of(day, LocalTime.of(22, 0), ZoneOffset.UTC).toInstant().toEpochMilli(),
            IndexingPolicy.computeResumeAtMillis(IndexingResumeMode.AtTenPm, morning),
        )
        assertEquals(
            ZonedDateTime.of(day.plusDays(1), LocalTime.of(22, 0), ZoneOffset.UTC).toInstant().toEpochMilli(),
            IndexingPolicy.computeResumeAtMillis(IndexingResumeMode.AtTenPm, lateNight),
        )
        assertEquals(
            morning.toInstant().toEpochMilli() + IndexingPolicy.TWENTY_FOUR_HOURS_MS,
            IndexingPolicy.computeResumeAtMillis(IndexingResumeMode.In24Hours, morning),
        )
    }

    @Test
    fun effectivelyPausedExpiresAtDeadline() {
        assertTrue(IndexingPolicy.isEffectivelyPaused(paused = true, resumeAtMillis = null, nowEpochMillis = 5_000L))
        assertTrue(IndexingPolicy.isEffectivelyPaused(paused = true, resumeAtMillis = 10_000L, nowEpochMillis = 9_999L))
        assertFalse(IndexingPolicy.isEffectivelyPaused(paused = true, resumeAtMillis = 10_000L, nowEpochMillis = 10_000L))
        assertFalse(IndexingPolicy.isEffectivelyPaused(paused = false, resumeAtMillis = 10_000L, nowEpochMillis = 1_000L))
    }

    @Test
    fun liveStateReflectsPauseRunningAndWaitingStates() {
        val noon = LocalTime.of(12, 0)
        val night = LocalTime.of(23, 0)

        assertEquals(
            IndexingLiveState.PausedUntilManual,
            IndexingPolicy.liveState(
                paused = true,
                resumeAtMillis = null,
                nowEpochMillis = 1_000L,
                schedule = IndexingSchedule.AtNightWhileCharging,
                isCharging = false,
                isAnyScanRunning = false,
                nowTime = noon,
            ),
        )
        assertEquals(
            IndexingLiveState.PausedUntilTime,
            IndexingPolicy.liveState(
                paused = true,
                resumeAtMillis = 5_000L,
                nowEpochMillis = 1_000L,
                schedule = IndexingSchedule.AtNightWhileCharging,
                isCharging = false,
                isAnyScanRunning = false,
                nowTime = noon,
            ),
        )
        assertEquals(
            IndexingLiveState.IndexingNow,
            IndexingPolicy.liveState(
                paused = false,
                resumeAtMillis = null,
                nowEpochMillis = 1_000L,
                schedule = IndexingSchedule.AtNightWhileCharging,
                isCharging = true,
                isAnyScanRunning = true,
                nowTime = night,
            ),
        )
        assertEquals(
            IndexingLiveState.WaitingForNightAndCharger,
            IndexingPolicy.liveState(
                paused = false,
                resumeAtMillis = null,
                nowEpochMillis = 1_000L,
                schedule = IndexingSchedule.AtNightWhileCharging,
                isCharging = false,
                isAnyScanRunning = false,
                nowTime = noon,
            ),
        )
        assertEquals(
            IndexingLiveState.WaitingForNight,
            IndexingPolicy.liveState(
                paused = false,
                resumeAtMillis = null,
                nowEpochMillis = 1_000L,
                schedule = IndexingSchedule.AtNightWhileCharging,
                isCharging = true,
                isAnyScanRunning = false,
                nowTime = noon,
            ),
        )
        assertEquals(
            IndexingLiveState.WaitingForCharger,
            IndexingPolicy.liveState(
                paused = false,
                resumeAtMillis = null,
                nowEpochMillis = 1_000L,
                schedule = IndexingSchedule.AtNightWhileCharging,
                isCharging = false,
                isAnyScanRunning = false,
                nowTime = night,
            ),
        )
        assertEquals(
            IndexingLiveState.Active,
            IndexingPolicy.liveState(
                paused = false,
                resumeAtMillis = null,
                nowEpochMillis = 1_000L,
                schedule = IndexingSchedule.AtNightWhileCharging,
                isCharging = true,
                isAnyScanRunning = false,
                nowTime = night,
            ),
        )
        assertEquals(
            IndexingLiveState.WaitingForNight,
            IndexingPolicy.liveState(
                paused = false,
                resumeAtMillis = null,
                nowEpochMillis = 1_000L,
                schedule = IndexingSchedule.AtNight,
                isCharging = true,
                isAnyScanRunning = false,
                nowTime = noon,
            ),
        )
        assertEquals(
            IndexingLiveState.WaitingForNight,
            IndexingPolicy.liveState(
                paused = false,
                resumeAtMillis = null,
                nowEpochMillis = 1_000L,
                schedule = IndexingSchedule.AtNight,
                isCharging = false,
                isAnyScanRunning = false,
                nowTime = noon,
            ),
        )
        assertEquals(
            IndexingLiveState.Active,
            IndexingPolicy.liveState(
                paused = false,
                resumeAtMillis = null,
                nowEpochMillis = 1_000L,
                schedule = IndexingSchedule.AtNight,
                isCharging = false,
                isAnyScanRunning = false,
                nowTime = night,
            ),
        )
    }

    @Test
    fun requiresChargingAndIsNightOnlyReflectEachSchedule() {
        assertFalse(IndexingPolicy.requiresCharging(IndexingSchedule.Anytime))
        assertTrue(IndexingPolicy.requiresCharging(IndexingSchedule.WhileCharging))
        assertFalse(IndexingPolicy.requiresCharging(IndexingSchedule.AtNight))
        assertTrue(IndexingPolicy.requiresCharging(IndexingSchedule.AtNightWhileCharging))

        assertFalse(IndexingPolicy.isNightOnly(IndexingSchedule.Anytime))
        assertFalse(IndexingPolicy.isNightOnly(IndexingSchedule.WhileCharging))
        assertTrue(IndexingPolicy.isNightOnly(IndexingSchedule.AtNight))
        assertTrue(IndexingPolicy.isNightOnly(IndexingSchedule.AtNightWhileCharging))
    }

    @Test
    fun canRunAutomaticallyRespectsPauseScheduleChargingAndNight() {
        val noon = LocalTime.of(12, 0)
        val night = LocalTime.of(23, 30)

        assertFalse(IndexingPolicy.canRunAutomatically(paused = true, IndexingSchedule.Anytime, isCharging = true, now = night))
        assertTrue(IndexingPolicy.canRunAutomatically(paused = false, IndexingSchedule.Anytime, isCharging = false, now = noon))

        assertFalse(IndexingPolicy.canRunAutomatically(paused = false, IndexingSchedule.WhileCharging, isCharging = false, now = night))
        assertTrue(IndexingPolicy.canRunAutomatically(paused = false, IndexingSchedule.WhileCharging, isCharging = true, now = noon))

        assertFalse(IndexingPolicy.canRunAutomatically(paused = false, IndexingSchedule.AtNight, isCharging = true, now = noon))
        assertFalse(IndexingPolicy.canRunAutomatically(paused = false, IndexingSchedule.AtNight, isCharging = false, now = noon))
        assertTrue(IndexingPolicy.canRunAutomatically(paused = false, IndexingSchedule.AtNight, isCharging = false, now = night))
        assertTrue(IndexingPolicy.canRunAutomatically(paused = false, IndexingSchedule.AtNight, isCharging = true, now = night))

        assertFalse(IndexingPolicy.canRunAutomatically(paused = false, IndexingSchedule.AtNightWhileCharging, isCharging = true, now = noon))
        assertFalse(IndexingPolicy.canRunAutomatically(paused = false, IndexingSchedule.AtNightWhileCharging, isCharging = false, now = night))
        assertTrue(IndexingPolicy.canRunAutomatically(paused = false, IndexingSchedule.AtNightWhileCharging, isCharging = true, now = night))
    }

    @Test
    fun migrateLegacyUsesNightDefaultOnFreshInstallAndPreservesExplicitLegacyValues() {
        val fresh = IndexingPolicy.migrateLegacy(
            hasLegacyBackgroundScan = false,
            legacyBackgroundScan = true,
            hasLegacyOnlyCharging = false,
            legacyOnlyCharging = false,
        )
        assertEquals(false to IndexingSchedule.AtNightWhileCharging, fresh)

        val explicitAnytime = IndexingPolicy.migrateLegacy(
            hasLegacyBackgroundScan = true,
            legacyBackgroundScan = true,
            hasLegacyOnlyCharging = true,
            legacyOnlyCharging = false,
        )
        assertEquals(false to IndexingSchedule.Anytime, explicitAnytime)

        val explicitCharging = IndexingPolicy.migrateLegacy(
            hasLegacyBackgroundScan = true,
            legacyBackgroundScan = true,
            hasLegacyOnlyCharging = true,
            legacyOnlyCharging = true,
        )
        assertEquals(false to IndexingSchedule.WhileCharging, explicitCharging)

        val explicitDisabled = IndexingPolicy.migrateLegacy(
            hasLegacyBackgroundScan = true,
            legacyBackgroundScan = false,
            hasLegacyOnlyCharging = false,
            legacyOnlyCharging = false,
        )
        assertEquals(true to IndexingSchedule.Anytime, explicitDisabled)
    }
}
