package com.nuvio.app.features.music

import com.nuvio.app.features.trailer.TrailerPlaybackSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:still-picture */
class StillPictureTest {
    private fun source(lines: Int, megabytes: Double, seconds: Int, square: Boolean = false) =
        TrailerPlaybackSource("https://x/videoplayback?clen=${(megabytes * 1_048_576).toLong()}&dur=$seconds.021&itag=399", "https://x/a", heightPx = lines, square = square)

    @Test
    fun aCoverIsNoVideo() {
        assertTrue(StillPicture.isSquare(1080, 1080))
        assertTrue(StillPicture.isSquare(732, 720))
        assertFalse(StillPicture.isSquare(1440, 1080))
        assertFalse(StillPicture.isSquare(0, 0))
        assertTrue(StillPicture.isStill(source(1080, 30.0, 200, square = true)))
        // A cover in the middle of a wide page.
        assertTrue(StillPicture.isStill(source(1080, 3.4, 255)))
    }

    @Test
    fun whatNickSawIsAVideo() {
        assertFalse(StillPicture.isStill(source(720, 22.0, 294)))
        assertFalse(StillPicture.isStill(source(1080, 23.0, 200)))
        assertFalse(StillPicture.isStill(source(480, 10.0, 240)))
        assertNull(StillPicture.kbps("https://x/videoplayback?dur=20"))
        assertFalse(StillPicture.isStill(TrailerPlaybackSource("https://x/manifest.m3u8")))
        assertEquals(400, StillPicture.kbps("https://x/v?a=1&clen=5000000&dur=100.0"))
    }
}
