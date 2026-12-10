package com.femi.gallery.domain.player

/** Where a video stopped: its [key] (its address), the [positionMs] and when that was written down. */
data class ResumeEntry(val key: String, val positionMs: Long, val savedAt: Long)

/**
 * The remembered positions as one piece of text for the settings store, newest first and at most [MAX_ENTRIES]: one line
 * for each, `position TAB savedAt TAB key`. Lines that do not read are skipped, so a damaged value costs the entries it
 * touches and nothing more.
 */
object ResumeStore {
    const val MAX_ENTRIES = 200

    fun decode(text: String?): List<ResumeEntry> {
        if (text.isNullOrEmpty()) return emptyList()
        return text.lineSequence().mapNotNull { line ->
            val parts = line.split('\t', limit = 3)
            if (parts.size != 3 || parts[2].isEmpty()) return@mapNotNull null
            val position = parts[0].toLongOrNull() ?: return@mapNotNull null
            val savedAt = parts[1].toLongOrNull() ?: return@mapNotNull null
            if (position < 0L) return@mapNotNull null
            ResumeEntry(key = parts[2], positionMs = position, savedAt = savedAt)
        }.toList()
    }

    fun encode(entries: List<ResumeEntry>): String =
        entries.joinToString("\n") { "${it.positionMs}\t${it.savedAt}\t${it.key}" }

    fun find(entries: List<ResumeEntry>, key: String): ResumeEntry? = entries.firstOrNull { it.key == key }

    /** [entries] with [key] set to [positionMs] (replacing what was there) as the newest, and the oldest dropped over the cap. */
    fun put(entries: List<ResumeEntry>, key: String, positionMs: Long, savedAt: Long): List<ResumeEntry> =
        (listOf(ResumeEntry(key, positionMs, savedAt)) + entries.filterNot { it.key == key }).take(MAX_ENTRIES)

    fun remove(entries: List<ResumeEntry>, key: String): List<ResumeEntry> = entries.filterNot { it.key == key }

    /** A saved position is only rewritten when it moved by this much (a pause right after a save changes nothing). */
    const val MIN_CHANGE_MS = 2_000L

    /** Whether [newMs] differs enough from what is saved ([oldMs], or null for nothing) to be worth writing. */
    fun isSignificantChange(oldMs: Long?, newMs: Long): Boolean = oldMs == null || kotlin.math.abs(newMs - oldMs) >= MIN_CHANGE_MS

    /**
     * The entries of [entries] that are still worth keeping: those whose video is in [existingIds], and those whose key
     * is not a gallery video address at all (those are left alone rather than guessed at).
     */
    fun withoutDeleted(entries: List<ResumeEntry>, existingIds: Set<Long>): List<ResumeEntry> =
        entries.filter { entry -> ResumeKeys.videoId(entry.key)?.let { it in existingIds } ?: true }
}

/** The key of a gallery video is its address, `content://media/external/video/media/<id>`. */
object ResumeKeys {
    private val pattern = Regex("""/video/media/(\d+)(?:[/?#].*)?$""")

    /** The media id in a gallery video's address, or null for any other address. */
    fun videoId(key: String): Long? = pattern.find(key)?.groupValues?.get(1)?.toLongOrNull()
}
