package com.femi.gallery.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.femi.gallery.di.ApplicationScope
import com.femi.gallery.domain.player.ProgressAction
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
            dataStore.edit { preferences ->
                val entries = ResumeStore.decode(preferences[KEY_POSITIONS])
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

    private companion object {
        val KEY_POSITIONS = stringPreferencesKey("video_resume_positions")
    }
}
