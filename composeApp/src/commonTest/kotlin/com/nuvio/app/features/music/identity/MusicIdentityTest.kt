package com.nuvio.app.features.music.identity

import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicArtistRef
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.library.ArtistArtwork
import com.nuvio.app.features.music.library.LibraryArtist
import com.nuvio.app.features.music.library.LibraryRelease
import com.nuvio.app.features.music.library.MusicLibraryState
import com.nuvio.app.features.music.library.ReleaseArtwork
import com.nuvio.app.features.music.library.ReleaseKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MusicIdentityTest {
    private fun release(key: String, cover: String?, date: String = "2020", yt: String? = null) = LibraryRelease(
        key = key, title = key, kind = ReleaseKind.Album, year = date.take(4), releaseDate = date,
        ytBrowseId = yt, art = ReleaseArtwork(covers = listOfNotNull(cover)),
    )

    private fun artist(
        art: ArtistArtwork = ArtistArtwork(),
        releases: List<LibraryRelease> = emptyList(),
        id: String = "UC1",
        name: String = "Hozier",
        mood: String? = null,
        palette: ArtworkPalette? = null,
    ) = LibraryArtist(id = id, name = name, art = art, releases = releases, mood = mood, palette = palette)

    @Test
    fun heroFollowsTheFallbackChain() {
        val covers = listOf(release("old", "c-old", "2014"), release("new", "c-new", "2024"))
        val all = ArtistArtwork(backgrounds = listOf("bg1", "bg2"), banner = "ban", wideThumb = "wide", thumb = "t")
        assertEquals(HeroImage("bg1", HeroSource.ArtistBackground), artist(all, covers).identity().hero)
        assertEquals(HeroImage("ban", HeroSource.Banner), artist(all.copy(backgrounds = emptyList()), covers).identity().hero)
        assertEquals(HeroImage("wide", HeroSource.WideThumb), artist(all.copy(backgrounds = emptyList(), banner = null), covers).identity().hero)
        // Last rung: the newest cover, to be blurred.
        assertEquals(HeroImage("c-new", HeroSource.BlurredCover), artist(ArtistArtwork(thumb = "t"), covers).identity().hero)
        assertNull(artist().identity().hero)
    }

    @Test
    fun logoAndCutoutPreferTheBetterVariant() {
        val id = artist(ArtistArtwork(logo = "l", logoHd = "lhd", clearArt = "ca", cutout = "co")).identity()
        assertEquals("lhd", id.logoUrl)
        assertEquals("ca", id.cutoutUrl)
        assertNull(artist().identity().logoUrl)
    }

    @Test
    fun anArtistWithNoArtNeverAsksForAPalette() {
        val id = artist().identity()
        assertTrue(id.paletteSources.isEmpty())
        assertFalse(id.needsPalette)
        assertNull(id.palette)
    }

    @Test
    fun motionComesFromMoodThenStyleAndGenre() {
        assertEquals(MotionProfile.Calm, motionProfile("Melancholy", null))
        assertEquals(MotionProfile.Driven, motionProfile("Aggressive", "Rock/Pop"))
        assertEquals(MotionProfile.Driven, motionProfile(null, "Heavy Metal"))
        assertEquals(MotionProfile.Calm, motionProfile(null, null, listOf("Folk")))
        assertEquals(MotionProfile.Steady, motionProfile(null, null))
        assertEquals(MotionProfile.Steady, motionProfile("Happy", "Pop"))
        // A mood that says both is a tie, and form breaks it.
        assertEquals(MotionProfile.Driven, motionProfile("Calm but intense", "Punk"))
        // Mood beats style.
        assertEquals(MotionProfile.Calm, motionProfile("Peaceful", "Metal"))
    }

    @Test
    fun theArtistWhoIsPlayingIsFoundByChannelIdThenByName() {
        val hozier = artist(id = "UC1", name = "Hozier")
        val metallica = artist(id = "UC2", name = "Metallica")
        val library = MusicLibraryState(artists = listOf(hozier, metallica))
        fun track(vararg refs: MusicArtistRef) = MusicTrack("v", "t", refs.toList(), 100, 1, true)

        assertEquals("UC2", playingArtist(track(MusicArtistRef("Whoever", "UC2")), null, library)?.id)
        assertEquals("UC1", playingArtist(track(MusicArtistRef("hozier")), null, library)?.id)
        val album = MusicAlbum("MPREb", "A", listOf(MusicArtistRef("Metallica", null)), null, null, null, emptyList(), null)
        assertEquals("UC2", playingArtist(null, album, library)?.id)
        assertNull(playingArtist(track(MusicArtistRef("Someone Else", "UC9")), null, library))
        assertNull(playingArtist(null, null, library))
    }

}
