package com.nuvio.app.features.music.fanart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class StageWarmStoreTest {
    @Test fun pressureDoesNotDuplicateInFlightWork() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            withTimeout(5_000) {
                val store = WarmStore<String>(1, scope)
                val started = CompletableDeferred<Unit>()
                val finish = CompletableDeferred<Unit>()
                var count = 0
                val first = async {
                    store.of("same") { count++; started.complete(Unit); finish.await(); "original" to true }
                }
                started.await()
                first.cancelAndJoin()
                // Evict multiple completed answers while the original is still preparing.
                assertEquals("x", store.of("x") { "x" to true })
                assertEquals("y", store.of("y") { "y" to true })
                val second = async { store.of("same") { count++; "duplicate" to true } }
                finish.complete(Unit)
                assertEquals("original", second.await())
                assertEquals(1, count)
                assertTrue(store.has("same"))
                assertFalse(store.has("y"))
            }
        } finally { scope.cancel() }
    }

    @Test fun failureCanRetryAndEmptyAnswerCanBeCached() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val store = WarmStore<String>(2, scope)
            assertNull(store.of("a") { error("failed") })
            assertFalse(store.has("a"))
            assertNull(store.of("a") { null to true })
            assertTrue(store.has("a"))
            assertNull(store.of("a") { error("must not call") })
        } finally { scope.cancel() }
    }

    @Test fun completedEntriesAreLeastRecentlyUsed() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val store = WarmStore<String>(2, scope)
            for (key in listOf("a", "b", "a", "c")) assertEquals(key, store.of(key) { key to true })
            assertTrue(store.has("a"))
            assertTrue(store.has("c"))
            assertFalse(store.has("b"))
        } finally { scope.cancel() }
    }
}
