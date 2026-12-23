// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.MusicArtistRef
import com.nuvio.app.features.music.MusicTrack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class StageWarmTest {
    private fun song(id: String, artist: String) = MusicTrack(id, id, listOf(MusicArtistRef(artist)), 200, 1, true)

    @Test
    fun theNextArtistIsTheFirstThatIsAnother() {
        val now = song("a", "Ren")
        assertEquals("c", nextArtistsSong(now, listOf(song("b", "REN"), song("c", "2Pac"), song("d", "Oasis")))?.videoId)
        assertNull(nextArtistsSong(now, listOf(song("b", "Ren"))))
        assertNull(nextArtistsSong(now, emptyList()))
    }

    @Test
    fun askedForTwiceItIsMadeOnce() = runBlocking {
        var made = 0
        val store = WarmStore<String>(2, CoroutineScope(Dispatchers.Default))
        val make: suspend () -> Pair<String?, Boolean> = { made++; delay(80); "x" to true }
        // Whoever asked first goes away; the work goes on for the second.
        val first = launch { store.of("a", make) }
        delay(20)
        first.cancel()
        assertEquals("x", async { store.of("a", make) }.await())
        assertEquals(1, made)
        assertTrue(store.has("a"))
        store.of("b", make)
        store.of("c", make)
        assertFalse(store.has("a"))
        assertEquals(3, made)
    }

    @Test
    fun aFailureIsNotKept() = runBlocking {
        val store = WarmStore<String>(2, CoroutineScope(Dispatchers.Default))
        assertNull(store.of("a") { null to false })
        assertNull(store.of("a") { error("no") })
        assertFalse(store.has("a"))
        assertEquals("x", store.of("a") { "x" to true })
        // Nobody in it is an answer.
        assertNull(store.of("b") { null to true })
        assertTrue(store.has("b"))
    }
}
