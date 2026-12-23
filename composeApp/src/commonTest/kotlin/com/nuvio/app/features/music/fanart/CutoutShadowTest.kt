// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertTrue

/** fork:lyric-show - a black shadow on the wall is not part of somebody, and a black shirt is. */
class CutoutShadowTest {
    private val w = 640
    private val h = 360

    /** A lit head on a dark shirt; the wall is grey, and beside the head is a round shadow with an edge [soft] wide. */
    private fun picture(soft: Float, shirt: Float = 0.05f): Pair<FloatArray, FloatArray> {
        fun head(x: Int, y: Int) = x in 200..320 && y in 40..240
        fun shirt(x: Int, y: Int) = y > 240 && x in 120..480
        val light = FloatArray(w * h) { i ->
            val x = i % w
            val y = i / w
            val out = (maxOf(abs(x - 350), abs(y - 200)) - 40).toFloat()
            when {
                head(x, y) -> 0.6f
                shirt(x, y) -> shirt
                else -> 0.006f + (out / soft).coerceIn(0f, 1f) * 0.4f
            }
        }
        val shape = FloatArray(w * h) { i ->
            val x = i % w
            val y = i / w
            if (head(x, y) || shirt(x, y) || (x in 320..394 && y in 156..240)) 1f else 0f
        }
        return shape to light
    }

    @Test
    fun aSoftBlackShadowGoes() {
        val (shape, light) = picture(soft = 30f)
        val out = CutoutShadow.remove(shape, light, w, h)
        assertTrue(out[200 * w + 360] == 0f && out[200 * w + 388] == 0f, "the shadow is still there")
        assertTrue(out[140 * w + 260] == 1f && out[300 * w + 300] == 1f && out[300 * w + 400] == 1f, "somebody lost a piece")
    }

    @Test
    fun aSharpBlackEdgeStays() {
        val (shape, light) = picture(soft = 1f)
        assertContentEquals(shape, CutoutShadow.remove(shape, light, w, h))
    }

    @Test
    fun blackHairIsKept() {
        val (shape, light) = picture(soft = 30f)
        assertContentEquals(shape, CutoutShadow.remove(shape, light, w, h, listOf(FanartShowRules.Box(300f / w, 150f / h, 420f / w, 260f / h))))
    }

    @Test
    fun blackClothesAreNotTakenForAShadow() {
        // As black as the shadow, and one with it: better a shadow too many than half a person.
        val (shape, light) = picture(soft = 30f, shirt = 0.006f)
        assertContentEquals(shape, CutoutShadow.remove(shape, light, w, h))
    }
}
