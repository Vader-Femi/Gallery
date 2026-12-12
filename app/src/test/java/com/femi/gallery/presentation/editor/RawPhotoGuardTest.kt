package com.femi.gallery.presentation.editor

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A guard on the source text for camera raw photos (DNG and the others). Android's decoders ignore the orientation of
 * these files and its thumbnails turn them only sometimes, so the app turns them itself in every place that shows
 * or edits them; and they are never written over (only saved as a copy). The orientation maths is tested in
 * RegionMathTest (the eight EXIF orientations) and the formats in RawFormatsTest.
 */
class RawPhotoGuardTest {

    private fun source(relative: String): String {
        var dir: File? = File(".").absoluteFile
        while (dir != null) {
            for (root in listOf("src/main/java", "app/src/main/java")) {
                val file = File(dir, "$root/com/femi/gallery/$relative")
                if (file.exists()) return file.readText()
            }
            dir = dir.parentFile
        }
        error("Source file not found: $relative")
    }

    @Test
    fun theGridAndTheViewerLoadRawPhotosThroughTheFetcherThatTurnsThem() {
        val app = source("GalleryApplication.kt")
        val components = app.substringAfter(".components {").substringBefore(".memoryCache")
        assertTrue("both fetchers are there", components.contains("RawImageFetcher.Factory()") && components.contains("MediaThumbnailFetcher.Factory()"))
        assertTrue("the raw one first, or the system thumbnail would win for small requests", components.indexOf("RawImageFetcher.Factory()") < components.indexOf("MediaThumbnailFetcher.Factory()"))
        val fetcher = source("data/image/RawImageFetcher.kt")
        assertTrue("only MediaStore pictures of a raw type", fetcher.contains("RawFormats.isRaw(mimeType)") && fetcher.contains("data.authority != \"media\""))
        assertTrue("decoded in software so it can be turned, then turned by the file's orientation", fetcher.contains("ALLOCATOR_SOFTWARE") && fetcher.contains("RawOrientation.apply(decoded, RawOrientation.read(context, uri))"))
        assertTrue("never bigger than 4096 px, since a raw file without a preview is developed from the sensor", fetcher.contains("MAX_SIDE = 4096"))
    }

    @Test
    fun theEditorTurnsRawPhotosToo() {
        val editor = source("data/edit/BitmapEditor.kt")
        val decode = editor.substringAfter("private fun decode(").substringBefore("private fun decodeUpright(")
        assertTrue(decode.contains("RawFormats.isRaw(") && decode.contains("RawOrientation.apply("))
        assertTrue("the saved copy says it is upright, as its pixels now are", Regex("""TAG_ORIENTATION, ExifInterface\.ORIENTATION_NORMAL""").findAll(editor).count() >= 2)
        assertFalse("the full-size patch reader is not used for raw files", source("data/edit/RegionReader.kt").contains("x-adobe-dng"))
    }

    @Test
    fun aRawPhotoIsNeverWrittenOver() {
        val screen = source("presentation/editor/EditorScreen.kt")
        assertTrue("Save goes straight to a copy for a raw photo", screen.contains("onSaveReplace = { if (state.isRaw) viewModel.saveAsCopy() else confirmReplace = true }"))
        val model = source("presentation/editor/EditorViewModel.kt")
        assertTrue("the view model asks whether it is raw", model.contains("isRawPhoto(uri)"))
        assertEquals("the use case is in the repository", 1, Regex("""suspend fun isRaw\(uri: String\): Boolean""").findAll(source("domain/repository/EditRepository.kt")).count())
    }
}
