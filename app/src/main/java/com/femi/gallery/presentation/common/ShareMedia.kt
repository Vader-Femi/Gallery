package com.femi.gallery.presentation.common

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import com.femi.gallery.R
import com.femi.gallery.di.ApplicationScope
import com.femi.gallery.domain.model.ShareZipNames
import com.femi.gallery.domain.repository.SettingsRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ShareEntryPoint {
    val settingsRepository: SettingsRepository

    @get:ApplicationScope
    val applicationScope: CoroutineScope
}

data class PreparedShare(
    val uris: List<Uri>,
    val mimeType: String?,
)

class PrivateShareException(cause: Throwable? = null) : IOException(cause)

/**
 * Reads the user's Private Sharing preference; returns `null` if the entry point cannot be
 * accessed (so the caller can fail closed rather than leaking metadata).
 */
fun isPrivateSharingEnabled(context: Context): Boolean? = try {
    EntryPointAccessors.fromApplication(context.applicationContext, ShareEntryPoint::class.java)
        .settingsRepository
        .getPrivateSharingSync()
} catch (_: Exception) {
    null
}

/**
 * Shares one or more photos/videos through the system share sheet. With private sharing on, every photo is first
 * copied without its metadata ([PhotoScrubber]); if any copy cannot be made, nothing is shared (it never falls back to
 * the original, which would hand out the place the photo was taken). Videos are shared as they are.
 */
fun shareUris(context: Context, uris: List<Uri>, mimeType: String? = null) {
    if (uris.isEmpty()) return
    val app = context.applicationContext

    val privateSharing = isPrivateSharingEnabled(app)
    if (privateSharing == null) {
        // The setting cannot be read: sharing something other than what the person chose is worse than not sharing.
        Toast.makeText(app, R.string.private_share_failed, Toast.LENGTH_LONG).show()
        return
    }

    if (!privateSharing) {
        launchShareIntent(context, uris, mimeType)
        return
    }

    val entryPoint = EntryPointAccessors.fromApplication(app, ShareEntryPoint::class.java)
    // Not tied to the screen: the copies are made even if the person leaves it meanwhile.
    entryPoint.applicationScope.launch(Dispatchers.IO) {
        val prepared = try {
            preparePrivateShare(app, uris)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("ShareMedia", "Private sharing: cannot remove the metadata, nothing is shared", e)
            withContext(Dispatchers.Main) { Toast.makeText(app, R.string.private_share_failed, Toast.LENGTH_LONG).show() }
            return@launch
        }
        withContext(Dispatchers.Main) {
            // The screen may be gone by now.
            val host = (context as? Activity)?.takeUnless { it.isFinishing || it.isDestroyed } ?: app
            launchShareIntent(host, prepared.uris, prepared.mimeType)
        }
    }
}

/**
 * Copies photos in [uris] into [SHARE_DIR] with metadata stripped (leaving videos intact) and
 * reports progress after each item. Cleans up any temporary files on error or cancellation.
 */
suspend fun preparePrivateShare(
    context: Context,
    uris: List<Uri>,
    onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
): PreparedShare = withContext(Dispatchers.IO) {
    val app = context.applicationContext
    val shareDir = File(app.cacheDir, SHARE_DIR).apply { mkdirs() }
    deleteOldCopies(shareDir)
    val made = ArrayList<File>()
    var completed = false
    try {
        val prepared = uris.mapIndexed { index, uri ->
            coroutineContext.ensureActive()
            val mime = app.contentResolver.getType(uri).orEmpty()
            val out = if (mime.startsWith("video/")) {
                uri
            } else {
                val copy = PhotoScrubber.scrub(app, uri, shareDir).also(made::add)
                FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", copy)
            }
            onProgress(index + 1, uris.size)
            out
        }
        val types = prepared.map { app.contentResolver.getType(it).orEmpty() }.distinct()
        val sendType = types.singleOrNull()?.ifEmpty { null }
            ?: if (types.all { it.startsWith("image/") }) "image/*" else "*/*"
        completed = true
        PreparedShare(prepared, sendType)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw PrivateShareException(e)
    } finally {
        if (!completed) made.forEach { it.delete() }
    }
}

/** Resolves the combined MIME type for [uris] off the main thread. */
suspend fun resolveShareMimeType(context: Context, uris: List<Uri>): String = withContext(Dispatchers.IO) {
    val app = context.applicationContext
    val types = uris.map { app.contentResolver.getType(it).orEmpty() }.distinct()
    types.singleOrNull()?.ifEmpty { null } ?: if (types.all { it.startsWith("image/") }) "image/*" else "*/*"
}

/**
 * Bundles [uris] into a single ZIP file inside [SHARE_DIR] so large selections share as a single
 * URI without stalling Android's Sharesheet. When [privateSharing] is true, photos are scrubbed
 * into a temporary scratch folder and deleted immediately after each entry is written.
 */
suspend fun createShareZip(
    context: Context,
    uris: List<Uri>,
    privateSharing: Boolean,
    onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
): Uri = withContext(Dispatchers.IO) {
    val app = context.applicationContext
    val resolver = app.contentResolver
    val shareDir = File(app.cacheDir, SHARE_DIR).apply { mkdirs() }
    deleteOldCopies(shareDir)
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val baseZip = File(shareDir, "Gallery_${stamp}.zip")
    val zipFile = if (baseZip.exists()) File.createTempFile("Gallery_${stamp}_", ".zip", shareDir) else baseZip
    val scrubDir = File(shareDir, "scrub_${System.nanoTime()}")
    val usedNames = HashSet<String>(uris.size)
    var completed = false

    try {
        ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zipOut ->
            // Photos and videos are already compressed; level 0 streams at I/O speed with no CRC overhead in memory.
            zipOut.setLevel(Deflater.NO_COMPRESSION)
            uris.forEachIndexed { index, uri ->
                coroutineContext.ensureActive()
                val (displayName, queriedMime) = queryNameAndMime(resolver, uri)
                val mime = queriedMime.ifEmpty { resolver.getType(uri).orEmpty() }
                val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime).orEmpty()
                val entryName = ShareZipNames.uniqueEntryName(displayName, index, ext, usedNames)

                val scrubbedFile = if (privateSharing && !mime.startsWith("video/")) {
                    try {
                        PhotoScrubber.scrub(app, uri, scrubDir)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        throw PrivateShareException(e)
                    }
                } else {
                    null
                }

                try {
                    val input = if (scrubbedFile != null) {
                        scrubbedFile.inputStream().buffered()
                    } else {
                        resolver.openInputStream(uri)?.buffered()
                            ?: throw IOException("Cannot open $uri")
                    }
                    input.use { stream ->
                        zipOut.putNextEntry(ZipEntry(entryName))
                        stream.copyTo(zipOut)
                        zipOut.closeEntry()
                    }
                } finally {
                    scrubbedFile?.delete()
                }
                onProgress(index + 1, uris.size)
            }
        }
        completed = true
        FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", zipFile)
    } finally {
        scrubDir.deleteRecursively()
        if (!completed) zipFile.delete()
    }
}

private fun queryNameAndMime(resolver: android.content.ContentResolver, uri: Uri): Pair<String?, String> =
    runCatching {
        resolver.query(
            uri,
            arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.MIME_TYPE),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getString(0) to cursor.getString(1).orEmpty()
            } else {
                null to ""
            }
        }
    }.getOrNull() ?: (null to "")

private const val SHARE_DIR = "share"
private const val COPY_LIFETIME_MS = 30 * 60 * 1000L

/** The copies made for sharing are removed after a while (and all of them when the app starts, see [clearShareCopies]). */
private fun deleteOldCopies(shareDir: File) {
    val cutoff = System.currentTimeMillis() - COPY_LIFETIME_MS
    shareDir.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
}

/** Deletes every copy that private sharing made earlier; they are only needed while the share sheet is in use. */
fun clearShareCopies(context: Context) {
    File(context.cacheDir, SHARE_DIR).deleteRecursively()
}

fun buildShareChooserIntent(context: Context, uris: List<Uri>, mimeType: String? = null): Intent {
    val send = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).apply { putExtra(Intent.EXTRA_STREAM, uris.first()) }
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }
    }
    send.type = mimeType?.ifEmpty { "*/*" } ?: "*/*"
    send.clipData = ClipData.newRawUri(null, uris.first()).also { clip ->
        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
    }
    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return Intent.createChooser(send, null).apply {
        if (context !is Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}

fun launchShareIntent(context: Context, uris: List<Uri>, mimeType: String? = null) {
    if (uris.isEmpty()) return
    context.startActivity(buildShareChooserIntent(context, uris, mimeType))
}
