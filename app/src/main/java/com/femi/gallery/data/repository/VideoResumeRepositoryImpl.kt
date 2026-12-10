package com.femi.gallery.data.repository

import android.content.Context
import android.provider.MediaStore
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.femi.gallery.di.ApplicationScope
import com.femi.gallery.domain.player.ProgressAction
import com.femi.gallery.domain.player.ResumeKeys
import com.femi.gallery.domain.player.ResumePolicy
import com.femi.gallery.domain.player.ResumeStore
import com.femi.gallery.domain.repository.VideoResumeRepository
import com.femi.gallery.presentation.settings.dataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Where each video stopped, kept in the app's settings store as one piece of text (see [ResumeStore]); nothing leaves
 * the phone. [report] and [clear] run in the application's scope, so a position written as the player closes is not
 * lost with the screen.
 */
@Singleton
class VideoResumeRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:ApplicationScope private val scope: CoroutineScope,
) : VideoResumeRepository {

    private val dataStore = context.dataStore

    override suspend fun saved(key: String): Long? =
        ResumeStore.find(ResumeStore.decode(dataStore.data.first()[KEY_POSITIONS]), key)?.positionMs

    override fun report(key: String, positionMs: Long, durationMs: Long) {
        val action = ResumePolicy.onProgress(positionMs, durationMs)
        if (action == ProgressAction.Ignore) return
        scope.launch {
            pruneDeletedOnce()
            dataStore.edit { preferences ->
                val entries = ResumeStore.decode(preferences[KEY_POSITIONS])
                // A position that has hardly moved is not written again (the file is rewritten whole each time).
                if (action is ProgressAction.Save && !ResumeStore.isSignificantChange(ResumeStore.find(entries, key)?.positionMs, action.positionMs)) {
                    return@edit
                }
                val updated = when (action) {
                    is ProgressAction.Save -> ResumeStore.put(entries, key, action.positionMs, System.currentTimeMillis())
                    ProgressAction.Clear -> ResumeStore.remove(entries, key)
                    ProgressAction.Ignore -> entries
                }
                preferences[KEY_POSITIONS] = ResumeStore.encode(updated)
            }
        }
    }

    override fun clear(key: String) {
        scope.launch {
            dataStore.edit { preferences ->
                preferences[KEY_POSITIONS] = ResumeStore.encode(ResumeStore.remove(ResumeStore.decode(preferences[KEY_POSITIONS]), key))
            }
        }
    }

    @Volatile
    private var prunedThisRun = false

    /**
     * Forgets the positions of videos that are gone from the phone (deleted here or in another app), once each time the
     * app runs, the first time a position is written. It asks the media store which of the remembered videos still
     * exist; if that gives no answer (no permission, an error) nothing is forgotten.
     */
    private suspend fun pruneDeletedOnce() {
        if (prunedThisRun) return
        prunedThisRun = true
        runCatching {
            val ids = ResumeStore.decode(dataStore.data.first()[KEY_POSITIONS]).mapNotNull { ResumeKeys.videoId(it.key) }.distinct()
            if (ids.isEmpty()) return
            val existing = existingVideoIds(ids)
            // An empty answer for ids that were asked about cannot be told from a failure: leave everything.
            if (existing.isEmpty()) return
            dataStore.edit { preferences ->
                val entries = ResumeStore.decode(preferences[KEY_POSITIONS])
                val kept = ResumeStore.withoutDeleted(entries, existing)
                if (kept.size != entries.size) preferences[KEY_POSITIONS] = ResumeStore.encode(kept)
            }
        }
    }

    private fun existingVideoIds(ids: List<Long>): Set<Long> {
        val found = HashSet<Long>()
        ids.chunked(500).forEach { chunk ->
            val selection = "${MediaStore.Video.Media._ID} IN (${chunk.joinToString(",") { "?" }})"
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Video.Media._ID),
                selection,
                chunk.map { it.toString() }.toTypedArray(),
                null,
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                while (cursor.moveToNext()) found += cursor.getLong(idColumn)
            }
        }
        return found
    }

    private companion object {
        val KEY_POSITIONS = stringPreferencesKey("video_resume_positions")
    }
}
