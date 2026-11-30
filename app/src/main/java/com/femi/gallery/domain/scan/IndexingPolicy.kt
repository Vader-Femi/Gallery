package com.femi.gallery.domain.scan

import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime

enum class IndexingSchedule {
    /** Index new photos whenever the app is used or in the background (when battery is not low). */
    Anytime,

    /** Only index automatically while the device is plugged in. */
    WhileCharging,

    /** Only index automatically overnight (10:00 PM - 6:00 AM). */
    AtNight,

    /** Only index automatically overnight (10:00 PM - 6:00 AM) while plugged in. */
    AtNightWhileCharging,
}

enum class IndexingResumeMode {
    /** Stay paused until the user manually turns indexing back on. */
    UntilITurnItOn,

    /** Automatically resume at the next 10:00 PM. */
    AtTenPm,

    /** Automatically resume 24 hours after pausing. */
    In24Hours,
}

enum class IndexingLiveState {
    PausedUntilManual,
    PausedUntilTime,
    IndexingNow,
    Active,
    WaitingForCharger,
    WaitingForNight,
    WaitingForNightAndCharger,
}

object IndexingPolicy {
    const val NIGHT_START_HOUR = 22
    const val NIGHT_END_HOUR = 6
    const val TWENTY_FOUR_HOURS_MS = 24L * 60 * 60 * 1000L

    val DEFAULT_SCHEDULE = IndexingSchedule.AtNightWhileCharging
    val DEFAULT_RESUME_MODE = IndexingResumeMode.UntilITurnItOn

    fun isInNightWindow(now: LocalTime): Boolean =
        now.hour >= NIGHT_START_HOUR || now.hour < NIGHT_END_HOUR

    fun requiresCharging(schedule: IndexingSchedule): Boolean =
        schedule == IndexingSchedule.WhileCharging || schedule == IndexingSchedule.AtNightWhileCharging

    fun isNightOnly(schedule: IndexingSchedule): Boolean =
        schedule == IndexingSchedule.AtNight || schedule == IndexingSchedule.AtNightWhileCharging

    fun isEffectivelyPaused(
        paused: Boolean,
        resumeAtMillis: Long?,
        nowEpochMillis: Long,
    ): Boolean = paused && (resumeAtMillis == null || nowEpochMillis < resumeAtMillis)

    fun computeResumeAtMillis(
        mode: IndexingResumeMode,
        now: ZonedDateTime,
    ): Long? = when (mode) {
        IndexingResumeMode.UntilITurnItOn -> null
        IndexingResumeMode.AtTenPm -> {
            val targetDate = if (now.toLocalTime().hour < NIGHT_START_HOUR) {
                now.toLocalDate()
            } else {
                now.toLocalDate().plusDays(1)
            }
            targetDate.atTime(NIGHT_START_HOUR, 0).atZone(now.zone).toInstant().toEpochMilli()
        }
        IndexingResumeMode.In24Hours ->
            now.toInstant().toEpochMilli() + TWENTY_FOUR_HOURS_MS
    }

    fun canRunAutomatically(
        paused: Boolean,
        schedule: IndexingSchedule,
        isCharging: Boolean,
        now: LocalTime,
    ): Boolean {
        if (paused) return false
        return when (schedule) {
            IndexingSchedule.Anytime -> true
            IndexingSchedule.WhileCharging -> isCharging
            IndexingSchedule.AtNight -> isInNightWindow(now)
            IndexingSchedule.AtNightWhileCharging -> isCharging && isInNightWindow(now)
        }
    }

    fun liveState(
        paused: Boolean,
        resumeAtMillis: Long?,
        nowEpochMillis: Long,
        schedule: IndexingSchedule,
        isCharging: Boolean,
        isAnyScanRunning: Boolean,
        nowTime: LocalTime,
    ): IndexingLiveState {
        if (isEffectivelyPaused(paused, resumeAtMillis, nowEpochMillis)) {
            return if (resumeAtMillis != null) {
                IndexingLiveState.PausedUntilTime
            } else {
                IndexingLiveState.PausedUntilManual
            }
        }
        if (isAnyScanRunning) return IndexingLiveState.IndexingNow
        return when (schedule) {
            IndexingSchedule.Anytime -> IndexingLiveState.Active
            IndexingSchedule.WhileCharging ->
                if (isCharging) IndexingLiveState.Active else IndexingLiveState.WaitingForCharger
            IndexingSchedule.AtNight ->
                if (isInNightWindow(nowTime)) IndexingLiveState.Active else IndexingLiveState.WaitingForNight
            IndexingSchedule.AtNightWhileCharging -> when {
                isInNightWindow(nowTime) ->
                    if (isCharging) IndexingLiveState.Active else IndexingLiveState.WaitingForCharger
                isCharging -> IndexingLiveState.WaitingForNight
                else -> IndexingLiveState.WaitingForNightAndCharger
            }
        }
    }

    /**
     * Milliseconds to wait before starting a night-only scan from [now]. Returns `0` when already
     * inside the overnight window.
     */
    fun delayUntilNextNightWindowMs(now: LocalDateTime): Long {
        if (isInNightWindow(now.toLocalTime())) return 0L
        val nextStart = now.toLocalDate().atTime(NIGHT_START_HOUR, 0)
        return Duration.between(now, nextStart).toMillis().coerceAtLeast(0L)
    }

    /**
     * Milliseconds left in the current overnight window from [now], or `0` if outside the window.
     */
    fun remainingNightWindowMs(now: LocalDateTime): Long {
        val time = now.toLocalTime()
        if (!isInNightWindow(time)) return 0L
        val endDate = if (time.hour < NIGHT_END_HOUR) now.toLocalDate() else now.toLocalDate().plusDays(1)
        val windowEnd = endDate.atTime(NIGHT_END_HOUR, 0)
        return Duration.between(now, windowEnd).toMillis().coerceAtLeast(0L)
    }

    fun migrateLegacy(
        hasLegacyBackgroundScan: Boolean,
        legacyBackgroundScan: Boolean,
        hasLegacyOnlyCharging: Boolean,
        legacyOnlyCharging: Boolean,
    ): Pair<Boolean, IndexingSchedule> {
        if (!hasLegacyBackgroundScan && !hasLegacyOnlyCharging) {
            return false to DEFAULT_SCHEDULE
        }
        val paused = if (hasLegacyBackgroundScan) !legacyBackgroundScan else false
        val schedule = if (hasLegacyOnlyCharging && legacyOnlyCharging) {
            IndexingSchedule.WhileCharging
        } else {
            IndexingSchedule.Anytime
        }
        return paused to schedule
    }
}
