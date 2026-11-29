package com.femi.gallery.data.work

import android.os.SystemClock
import com.femi.gallery.core.lifecycle.AppForeground
import com.femi.gallery.domain.repository.ClipIndexRepository
import com.femi.gallery.domain.repository.ColorIndexRepository
import com.femi.gallery.domain.repository.LabelIndexRepository
import com.femi.gallery.domain.repository.LocationRepository
import com.femi.gallery.domain.repository.TextIndexRepository
import com.femi.gallery.domain.scan.ScanWaitPlan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runs the library scans (places, text, colours, labels, and what photos show) for a background job and waits for them. The
 * scans themselves live in the app and keep their own progress; this only starts them, which does
 * nothing for a scan that is already running or has nothing new to read, and keeps the job alive for as
 * long as they work.
 */
@Singleton
class BackgroundScanRunner @Inject constructor(
    private val locations: LocationRepository,
    private val text: TextIndexRepository,
    private val colors: ColorIndexRepository,
    private val labels: LabelIndexRepository,
    private val clip: ClipIndexRepository,
    private val faces: com.femi.gallery.domain.repository.FaceIndexRepository,
) {
    enum class Outcome {
        /** Every scan finished. */
        Finished,

        /** The time ran out with scans still working; they were stopped and will carry on in the next run. */
        TimeUp,
    }

    fun startAll() {
        locations.startScan()
        text.startScan()
        colors.startScan()
        labels.startScan()
        clip.startScan()
        faces.startScan()
    }

    fun stopAll() {
        locations.stopScan()
        text.stopScan()
        colors.stopScan()
        labels.stopScan()
        clip.stopScan()
        faces.stopScan()
    }

    suspend fun run(limitMs: Long, onProgress: suspend (scanned: Int, total: Int) -> Unit = { _, _ -> }): Outcome {
        startAll()

        val startedAt = SystemClock.elapsedRealtime()
        try {
            while (true) {
                val running = locations.isRunning || text.isRunning || colors.isRunning || labels.isRunning || clip.isRunning || faces.isRunning

                val scanned = text.scan.value.scanned + colors.scan.value.scanned + labels.scan.value.scanned + locations.scan.value.scanned +
                    clip.scan.value.scanned + faces.scan.value.scanned
                val total = text.scan.value.total + colors.scan.value.total + labels.scan.value.total + locations.scan.value.total + clip.scan.value.total +
                    faces.scan.value.total
                if (total > 0) {
                    onProgress(scanned, total)
                }

                when (ScanWaitPlan.next(running, SystemClock.elapsedRealtime() - startedAt, limitMs)) {
                    ScanWaitPlan.Step.Done -> return Outcome.Finished
                    ScanWaitPlan.Step.GiveUp -> {
                        stopWhenNobodyIsWatching()
                        return Outcome.TimeUp
                    }
                    ScanWaitPlan.Step.Wait -> delay(POLL_MS)
                }
            }
        } catch (e: CancellationException) {
            // The system ended the job (low battery, the charger was unplugged, the person turned it off).
            stopWhenNobodyIsWatching()
            throw e
        }
    }

    /** A scan the person is watching in the app carries on; only scans that were left running in the background stop. */
    private fun stopWhenNobodyIsWatching() {
        if (AppForeground.isInForeground) return
        stopAll()
    }

    private companion object {
        const val POLL_MS = 1_000L
    }
}
