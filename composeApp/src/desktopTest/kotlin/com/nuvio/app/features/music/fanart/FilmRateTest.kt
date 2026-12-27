package com.nuvio.app.features.music.fanart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** fork:sharper-video */
class FilmRateTest {
    private fun said(fps: String) = "  Stream #0:0(eng): Video: av1 (Main) (av01 / 0x31307661), yuv420p(tv, bt709), 1920x1080, 1789 kb/s, $fps fps, $fps tbr, 24k tbn (default)"

    @Test
    fun aVideoKeepsItsOwnRate() {
        assertEquals(25.0, FilmRate.of(said("25")))
        assertEquals(23.976, FilmRate.of(said("23.98"))!!, 0.001)
        assertEquals(29.97, FilmRate.of(said("59.94"))!!, 0.001)
        assertEquals(25.0, FilmRate.of(said("50")))
        assertNull(FilmRate.of(said("1")))
        assertNull(FilmRate.of("No such file"))
    }
}
