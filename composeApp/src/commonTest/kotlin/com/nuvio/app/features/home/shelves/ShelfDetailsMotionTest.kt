package com.nuvio.app.features.home.shelves

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShelfDetailsMotionTest {
    private val home = ShelfMotionRect(left = 144f, top = 640f, width = 1350f, height = 255f)
    private val page = ShelfMotionRect(left = 144f, top = 195f, width = 1350f, height = 255f)

    @Test
    fun lerpClampsProgress() {
        assertEquals(10f, ShelfDetailsMotion.lerp(10f, 20f, -1f))
        assertEquals(15f, ShelfDetailsMotion.lerp(10f, 20f, 0.5f))
        assertEquals(20f, ShelfDetailsMotion.lerp(10f, 20f, 2f))
    }

    @Test
    fun riseStartsBelowAndEndsInPlace() {
        assertEquals(ShelfDetailsMotion.RISE_DP, ShelfDetailsMotion.riseOffset(0f))
        assertEquals(0f, ShelfDetailsMotion.riseOffset(1f))
        assertEquals(30f, ShelfDetailsMotion.riseOffset(0.5f, riseDp = 60f))
    }

    @Test
    fun sameSizeBoxesOnlyShift() {
        val start = assertNotNull(ShelfDetailsMotion.logoTransform(home, page, 0f))
        assertEquals(0f, start.translationX)
        assertEquals(445f, start.translationY)
        assertEquals(1f, start.scale)
        val end = assertNotNull(ShelfDetailsMotion.logoTransform(home, page, 1f))
        assertEquals(ShelfLogoTransform(0f, 0f, 1f), end)
    }

    @Test
    fun smallerHomeLogoScalesUpAndKeepsItsBottomLeft() {
        val small = ShelfMotionRect(left = 200f, top = 700f, width = 675f, height = 127.5f)
        val start = assertNotNull(ShelfDetailsMotion.logoTransform(small, page, 0f))
        assertEquals(0.5f, start.scale)
        assertEquals(56f, start.translationX)
        // Drawn at page.top + ty with height page.height * scale: its bottom lands on the small box's bottom.
        assertEquals(small.bottom, page.top + start.translationY + page.height * start.scale)
        val mid = assertNotNull(ShelfDetailsMotion.logoTransform(small, page, 0.5f))
        assertTrue(mid.scale > 0.5f && mid.scale < 1f)
    }

    @Test
    fun noTransformWithoutBothBoxes() {
        assertNull(ShelfDetailsMotion.logoTransform(null, page, 0f))
        assertNull(ShelfDetailsMotion.logoTransform(home, null, 0f))
        assertNull(ShelfDetailsMotion.logoTransform(home, page.copy(width = 0f), 0f))
    }

    @Test
    fun linesRiseInOrderAndTheBandFollows() {
        val delays = ShelfDetailsMotion.LINE_DELAYS_MS
        assertEquals(5, delays.size)
        assertEquals(delays.sorted(), delays)
        assertTrue(ShelfDetailsMotion.BAND_DELAY_MS > delays.first())
        assertTrue(ShelfDetailsMotion.GLIDE_OUT_MS < ShelfDetailsMotion.GLIDE_IN_MS)
    }

    @Test
    fun crumbNewPartsStartAfterHomeAndTheRow() {
        assertEquals(2, ShelfDetailsMotion.firstNewCrumb(hasRow = true))
        assertEquals(1, ShelfDetailsMotion.firstNewCrumb(hasRow = false))
    }
}
