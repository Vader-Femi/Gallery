package com.femi.gallery.domain.repository

/** Where the person stopped watching each video, for "continue where you left off". On this phone only. */
interface VideoResumeRepository {
    /** The remembered position of the video with this [key] (its address), or null. */
    suspend fun saved(key: String): Long?

    /**
     * The player reports where it is: the position is saved, forgotten (the video was finished) or left alone, by
     * [com.femi.gallery.domain.player.ResumePolicy.onProgress]. It carries on if the screen goes straight away.
     */
    fun report(key: String, positionMs: Long, durationMs: Long)

    /** Forgets the position of the video with this [key]. */
    fun clear(key: String)
}
