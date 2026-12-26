package com.nuvio.app.features.music.fanart

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.music.ArtistPictures
import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicAlbumSummary
import com.nuvio.app.features.music.MusicArtist
import com.nuvio.app.features.music.MusicArtistRef
import com.nuvio.app.features.music.MusicArtistSummary
import com.nuvio.app.features.music.MusicCatalog
import com.nuvio.app.features.music.MusicPlayer
import com.nuvio.app.features.music.MusicResolution
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.MusicPlayMode
import com.nuvio.app.features.music.MusicRepeat
import com.nuvio.app.features.music.library.MusicAccountShelves
import com.nuvio.app.features.music.library.MusicLibraryState
import com.nuvio.app.features.player.PlayerPlaybackSnapshot
import com.nuvio.app.features.trailer.TrailerPlaybackSource
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

/** fork:discover - the page driven with keys, and what played before coming back. */
@OptIn(ExperimentalComposeUiApi::class, androidx.compose.ui.InternalComposeUiApi::class)
class FanartDiscoverTest {
    private object Nothing : MusicCatalog {
        override suspend fun searchAlbums(query: String): List<MusicAlbumSummary> = emptyList()
        override suspend fun searchArtists(query: String): List<MusicArtistSummary> = emptyList()
        override suspend fun album(browseId: String): MusicAlbum? = null
        override suspend fun artist(browseId: String): MusicArtist? = null
    }

    private fun player() = MusicPlayer(CoroutineScope(Dispatchers.Unconfined), resolver = { t, _, mode ->
        MusicResolution.Playable(t, mode, t.videoId, TrailerPlaybackSource("https://x/${t.videoId}"), viaCounterpart = false)
    })

    private fun card(name: String) = DiscoverCard("UC$name", MusicArtist("UC$name", name, null, emptyList()), null, emptyList(), listOf("folk", "Wales", "since 2009", "4 albums"),
        "$name began on the street with a guitar and a loop pedal, and sings long stories about illness, money and hope.")

    private fun shot(scene: ImageComposeScene, name: String, at: Long): Bitmap {
        val image = scene.render(at)
        runCatching { File(File("build/test-screenshots").apply { mkdirs() }, "fanart_music_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
        return Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
    }

    @Test
    fun theKeysOfDiscover() {
        val deck = DiscoverMemory.deck
        deck.levels.clear()
        deck.levels += DiscoverLevel(null).apply {
            finds = listOf(DiscoverFind("Jamiroquai", "You played them 26 times, and they are not in your library"), DiscoverFind("King Gizzard & The Lizard Wizard", "Because you play Ren and Eminem"), DiscoverFind("Passenger", "Because you play Ren"))
            full = true
        }
        deck.level!!.finds.forEach { deck.cards[it.key] = card(it.name) }
        val state = FanartMusicState(MusicPlace.Front).apply { go(MusicPlace.Discover) }
        val player = player()
        var ns = 0L
        val scene = ImageComposeScene(width = 1920, height = 1080, density = Density(1f)) {
            CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) {
                FanartMusic(state, MusicLibraryState(), emptyList(), MusicAccountShelves.State(), emptyList(), Nothing, player, {}, {}, artOf = { _, _, _ -> ArtistPictures(emptyList()) })
            }
        }
        fun frames(n: Int) = repeat(n) { ns += 50_000_000L; scene.render(ns).close(); Thread.sleep(12) }
        fun press(key: Key) {
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
            frames(1)
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
            frames(24)
        }
        try {
            frames(40)
            shot(scene, "discover", ns)
            press(Key.DirectionRight)
            assertEquals("King Gizzard & The Lizard Wizard", deck.find?.name)
            shot(scene, "discover_long", ns)
            press(Key.Enter)
            assertEquals(true, deck.kept["UCKing Gizzard & The Lizard Wizard"], "OK does not add")
            assertEquals(1, deck.sweeps)
            press(Key.Enter)
            assertEquals(true, deck.kept["UCKing Gizzard & The Lizard Wizard"], "a second quick OK takes them out")
            press(Key.DirectionRight)
            press(Key.DirectionRight)
            assertEquals("Passenger", deck.find?.name)
            press(Key.DirectionLeft)
            press(Key.DirectionLeft)
            assertEquals("Jamiroquai", deck.find?.name)
            press(Key.DirectionDown)
            assertEquals("Jamiroquai", deck.level?.from)
            press(Key.Escape)
            assertEquals(null, deck.level?.from, "Back does not go back a row")
            assertEquals(MusicPlace.Discover, state.place)
            press(Key.Escape)
            assertEquals(MusicPlace.Front, state.place, "Back does not leave the first row")
        } finally {
            scene.close()
            deck.levels.clear()
            deck.kept.clear()
        }
    }

    @Test
    fun somebodyNewIsMetOnAddToTheLibrary() {
        val state = FanartMusicState(MusicPlace.Artist("UCnew", "Passenger"))
        val scene = ImageComposeScene(width = 1920, height = 1080, density = Density(1f)) {
            CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) {
                FanartMusic(state, MusicLibraryState(), emptyList(), MusicAccountShelves.State(), emptyList(), Nothing, player(), {}, {}, artOf = { _, _, _ -> ArtistPictures(emptyList()) })
            }
        }
        try {
            repeat(40) { scene.render(it * 50_000_000L).close(); Thread.sleep(12) }
            val shot = shot(scene, "artist_new", 3_000_000_000L)
            var lit = 0
            for (y in 200 until 270 step 2) for (x in 500 until 1420 step 2) if (shot.getColor(x, y) shr 16 and 0xFF > 200) lit++
            assertTrue(lit > 400, "the words over the name are not there: $lit")
            assertEquals(0, state.artistWord(MusicPlace.Artist("UCnew", "Passenger"), saved = false))
        } finally {
            scene.close()
        }
    }

    @Test
    fun whatPlayedBeforeGoesOnWhereItWas() {
        fun track(id: String) = MusicTrack(id, id, listOf(MusicArtistRef("Ren")), 200, 1, true)
        fun album(id: String, vararg songs: String) = MusicAlbum(id, id, emptyList(), null, null, null, songs.map(::track), null)
        val player = player()
        player.play(album("own", "a", "b", "c"), trackIndex = 1)
        player.enqueue(album("next", "d"))
        player.setRepeat(MusicRepeat.All)
        player.onSnapshot(PlayerPlaybackSnapshot(isLoading = false, isPlaying = true, positionMs = 61_000L, durationMs = 200_000L))
        val held = player.hold()!!
        player.setRepeat(MusicRepeat.Off)
        player.play(album("clip", "x"), mode = MusicPlayMode.Audio, startPositionMs = 40_000L)
        assertEquals("x", player.state.value.track?.videoId)
        player.giveBack(held)
        player.state.value.let {
            assertEquals("b", it.track?.videoId)
            assertEquals(61_000L, it.startPositionMs)
            assertEquals(MusicRepeat.All, it.repeat)
        }
        assertEquals(listOf("c", "d"), player.upNext(5).map { it.videoId })
        player.next()
        assertEquals("c", player.state.value.track?.videoId)
    }
}
