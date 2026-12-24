// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:lyric-show - two looks make one whole person, and the crowd stays in the picture. */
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

    @Test
    fun theCrowdIsLeftOut() {
        val out = CutoutPeople.withFaces(map { x, y -> if (onSinger(x, y) || onPasser(x, y)) 1f else 0f }, w, h, listOf(singer, passer))!!
        assertTrue(at(out, 0.37f, 0.2f) > 0.9f && at(out, 0.4f, 0.8f) > 0.9f)
        assertEquals(0f, at(out, 0.87f, 0.7f), "somebody in the crowd is cut out")
    }

    @Test
    fun withHalfAFaceNobodyIsCutOut() =
        assertNull(CutoutPeople.withFaces(map { x, y -> if (onFace(x, y)) 0.1f else if (onSinger(x, y)) 0.95f else 0f }, w, h, listOf(singer)))

    @Test
    fun withoutAFaceOnlyAFigureAloneIsCutOut() {
        val one = map { x, y -> if (onSinger(x, y)) 1f else 0f }
        assertContentEquals(one, CutoutPeople.withFaces(one, w, h, emptyList()))
        assertNull(CutoutPeople.withFaces(map { x, y -> if (onSinger(x, y) || onPasser(x, y)) 1f else 0f }, w, h, emptyList()))
    }

    @Test
    fun softHairStays() {
        val out = CutoutPeople.withFaces(map { x, y -> if (onSinger(x, y)) 1f else if (y in 0.1f..0.3f && x in 0.5f..0.53f) 0.5f else 0f }, w, h, listOf(singer))!!
        assertEquals(0.5f, at(out, 0.51f, 0.2f))
    }

    @Test
    fun theBandAreAllMainFaces() {
        val band = listOf(singer, singer.copy(left = 0.6f, right = 0.72f, bottom = 0.3f), passer)
        assertEquals(band.take(2), CutoutPeople.main(band))
    }
}
