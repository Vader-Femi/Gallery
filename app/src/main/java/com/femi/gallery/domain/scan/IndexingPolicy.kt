package com.femi.gallery.domain.scan

import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

enum class IndexingSchedule {
    /** Index new photos whenever the app is used or in the background (when battery is not low). */
    Anytime,

    /** Only index automatically while the device is plugged in. */
    WhileCharging,

    /** Only index automatically overnight (10:00 PM - 6:00 AM) while plugged in. */
    AtNightWhileCharging,
}

object IndexingPolicy {
    const val NIGHT_START_HOUR = 22
    const val NIGHT_END_HOUR = 6

    fun isInNightWindow(now: LocalTime): Boolean =
        now.hour >= NIGHT_START_HOUR || now.hour < NIGHT_END_HOUR

    fun requiresCharging(schedule: IndexingSchedule): Boolean =
        schedule != IndexingSchedule.Anytime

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
            IndexingSchedule.AtNightWhileCharging -> isCharging && isInNightWindow(now)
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
        backgroundScan: Boolean,
        scanOnlyWhileCharging: Boolean,
    ): Pair<Boolean, IndexingSchedule> {
        val schedule = if (scanOnlyWhileCharging) {
            IndexingSchedule.WhileCharging
        } else {
            IndexingSchedule.Anytime
        }
        return (!backgroundScan) to schedule
    }
}
