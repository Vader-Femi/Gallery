package com.femi.gallery.domain.player

/** What opening a video that was not finished does: the "Resume playback" setting. */
enum class ResumeMode {
    /** Ask each time (the default). */
    Ask,

    /** Carry on from where it stopped, without asking. */
    Continue,

    /** Play from the start, without asking. */
    StartOver,
}

/** What to do when a video is opened. */
sealed interface ResumeDecision {
    /** Open the player at [startMs]. */
    data class Play(val startMs: Long) : ResumeDecision

    /** Ask whether to carry on from [savedMs]; [startMs] is where the player would otherwise start. */
    data class Ask(val savedMs: Long, val startMs: Long) : ResumeDecision
}

/** What leaving a video at some position does to what is remembered about it. */
sealed interface ProgressAction {
    data class Save(val positionMs: Long) : ProgressAction
    data object Clear : ProgressAction
    data object Ignore : ProgressAction
}

/** The rules of "continue where you left off", with no Android in them. */
object ResumePolicy {
    /** The first and the last few seconds of a video do not count as having started or as not being finished. */
    const val EDGE_MS = 5_000L

    /**
     * What to do with the position the player reports (when it pauses, leaves, or on its regular check): a position in
     * the middle is saved; one at the end means the video was finished, so it is forgotten; one in the first seconds,
     * or with no known length, changes nothing (opening a video and leaving at once must not erase what was saved).
     */
    fun onProgress(positionMs: Long, durationMs: Long): ProgressAction = when {
        durationMs <= 0L -> ProgressAction.Ignore
        positionMs < EDGE_MS -> ProgressAction.Ignore
        positionMs >= durationMs - EDGE_MS -> ProgressAction.Clear
        else -> ProgressAction.Save(positionMs)
    }

    /**
     * What to do when a video is opened with [savedMs] remembered (null for none) and the player about to start at
     * [startMs] (more than zero when the person was already watching the small player in the viewer, who then carries on
     * from there and is not asked).
     */
    fun decide(mode: ResumeMode, savedMs: Long?, startMs: Long): ResumeDecision {
        if (savedMs == null || startMs >= EDGE_MS) return ResumeDecision.Play(startMs)
        return when (mode) {
            ResumeMode.Ask -> ResumeDecision.Ask(savedMs, startMs)
            ResumeMode.Continue -> ResumeDecision.Play(savedMs)
            ResumeMode.StartOver -> ResumeDecision.Play(startMs)
        }
    }
}
