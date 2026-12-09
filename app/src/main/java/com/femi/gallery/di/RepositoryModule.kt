package com.femi.gallery.di

import com.femi.gallery.data.db.RoomClipStore
import com.femi.gallery.data.db.RoomLabelStore
import com.femi.gallery.data.db.RoomColorStore
import com.femi.gallery.data.db.RoomTextStore
import com.femi.gallery.data.db.RoomLocationStore
import com.femi.gallery.data.clip.ClipModelManagerImpl
import com.femi.gallery.data.clip.OnnxClipEmbedder
import com.femi.gallery.data.duplicates.ContentFileHasher
import com.femi.gallery.data.video.TransformerVideoTrimRepository
import com.femi.gallery.data.repository.DuplicateRepositoryImpl
import com.femi.gallery.data.repository.SimilarPhotoRepositoryImpl
import com.femi.gallery.data.story.FileStoryEditStore
import com.femi.gallery.data.edit.BitmapEditor
import com.femi.gallery.data.label.MlKitImageLabeller
import com.femi.gallery.data.map.AssetMapDataRepository
import com.femi.gallery.data.repository.ClipIndexRepositoryImpl
import com.femi.gallery.data.repository.ColorIndexRepositoryImpl
import com.femi.gallery.data.repository.LabelIndexRepositoryImpl
import com.femi.gallery.data.repository.LocationRepositoryImpl
import com.femi.gallery.data.repository.MediaRepositoryImpl
import com.femi.gallery.data.repository.TextIndexRepositoryImpl
import com.femi.gallery.data.text.MlKitTextRecognizer
import com.femi.gallery.domain.repository.ClipIndexRepository
import com.femi.gallery.domain.repository.ClipStore
import com.femi.gallery.domain.repository.ColorIndexRepository
import com.femi.gallery.domain.duplicates.FileHasher
import com.femi.gallery.domain.repository.ColorStore
import com.femi.gallery.domain.repository.DuplicateRepository
import com.femi.gallery.domain.repository.SimilarPhotoRepository
import com.femi.gallery.domain.repository.StoryEditStore
import com.femi.gallery.domain.repository.EditRepository
import com.femi.gallery.domain.video.VideoTrimRepository
import com.femi.gallery.domain.repository.ClipModelManager
import com.femi.gallery.domain.repository.ImageEmbedder
import com.femi.gallery.domain.repository.ImageLabeller
import com.femi.gallery.domain.repository.LabelIndexRepository
import com.femi.gallery.domain.repository.LabelStore
import com.femi.gallery.domain.repository.LocationRepository
import com.femi.gallery.domain.repository.LocationStore
import com.femi.gallery.domain.repository.MapDataRepository
import com.femi.gallery.domain.repository.MediaRepository
import com.femi.gallery.domain.repository.TextIndexRepository
import com.femi.gallery.domain.repository.TextRecognizer
import com.femi.gallery.domain.repository.TextStore
import com.femi.gallery.domain.repository.SettingsRepository
import com.femi.gallery.data.repository.SettingsRepositoryImpl
import com.femi.gallery.data.repository.VideoResumeRepositoryImpl
import com.femi.gallery.domain.repository.VideoResumeRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    abstract fun bindMediaRepository(impl: MediaRepositoryImpl): MediaRepository

    @Binds
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds
    abstract fun bindVideoResumeRepository(impl: VideoResumeRepositoryImpl): VideoResumeRepository

    @Binds
    abstract fun bindEditRepository(impl: BitmapEditor): EditRepository

    @Binds
    abstract fun bindVideoTrimRepository(impl: TransformerVideoTrimRepository): VideoTrimRepository

    @Binds
    abstract fun bindLocationRepository(impl: LocationRepositoryImpl): LocationRepository

    @Binds
    abstract fun bindLocationStore(impl: RoomLocationStore): LocationStore

    @Binds
    abstract fun bindMapDataRepository(impl: AssetMapDataRepository): MapDataRepository

    @Binds
    abstract fun bindTextStore(impl: RoomTextStore): TextStore

    @Binds
    abstract fun bindTextRecognizer(impl: MlKitTextRecognizer): TextRecognizer

    @Binds
    abstract fun bindTextIndexRepository(impl: TextIndexRepositoryImpl): TextIndexRepository

    @Binds
    abstract fun bindColorStore(impl: RoomColorStore): ColorStore

    @Binds
    abstract fun bindStoryEditStore(impl: FileStoryEditStore): StoryEditStore

    @Binds
    abstract fun bindFileHasher(impl: ContentFileHasher): FileHasher

    @Binds
    abstract fun bindDuplicateRepository(impl: DuplicateRepositoryImpl): DuplicateRepository

    @Binds
    abstract fun bindSimilarPhotoRepository(impl: SimilarPhotoRepositoryImpl): SimilarPhotoRepository

    @Binds
    abstract fun bindColorIndexRepository(impl: ColorIndexRepositoryImpl): ColorIndexRepository

    @Binds
    abstract fun bindLabelStore(impl: RoomLabelStore): LabelStore

    @Binds
    abstract fun bindImageLabeller(impl: MlKitImageLabeller): ImageLabeller

    @Binds
    abstract fun bindLabelIndexRepository(impl: LabelIndexRepositoryImpl): LabelIndexRepository

    @Binds
    abstract fun bindClipStore(impl: RoomClipStore): ClipStore

    @Binds
    abstract fun bindImageEmbedder(impl: OnnxClipEmbedder): ImageEmbedder

    @Binds
    abstract fun bindClipModelManager(impl: ClipModelManagerImpl): ClipModelManager

    @Binds
    abstract fun bindClipIndexRepository(impl: ClipIndexRepositoryImpl): ClipIndexRepository

    @Binds
    abstract fun bindMotionPhotoRepository(impl: com.femi.gallery.data.motion.MotionPhotoRepositoryImpl): com.femi.gallery.domain.repository.MotionPhotoRepository

    @Binds
    abstract fun bindFaceDetector(impl: com.femi.gallery.data.face.MlKitFaceDetector): com.femi.gallery.domain.repository.FaceDetector

    @Binds
    abstract fun bindFaceIndexRepository(impl: com.femi.gallery.data.repository.FaceIndexRepositoryImpl): com.femi.gallery.domain.repository.FaceIndexRepository

    @Binds
    abstract fun bindPersonIndex(impl: com.femi.gallery.data.face.PersonIndexImpl): com.femi.gallery.domain.face.PersonIndex
}
