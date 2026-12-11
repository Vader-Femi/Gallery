package com.femi.gallery.data.edit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.femi.gallery.domain.edit.PhotoRegions
import com.femi.gallery.domain.edit.RegionPlan
import java.io.InputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Reads parts of a photo at full size with Android's region decoder, for the sharp patches of the editor (see
 * RegionMath). The decoder is not safe to use from two threads at once, hence the mutex. Only formats whose region
 * decoding agrees with the picture decoder about orientation are opened (JPEG, PNG and WebP): for the others
 * [open] gives null, and the editor keeps the preview.
 */
internal class RegionReader private constructor(
    private val decoder: BitmapRegionDecoder,
    override val exifOrientation: Int,
    private val io: CoroutineDispatcher,
) : PhotoRegions {

    private val lock = Mutex()
    override val width: Int get() = decoder.width
    override val height: Int get() = decoder.height

    override suspend fun read(plan: RegionPlan): Bitmap? = withContext(io) {
        lock.withLock {
            runCatching {
                val options = BitmapFactory.Options().apply {
                    inSampleSize = plan.sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val region = decoder.decodeRegion(Rect(plan.left, plan.top, plan.right, plan.bottom), options) ?: return@runCatching null
                val turn = plan.turn
                if (turn.a == 1 && turn.b == 0 && turn.c == 0 && turn.d == 1) {
                    region
                } else {
                    val matrix = Matrix().apply {
                        setValues(floatArrayOf(turn.a.toFloat(), turn.b.toFloat(), 0f, turn.c.toFloat(), turn.d.toFloat(), 0f, 0f, 0f, 1f))
                    }
                    val turned = Bitmap.createBitmap(region, 0, 0, region.width, region.height, matrix, true)
                    if (turned !== region) region.recycle()
                    turned
                }
            }.getOrNull()
        }
    }

    override fun close() {
        runCatching { decoder.recycle() }
    }

    companion object {
        private val SUPPORTED = setOf("image/jpeg", "image/png", "image/webp")

        fun open(context: Context, uri: Uri, io: CoroutineDispatcher): RegionReader? {
            val resolver = context.contentResolver
            if (resolver.getType(uri) !in SUPPORTED) return null
            val orientation = resolver.openInputStream(uri)?.use { stream: InputStream ->
                ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL
            val decoder = resolver.openInputStream(uri)?.use { stream: InputStream ->
                BitmapRegionDecoder.newInstance(stream)
            } ?: return null
            return RegionReader(decoder, orientation, io)
        }
    }
}
