package com.femi.gallery.data.image

import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import coil3.ImageLoader
import coil3.Uri as CoilUri
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.Options
import coil3.size.Dimension
import com.femi.gallery.domain.edit.DecodeSizing
import com.femi.gallery.domain.edit.RawFormats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Loads camera raw photos (DNG and the others of [RawFormats]), for the grid and the viewer alike. Android's own
 * thumbnails of these are turned by the file's orientation only some of the time (when the file has a thumbnail inside
 * it) and its decoders never turn them, which is why portrait raw shots showed sideways. This decodes the picture at the
 * size asked for and turns it by the orientation in the file, always. If it fails Coil's own loading is tried (the
 * picture may then show sideways, but it shows).
 */
class RawImageFetcher(
    private val data: CoilUri,
    private val options: Options,
) : Fetcher {

    override suspend fun fetch(): FetchResult? = withContext(Dispatchers.IO) {
        val context = options.context
        val uri = Uri.parse(data.toString())
        try {
            val requested = listOfNotNull((options.size.width as? Dimension.Pixels)?.px, (options.size.height as? Dimension.Pixels)?.px)
            val targetLongest = (requested.maxOrNull() ?: MAX_SIDE).coerceIn(1, MAX_SIDE)
            var scaled = false
            val decoded = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                // Software, so that the picture can be turned afterwards.
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                DecodeSizing.fitLongest(info.size.width, info.size.height, targetLongest)?.let {
                    decoder.setTargetSize(it.width, it.height)
                    scaled = true
                }
            }
            val upright = RawOrientation.apply(decoded, RawOrientation.read(context, uri))
            ImageFetchResult(image = upright.asImage(), isSampled = scaled, dataSource = DataSource.DISK)
        } catch (e: Exception) {
            Log.w("RawImageFetcher", "could not load $data", e)
            null
        }
    }

    class Factory : Fetcher.Factory<CoilUri> {
        override fun create(data: CoilUri, options: Options, imageLoader: ImageLoader): Fetcher? {
            // Only MediaStore pictures, and only camera raw ones; everything else keeps its own fetcher.
            if (data.scheme != "content" || data.authority != "media") return null
            val mimeType = runCatching { options.context.contentResolver.getType(Uri.parse(data.toString())) }.getOrNull()
            return if (RawFormats.isRaw(mimeType)) RawImageFetcher(data, options) else null
        }
    }

    private companion object {
        /** A raw photo with no preview inside is developed from the sensor data: never ask for more than this. */
        const val MAX_SIDE = 4096
    }
}
