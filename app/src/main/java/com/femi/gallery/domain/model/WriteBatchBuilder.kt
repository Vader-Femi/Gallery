package com.femi.gallery.domain.model

import kotlinx.coroutines.CancellationException

/** A single system write/delete request paired with the exact [uris] it covers. */
data class BuiltWriteRequest<T>(
    val uris: List<String>,
    val request: T,
)

/**
 * Splits [uris] into chunks of at most [batchSize] and builds one request per chunk. If creating a
 * request for a chunk throws (for example `TransactionTooLargeException` or an
 * `IllegalArgumentException` from a stale URI), the chunk is recursively bisected so valid URIs
 * still succeed and only unresolvable single URIs are skipped.
 */
object WriteBatchBuilder {

    fun <T> build(
        uris: List<String>,
        batchSize: Int = WriteLimits.BATCH_SIZE,
        onSkip: (uri: String, error: Throwable) -> Unit = { _, _ -> },
        create: (List<String>) -> T,
    ): List<BuiltWriteRequest<T>> {
        if (uris.isEmpty()) return emptyList()
        val size = batchSize.coerceAtLeast(1)
        return uris.chunked(size).flatMap { chunk ->
            buildChunk(chunk, onSkip, create)
        }
    }

    fun <T> buildChunk(
        chunk: List<String>,
        onSkip: (uri: String, error: Throwable) -> Unit = { _, _ -> },
        create: (List<String>) -> T,
    ): List<BuiltWriteRequest<T>> {
        if (chunk.isEmpty()) return emptyList()
        return try {
            listOf(BuiltWriteRequest(chunk, create(chunk)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (chunk.size <= 1) {
                chunk.firstOrNull()?.let { onSkip(it, e) }
                emptyList()
            } else {
                val mid = chunk.size / 2
                buildChunk(chunk.subList(0, mid), onSkip, create) +
                    buildChunk(chunk.subList(mid, chunk.size), onSkip, create)
            }
        }
    }
}

/**
 * Lazily produces [BuiltWriteRequest]s one chunk at a time so huge operations (like emptying a
 * large recycle bin) show the first confirmation dialog immediately without allocating every
 * `PendingIntent` upfront, and can split a chunk smaller even if launching its dialog fails.
 */
class WriteChunkQueue<T>(
    uris: List<String>,
    batchSize: Int = WriteLimits.BATCH_SIZE,
    private val buildChunkRequests: suspend (List<String>) -> List<BuiltWriteRequest<T>>,
) {
    private val remainingChunks = ArrayDeque(uris.chunked(batchSize.coerceAtLeast(1)))
    private val pendingRequests = ArrayDeque<BuiltWriteRequest<T>>()
    private val approvedUris = mutableListOf<String>()
    private var current: BuiltWriteRequest<T>? = null

    suspend fun next(): BuiltWriteRequest<T>? {
        while (pendingRequests.isEmpty() && remainingChunks.isNotEmpty()) {
            val chunk = remainingChunks.removeFirst()
            val built = try {
                buildChunkRequests(chunk)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            pendingRequests.addAll(built)
        }
        val nextReq = if (pendingRequests.isEmpty()) null else pendingRequests.removeFirst()
        current = nextReq
        return nextReq
    }

    fun markApproved() {
        current?.let { req ->
            approvedUris.addAll(req.uris)
            current = null
        }
    }

    /**
     * Handles a failure to launch the current request (e.g. `TransactionTooLargeException` on
     * `startIntentSenderForResult`). Splits multi-item requests in half to retry, or skips a
     * single unlaunchable item. Returns true if more work remains.
     */
    fun retrySmallerOnLaunchFailure(): Boolean {
        val req = current ?: return false
        current = null
        if (req.uris.size > 1) {
            val mid = req.uris.size / 2
            remainingChunks.addFirst(req.uris.subList(mid, req.uris.size))
            remainingChunks.addFirst(req.uris.subList(0, mid))
            return true
        }
        return pendingRequests.isNotEmpty() || remainingChunks.isNotEmpty()
    }

    val approvedCount: Int get() = approvedUris.size

    fun approved(): List<String> = approvedUris.toList()
}
