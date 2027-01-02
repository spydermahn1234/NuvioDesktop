// FORK UI (Spyder): shared in-flight Stage preparation.
package com.nuvio.app.features.music.fanart

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

/** Ready answers are bounded; in-flight work is shared and never evicted by another key. */
internal class WarmStore<T>(private val most: Int, private val scope: CoroutineScope) {
    init { require(most > 0) }
    private val lock = Mutex()
    private val kept = LinkedHashMap<String, T?>()
    private val pending = HashMap<String, Deferred<T?>>()
    private val workers = Semaphore(2)

    suspend fun of(key: String, make: suspend () -> Pair<T?, Boolean>): T? = read(key, false, make)
    /** Explicit refresh joins in-flight work and preserves the last good cached answer on failure. */
    suspend fun fresh(key: String, make: suspend () -> Pair<T?, Boolean>): T? = read(key, true, make)
    private suspend fun read(key: String, refresh: Boolean, make: suspend () -> Pair<T?, Boolean>): T? {
        val job = lock.withLock {
            if (!refresh && key in kept) {
                val value = kept.remove(key)
                kept[key] = value
                return value
            }
            pending[key] ?: scope.async(start = CoroutineStart.LAZY) {
                try {
                    val (value, keep) = workers.withPermit {
                        try { make() }
                        catch (error: CancellationException) { throw error }
                        catch (_: Throwable) { null to false }
                    }
                    lock.withLock {
                        if (keep) {
                            kept[key] = value
                            while (kept.size > most) kept.remove(kept.keys.first())
                        }
                    }
                    value
                } finally {
                    // The shared scope is normally process-long; even cancellation must not pin a failed job.
                    kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                        lock.withLock { pending.remove(key) }
                    }
                }
            }.also { pending[key] = it; it.start() }
        }
        return job.await()
    }

    suspend fun has(key: String): Boolean = lock.withLock { key in kept }
}
