package com.nuvio.app.features.home.fanart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FanartSplashRulesTest {
    private val r = FanartSplashRules

    @Test
    fun itStandsStillAndEndsWithTheWholeWindowClear() {
        assertEquals(0f, r.parted(0f))
        assertEquals(1f, r.slash(0f))
        assertEquals(1f, r.parted(1f), 0.001f)
        assertEquals(0f, r.slash(1f))
        // Wide, square and tall windows: the leaning edge is past the side at its widest.
        for (h in listOf(800f, 1080f, 1440f, 1920f)) {
            assertTrue(r.slashAt(0f, h) - r.travel(h) < 0f, "left half still there at $h")
            assertTrue(r.slashAt(h, h) + r.travel(h) > 1920f, "right half still there at $h")
        }
    }

    @Test
    fun theSlashReachesBothEdgesBeforeTheHalvesAreFarApart() {
        assertTrue(r.reach(0.28f, 1080f) >= 540f)
        assertTrue(r.parted(0.28f) < 0.02f)
        var last = -1f
        for (i in 0..50) r.parted(i / 50f).let { assertTrue(it >= last); last = it }
    }
}
