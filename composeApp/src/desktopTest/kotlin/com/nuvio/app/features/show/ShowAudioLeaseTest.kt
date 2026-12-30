// FORK (Spyder): fork:the-show, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.show

import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicPlayer
import com.nuvio.app.features.music.MusicRepeat
import com.nuvio.app.features.music.MusicResolution
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.player.PlayerPlaybackSnapshot
import com.nuvio.app.features.trailer.TrailerPlaybackSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShowAudioLeaseTest {
    private class Fake {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        var now = "original, paused at 31s, repeat all"
        var revision = 0L
        var captures = 0
        var clears = 0
        val restored = mutableListOf<String>()
        var fade = CompletableDeferred<Unit>()
        var resolve = CompletableDeferred<Unit>()
        val lease = ShowAudioLease(
            scope, { revision },
            { captures++; now },
            { saved: String -> restored += saved; revision++; now = saved },
            { resolve.await() },
            { clears++ },
        )

        fun play(name: String) { now = name; revision++ }
        fun start() = lease.start { turn -> assertTrue(turn.change { play("trailer") }) }
        fun stop() = lease.stop { owns -> fade.await(); assertTrue(owns() || now == "external") }
        fun finish() { fade.complete(Unit); resolve.complete(Unit) }
    }

    private inline fun using(test: (Fake) -> Unit) {
        val f = Fake()
        try { test(f) } finally { f.scope.cancel() }
    }

    @Test fun repeatedStopNeverCancelsTheOnlyRestore() = using { f ->
        f.start(); f.stop(); f.stop()
        assertTrue(f.restored.isEmpty())
        f.finish()
        assertEquals(listOf("original, paused at 31s, repeat all"), f.restored)
        assertEquals(1, f.captures)
        f.stop()
        assertEquals(1, f.restored.size)
    }

    @Test fun reopeningDuringFadeKeepsTheFirstSnapshot() = using { f ->
        f.start(); f.stop(); f.start()
        assertEquals(1, f.captures)
        f.stop(); f.finish()
        assertEquals(listOf("original, paused at 31s, repeat all"), f.restored)
    }

    @Test fun reopeningDuringAsyncRestoreKeepsFirstSnapshot() = using { f ->
        f.start(); f.stop(); f.fade.complete(Unit)
        // Restoration command started; its resolver has not settled yet.
        assertEquals(1, f.restored.size)
        f.start(); f.stop(); f.resolve.complete(Unit)
        assertEquals(1, f.captures)
        assertEquals(listOf("original, paused at 31s, repeat all", "original, paused at 31s, repeat all"), f.restored)
    }

    @Test fun stopBeforeTemporaryPlayDoesNotRestartOriginalMusic() = using { f ->
        val load = CompletableDeferred<Unit>()
        f.lease.start { turn -> load.await(); turn.change { f.play("trailer") } }
        f.stop(); load.complete(Unit); f.finish()
        assertTrue(f.restored.isEmpty())
        assertEquals("original, paused at 31s, repeat all", f.now)
    }

    @Test fun stopWhileTemporaryRequestIsResolvingRestoresOriginalQueue() = using { f ->
        val load = CompletableDeferred<Unit>()
        f.lease.start { turn ->
            // MusicPlayer changes the request revision before its album is visible.
            assertTrue(turn.change { f.revision++ })
            load.await()
            turn.change { f.play("trailer") }
        }
        f.stop(); f.finish(); load.complete(Unit)
        assertEquals(listOf("original, paused at 31s, repeat all"), f.restored)
        assertEquals("original, paused at 31s, repeat all", f.now)
    }

    @Test fun newPlayerRequestDuringFadeWins() = using { f ->
        f.start(); f.stop(); f.play("external")
        f.finish()
        assertTrue(f.restored.isEmpty())
        assertEquals("external", f.now)
        assertFalse(f.lease.ownsPlayback())
    }

    @Test fun newRequestWhileFindingMusicCannotBeOverwritten() = using { f ->
        val load = CompletableDeferred<Unit>()
        f.lease.start { turn ->
            load.await()
            assertFalse(turn.change { f.play("trailer") })
        }
        f.play("external"); load.complete(Unit); f.stop(); f.finish()
        assertEquals("external", f.now)
        assertTrue(f.restored.isEmpty())
    }

    @Test fun lateStartupFromAnOlderTurnIsRejected() = using { f ->
        var earlier: (() -> Boolean)? = null
        f.lease.start { turn -> earlier = { turn.change { f.play("late") } } }
        f.start()
        assertFalse(earlier!!())
        assertEquals("trailer", f.now)
        f.stop(); f.finish()
    }

    @Test fun aFinishedRestoreAllowsANewOriginalSnapshot() = using { f ->
        f.start(); f.stop(); f.finish()
        f.play("another song")
        f.start(); f.stop()
        assertEquals(2, f.captures)
        assertEquals(listOf("original, paused at 31s, repeat all", "another song"), f.restored)
    }

    private fun album(name: String, count: Int = 1) = MusicAlbum(
        name, name, emptyList(), null, null, null,
        (1..count).map { MusicTrack("$name-$it", "$name $it", emptyList(), 200, it, true) }, null,
    )

    @Test fun realPlayerRestoresPausedQueueAfterRapidReopen() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val player = MusicPlayer(scope, { track, _, mode ->
                MusicResolution.Playable(track, mode, track.videoId, TrailerPlaybackSource(track.videoId), false)
            }, now = { 0L })
            val original = album("original", 3)
            player.play(original, trackIndex = 1)
            player.onSnapshot(PlayerPlaybackSnapshot(isLoading = false, isPlaying = true, durationMs = 200_000, positionMs = 31_000))
            player.pause()
            player.setRepeat(MusicRepeat.All)
            val fade = CompletableDeferred<Unit>()
            val lease = ShowAudioLease(scope, { player.requestRevision }, { player.hold() },
                { held -> if (held != null) player.giveBack(held) else player.stop() },
                { player.awaitRequest(it) }, {})
            fun open() = lease.start { turn ->
                turn.change { player.setRepeat(MusicRepeat.Off); player.play(album("trailer")) }
            }
            open(); lease.stop { fade.await() }; open(); lease.stop { fade.await() }; fade.complete(Unit)
            val state = player.state.value
            assertEquals(original, state.album)
            assertEquals(1, state.trackIndex)
            assertEquals(31_000L, state.positionMs)
            assertFalse(state.playWhenReady)
            assertEquals(MusicRepeat.All, state.repeat)
            assertTrue(state.hasNext)
        } finally { scope.cancel() }
    }

    @Test fun realPlayerNaturalTrailerEndStillLetsShowRestoreOriginal() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val player = MusicPlayer(scope, { track, _, mode ->
                MusicResolution.Playable(track, mode, track.videoId, TrailerPlaybackSource(track.videoId), false)
            }, now = { 0L })
            val original = album("original")
            player.play(original)
            val lease = ShowAudioLease(scope, { player.requestRevision }, { player.hold() },
                { held -> if (held != null) player.giveBack(held) else player.stop() },
                { player.awaitRequest(it) }, {})
            lease.start { turn -> turn.change { player.setRepeat(MusicRepeat.Off); player.play(album("trailer")) } }
            player.onSnapshot(PlayerPlaybackSnapshot(isLoading = false, isPlaying = true, durationMs = 200_000, positionMs = 200_000))
            player.onSurfaceEnded()
            assertFalse(player.state.value.isActive)
            lease.stop {}
            assertEquals(original, player.state.value.album)
        } finally { scope.cancel() }
    }

    @Test fun realPlayerDelayedExternalRequestWinsOverFade() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val resolving = CompletableDeferred<Unit>()
            val player = MusicPlayer(scope, { track, a, mode ->
                if (a.title == "external") resolving.await()
                MusicResolution.Playable(track, mode, track.videoId, TrailerPlaybackSource(track.videoId), false)
            }, now = { 0L })
            player.play(album("original"))
            val fade = CompletableDeferred<Unit>()
            val lease = ShowAudioLease(scope, { player.requestRevision }, { player.hold() },
                { held -> if (held != null) player.giveBack(held) else player.stop() },
                { player.awaitRequest(it) }, {})
            val trailer = album("trailer")
            val external = album("external")
            lease.start { turn -> turn.change { player.play(trailer) } }
            lease.stop { fade.await() }
            player.play(external)
            assertEquals(trailer, player.state.value.album, "the new request is still resolving")
            fade.complete(Unit)
            resolving.complete(Unit)
            assertEquals(external, player.state.value.album)
        } finally { scope.cancel() }
    }

}
