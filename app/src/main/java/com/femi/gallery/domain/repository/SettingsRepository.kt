package com.femi.gallery.domain.repository

import com.femi.gallery.domain.clip.ClipNormalization
import com.femi.gallery.domain.mirror.AlbumSortOption
import com.femi.gallery.domain.model.SlideshowSpeed
import com.femi.gallery.domain.player.ResumeMode
import com.femi.gallery.domain.scan.IndexingResumeMode
import com.femi.gallery.domain.scan.IndexingSchedule
import com.femi.gallery.presentation.pictures.TimelineZoom
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val themeMode: Flow<Int>
    val autoplayVideos: Flow<Boolean>
    val muteVideos: Flow<Boolean>
    val playAudioInBackground: Flow<Boolean>
    val indexingPaused: Flow<Boolean>
    val indexingSchedule: Flow<IndexingSchedule>
    val indexingResumeMode: Flow<IndexingResumeMode>
    val indexingResumeAtMillis: Flow<Long?>
    val slideshowSpeed: Flow<SlideshowSpeed>

    /** What opening a video that was not finished does (ask, continue, start over). */
    val videoResumeMode: Flow<ResumeMode>
    val slideshowShuffle: Flow<Boolean>
    val slideshowMusicEnabled: Flow<Boolean>
    val slideshowMusicTrack: Flow<com.femi.gallery.domain.model.SlideshowMusicTrack>
    val slideshowCustomMusicUri: Flow<String?>
    val slideshowCustomMusicName: Flow<String?>
    val timelineZoom: Flow<TimelineZoom>
    val semanticSearch: Flow<Boolean>
    /** Whether faces are looked for in the photos, to group them by person (on this phone only). */
    val faceRecognition: Flow<Boolean>
    val semanticSearchStrictness: Flow<SemanticSearchStrictness>
    val clipNormalization: Flow<ClipNormalization>
    val albumSortOption: Flow<AlbumSortOption>
    val hiddenAlbums: Flow<Set<String>>
    val privateSharing: Flow<Boolean>
    val expressiveHaptics: Flow<Boolean>

    suspend fun setThemeMode(mode: Int)
    suspend fun setAutoplayVideos(enabled: Boolean)
    suspend fun setMuteVideos(enabled: Boolean)
    suspend fun setPlayAudioInBackground(enabled: Boolean)
    suspend fun setIndexingPaused(paused: Boolean)
    suspend fun setIndexingSchedule(schedule: IndexingSchedule)
    suspend fun setIndexingResumeMode(mode: IndexingResumeMode)
    suspend fun resumeIndexingIfExpired(nowMillis: Long = System.currentTimeMillis()): Boolean
    suspend fun setSlideshowSpeed(speed: SlideshowSpeed)

    suspend fun setVideoResumeMode(mode: ResumeMode)
    suspend fun setSlideshowShuffle(enabled: Boolean)
    suspend fun setSlideshowMusicEnabled(enabled: Boolean)
    suspend fun setSlideshowMusicTrack(track: com.femi.gallery.domain.model.SlideshowMusicTrack)
    suspend fun setSlideshowCustomMusic(uri: String?, name: String?)
    suspend fun setTimelineZoom(zoom: TimelineZoom)
    suspend fun setSemanticSearch(enabled: Boolean)
    suspend fun setFaceRecognition(enabled: Boolean)
    suspend fun setSemanticSearchStrictness(strictness: SemanticSearchStrictness)
    suspend fun setClipNormalization(normalization: ClipNormalization)
    suspend fun setAlbumSortOption(option: AlbumSortOption)
    suspend fun setHiddenAlbums(albums: Set<String>)
    suspend fun setPrivateSharing(enabled: Boolean)
    suspend fun setExpressiveHaptics(enabled: Boolean)

    // For synchronous reads if absolutely necessary during init
    fun getThemeModeSync(): Int
    fun getSemanticSearchSync(): Boolean
    fun getIndexingPausedSync(): Boolean
    fun getIndexingScheduleSync(): IndexingSchedule
    fun getIndexingResumeModeSync(): IndexingResumeMode
    fun getIndexingResumeAtMillisSync(): Long?
    fun getTimelineZoomSync(): TimelineZoom
    fun getClipNormalizationSync(): ClipNormalization
    fun getPlayAudioInBackgroundSync(): Boolean
    fun getPrivateSharingSync(): Boolean
    fun getExpressiveHapticsSync(): Boolean
}

enum class SemanticSearchStrictness {
    Relaxed,
    Normal,
    Strict
}
