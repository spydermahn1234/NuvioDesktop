// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:lyric-show - two looks make one whole person, and when they do not agree nobody is cut out. */
class CutoutPeopleTest {
    private val w = 120
    private val h = 80
    private val singer = FanartShowRules.Box(0.3f, 0.1f, 0.45f, 0.35f)
    private val passer = FanartShowRules.Box(0.85f, 0.4f, 0.9f, 0.48f)
    private fun map(value: (x: Float, y: Float) -> Float) = FloatArray(w * h) { value((it % w + 0.5f) / w, (it / w + 0.5f) / h) }
    private fun onSinger(x: Float, y: Float) = x in 0.25f..0.5f && y > 0.05f
    private fun onFace(x: Float, y: Float) = x in 0.3f..0.45f && y in 0.1f..0.35f
    private fun onPasser(x: Float, y: Float) = x in 0.8f..0.95f && y > 0.35f
    private fun at(m: FloatArray, x: Float, y: Float) = m[(y * h).toInt() * w + (x * w).toInt()]

    @Test
    fun aHoleIsFilledAndAWallIsNot() {
        // The small look has a hole in the jacket; the large one has it whole, and takes the wall beside them for a person.
        val shape = map { x, y -> if (onSinger(x, y) && !(x in 0.35f..0.4f && y in 0.6f..0.7f)) 1f else 0f }
        val fine = map { x, y -> if (onSinger(x, y) || (x in 0.5f..0.7f && y in 0.3f..0.6f)) 1f else 0f }
        val out = CutoutPeople.join(shape, fine, w, h)
        assertTrue(at(out, 0.375f, 0.65f) > 0.9f, "the hole is still there")
        assertTrue(at(out, 0.6f, 0.45f) < 0.1f, "the wall is cut out")
        assertTrue(at(out, 0.3f, 0.9f) > 0.9f)
    }

    private val whole = map { x, y -> if (onSinger(x, y)) 1f else 0f }

    @Test
    fun whenBothLooksAgreeTheyAreCutOut() {
        val out = CutoutPeople.of(whole, whole, w, h, listOf(singer))!!
        assertTrue(at(out, 0.37f, 0.2f) > 0.9f && at(out, 0.4f, 0.8f) > 0.9f)
    }

    @Test
    fun withHalfAHeadInOneLookNobodyIsCutOut() {
        // The top of a dark head on a dark wall: very little of the whole shape, but much of the head.
        val scalped = map { x, y -> if (onSinger(x, y) && !(y < 0.12f && x > 0.36f)) 1f else 0f }
        assertTrue(CutoutPeople.alike(whole, scalped, w, h, emptyList()))
        assertNull(CutoutPeople.of(whole, scalped, w, h, listOf(singer)))
        assertNull(CutoutPeople.of(scalped, whole, w, h, listOf(singer)))
    }

    @Test
    fun ofThreeLooksTheMiddleOneCounts() {
        val behind = map { x, y -> if (onSinger(x, y) || (x in 0.5f..0.56f && y in 0.15f..0.35f)) 1f else 0f }
        val noHat = map { x, y -> if (onSinger(x, y) && y > 0.075f) 1f else 0f }
        val out = CutoutPeople.ofThree(behind, noHat, whole, w, h, listOf(singer))!!
        assertTrue(at(out, 0.4f, 0.06f) > 0.9f, "the hat is gone")
        assertTrue(at(out, 0.53f, 0.25f) < 0.1f, "who stood behind is cut out")
        assertNull(CutoutPeople.ofThree(behind, FloatArray(w * h), FloatArray(w * h), w, h, listOf(singer)))
    }

    @Test
    fun whenTheLooksSeeSomethingElseNobodyIsCutOut() {
        assertNull(CutoutPeople.of(whole, map { x, y -> if (onPasser(x, y)) 1f else 0f }, w, h, emptyList()))
        assertNull(CutoutPeople.of(whole, FloatArray(w * h), w, h, emptyList()))
        assertNull(CutoutPeople.of(FloatArray(w * h), FloatArray(w * h), w, h, emptyList()))
    }

    @Test
    fun withHalfAFaceNobodyIsCutOut() {
        val half = map { x, y -> if (onFace(x, y) && x < 0.375f) 0f else if (onSinger(x, y)) 1f else 0f }
        assertNull(CutoutPeople.of(half, half, w, h, listOf(singer)))
    }

    @Test
    fun somebodyLeftOutAltogetherIsNoReasonToStop() {
        val other = singer.copy(left = 0.7f, right = 0.85f)
        assertTrue(CutoutPeople.of(whole, whole, w, h, listOf(singer, other)) != null)
        assertNull(CutoutPeople.of(whole, whole, w, h, listOf(other)), "the only face is not in it")
    }

    @Test
    fun aRecordSleeveIsNobody() {
        val sleeve = map { x, y -> if (x in 0.1f..0.9f && y in 0.3f..0.7f) 1f else 0f }
        assertNull(CutoutPeople.of(sleeve, sleeve, w, h, emptyList()))
    }

    @Test
    fun specksGoAndSoftHairStays() {
        val seen = map { x, y -> if (onSinger(x, y)) 1f else if (y in 0.1f..0.3f && x in 0.5f..0.53f) 0.4f else if (x in 0.9f..0.93f && y in 0.8f..0.85f) 1f else 0f }
        val out = CutoutPeople.of(seen, seen, w, h, listOf(singer))!!
        assertEquals(0.4f, at(out, 0.52f, 0.2f), 0.001f)
        assertEquals(0f, at(out, 0.915f, 0.82f))
    }

    @Test
    fun aHairBeforeAWhiteWallIsNotWhite() {
        // Half of the point is a black hair, half a white wall.
        assertEquals(0f, CutoutRules.own(0.5f, 0f, 1f, 0.5f), 0.001f)
        assertEquals(0.3f, CutoutRules.own(0.3f, 0.9f, 1f, 1f), 0.001f)
        val white = map { x, _ -> if (x > 0.5f) 1f else 0f }
        assertTrue(at(CutoutRules.near(white, map { x, _ -> if (x < 0.5f) 1f else 0f }, w, h, 6), 0.52f, 0.5f) < 0.01f)
    }

    @Test
    fun theBandAreAllMainFaces() {
        val band = listOf(singer, singer.copy(left = 0.6f, right = 0.72f, bottom = 0.3f), passer)
        assertEquals(band.take(2), CutoutPeople.main(band))
    }
}
