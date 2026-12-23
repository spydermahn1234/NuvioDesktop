// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.home.fanart.FanartPicture
import com.nuvio.app.features.music.ArtistPictures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import com.nuvio.app.features.music.ArtistFanartRepository
import kotlinx.coroutines.runBlocking

/** fork:artist-names - an artist's picture when the look-up fails, finds nothing, or finds a picture that does not load. */
class MusicPicturesTest {
    private fun shown(cover: String?, refused: Set<String> = emptySet(), vararg answers: ArtistPictures?): Pair<List<FanartPicture>, Int> {
        val out = ArrayList<FanartPicture>()
        var asked = 0
        runBlocking { musicPictures(cover, refused, { answers.getOrNull(asked++) }, listOf(0L, 0L, 0L)) { out += it } }
        return out to asked
    }

    @Test
    fun noAnswerIsAskedForAgain() {
        val (pictures, asked) = shown("cover", emptySet(), null, ArtistPictures(listOf("wide")))
        assertEquals(listOf(FanartPicture("cover", blurred = true), FanartPicture("wide")), pictures)
        assertEquals(2, asked)
        assertEquals(3, shown(null).second)
    }

    @Test
    fun anAnswerWithoutPicturesIsNot() {
        val (pictures, asked) = shown(null, emptySet(), ArtistPictures(emptyList(), "portrait"))
        assertEquals(listOf(FanartPicture("portrait", blurred = true)), pictures)
        assertEquals(1, asked)
    }

    @Test
    fun aPictureThatDoesNotLoadIsPassedOver() {
        assertEquals(listOf(FanartPicture("second")), shown("cover", setOf("first"), ArtistPictures(listOf("first", "second"))).first)
    }

    @Test
    fun youTubeMusicsWidePictureIsTakenAndItsSquareOneIsNot() {
        assertEquals("https://yt3.googleusercontent.com/abc=w2560-h1440-p-l90-rj", ArtistFanartRepository.widePicture("https://yt3.googleusercontent.com/abc=w2880-h1200-p-l90-rj"))
        assertNull(ArtistFanartRepository.widePicture("https://yt3.googleusercontent.com/abc=w544-h544-l90-rj"))
        assertNull(ArtistFanartRepository.widePicture("https://yt3.googleusercontent.com/abc=s900"))
    }
}
