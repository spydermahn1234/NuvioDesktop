// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:lyric-show - two models make one whole person, and the crowd stays in the picture. */
class CutoutPeopleTest {
    private val side = 80
    private val small = 40
    private val singer = FanartShowRules.Box(0.3f, 0.1f, 0.45f, 0.35f)
    private val passer = FanartShowRules.Box(0.85f, 0.4f, 0.9f, 0.48f)
    private fun map(n: Int, value: (x: Float, y: Float) -> Float) = FloatArray(n * n) { value((it % n + 0.5f) / n, (it / n + 0.5f) / n) }
    private fun onSinger(x: Float, y: Float) = x in 0.25f..0.5f && y > 0.05f
    private fun onFace(x: Float, y: Float) = x in 0.3f..0.45f && y in 0.1f..0.35f
    private fun onPasser(x: Float, y: Float) = x in 0.8f..0.95f && y > 0.35f
    private fun at(m: FloatArray, x: Float, y: Float) = m[(y * side).toInt() * side + (x * side).toInt()]

    /** The subject without its face. */
    private val half = map(side) { x, y -> if (onFace(x, y)) 0.1f else if (onSinger(x, y)) 0.95f else if (onPasser(x, y)) 0.6f else 0f }
    private val people = map(small) { x, y -> if (onSinger(x, y) || onPasser(x, y)) 1f else 0f }

    @Test
    fun theFaceIsMadeWholeAndTheCrowdIsLeftOut() {
        val out = CutoutPeople.together(half, side, people, small, listOf(singer, passer))!!
        assertTrue(at(out, 0.37f, 0.2f) > 0.9f, "the face is missing")
        assertTrue(at(out, 0.4f, 0.8f) > 0.9f, "the body is missing")
        assertEquals(0f, at(out, 0.87f, 0.7f), "somebody in the crowd is cut out")
    }

    @Test
    fun withHalfAFaceNobodyIsCutOut() {
        assertNull(CutoutPeople.together(half, side, null, 0, listOf(singer)))
        assertNull(CutoutPeople.together(half, side, map(small) { _, _ -> 0f }, small, listOf(singer)))
    }

    @Test
    fun withoutAFaceTheSubjectIsAsItWas() = assertContentEquals(half, CutoutPeople.together(half, side, people, small, emptyList()))

    @Test
    fun theBandAreAllMainFaces() {
        val band = listOf(singer, singer.copy(left = 0.6f, right = 0.72f, bottom = 0.3f), passer)
        assertEquals(band.take(2), CutoutPeople.main(band))
    }
}
