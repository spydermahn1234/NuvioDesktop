// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** fork:word-signs - a line that letters stand on, round the middle of the page. [closed]: they go round it. Pure. */
internal class LetterLine(private val points: List<Offset>, val closed: Boolean) {
    private val far = FloatArray(points.size).also { for (i in 1 until points.size) it[i] = it[i - 1] + hypot(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y) }
    val length: Float = far.last()

    /** Where a letter [at] along it stands, and how far it is turned, in degrees. */
    fun at(at: Float): Pair<Offset, Float> {
        val d = if (closed) at.mod(length) else at.coerceIn(0f, length)
        return point(d) to run {
            // From a little before to a little after: a letter is wide, and does not tip over in a corner.
            val a = if (closed) point((d - REACH).mod(length)) else point((d - REACH).coerceAtLeast(0f))
            val b = if (closed) point((d + REACH).mod(length)) else point((d + REACH).coerceAtMost(length))
            atan2(b.y - a.y, b.x - a.x) * 180f / PI.toFloat()
        }
    }

    private fun point(d: Float): Offset {
        val i = far.binarySearch(d).let { if (it >= 0) it else -it - 1 }.coerceIn(1, points.lastIndex)
        val t = ((d - far[i - 1]) / (far[i] - far[i - 1]).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
        return Offset(points[i - 1].x + (points[i].x - points[i - 1].x) * t, points[i - 1].y + (points[i].y - points[i - 1].y) * t)
    }

    companion object {
        private const val REACH = 34f
        private const val STEPS = 240
        /** [round]: every point becomes the middle of so many on both sides of it, so that no corner is left for letters to run into one another. */
        private fun of(closed: Boolean, round: Int = 0, f: (Float) -> Offset): LetterLine {
            val all = List(STEPS + 1) { f(it / STEPS.toFloat()) }
            if (round == 0) return LetterLine(all, closed)
            val soft = List(STEPS) { i -> (-round..round).fold(Offset.Zero) { sum, d -> sum + all[(i + d).mod(STEPS)] } / (2f * round + 1f) }
            return LetterLine(soft + soft.first(), closed)
        }
        private const val ROUND = 2f * PI.toFloat()

        /** From the dip, over the right side and down: so the first words stand upright. */
        val Heart: LetterLine by lazy {
            of(true, round = 15) { t ->
                val a = t * ROUND
                val s = sin(a)
                Offset(29f * 16f * s * s * s, -28f * (13f * cos(a) - 5f * cos(2 * a) - 2f * cos(3 * a) - cos(4 * a)) - 40f)
            }
        }

        /** The sign for what never ends. */
        val Forever: LetterLine by lazy { of(true) { t -> val a = t * ROUND + PI.toFloat() / 2f; Offset(-700f * cos(a), 560f * sin(a) * cos(a)) } }

        /** One arch over the page. */
        val Rainbow: LetterLine by lazy { of(false) { t -> val a = PI.toFloat() * (1f - (0.06f + 0.88f * t)); Offset(800f * cos(a), 300f - 560f * sin(a)) } }

        /** Two and a half times round, always nearer to the middle. */
        val Spiral: LetterLine by lazy { of(false) { t -> val a = t * ROUND * 2.5f - PI.toFloat(); val r = 400f - 290f * t; Offset(r * 1.35f * cos(a), r * sin(a)) } }
    }
}
