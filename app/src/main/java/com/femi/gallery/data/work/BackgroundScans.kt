package com.femi.gallery.data.work

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.femi.gallery.data.repository.SettingsRepositoryImpl
import com.femi.gallery.domain.repository.SettingsRepository
import com.femi.gallery.domain.scan.IndexingPolicy
import com.femi.gallery.domain.scan.IndexingSchedule
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Puts the background scan job in the system's queue (or takes it out when paused).
 *
 * Two jobs share one worker: one to run as soon as its conditions hold (or when the next night
 * window opens), and one a day, so new photos are read even if the app is not opened.
 * Both wait for the battery not to be low, and for the charger when the chosen schedule requires it.
 */
object BackgroundScans {
    private const val NOW = "library-scan-now"
    private const val DAILY = "library-scan-daily"
    private const val RESUME = "library-scan-resume"

    fun isDeviceCharging(context: Context): Boolean {
        val batteryIntent = context.applicationContext.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
        )
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL ||
            plugged != 0
    }

    fun canRunAutomaticallyNow(
        context: Context,
        settingsRepository: SettingsRepository? = null,
    ): Boolean {
        val repo = settingsRepository ?: SettingsRepositoryImpl(context)
        return IndexingPolicy.canRunAutomatically(
            paused = repo.getIndexingPausedSync(),
            schedule = repo.getIndexingScheduleSync(),
            isCharging = isDeviceCharging(context),
            now = LocalTime.now(),
        )
    }

    /**
     * Brings the queue in line with the settings. With [settingsChanged] the jobs are replaced so their
     * conditions match the new settings; otherwise a job that is already queued is left alone.
     */
    fun update(context: Context, settingsRepository: SettingsRepository? = null, settingsChanged: Boolean = false) {
        val repo = settingsRepository ?: SettingsRepositoryImpl(context)
        val work = WorkManager.getInstance(context.applicationContext)
        if (repo.getIndexingPausedSync()) {
            work.cancelUniqueWork(NOW)
            work.cancelUniqueWork(DAILY)
            val resumeAt = repo.getIndexingResumeAtMillisSync()
            if (resumeAt != null) {
                val delayMs = (resumeAt - System.currentTimeMillis()).coerceAtLeast(0L)
                work.enqueueUniqueWork(
                    RESUME,
                    ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<ResumeIndexingWorker>()
                        .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                        .build(),
                )
            } else {
                work.cancelUniqueWork(RESUME)
            }
            return
        }

        work.cancelUniqueWork(RESUME)

        val schedule = repo.getIndexingScheduleSync()
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .setRequiresCharging(IndexingPolicy.requiresCharging(schedule))
            .build()

        val initialDelayMs = if (schedule == IndexingSchedule.AtNightWhileCharging) {
            IndexingPolicy.delayUntilNextNightWindowMs(LocalDateTime.now())
        } else {
            0L
        }

        val oneTimeBuilder = OneTimeWorkRequestBuilder<ScanWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
        if (initialDelayMs > 0L) {
            oneTimeBuilder.setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
        }

        work.enqueueUniqueWork(
            NOW,
            if (settingsChanged) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            oneTimeBuilder.build(),
        )

        val periodicBuilder = PeriodicWorkRequestBuilder<ScanWorker>(1, TimeUnit.DAYS)
            .setConstraints(constraints)
        if (initialDelayMs > 0L) {
            periodicBuilder.setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
        }

        work.enqueueUniquePeriodicWork(
            DAILY,
            if (settingsChanged) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
            periodicBuilder.build(),
        )
    }
}
