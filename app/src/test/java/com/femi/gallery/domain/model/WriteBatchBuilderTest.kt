package com.femi.gallery.domain.model

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WriteBatchBuilderTest {

    @Test
    fun batchSizeIsSafeForBinderLimits() {
        assertTrue(WriteLimits.BATCH_SIZE in 1..100)
    }

    @Test
    fun splits500UrisIntoExpectedChunks() {
        val uris = (1..500).map { "content://media/external/images/media/$it" }

        val built = WriteBatchBuilder.build(uris) { chunk -> chunk.size }

        val expectedChunks = (500 + WriteLimits.BATCH_SIZE - 1) / WriteLimits.BATCH_SIZE
        assertEquals(expectedChunks, built.size)
        assertEquals(uris, built.flatMap { it.uris })
    }

    @Test
    fun bisectsChunkWhenSingleStaleUriThrows() {
        val uris = (1..100).map { "content://media/external/images/media/$it" }
        val stale = "content://media/external/images/media/42"
        val skipped = mutableListOf<String>()

        val built = WriteBatchBuilder.build(
            uris = uris,
            onSkip = { uri, _ -> skipped.add(uri) },
        ) { chunk ->
            if (stale in chunk) throw IllegalArgumentException("Stale URI")
            chunk
        }

        assertEquals(listOf(stale), skipped)
        assertEquals(uris - stale, built.flatMap { it.uris })
        assertTrue(built.size > 1)
    }

    @Test
    fun bisectsChunkWhenBinderSizeLimitIsSmallerThanBatchSize() {
        val uris = (1..100).map { "content://media/external/images/media/$it" }
        val skipped = mutableListOf<String>()

        val built = WriteBatchBuilder.build(
            uris = uris,
            onSkip = { uri, _ -> skipped.add(uri) },
        ) { chunk ->
            if (chunk.size > 25) throw RuntimeException("TransactionTooLargeException")
            chunk.size
        }

        assertTrue(skipped.isEmpty())
        assertEquals(uris, built.flatMap { it.uris })
        assertTrue(built.all { it.request <= 25 })
    }

    @Test
    fun rethrowsCancellationWithoutBisection() {
        val uris = (1..10).map { "content://media/external/images/media/$it" }
        var attempts = 0
        var cancelled = false

        try {
            WriteBatchBuilder.build(uris) {
                attempts++
                throw CancellationException("cancelled")
            }
        } catch (_: CancellationException) {
            cancelled = true
        }

        assertTrue(cancelled)
        assertEquals(1, attempts)
    }

    @Test
    fun chunkQueueBuildsLazilyOneChunkAtATime() = runBlocking {
        val uris = (1..250).map { "content://media/external/images/media/$it" }
        val builtChunks = mutableListOf<Int>()
        val queue = WriteChunkQueue(uris, batchSize = 100) { chunk ->
            builtChunks.add(chunk.size)
            listOf(BuiltWriteRequest(chunk, chunk.size))
        }

        assertTrue(builtChunks.isEmpty())

        val first = queue.next()!!
        assertEquals(100, first.uris.size)
        assertEquals(listOf(100), builtChunks)

        queue.markApproved()
        val second = queue.next()!!
        assertEquals(100, second.uris.size)
        assertEquals(listOf(100, 100), builtChunks)
        queue.markApproved()

        // User stops before chunk 3: chunk 3 is never built.
        assertEquals(200, queue.approved().size)
        assertEquals(listOf(100, 100), builtChunks)
    }

    @Test
    fun chunkQueueRetriesSmallerHalvesOnLaunchFailureAndSkipsSingleBadItem() = runBlocking {
        val uris = (1..4).map { "uri_$it" }
        val queue = WriteChunkQueue(uris, batchSize = 4) { chunk ->
            listOf(BuiltWriteRequest(chunk, chunk.joinToString()))
        }

        // Initial 4-item request fails to launch -> splits into [1, 2] and [3, 4].
        assertEquals(4, queue.next()!!.uris.size)
        assertTrue(queue.retrySmallerOnLaunchFailure())

        // First half [1, 2] succeeds.
        assertEquals(listOf("uri_1", "uri_2"), queue.next()!!.uris)
        queue.markApproved()

        // Second half [3, 4] fails to launch -> splits into [3] and [4].
        assertEquals(listOf("uri_3", "uri_4"), queue.next()!!.uris)
        assertTrue(queue.retrySmallerOnLaunchFailure())

        // Single item [3] fails to launch -> skipped, continues to [4].
        assertEquals(listOf("uri_3"), queue.next()!!.uris)
        assertTrue(queue.retrySmallerOnLaunchFailure())

        // [4] succeeds.
        assertEquals(listOf("uri_4"), queue.next()!!.uris)
        queue.markApproved()

        assertNull(queue.next())
        assertEquals(listOf("uri_1", "uri_2", "uri_4"), queue.approved())
    }

    @Test
    fun chunkQueueSkipsEmptyChunksAndFinishesCleanly() = runBlocking {
        val uris = (1..6).map { "uri_$it" }
        val queue = WriteChunkQueue(uris, batchSize = 2) { chunk ->
            // Chunk 1 fails completely, chunks 2 and 3 succeed.
            if (chunk.first() == "uri_1") emptyList()
            else listOf(BuiltWriteRequest(chunk, chunk.size))
        }

        assertEquals(listOf("uri_3", "uri_4"), queue.next()!!.uris)
        queue.markApproved()
        assertEquals(listOf("uri_5", "uri_6"), queue.next()!!.uris)
        queue.markApproved()
        assertNull(queue.next())
        assertFalse(queue.retrySmallerOnLaunchFailure())
        assertEquals(listOf("uri_3", "uri_4", "uri_5", "uri_6"), queue.approved())
    }
}
