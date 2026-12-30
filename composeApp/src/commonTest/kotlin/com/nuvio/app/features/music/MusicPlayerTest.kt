package com.nuvio.app.features.music

import com.nuvio.app.features.music.record.RecordSideRules
import com.nuvio.app.features.player.PlayerPlaybackSnapshot
import com.nuvio.app.features.trailer.TrailerPlaybackSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MusicPlayerTest {
    private fun album(n: Int) = MusicAlbum(
        "MPREb_x", "Album", listOf(MusicArtistRef("Artist")), "2020", "Album", null,
        (1..n).map { MusicTrack("id$it", "Track $it", emptyList(), 200, it, true) }, null,
    )

    private class Fake(
        val noVideo: Set<String> = emptySet(),
        val fallbackFor: Set<String> = emptySet(),
    ) {
        val calls = ArrayList<String>()
        val resolver: MusicTrackResolver = { track, _, mode ->
            calls += "${track.videoId}|$mode"
            when {
                mode == MusicPlayMode.Video && track.videoId in noVideo -> MusicResolution.NoVideo(track)
                else -> MusicResolution.Playable(
                    track, mode, track.videoId,
                    TrailerPlaybackSource(
                        videoUrl = "v-${track.videoId}-$mode",
                        fallback = if (track.videoId in fallbackFor) TrailerPlaybackSource(videoUrl = "fb-${track.videoId}") else null,
                    ),
                    viaCounterpart = mode == MusicPlayMode.Video,
                )
            }
        }
    }

    private fun player(fake: Fake): MusicPlayer =
        MusicPlayer(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), fake.resolver, now = { 0L })

    private fun MusicPlayer.playing(positionMs: Long, durationMs: Long = 200_000L) =
        onSnapshot(PlayerPlaybackSnapshot(isLoading = false, isPlaying = true, durationMs = durationMs, positionMs = positionMs))

    @Test
    fun playStartsTheTrackAndResolvesTheNextOneAhead() {
        val fake = Fake()
        val p = player(fake)
        p.play(album(3), trackIndex = 0)
        val s = p.state.value
        assertEquals("id1", s.track?.videoId)
        assertEquals("v-id1-Audio", s.source?.videoUrl)
        assertTrue(s.hasNext)
        assertTrue(s.isLoading)
        // The second track was resolved before anyone asked for it.
        assertTrue("id2|Audio" in fake.calls)
        assertFalse("id3|Audio" in fake.calls)
    }

    @Test
    fun playCanOpenTheTrackPartWayIn() {
        val p = player(Fake())
        p.play(album(3), trackIndex = 1, startPositionMs = 33_500L)
        val s = p.state.value
        assertEquals("id2", s.track?.videoId)
        assertEquals(33_500L, s.startPositionMs)
        assertEquals(33_500L, s.positionMs)
    }

    @Test
    fun aStartPositionIsNotCarriedToADifferentTrack() {
        // The requested track cannot be opened, so the next one plays: the chorus time was for the first, so it starts at 0.
        val unplayable = Fake().resolver.let { base ->
            val failing: MusicTrackResolver = { track, a, mode ->
                if (track.videoId == "id1") MusicResolution.Failed(track, "gone") else base(track, a, mode)
            }
            failing
        }
        val p = MusicPlayer(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), unplayable, now = { 0L })
        p.play(album(3), trackIndex = 0, startPositionMs = 33_500L)
        val s = p.state.value
        assertEquals("id2", s.track?.videoId)
        assertEquals(0L, s.startPositionMs)
    }

    @Test
    fun playbackRevisionChangesBeforeTheNewAlbumResolves() {
        val gate = CompletableDeferred<Unit>()
        val base = Fake().resolver
        val p = MusicPlayer(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), { track, album, mode ->
            if (album.title == "Second") gate.await()
            base(track, album, mode)
        })
        val first = album(1)
        p.play(first)
        val previous = p.requestRevision
        p.play(first.copy(browseId = "MPREb_second", title = "Second", tracks = listOf(first.tracks.single().copy(videoId = "second"))))
        assertTrue(p.requestRevision > previous)
        assertEquals(first, p.state.value.album, "the new request precedes the visible album")
        val pending = p.requestRevision
        p.stop()
        assertTrue(p.requestRevision > pending)
        gate.complete(Unit)
        assertFalse(p.state.value.isActive)
    }

    @Test
    fun naturalEndDoesNotSupersedeTemporaryPlaybackOwnership() {
        val p = player(Fake())
        p.play(album(1))
        p.setRepeat(MusicRepeat.Off)
        val revision = p.requestRevision
        p.playing(200_000L)
        p.onSurfaceEnded()
        assertEquals(revision, p.requestRevision)
        assertFalse(p.state.value.isActive)
    }

    @Test
    fun aNormalPlayStillStartsAtZero() {
        val p = player(Fake())
        p.play(album(2))
        assertEquals(0L, p.state.value.startPositionMs)
    }

    @Test
    fun endingMovesOnUsingTheResolutionAlreadyMade() {
        val fake = Fake()
        val p = player(fake)
        p.play(album(3))
        val firstLoad = p.state.value.loadId
        p.playing(positionMs = 199_000L)
        p.onSurfaceEnded()
        val s = p.state.value
        assertEquals("id2", s.track?.videoId)
        assertNotEquals(firstLoad, s.loadId)
        assertEquals(0L, s.startPositionMs)
        assertEquals(1, fake.calls.count { it == "id2|Audio" })
        // And the one after it is now being resolved.
        assertTrue("id3|Audio" in fake.calls)
    }

    @Test
    fun theLastTrackEndingStopsThePlayer() {
        val p = player(Fake())
        p.play(album(2), trackIndex = 1)
        p.playing(199_000L)
        p.onSurfaceEnded()
        assertFalse(p.state.value.isActive)
        assertNull(p.state.value.source)
    }

    @Test
    fun videoModeSkipsTracksWithNoVideoAndSaysSo() {
        val fake = Fake(noVideo = setOf("id2"))
        val p = player(fake)
        p.play(album(3), mode = MusicPlayMode.Video)
        p.playing(199_000L)
        p.onSurfaceEnded()
        val s = p.state.value
        assertEquals("id3", s.track?.videoId)
        assertEquals(2, s.trackIndex)
        assertNotNull(s.notice)
        assertTrue(s.notice!!.contains("Skipped 1"))
    }

    @Test
    fun videoToAudioKeepsTheStreamPlayingAndTheNextSongIsAudio() {
        val p = player(Fake())
        p.play(album(3))
        p.playing(10_000L)
        p.switchMode(MusicPlayMode.Video)
        val video = p.state.value
        p.playing(40_000L)
        p.switchMode(MusicPlayMode.Audio)
        val s = p.state.value
        assertEquals(MusicPlayMode.Audio, s.mode)
        assertEquals(video.loadId, s.loadId)
        assertEquals(video.source, s.source)
        assertTrue(s.videoCutPlaying)
        // Back to video on the same song: the stream never stopped, so nothing reloads.
        p.switchMode(MusicPlayMode.Video)
        assertEquals(video.loadId, p.state.value.loadId)
        p.switchMode(MusicPlayMode.Audio)
        p.playing(199_000L)
        p.onSurfaceEnded()
        assertEquals("v-id2-Audio", p.state.value.source?.videoUrl)
        assertEquals(MusicPlayMode.Audio, p.state.value.mode)
        assertTrue(!p.state.value.videoCutPlaying)
    }

    @Test
    fun switchingModeKeepsTheSongAndThePosition() {
        val p = player(Fake())
        p.play(album(3))
        p.playing(positionMs = 61_000L)
        p.switchMode(MusicPlayMode.Video)
        val s = p.state.value
        assertEquals(MusicPlayMode.Video, s.mode)
        assertEquals("id1", s.track?.videoId)
        assertEquals("v-id1-Video", s.source?.videoUrl)
        assertEquals(61_000L, s.startPositionMs)
        // The next track is now looked up for video, so the following advance stays in video mode.
        p.playing(199_000L)
        p.onSurfaceEnded()
        assertEquals("v-id2-Video", p.state.value.source?.videoUrl)
    }

    @Test
    fun switchingToVideoWithNoVideoLeavesTheSongPlaying() {
        val p = player(Fake(noVideo = setOf("id1")))
        p.play(album(2))
        val before = p.state.value
        p.playing(30_000L)
        p.switchMode(MusicPlayMode.Video)
        val s = p.state.value
        assertEquals(MusicPlayMode.Audio, s.mode)
        assertEquals(before.loadId, s.loadId)
        assertEquals(before.source, s.source)
        assertEquals("The video would not open", s.notice)
    }

    @Test
    fun aStreamThatFailsToOpenTriesItsFallbackThenSkips() {
        val p = player(Fake(fallbackFor = setOf("id1")))
        p.play(album(3))
        p.playing(0L)
        p.onSurfaceError()
        assertEquals("fb-id1", p.state.value.source?.videoUrl)
        assertEquals("id1", p.state.value.track?.videoId)
        // No fallback left: the album moves on rather than stalling.
        p.onSurfaceError()
        assertEquals("id2", p.state.value.track?.videoId)
        assertNotNull(p.state.value.notice)
    }

    @Test
    fun aSoundDeviceInUseKeepsTheSongAndThePlace() {
        val p = player(Fake(fallbackFor = setOf("id1")))
        p.play(album(3))
        p.playing(positionMs = 94_000L)
        // A film took it: paused by the film, then the device is gone. What the dead player still says changes nothing.
        p.pause()
        val load = p.state.value.loadId
        p.onSoundDeviceLost()
        p.playing(positionMs = 0L)
        p.onSurfaceEnded()
        p.onSurfaceError()
        assertEquals("id1", p.state.value.track?.videoId)
        assertEquals(load, p.state.value.loadId)
        assertEquals(94_000L, p.state.value.positionMs)
        p.resume()
        val s = p.state.value
        assertEquals("id1", s.track?.videoId)
        assertEquals(94_000L, s.startPositionMs)
        assertEquals(true, s.playWhenReady)
        assertEquals(true, s.loadId > load)
        // Still not to be had: it waits again, and says so.
        p.onSoundDeviceLost()
        assertEquals("id1", p.state.value.track?.videoId)
        assertEquals(false, p.state.value.playWhenReady)
        assertNotNull(p.state.value.notice)
        // Another song can be picked meanwhile.
        p.next()
        assertEquals("id2", p.state.value.track?.videoId)
    }

    @Test
    fun aStreamCutOffEarlyContinuesOnItsFallbackFromTheSamePlace() {
        val p = player(Fake(fallbackFor = setOf("id1")))
        p.play(album(3))
        p.playing(positionMs = 40_000L)
        p.onSurfaceEnded()
        val s = p.state.value
        assertEquals("id1", s.track?.videoId)
        assertEquals("fb-id1", s.source?.videoUrl)
        assertEquals(40_000L, s.startPositionMs)
    }

    @Test
    fun previousRestartsASongThatHasBeenPlayingAndOtherwiseGoesBack() {
        val p = player(Fake())
        p.play(album(3), trackIndex = 1)
        p.playing(positionMs = 30_000L)
        p.previous()
        assertEquals("id2", p.state.value.track?.videoId)
        assertEquals(0L, p.seekRequests.value?.positionMs)
        p.playing(positionMs = 1_000L)
        p.previous()
        assertEquals("id1", p.state.value.track?.videoId)
    }

    @Test
    fun pauseAndResumeOnlyChangeWhatIsWanted() {
        val p = player(Fake())
        p.play(album(2))
        val load = p.state.value.loadId
        p.togglePlayback()
        assertFalse(p.state.value.playWhenReady)
        assertEquals(load, p.state.value.loadId)
        p.togglePlayback()
        assertTrue(p.state.value.playWhenReady)
    }

    @Test
    fun pickingATrackWhilePausedPlaysThePickedTrack() {
        val p = player(Fake())
        p.play(album(3))
        p.pause()
        p.jumpTo(2)
        assertEquals("id3", p.state.value.track?.videoId)
        assertTrue(p.state.value.playWhenReady)
    }

    @Test
    fun anAlbumNothingInItCanPlayStartsNothing() {
        val nothing: MusicTrackResolver = { track, _, _ -> MusicResolution.Failed(track, "gone") }
        val p = MusicPlayer(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), nothing, now = { 0L })
        p.play(album(2), mode = MusicPlayMode.Video)
        assertFalse(p.state.value.isActive)
        assertNotNull(p.state.value.notice)
    }

    @Test
    fun anAlbumWithNoVideoForAnyTrackPlaysAsAudioInsteadOfDoingNothing() {
        // The mode came from the song that was playing; Play on another album must not leave that song going.
        val fake = Fake(noVideo = setOf("id1", "id2"))
        val p = player(fake)
        p.play(album(2), mode = MusicPlayMode.Video)
        val s = p.state.value
        assertTrue(s.isActive)
        assertEquals("id1", s.track?.videoId)
        assertEquals(MusicPlayMode.Audio, s.mode)
        assertNotNull(s.notice)
    }

    private fun albumOf(prefix: String, n: Int) = MusicAlbum(
        "MPREb_$prefix", prefix, listOf(MusicArtistRef("Artist")), "2020", "Album", null,
        (1..n).map { MusicTrack("$prefix$it", "Track $it", emptyList(), 200, it, true) }, null,
    )

    @Test
    fun playAlbumsCarriesOnIntoTheNextAlbumAndStopsAfterTheLast() {
        val p = player(Fake())
        p.playAlbums(listOf(albumOf("a", 1), albumOf("b", 2)))
        assertEquals("a1", p.state.value.track?.videoId)
        // The first album has one track, but another album is queued, so Next is on.
        assertTrue(p.state.value.hasNext)
        p.playing(positionMs = 199_000L)
        p.onSurfaceEnded()
        assertEquals("b1", p.state.value.track?.videoId)
        assertEquals("MPREb_b", p.state.value.album?.browseId)
        p.playing(positionMs = 199_000L)
        p.onSurfaceEnded()
        assertEquals("b2", p.state.value.track?.videoId)
        assertFalse(p.state.value.hasNext)
        p.playing(positionMs = 199_000L)
        p.onSurfaceEnded()
        assertFalse(p.state.value.isActive)
    }

    @Test
    fun nextAtTheEndOfAnAlbumStartsTheQueuedOne() {
        val p = player(Fake())
        p.playAlbums(listOf(albumOf("a", 1), albumOf("b", 1)))
        p.next()
        assertEquals("b1", p.state.value.track?.videoId)
    }

    @Test
    fun playingAnAlbumAfterPlayAlbumsDropsTheQueuedOnes() {
        val p = player(Fake())
        p.playAlbums(listOf(albumOf("a", 1), albumOf("b", 1)))
        p.play(albumOf("c", 1))
        assertFalse(p.state.value.hasNext)
        p.playing(positionMs = 199_000L)
        p.onSurfaceEnded()
        assertFalse(p.state.value.isActive)
    }

    @Test
    fun playAlbumsSkipsAlbumsWithNoTracks() {
        val p = player(Fake())
        p.playAlbums(listOf(albumOf("a", 0), albumOf("b", 1)))
        assertEquals("b1", p.state.value.track?.videoId)
    }

    @Test
    fun enqueueStartsAnIdlePlayerAndOtherwisePlaysAfterwards() {
        val p = player(Fake())
        assertFalse(p.enqueue(albumOf("a", 1)))
        assertEquals("a1", p.state.value.track?.videoId)
        assertTrue(p.enqueue(albumOf("b", 1)))
        assertTrue(p.state.value.hasNext)
        assertEquals(listOf("b1"), p.upNext(4).map { it.videoId })
        p.playing(positionMs = 199_000L)
        p.onSurfaceEnded()
        assertEquals("b1", p.state.value.track?.videoId)
    }

    @Test
    fun formatsTimes() {
        assertEquals("0:00", formatMusicTime(-5))
        assertEquals("3:07", formatMusicTime(187_000))
        assertEquals("1:02:09", formatMusicTime(3_729_000))
    }

    // fork:music - the open dock's queue controls.
    @Test
    fun removeUpNextTakesOneTrackOutOfTheRest() {
        val p = player(Fake())
        p.play(album(4), trackIndex = 0)
        p.removeUpNext(album(4).tracks[1])
        assertEquals(listOf("id3", "id4"), p.upNext(10).map { it.videoId })
        assertTrue(p.state.value.hasNext)
    }

    @Test
    fun playTrackNextMovesATrackToTheFront() {
        val p = player(Fake())
        p.play(album(4), trackIndex = 0)
        p.playTrackNext(album(4).tracks[3])
        assertEquals(listOf("id4", "id2", "id3"), p.upNext(10).map { it.videoId })
    }

    @Test
    fun clearUpNextEmptiesTheQueueAndKeepsTheSong() {
        val p = player(Fake())
        p.play(album(4), trackIndex = 0)
        p.clearUpNext()
        assertTrue(p.upNext(10).isEmpty())
        assertFalse(p.state.value.hasNext)
        assertEquals("id1", p.state.value.track?.videoId)
    }

    @Test
    fun repeatOneReplaysTheSongAndRepeatAllRestartsTheQueue() {
        val p = player(Fake())
        p.play(album(2), trackIndex = 0)
        p.playing(positionMs = 199_000L)
        p.setRepeat(MusicRepeat.One)
        val load = p.state.value.loadId
        p.onSurfaceEnded()
        assertEquals("id1", p.state.value.track?.videoId)
        assertNotEquals(load, p.state.value.loadId)
        p.setRepeat(MusicRepeat.All)
        p.next()
        assertEquals("id2", p.state.value.track?.videoId)
        p.onSurfaceEnded()
        assertEquals("id1", p.state.value.track?.videoId)
    }

    // fork:side-a-side-b - an album played as a record: 2 + 2 tracks (equal lengths split after track 2).
    private fun MusicPlayer.playRecord(n: Int = 4) = album(n).let { playAsRecord(it, RecordSideRules.split(it.tracks)) }

    @Test
    fun aRecordStopsAtTheEndOfSideAAndFlipPlaysSideB() {
        val p = player(Fake())
        p.playRecord()
        assertEquals(0, p.state.value.record?.side)
        p.playing(199_000L)
        p.onSurfaceEnded()
        assertEquals("id2", p.state.value.track?.videoId)
        p.playing(199_000L)
        p.onSurfaceEnded()
        val s = p.state.value
        assertEquals("id2", s.track?.videoId)
        assertEquals(true, s.record?.awaitingFlip)
        assertFalse(s.playWhenReady)
        p.flip()
        val b = p.state.value
        assertEquals("id3", b.track?.videoId)
        assertEquals(1, b.record?.side)
        assertEquals(false, b.record?.awaitingFlip)
        assertTrue(b.playWhenReady)
    }

    @Test
    fun resumeAndPlayPauseTurnTheRecordOver() {
        val p = player(Fake())
        p.playRecord()
        p.jumpTo(1)
        p.playing(199_000L)
        p.onSurfaceEnded()
        p.resume()
        assertEquals("id3", p.state.value.track?.videoId)
        val q = player(Fake())
        q.playRecord()
        q.jumpTo(1)
        q.playing(199_000L)
        q.onSurfaceEnded()
        q.togglePlayback()
        assertEquals("id3", q.state.value.track?.videoId)
        assertEquals(1, q.state.value.record?.side)
    }

    @Test
    fun nextAtTheEndOfASideWaitsForTheFlip() {
        val p = player(Fake())
        p.playRecord()
        p.next()
        assertEquals("id2", p.state.value.track?.videoId)
        p.next()
        assertEquals("id2", p.state.value.track?.videoId)
        assertEquals(true, p.state.value.record?.awaitingFlip)
        assertFalse(p.state.value.playWhenReady)
    }

    @Test
    fun playingAnAlbumClearsTheRecord() {
        val p = player(Fake())
        p.playRecord()
        assertNotNull(p.state.value.record)
        p.play(album(4))
        assertNull(p.state.value.record)
        p.next()
        p.next()
        assertEquals("id3", p.state.value.track?.videoId)
    }

    @Test
    fun nothingIsQueuedGaplesslyAcrossTheSideBreak() {
        val p = player(Fake())
        p.playRecord()
        assertNotNull(p.state.value.gaplessNext)
        p.jumpTo(1)
        assertNull(p.state.value.gaplessNext)
    }

    @Test
    fun theLastSideEndingStopsTheRecordEvenOnRepeatAll() {
        val p = player(Fake())
        p.playRecord()
        p.setRepeat(MusicRepeat.All)
        p.setShuffled(true)
        assertFalse(p.state.value.shuffled)
        p.jumpTo(3)
        p.playing(199_000L)
        p.onSurfaceEnded()
        assertFalse(p.state.value.isActive)
        assertNull(p.state.value.record)
    }
}
