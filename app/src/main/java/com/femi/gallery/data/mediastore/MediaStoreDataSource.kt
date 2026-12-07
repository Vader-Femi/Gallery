package com.femi.gallery.data.mediastore

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import com.femi.gallery.data.clip.SemanticSearch
import com.femi.gallery.data.color.ColorIndexHolder
import com.femi.gallery.data.label.LabelIndexHolder
import com.femi.gallery.data.location.LocationIndex
import com.femi.gallery.data.map.PhotoPlaceIndexHolder
import com.femi.gallery.data.text.TextIndexHolder
import com.femi.gallery.data.db.MediaMirror
import com.femi.gallery.di.IoDispatcher
import com.femi.gallery.domain.mirror.MirrorQuery
import com.femi.gallery.domain.model.Album
import com.femi.gallery.domain.model.AlbumPaths
import com.femi.gallery.domain.model.BuiltWriteRequest
import com.femi.gallery.domain.model.MediaItem
import com.femi.gallery.domain.model.MediaOrder
import com.femi.gallery.domain.model.MediaStamps
import com.femi.gallery.domain.model.MediaOrdering
import com.femi.gallery.domain.model.MediaRef
import com.femi.gallery.domain.model.HiddenAlbums
import com.femi.gallery.domain.model.HiddenAlbumsKey
import com.femi.gallery.domain.model.SpecialAlbums
import com.femi.gallery.domain.model.TimelineGranularity
import com.femi.gallery.domain.model.TimelineGrouper
import com.femi.gallery.domain.repository.SettingsRepository
import com.femi.gallery.domain.model.WriteBatchBuilder
import com.femi.gallery.domain.model.WriteLimits
import com.femi.gallery.domain.model.MediaType
import com.femi.gallery.domain.search.SearchCriteria
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaStoreDataSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val io: CoroutineDispatcher,
    private val locationIndex: LocationIndex,
    private val textIndex: TextIndexHolder,
    private val colorIndex: ColorIndexHolder,
    private val labelIndex: LabelIndexHolder,
    private val photoPlaceIndexHolder: PhotoPlaceIndexHolder,
    private val semanticSearch: SemanticSearch,
    private val personIndex: com.femi.gallery.domain.face.PersonIndex,
    private val mirror: MediaMirror,
    private val settingsRepository: SettingsRepository,
) {
    private val resolver: ContentResolver get() = context.contentResolver

    val collectionUri: Uri = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)

    /**
     * MediaProvider notifies on volume-specific URIs ("external" vs "external_primary"), and
     * camera apps often use a different one from the apps that save via MediaStore. Watching
     * the whole provider authority catches every one of them; the only cost is an occasional
     * extra refresh when non-photo media changes.
     */
    val observedUris: List<Uri> = listOf(MediaStore.AUTHORITY_URI)

    /** Increases whenever anything in the volume's MediaStore changes. */
    fun generation(): Long = MediaStore.getGeneration(context, MediaStore.VOLUME_EXTERNAL_PRIMARY)

    /**
     * Ids and dates of everything matching the filters, newest first. A photo's date is when it
     * was taken, or when it was added if the file has no "date taken" (WhatsApp images,
     * screenshots, ...). MediaProvider cannot sort by "one column, else another", so the ordering
     * is done here; only two numbers per item are read, which is cheap even for 50,000 photos.
     */
    suspend fun loadOrder(bucketId: Long? = null, search: SearchCriteria? = null): MediaOrder = withContext(io) {
        val excluded = HiddenAlbums.excludedFor(bucketId, hiddenAlbums())
        // The local copy of the library answers what it can (see MirrorQuery); the rest is read from MediaStore.
        MirrorQuery.from(bucketId, search, excluded)?.let { query ->
            fromMirror { mirror.order(query) }?.let { return@withContext it }
        }
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
        )
        val order = resolver.query(collectionUri, projection, queryArgs(bucketId = bucketId, search = search, textMatches = combinedMatches(search), excludedBuckets = excluded), null)?.use { cursor ->
            val ids = LongArray(cursor.count)
            val dates = LongArray(cursor.count)
            val videos = BooleanArray(cursor.count)
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val takenColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_TAKEN)
            val addedColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
            val typeColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE)
            var i = 0
            while (cursor.moveToNext() && i < ids.size) {
                ids[i] = cursor.getLong(idColumn)
                dates[i] = MediaOrdering.effectiveDateMillis(taken = cursor.getLong(takenColumn), addedSeconds = cursor.getLong(addedColumn))
                videos[i] = cursor.getInt(typeColumn) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                i++
            }
            MediaOrdering.newestFirst(ids, dates, videos, i)
        } ?: MediaOrder.Empty
        // Where a photo was taken is not in MediaStore, so an area is applied here, from the scan results.
        val area = search?.area
        val afterArea = if (area == null) order else order.retainIds(locationIndex.current().idsIn(area))
        val specific = search?.specificIds
        val afterSpecific = if (specific == null) afterArea else afterArea.retainIds(specific.toSet())
        if (search?.excludeJunk == true) {
            val junk = try { mirror.junkIds().toSet() } catch (e: Exception) { emptySet() }
            if (junk.isNotEmpty()) {
                val kept = afterSpecific.ids.filter { it !in junk }.toSet()
                afterSpecific.retainIds(kept)
            } else afterSpecific
        } else afterSpecific
    }

    /** [block] on the mirror once it is up to date, or null when it cannot answer (not copied yet, no access, any error). */
    private suspend fun <T> fromMirror(block: suspend () -> T): T? = try {
        if (mirror.fresh()) block() else null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** Like [fromMirror], without checking MediaStore for changes first (for reading rows by id). */
    private suspend fun <T> fromMirrorIfCopied(block: suspend () -> T): T? = try {
        if (mirror.hasCopy()) block() else null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** What the mirror needs from MediaStore: the items that changed after [generation] (in the volume's own numbering). */
    suspend fun loadItemsChangedSince(generation: Long): List<MediaItem> = withContext(io) {
        val args = Bundle().apply {
            putString(
                ContentResolver.QUERY_ARG_SQL_SELECTION,
                "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (?, ?) AND ${MediaStore.MediaColumns.GENERATION_MODIFIED} > ?",
            )
            putStringArray(
                ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,
                arrayOf(
                    MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
                    MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString(),
                    generation.toString(),
                ),
            )
        }
        resolver.query(collectionUri, PROJECTION, args, null)?.use { cursor ->
            val columns = Columns(cursor)
            val items = ArrayList<MediaItem>(cursor.count)
            while (cursor.moveToNext()) items.add(cursor.toMediaItem(columns))
            items
        }.orEmpty()
    }

    /** How many photos and videos MediaStore holds (not the recycle bin). */
    suspend fun countItems(): Int = withContext(io) {
        resolver.query(collectionUri, arrayOf(MediaStore.MediaColumns._ID), queryArgs(), null)?.use { it.count } ?: 0
    }

    /** The id of every photo and video MediaStore holds (not the recycle bin). */
    suspend fun loadAllIds(): LongArray = withContext(io) {
        resolver.query(collectionUri, arrayOf(MediaStore.MediaColumns._ID), queryArgs(), null)?.use { cursor ->
            val ids = LongArray(cursor.count)
            var i = 0
            while (cursor.moveToNext() && i < ids.size) ids[i++] = cursor.getLong(0)
            ids.copyOf(i)
        } ?: LongArray(0)
    }

    /** Every photo and video in the library (not the recycle bin), in no particular order; used to look for duplicates. */
    suspend fun loadAllItems(): List<MediaItem> = withContext(io) {
        val items = fromMirror { mirror.allItems() } ?: loadAllItemsFromMediaStore()
        val hidden = hiddenAlbums()
        if (hidden.isEmpty()) items else items.filter { it.bucketId !in hidden }
    }

    /** [HiddenAlbumsKey] of the albums hidden now, for results built from the photos that show. */
    suspend fun hiddenAlbumsKey(): Long = HiddenAlbumsKey.of(hiddenAlbums())

    /** The albums the person hid in Settings; their photos are left out of everything but the album list. */
    private suspend fun hiddenAlbums(): Set<Long> = try {
        settingsRepository.hiddenAlbums.first().mapNotNull { it.toLongOrNull() }.toSet()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        emptySet()
    }

    /** [loadAllItems], read from MediaStore itself (it is also what fills the mirror). */
    suspend fun loadAllItemsFromMediaStore(): List<MediaItem> = withContext(io) {
        resolver.query(collectionUri, PROJECTION, queryArgs(), null)?.use { cursor ->
            val columns = Columns(cursor)
            val items = ArrayList<MediaItem>(cursor.count)
            while (cursor.moveToNext()) items.add(cursor.toMediaItem(columns))
            items
        }.orEmpty()
    }

    /** Id and last-modified time of every photo and video: what background scans compare against. */
    suspend fun loadImageStamps(): MediaStamps = withContext(io) {
        val projection = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATE_MODIFIED)
        val args = queryArgs(search = SearchCriteria())
        resolver.query(collectionUri, projection, args, null)?.use { cursor ->
            val ids = LongArray(cursor.count)
            val modified = LongArray(cursor.count)
            var i = 0
            while (cursor.moveToNext() && i < ids.size) {
                ids[i] = cursor.getLong(0)
                modified[i] = cursor.getLong(1)
                i++
            }
            MediaStamps(ids.copyOf(i), modified.copyOf(i))
        } ?: MediaStamps.Empty
    }

    /** Dates (epoch seconds) of the matching items, newest first. Used to build day sections. */
    suspend fun loadDatesSeconds(bucketId: Long? = null, search: SearchCriteria? = null): LongArray {
        val order = loadOrder(bucketId, search)
        return LongArray(order.size) { order.datesMillis[it] / 1000 }
    }

    /**
     * Loads the full rows for [ids] (one page of an ordered list) and returns them in that same
     * order. Items that no longer exist or match are skipped.
     */
    suspend fun loadByIds(
        ids: LongArray,
        bucketId: Long? = null,
        search: SearchCriteria? = null,
    ): List<MediaItem> = withContext(io) {
        if (ids.isEmpty()) return@withContext emptyList()
        // The ids usually come from an order the mirror made, so it holds their rows. A page load does not check
        // MediaStore for changes first. If the mirror lacks any of the ids (it is behind, or the order came from
        // MediaStore) the whole page is read from MediaStore, which is always right.
        if (MirrorQuery.from(bucketId, search) != null) {
            fromMirrorIfCopied { mirror.items(ids) }?.takeIf { it.size == ids.size }?.let { return@withContext it }
        }
        loadByIdsFromMediaStore(ids, bucketId, search)
    }

    /**
     * [loadByIds] without the photos of hidden albums, for screens that reach photos through an id list kept earlier
     * (the photos of a person), which were found before the album was hidden.
     */
    suspend fun loadVisibleByIds(ids: LongArray): List<MediaItem> {
        val items = loadByIds(ids)
        val hidden = hiddenAlbums()
        return if (hidden.isEmpty()) items else items.filter { it.bucketId !in hidden }
    }

    /** [loadByIds] read from MediaStore itself. */
    suspend fun loadByIdsFromMediaStore(
        ids: LongArray,
        bucketId: Long? = null,
        search: SearchCriteria? = null,
    ): List<MediaItem> = withContext(io) {
        if (ids.isEmpty()) return@withContext emptyList()
        val byId = resolver.query(
            collectionUri,
            PROJECTION,
            queryArgs(bucketId = bucketId, search = search, onlyIds = ids, textMatches = combinedMatches(search)),
            null,
        )?.use { cursor ->
            val columns = Columns(cursor)
            buildMap(cursor.count) {
                while (cursor.moveToNext()) {
                    val item = cursor.toMediaItem(columns)
                    put(item.id, item)
                }
            }
        }.orEmpty()
        ids.map { byId[it] }.filterNotNull()
    }

    /**
     * Device folders ("buckets") with their newest item as the cover and an item count.
     * The Camera folder is pinned first, the rest are ordered by most recent activity.
     */
    suspend fun loadAlbums(): List<Album> = withContext(io) {
        fromMirror { mirror.albums() }?.takeIf { it.isNotEmpty() }?.let { return@withContext it }
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.MediaColumns.BUCKET_ID,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.DATE_ADDED,
        )
        val folders = resolver.query(collectionUri, projection, queryArgs(), null)?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val typeColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE)
            val bucketColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_ID)
            val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            val pathColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
            val takenColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_TAKEN)
            val addedColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)

            // Rows arrive in no particular order, so the cover is the item with the newest date.
            val albumsMap = HashMap<Long, AlbumBuilder>()
            while (cursor.moveToNext()) {
                val bucketId = cursor.getLong(bucketColumn)
                val date = MediaOrdering.effectiveDateMillis(cursor.getLong(takenColumn), cursor.getLong(addedColumn))
                val isVideo = cursor.getInt(typeColumn) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                val coverUri = contentUri(cursor.getLong(idColumn), isVideo).toString()
                val existing = albumsMap[bucketId]
                if (existing == null) {
                    albumsMap[bucketId] = AlbumBuilder(
                        bucketId = bucketId,
                        name = cursor.getString(nameColumn).orEmpty(),
                        relativePath = cursor.getString(pathColumn).orEmpty(),
                        coverUri = coverUri,
                        newestDate = date,
                        itemCount = 1,
                    )
                } else {
                    existing.itemCount++
                    if (date > existing.newestDate) {
                        existing.newestDate = date
                        existing.coverUri = coverUri
                    }
                }
            }

            albumsMap.values
                .map { builder ->
                    Album(
                        bucketId = builder.bucketId,
                        name = builder.name,
                        relativePath = builder.relativePath,
                        coverUri = builder.coverUri,
                        itemCount = builder.itemCount,
                        newestDate = builder.newestDate,
                    )
                }
                .sortedByDescending { it.relativePath == CAMERA_PATH } // stable: keeps recency order otherwise
        } ?: emptyList()

        folders
    }

    suspend fun loadAlbumName(bucketId: Long): String = withContext(io) {
        val projection = arrayOf(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
        resolver.query(collectionUri, projection, queryArgs(bucketId = bucketId), null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else ""
        }.orEmpty()
    }

    private class AlbumBuilder(
        val bucketId: Long,
        val name: String,
        val relativePath: String,
        var coverUri: String,
        var newestDate: Long,
        var itemCount: Int,
    )

    /** A virtual album ([SpecialAlbums]) with its newest item as cover, or null when empty. */
    private suspend fun loadCollection(id: Long): Album? {
        val order = loadOrder(bucketId = id)
        if (order.size == 0) return null
        val cover = loadByIds(longArrayOf(order.ids.first()), bucketId = id).firstOrNull() ?: return null
        return Album(
            bucketId = id,
            name = "",
            relativePath = "",
            coverUri = cover.uri,
            itemCount = order.size,
        )
    }

    suspend fun loadRefs(bucketId: Long? = null, search: SearchCriteria? = null): List<MediaRef> = withContext(io) {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.MediaColumns.IS_FAVORITE,
        )
        val excluded = HiddenAlbums.excludedFor(bucketId, hiddenAlbums())
        val refs = resolver.query(collectionUri, projection, queryArgs(bucketId = bucketId, search = search, textMatches = combinedMatches(search), excludedBuckets = excluded), null)
            ?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val typeColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE)
                val favoriteColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.IS_FAVORITE)
                buildList(cursor.count) {
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idColumn)
                        val isVideo = cursor.getInt(typeColumn) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                        add(MediaRef(id, contentUri(id, isVideo).toString(), cursor.getInt(favoriteColumn) == 1))
                    }
                }
            } ?: emptyList()
        val area = search?.area
        if (area == null) {
            refs
        } else {
            val inside = locationIndex.current().idsIn(area)
            refs.filter { it.id in inside }
        }
    }

    /**
     * Ids, URIs and favorite flags of every item in the timeline section for [epochDay] at
     * [granularity], matching the exact ordering/filtering of [loadOrder].
     */
    suspend fun loadSectionRefs(
        epochDay: Long,
        granularity: TimelineGranularity,
        bucketId: Long? = null,
        search: SearchCriteria? = null,
    ): List<MediaRef> = withContext(io) {
        val order = loadOrder(bucketId, search)
        if (order.size == 0) return@withContext emptyList()
        val (startSec, endSec) = TimelineGrouper.periodBoundsSeconds(epochDay, granularity)
        val matchingIndices = ArrayList<Int>()
        for (i in 0 until order.size) {
            val seconds = order.datesMillis[i] / 1000L
            if (seconds in startSec until endSec) {
                matchingIndices.add(i)
            }
        }
        if (matchingIndices.isEmpty()) return@withContext emptyList()
        val ids = LongArray(matchingIndices.size) { order.ids[matchingIndices[it]] }
        val favorites = loadFavoriteIds(ids, bucketId)
        matchingIndices.map { index ->
            val id = order.ids[index]
            val isVideo = order.isVideos[index]
            MediaRef(
                id = id,
                uri = contentUri(id, isVideo).toString(),
                isFavorite = id in favorites,
                isVideo = isVideo,
            )
        }
    }

    private suspend fun loadFavoriteIds(ids: LongArray, bucketId: Long?): Set<Long> {
        if (ids.isEmpty()) return emptySet()
        if (bucketId == SpecialAlbums.FAVORITES) return ids.toHashSet()
        if (bucketId != SpecialAlbums.TRASH) {
            fromMirror { mirror.favoriteIds(ids) }?.let { return it }
        }
        val result = HashSet<Long>()
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        for (chunk in ids.asList().chunked(FAVORITE_ID_CHUNK)) {
            val args = queryArgs(bucketId = bucketId, onlyIds = chunk.toLongArray()).apply {
                val existing = getString(ContentResolver.QUERY_ARG_SQL_SELECTION).orEmpty()
                putString(
                    ContentResolver.QUERY_ARG_SQL_SELECTION,
                    "$existing AND ${MediaStore.MediaColumns.IS_FAVORITE} = 1",
                )
            }
            resolver.query(collectionUri, projection, args, null)?.use { cursor ->
                while (cursor.moveToNext()) result.add(cursor.getLong(0))
            }
        }
        return result
    }

    /**
     * Each request is a system dialog ("Allow Gallery to move 12 items to trash?"). Large
     * selections are split and bisected on failure so binder limits or a single stale URI never
     * block the rest of the batch.
     */
    suspend fun createTrashRequests(uris: List<String>, trash: Boolean): List<BuiltWriteRequest<IntentSender>> = withContext(io) {
        buildRequests(uris) { chunk -> MediaStore.createTrashRequest(resolver, chunk, trash).intentSender }
    }

    suspend fun createFavoriteRequests(uris: List<String>, favorite: Boolean): List<BuiltWriteRequest<IntentSender>> = withContext(io) {
        buildRequests(uris) { chunk -> MediaStore.createFavoriteRequest(resolver, chunk, favorite).intentSender }
    }

    /** Adds the conditions of [search] to a query; every condition must match. */
    private fun appendSearch(
        search: SearchCriteria,
        textMatches: Map<String, Set<Long>>,
        selection: StringBuilder,
        args: MutableList<String>,
    ) {
        search.terms.forEach { term ->
            // A word matches a photo by its file name, its album, or the text written in the photo.
            // The ids are numbers written straight into the query: there can be thousands of them.
            val written = textMatches[term].orEmpty()
            selection.append(
                " AND (${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? OR ${MediaStore.MediaColumns.BUCKET_DISPLAY_NAME} LIKE ?",
            )
            if (written.isNotEmpty()) {
                selection.append(" OR ${MediaStore.MediaColumns._ID} IN (${written.joinToString(",")})")
            }
            selection.append(")")
            args.add("%$term%")
            args.add("%$term%")
        }
        if (search.dateRanges.isNotEmpty()) {
            // Same date the grid shows: date taken, else date added (seconds, hence the *1000).
            val taken = MediaStore.MediaColumns.DATE_TAKEN
            val added = MediaStore.MediaColumns.DATE_ADDED
            selection.append(
                search.dateRanges.joinToString(separator = " OR ", prefix = " AND (", postfix = ")") {
                    "(($taken >= ? AND $taken <= ?) OR (($taken IS NULL OR $taken = 0) AND $added >= ? AND $added <= ?))"
                },
            )
            search.dateRanges.forEach { range ->
                args.add((range.first * 1000L).toString())
                args.add((range.last * 1000L + 999L).toString())
                args.add(range.first.toString())
                args.add(range.last.toString())
            }
        }
        search.mediaType?.let { type ->
            selection.append(" AND ${MediaStore.Files.FileColumns.MEDIA_TYPE} = ?")
            args.add(
                when (type) {
                    MediaType.Image -> MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE
                    MediaType.Video -> MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                }.toString(),
            )
        }
        if (search.favoritesOnly) selection.append(" AND ${MediaStore.MediaColumns.IS_FAVORITE} = 1")
        if (search.specificIds != null) {
            if (search.specificIds.isEmpty()) {
                selection.append(" AND 1=0")
            } else {
                selection.append(" AND ${MediaStore.MediaColumns._ID} IN (${search.specificIds.joinToString(",")})")
            }
        }
        if (search.excludeJunk) {
            selection.append(
                " AND ${MediaStore.MediaColumns.DISPLAY_NAME} NOT LIKE 'Screenshot%'" +
                " AND ${MediaStore.MediaColumns.DISPLAY_NAME} NOT LIKE 'screenshot%'" +
                " AND ${MediaStore.MediaColumns.DISPLAY_NAME} NOT LIKE 'screen_%'" +
                " AND ${MediaStore.MediaColumns.DISPLAY_NAME} NOT LIKE 'screenrecording%'" +
                " AND ${MediaStore.MediaColumns.DISPLAY_NAME} NOT LIKE 'screen_recording%'" +
                " AND ${MediaStore.MediaColumns.DISPLAY_NAME} NOT LIKE 'receipt%'" +
                " AND ${MediaStore.MediaColumns.BUCKET_DISPLAY_NAME} NOT LIKE '%Screenshot%'" +
                " AND ${MediaStore.MediaColumns.BUCKET_DISPLAY_NAME} NOT LIKE '%screenshot%'" +
                " AND ${MediaStore.MediaColumns.BUCKET_DISPLAY_NAME} NOT LIKE '%Screen recording%'" +
                " AND ${MediaStore.MediaColumns.BUCKET_DISPLAY_NAME} NOT LIKE '%Screen Recording%'" +
                " AND ${MediaStore.MediaColumns.BUCKET_DISPLAY_NAME} NOT LIKE '%WhatsApp Sticker%'" +
                " AND ${MediaStore.MediaColumns.BUCKET_DISPLAY_NAME} NOT LIKE '%Receipt%'",
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                selection.append(
                    " AND (${MediaStore.MediaColumns.RELATIVE_PATH} IS NULL" +
                    " OR (${MediaStore.MediaColumns.RELATIVE_PATH} NOT LIKE '%Screenshots%'" +
                    " AND ${MediaStore.MediaColumns.RELATIVE_PATH} NOT LIKE '%screenshots%'" +
                    " AND ${MediaStore.MediaColumns.RELATIVE_PATH} NOT LIKE '%Screen recordings%'" +
                    " AND ${MediaStore.MediaColumns.RELATIVE_PATH} NOT LIKE '%WhatsApp Stickers%'))",
                )
            }
        }
    }

    suspend fun createDeleteRequests(uris: List<String>): List<BuiltWriteRequest<IntentSender>> = withContext(io) {
        buildRequests(uris) { chunk -> MediaStore.createDeleteRequest(resolver, chunk).intentSender }
    }

    suspend fun createWriteRequests(uris: List<String>): List<BuiltWriteRequest<IntentSender>> = withContext(io) {
        buildRequests(uris) { chunk -> MediaStore.createWriteRequest(resolver, chunk).intentSender }
    }

    private fun buildRequests(
        uris: List<String>,
        create: (List<Uri>) -> IntentSender,
    ): List<BuiltWriteRequest<IntentSender>> =
        WriteBatchBuilder.build(
            uris = uris,
            batchSize = WriteLimits.BATCH_SIZE,
            onSkip = { uri, error -> Log.w(TAG, "Skipping media URI in write request: $uri", error) },
        ) { chunk ->
            create(chunk.map(Uri::parse))
        }

    /**
     * Moves each item by changing its folder. Only works for items the user approved through
     * [createWriteRequests]; items that fail (e.g. a protected folder) are skipped.
     */
    suspend fun moveItems(uris: List<String>, relativePath: String): Int = withContext(io) {
        uris.map { uri ->
            async {
                runCatching {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.RELATIVE_PATH, AlbumPaths.forMedia(relativePath, isVideo = isVideoUri(uri)))
                    }
                    resolver.update(Uri.parse(uri), values, null, null) > 0
                }.getOrDefault(false)
            }
        }.awaitAll().count { it }
    }

    /** Copies each item into a new entry in the album folder; the original is untouched. */
    suspend fun copyItems(uris: List<String>, relativePath: String): Int = withContext(io) {
        uris.map { uri ->
            async { runCatching { copyItem(Uri.parse(uri), relativePath) }.getOrDefault(false) }
        }.awaitAll().count { it }
    }

    private fun copyItem(source: Uri, relativePath: String): Boolean {
        val projection = arrayOf(
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.DATE_ADDED,
        )
        // The generic files table has every column, whichever collection the item came from.
        val row = ContentUris.withAppendedId(collectionUri, ContentUris.parseId(source))
        val meta = resolver.query(row, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                CopyMeta(cursor.getString(0), cursor.getString(1), cursor.getLong(2), cursor.getLong(3))
            } else {
                null
            }
        } ?: return false
        val name = meta.name ?: return false
        val mime = meta.mime ?: return false
        val isVideo = mime.startsWith("video/")
        val taken = meta.taken.takeIf { it > 0 } ?: (meta.added * 1000L)

        val target = resolver.insert(
            if (isVideo) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            else MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, AlbumPaths.forMedia(relativePath, isVideo))
                put(MediaStore.MediaColumns.DATE_TAKEN, taken)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            },
        ) ?: return false
        return try {
            val input = resolver.openInputStream(source) ?: error("Cannot read $source")
            val output = resolver.openOutputStream(target) ?: error("Cannot write $target")
            input.use { from -> output.use { to -> from.copyTo(to) } }
            resolver.update(target, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            true
        } catch (e: Exception) {
            resolver.delete(target, null, null)
            false
        }
    }

    private class CopyMeta(val name: String?, val mime: String?, val taken: Long, val added: Long)

    private fun isVideoUri(uri: String): Boolean = uri.contains("/video/")

    private fun contentUri(id: Long, isVideo: Boolean): Uri {
        val base = if (isVideo) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        }
        return ContentUris.withAppendedId(base, id)
    }

    /**
     * For each word typed in a search, the matching photos: by name, album, text in the photo, colour, object and
     * scene labels, or place name. On top of that, when an image/text model is installed, the whole search read as a
     * description of a photo adds the photos that look like it. These are added to the matches of every word, so
     * nothing that matched a word before stops matching.
     */
    private suspend fun combinedMatches(search: SearchCriteria?): Map<String, Set<Long>> {
        val terms = search?.terms?.distinct().orEmpty()
        if (terms.isEmpty()) return emptyMap()
        val described = semanticSearch.idsFor(terms)
        return terms.associateWith { term ->
            textIndex.idsMatching(term) + colorIndex.idsMatching(term) + labelIndex.idsMatching(term) +
                photoPlaceIndexHolder.idsMatching(term) + personIndex.idsMatching(term) + described
        }
    }

    private fun queryArgs(
        bucketId: Long? = null,
        search: SearchCriteria? = null,
        /** The photos each search word is written in, see [textMatches]. */
        textMatches: Map<String, Set<Long>> = emptyMap(),
        /** Restricts the query to these ids (used to load one page of an ordered list). */
        onlyIds: LongArray? = null,
        /** Albums left out of the result (the hidden ones). */
        excludedBuckets: Set<Long> = emptySet(),
    ): Bundle = Bundle().apply {
        val selection = StringBuilder("${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (?, ?)")
        val selectionArgs = mutableListOf(
            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString(),
        )
        when (bucketId) {
            null -> Unit
            SpecialAlbums.FAVORITES -> selection.append(" AND ${MediaStore.MediaColumns.IS_FAVORITE} = 1")
            // Trashed items are hidden from normal queries; this asks for only those.
            SpecialAlbums.TRASH -> putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
            else -> {
                selection.append(" AND ${MediaStore.MediaColumns.BUCKET_ID} = ?")
                selectionArgs.add(bucketId.toString())
            }
        }
        if (excludedBuckets.isNotEmpty()) {
            selection.append(" AND (${MediaStore.MediaColumns.BUCKET_ID} IS NULL OR ${MediaStore.MediaColumns.BUCKET_ID} NOT IN (${excludedBuckets.joinToString(",") { "?" }}))")
            excludedBuckets.forEach { selectionArgs.add(it.toString()) }
        }
        if (search != null) appendSearch(search, textMatches, selection, selectionArgs)
        if (onlyIds != null && onlyIds.isNotEmpty()) {
            selection.append(" AND ${MediaStore.MediaColumns._ID} IN (${onlyIds.joinToString(",") { "?" }})")
            onlyIds.forEach { selectionArgs.add(it.toString()) }
        }
        putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection.toString())
        putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs.toTypedArray())
    }

    private class Columns(cursor: Cursor) {
        val id = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
        val mediaType = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE)
        val displayName = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
        val mimeType = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
        val dateTaken = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_TAKEN)
        val dateAdded = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
        val width = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.WIDTH)
        val height = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.HEIGHT)
        val size = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
        val duration = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION)
        val bucketId = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_ID)
        val bucketName = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
        val relativePath = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
        val favorite = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.IS_FAVORITE)
    }

    private fun Cursor.toMediaItem(c: Columns): MediaItem {
        val id = getLong(c.id)
        val isVideo = getInt(c.mediaType) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
        val addedMillis = getLong(c.dateAdded) * 1000L
        return MediaItem(
            id = id,
            uri = contentUri(id, isVideo).toString(),
            displayName = getString(c.displayName).orEmpty(),
            mimeType = getString(c.mimeType).orEmpty(),
            type = if (isVideo) MediaType.Video else MediaType.Image,
            dateTakenMillis = getLong(c.dateTaken).takeIf { it > 0 } ?: addedMillis,
            dateAddedMillis = addedMillis,
            width = getInt(c.width),
            height = getInt(c.height),
            sizeBytes = getLong(c.size),
            durationMillis = if (isVideo) getLong(c.duration) else 0L,
            bucketId = getLong(c.bucketId),
            bucketName = getString(c.bucketName).orEmpty(),
            relativePath = getString(c.relativePath).orEmpty(),
            isFavorite = getInt(c.favorite) == 1,
        )
    }

    private companion object {
        const val TAG = "MediaStoreDataSource"
        const val CAMERA_PATH = "DCIM/Camera/"
        const val FAVORITE_ID_CHUNK = 500

        val PROJECTION = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DURATION,
            MediaStore.MediaColumns.BUCKET_ID,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.IS_FAVORITE,
        )
    }
}
