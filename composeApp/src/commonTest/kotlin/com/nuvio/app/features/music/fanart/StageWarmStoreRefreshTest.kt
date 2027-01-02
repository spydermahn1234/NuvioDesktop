package com.nuvio.app.features.music.fanart

import kotlinx.coroutines.*
import kotlin.test.*

class StageWarmStoreRefreshTest {
    @Test fun freshReadsOnlyTargetAndKeepOldWhileRefreshingOrFailed()=runBlocking {
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
        try {
            val store=WarmStore<String>(6,scope)
            store.of("a") { "old" to true }
            store.of("b") { "other" to true }
            val entered=CompletableDeferred<Unit>()
            val finish=CompletableDeferred<Unit>()
            val pending=async { store.fresh("a") { entered.complete(Unit); finish.await(); "new" to true } }
            entered.await()
            assertEquals("old",store.of("a") { error("cached") })
            assertEquals("other",store.of("b") { error("target only") })
            val joined=async(start=CoroutineStart.UNDISPATCHED) { store.fresh("a") { error("duplicate") } }
            finish.complete(Unit)
            assertEquals("new",pending.await());assertEquals("new",joined.await())
            assertNull(store.fresh("a") { null to false })
            assertEquals("new",store.of("a") { error("preserved") })
        } finally { scope.cancel() }
    }
}
