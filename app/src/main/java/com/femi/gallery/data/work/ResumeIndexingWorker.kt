package com.femi.gallery.data.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.femi.gallery.core.lifecycle.AppForeground
import com.femi.gallery.domain.repository.SettingsRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Unpauses indexing when the user's chosen timer (10:00 PM or 24 hours) expires, then restores
 * background scan scheduling according to the saved schedule.
 */
class ResumeIndexingWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun settingsRepository(): SettingsRepository
        fun runner(): BackgroundScanRunner
    }

    override suspend fun doWork(): Result {
        val deps = EntryPointAccessors.fromApplication(applicationContext, Dependencies::class.java)
        val settings = deps.settingsRepository()
        val resumed = settings.resumeIndexingIfExpired(System.currentTimeMillis())
        if (resumed) {
            Log.i(TAG, "Auto-resumed indexing after scheduled pause")
            BackgroundScans.update(applicationContext, settings, settingsChanged = true)
            if (AppForeground.isInForeground && BackgroundScans.canRunAutomaticallyNow(applicationContext, settings)) {
                deps.runner().startAll()
            }
        }
        return Result.success()
    }

    private companion object {
        const val TAG = "ResumeIndexingWorker"
    }
}
