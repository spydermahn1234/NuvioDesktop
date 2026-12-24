package com.nuvio.app.features.youtube.fanart

import kotlin.test.Test
import kotlin.test.assertEquals

/** fork:fanart-look - the black bars in a wide film's thumbnail. */
class TubeBarsTest {
    private val wide = 16f / 9f
    private fun rows(top: Int, foot: Int, count: Int = 100) = IntArray(count) { if (it < top || it >= count - foot) 6 else 180 }

    @Test
    fun barsOverAndUnderAFilmAreCutOff() {
        assertEquals(1f / 0.76f, TubeBars.zoom(1280, 720, wide, rows(12, 12)), 0.001f)
        assertEquals(1f / 0.74f, TubeBars.zoom(1280, 720, wide, rows(12, 13)), 0.001f)
    }

    @Test
    fun aPictureWithoutBarsKeepsItsSize() {
        assertEquals(1f, TubeBars.zoom(1280, 720, wide, rows(0, 0)))
        // Dark at the top only, dark for the most part, or black from top to foot: that is the picture itself.
        assertEquals(1f, TubeBars.zoom(1280, 720, wide, rows(15, 0)))
        assertEquals(1f, TubeBars.zoom(1280, 720, wide, rows(35, 35)))
        assertEquals(1f, TubeBars.zoom(1280, 720, wide, IntArray(100)))
        assertEquals(1f, TubeBars.zoom(1280, 720, wide, IntArray(0)))
    }

    @Test
    fun theBarsOfAnOldThumbnailAreGoneAlready() {
        // 480 x 360 round a 16:9 picture: filling the tile cuts 45 lines at the top and at the foot.
        assertEquals(1f, TubeBars.zoom(480, 360, wide, rows(45, 45, 360)))
    }
}
