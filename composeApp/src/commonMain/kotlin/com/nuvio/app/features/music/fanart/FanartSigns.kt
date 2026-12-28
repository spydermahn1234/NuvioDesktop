// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import com.nuvio.app.core.ui.FirstDraws
import com.nuvio.app.features.home.fanart.FanartInk
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/*
 * fork:word-signs - draws the signs of StageSigns.kt: a large one behind the words and behind whoever is in the picture, and small ones that go their
 * own way. Flat ink in the look's colour, no gradient. All of it is worked out from the place in the song, so a jump or a pause leaves nothing behind.
 */

/** The shapes, each on a square of 24 round (12, 12). */
internal object SignShapes {
    private const val MID = 12f

    private fun circle(x: Float, y: Float, r: Float) = "M${x - r} ${y}A$r $r 0 1 0 ${x + r} ${y}A$r $r 0 1 0 ${x - r} ${y}Z"

    private fun parsed(d: String): Path = PathParser().parsePathString(d).toPath().apply { fillType = PathFillType.EvenOdd }

    private fun star(points: Int, outer: Float, inner: Float, from: Float = -90f): String = (0 until points * 2).joinToString("L", "M", "Z") { i ->
        val a = (from + i * 180f / points) * PI.toFloat() / 180f
        val r = if (i % 2 == 0) outer else inner
        "${MID + r * cos(a)} ${MID + r * sin(a)}"
    }

    private fun gear(): String {
        val teeth = 9
        val s = StringBuilder()
        for (i in 0 until teeth) for ((share, r) in listOf(0.06f to 8.4f, 0.17f to 11.2f, 0.43f to 11.2f, 0.54f to 8.4f)) {
            val a = (i + share) * 2f * PI.toFloat() / teeth
            s.append(if (s.isEmpty()) "M" else "L").append(MID + r * cos(a)).append(' ').append(MID + r * sin(a))
        }
        return s.append("Z").append(circle(MID, MID, 3.6f)).toString()
    }

    private fun sun(): String = circle(MID, MID, 5.4f) + (0 until 10).joinToString("") { i ->
        val a = i * 2f * PI.toFloat() / 10
        fun p(r: Float, off: Float) = "${MID + r * cos(a + off)} ${MID + r * sin(a + off)}"
        "M${p(7.3f, -0.17f)}L${p(11.6f, -0.07f)}L${p(11.6f, 0.07f)}L${p(7.3f, 0.17f)}Z"
    }

    private const val HEART = "M12 21.5C3 14.5 1.5 10.5 1.5 7.5C1.5 4.5 3.9 2.5 6.6 2.5C9 2.5 11 3.8 12 6C13 3.8 15 2.5 17.4 2.5C20.1 2.5 22.5 4.5 22.5 7.5C22.5 10.5 21 14.5 12 21.5Z"

    private val made = HashMap<Sign, Path>()

    fun of(sign: Sign): Path = made.getOrPut(sign) { parsed(text(sign)) }

    /** These are lines, not areas. */
    fun lined(sign: Sign): Boolean = sign == Sign.Snow || sign == Sign.World

    private fun text(sign: Sign): String = when (sign) {
        Sign.Heart -> HEART
        Sign.BrokenHeart -> "M11.2 20.8C3 14.5 1.2 10.8 1.2 7.8C1.2 4.6 3.7 2.6 6.3 2.6C8.4 2.6 10.1 3.6 11 5.2L9.2 9L12 12L9.6 15.4Z M13 20.7L12 15.8L14.6 12L11.6 8.8L13.4 5C14.4 3.5 16 2.6 17.8 2.6C20.4 2.6 22.8 4.6 22.8 7.8C22.8 10.8 21 14.4 13 20.7Z"
        Sign.Kiss -> "M1 11.8C5 8 8 5.8 10 5.8C11 5.8 11.5 6.8 12 6.8C12.5 6.8 13 5.8 14 5.8C16 5.8 19 8 23 11.8C19 17 15.5 18.6 12 18.6C8.5 18.6 5 17 1 11.8Z M4.4 11.8C8 10.9 10 11.4 12 11.4C14 11.4 16 10.9 19.6 11.8C16 13.2 8 13.2 4.4 11.8Z"
        Sign.Star -> star(5, 11.3f, 4.7f)
        Sign.Moon -> "M15.2 1.6A10.6 10.6 0 1 0 22.4 15.4A8.7 8.7 0 0 1 15.2 1.6Z"
        Sign.Sun -> sun()
        Sign.Rain -> "M6.2 15.5A4.6 4.6 0 0 1 6 6.4A6.3 6.3 0 0 1 18 6A4.8 4.8 0 0 1 18 15.5Z M7.6 17.3L9.2 17.3L7.6 22.4L6 22.4Z M12.2 17.3L13.8 17.3L12.2 22.4L10.6 22.4Z M16.8 17.3L18.4 17.3L16.8 22.4L15.2 22.4Z"
        Sign.Tear -> "M12 1.5C12 1.5 4.5 10.5 4.5 15A7.5 7.5 0 0 0 19.5 15C19.5 10.5 12 1.5 12 1.5Z"
        Sign.Snow -> (0 until 6).joinToString("") { i ->
            val a = i * PI.toFloat() / 3f - PI.toFloat() / 2f
            fun p(r: Float, off: Float) = "${MID + r * cos(a) - off * sin(a)} ${MID + r * sin(a) + off * cos(a)}"
            "M$MID ${MID}L${p(10.6f, 0f)}M${p(9f, -2.6f)}L${p(6.2f, 0f)}L${p(9f, 2.6f)}"
        }
        Sign.Flame -> "M12.6 1C13 6 19.2 8.6 19.2 15.4A7.2 7.2 0 0 1 4.8 15.4C4.8 12 6.8 10 7.4 6.8C9 8 9.9 9.4 10.1 11C11.8 8.6 12.8 5 12.6 1Z M12.2 13.2C12.6 15 14.6 15.8 14.6 18A2.6 2.6 0 0 1 9.4 18C9.4 16.4 11.4 15.4 12.2 13.2Z"
        Sign.Bolt -> "M14.8 1L4 14H11L8.8 23L20 9.5H12.8Z"
        Sign.Flower -> (0 until 6).joinToString("") { i -> val a = i * PI.toFloat() / 3f; circle(MID + 6.9f * cos(a), MID + 6.9f * sin(a), 3.4f) } + circle(MID, MID, 2.9f)
        Sign.Leaf -> "M2.2 22.4L6 17.4C2.6 9 9.6 2.6 21.8 2.2C22 14.6 15.4 21.4 7.2 18.6L3.6 23.2Z M7.6 16.4L16.8 7.2L8.8 17Z"
        Sign.Tree -> "M12 1L18 8.6H15.6L20.4 15.8H13.8V23H10.2V15.8H3.6L8.4 8.6H6Z"
        Sign.Eye -> "M1 12C5 5.8 9 4.6 12 4.6C15 4.6 19 5.8 23 12C19 18.2 15 19.4 12 19.4C9 19.4 5 18.2 1 12Z" + circle(MID, MID, 4.9f) + circle(MID, MID, 2.3f)
        Sign.Crown -> "M1.8 5.8L7 11.6L12 3.2L17 11.6L22.2 5.8L20 17.6H4Z M4 19.2H20V21.8H4Z"
        Sign.Diamond -> "M6 3.4H18L23 9.4L12 22.2L1 9.4Z M8.4 10.2L12 18.6L15.6 10.2Z M8.2 8.6L10 5H14L15.8 8.6Z"
        Sign.Coin -> circle(MID, MID, 10.8f) + circle(MID, MID, 8.6f) + "M12 5.8L15.4 12L12 18.2L8.6 12Z"
        Sign.Key -> "M7 6.2A5.8 5.8 0 1 0 12.5 13.8H15.6V17.2H18.6V13.8H20V17.2H23.2V10.2H12.5A5.8 5.8 0 0 0 7 6.2Z" + circle(6.8f, 12f, 2.3f)
        Sign.Clock -> circle(MID, MID, 11f) + circle(MID, MID, 9f)
        Sign.Bell -> "M12 1.6A2 2 0 0 1 14 4C17.6 5 19.2 8 19.2 11.6V15.8L21.8 18.8H2.2L4.8 15.8V11.6C4.8 8 6.4 5 10 4A2 2 0 0 1 12 1.6Z M9 20.2H15A3 2.8 0 0 1 9 20.2Z"
        Sign.Note -> "M8 3.4L21 1.2V16.4A3.5 3.1 0 1 1 18.4 13.4V7L10.6 8.3V19.4A3.5 3.1 0 1 1 8 16.4Z"
        Sign.Bird -> "M0.8 8.6C5 5.4 9.2 6.8 12 11.8C14.8 6.8 19 5.4 23.2 8.6C18.4 8.4 14.9 11.2 12 17.4C9.1 11.2 5.6 8.4 0.8 8.6Z"
        Sign.Wings -> "M11.2 7.6C8.4 3.8 4.2 2.8 0.8 3.8C0.8 6 1.4 7.6 2.2 8.8C2 10.6 2.8 12.2 4 13C4.2 15 5.8 16.4 7.2 16.6C8 18.6 9.8 19.8 11.2 20Z M12.8 7.6C15.6 3.8 19.8 2.8 23.2 3.8C23.2 6 22.6 7.6 21.8 8.8C22 10.6 21.2 12.2 20 13C19.8 15 18.2 16.4 16.8 16.6C16 18.6 14.2 19.8 12.8 20Z"
        Sign.Wave -> listOf(3f, 9.4f, 15.8f).joinToString("") { y -> "M0.5 ${y + 3}C3 ${y - 1} 5.2 ${y - 1} 8 ${y + 2}C10.8 ${y + 5} 13.2 ${y + 5} 16 ${y + 2}C18.8 ${y - 1} 21 ${y - 1} 23.5 ${y + 3}L23.5 ${y + 6}C21 ${y + 2} 18.8 ${y + 2} 16 ${y + 5}C13.2 ${y + 8} 10.8 ${y + 8} 8 ${y + 5}C5.2 ${y + 2} 3 ${y + 2} 0.5 ${y + 6}Z" }
        Sign.Boat -> "M11.2 1.6V15H3Z M13 4.6L20.4 15H13Z M1.4 16.8H22.6L19 22.2H5Z"
        Sign.Mountain -> "M0.8 21L9 4.4L13.2 12.6L15.8 8.4L23.2 21Z M9 8.2L6.6 13L9 11.8L11.2 13Z"
        Sign.House -> "M12 2L23.4 12H19.8V22H14.6V15H9.4V22H4.2V12H0.6Z"
        Sign.Door -> "M4.6 1.4H19.4V22.6H4.6Z M6.8 3.6V22.6H17.2V3.6Z M8 4.8L15.6 7V24L8 22Z" + circle(14f, 14f, 0.8f)
        Sign.Car -> "M2.6 11L5.4 5H18.6L21.4 11L23 12.6V18.4H1V12.6Z M6.8 6.8L5 11H19L17.2 6.8Z M3 18.4H7V21H3Z M17 18.4H21V21H17Z" + circle(4.8f, 14.6f, 1.3f) + circle(19.2f, 14.6f, 1.3f)
        Sign.Train -> "M4.6 1.4H19.4V18.6H4.6Z M7 4H17V10H7Z M6 20H18L20.6 23H3.4Z" + circle(8.2f, 14.4f, 1.5f) + circle(15.8f, 14.4f, 1.5f)
        Sign.Plane -> "M12 0.8C13.3 0.8 13.9 3 13.9 5V9L23.2 14.6V17.2L13.9 14.4V19L16.6 21V22.8L12 21.6L7.4 22.8V21L10.1 19V14.4L0.8 17.2V14.6L10.1 9V5C10.1 3 10.7 0.8 12 0.8Z"
        Sign.World -> circle(MID, MID, 10.4f) + "M12 1.6C6 7 6 17 12 22.4C18 17 18 7 12 1.6Z M1.6 12H22.4 M3.4 6.4H20.6 M3.4 17.6H20.6"
        Sign.Gear -> gear()
        Sign.Phone -> "M6 0.8H18V23.2H6Z M7.8 3.4H16.2V18.6H7.8Z" + circle(12f, 20.9f, 1.1f)
        Sign.Letter -> "M1.2 4.6H22.8V19.4H1.2Z M3.6 6.4L12 13.4L20.4 6.4Z"
        Sign.Ghost -> "M12 1.4C7 1.4 4.2 5 4.2 10V22.8L7.4 19.8L9.7 22.8L12 19.8L14.3 22.8L16.6 19.8L19.8 22.8V10C19.8 5 17 1.4 12 1.4Z" + circle(9f, 9.4f, 1.7f) + circle(15f, 9.4f, 1.7f)
        Sign.Smile -> circle(MID, MID, 11f) + circle(8.2f, 8.8f, 1.6f) + circle(15.8f, 8.8f, 1.6f) + "M5.6 13.2H18.4A6.4 6.4 0 0 1 5.6 13.2Z"
        Sign.Glass -> "M2.6 1.8H21.4L13.6 12V20H18.4V22.4H5.6V20H10.4V12Z M7.4 4.2L9.2 6.6H14.8L16.6 4.2Z"
        Sign.Dice -> "M2.4 2.4H21.6V21.6H2.4Z" + listOf(7f to 7f, 17f to 7f, 12f to 12f, 7f to 17f, 17f to 17f).joinToString("") { (x, y) -> circle(x, y, 1.9f) }
    }
}

private const val LARGE = 760f
private const val SMALL = 12
private const val SMALL_MS = 2_400f

/** How large a sign is [t] seconds after its word began: it springs past its size and back. */
internal fun signSize(t: Float): Float = if (t <= 0f) 0f else 1f - exp(-t * 7f) * cos(t * 17f)

/** The sign of the line [s], behind whoever is in the picture: the large one and most small ones under the words, the light small ones ([over]) on them. */
internal fun DrawScope.sign(at: SignAt, s: ShowScene, now: Long, there: Float, onPink: Boolean, kick: Float, tall: Float, over: Boolean) {
    val w = s.words.getOrNull(at.word) ?: return
    val t = (now - w.word.fromMs + 60L) / 1_000f
    val gone = FanartShowRules.gone(s.scene, now)
    val alpha = there * (1f - gone)
    if (t <= 0f || alpha <= 0.004f) return
    FirstDraws.saw(at.sign)
    val sign = at.sign
    val shape = SignShapes.of(sign)
    val ink = if (onPink) FanartInk.Dark else FanartInk.Accent
    val c = w.cell
    // By its word, and whole on the page.
    val half = LARGE / 2f + 20f
    val x = (c.x + c.width / 2f).coerceIn(half, PAGE - half)
    val y = (c.base - c.size * FanartShowRules.CAP / 2f).coerceIn(half, tall - half)
    val seed = at.word * 31 + (s.scene.inMs % 9_973L).toInt()

    // ---- The small ones. ----
    repeat(SMALL) { n ->
        if ((n % 3 == 0) != over) return@repeat
        fun chance(k: Int) = FanartDirector.chance(seed + n * 7 + k * 1_003)
        val born = chance(1) * 0.7f
        val age = (t - born) / (SMALL_MS / 1_000f)
        if (age <= 0f || age >= 1f) return@repeat
        val size = 64f + 96f * chance(2)
        val dir = chance(3) * 2f * PI.toFloat()
        val out = 1f - (1f - age) * (1f - age)
        val side = (chance(4) - 0.5f) * 2f
        val (sx, sy) = when (sign.way) {
            SignWay.Rise -> x + side * 620f + 40f * sin(age * 9f + n) to y + 260f - out * (620f + 300f * chance(5))
            SignWay.Fall -> x + side * 760f + 34f * sin(age * 7f + n) to y - 460f + age * (900f + 260f * chance(5))
            SignWay.Twinkle -> x + side * 820f to y + (chance(5) - 0.5f) * 760f
            SignWay.Cross -> x - 700f + (chance(5) * 500f + 1_500f) * age to y + side * 330f
            else -> x + cos(dir) * (300f + 480f * out) to y + sin(dir) * (220f + 300f * out)
        }
        val blink = if (sign.way == SignWay.Twinkle) sin(age * PI.toFloat() * 3f).let { it * it } else 1f
        val spin = when (sign.way) { SignWay.Turn, SignWay.Fall -> side * 160f * age; SignWay.Cross -> 0f; else -> side * 22f }
        shape(sign, shape, sx, sy, size * (0.4f + 0.6f * minOf(1f, age * 6f)) * blink, spin, if (n % 3 == 0) FanartInk.Light else ink, alpha * minOf(1f, (1f - age) * 3f), filled = true)
    }

    // ---- The large one. ----
    if (over) return
    val since = t.coerceAtLeast(0f)
    val turn = when (sign.way) {
        SignWay.Turn -> since * 46f
        SignWay.Swing -> 13f * sin(since * 3.4f) * exp(-since * 0.25f)
        SignWay.Fall -> 5f * sin(since * 1.7f)
        else -> 0f
    }
    val beat = when (sign.way) { SignWay.Beat -> 0.10f * kick + 0.03f * abs(sin(since * 3.6f)); else -> 0.05f * kick }
    val dx = if (sign.way == SignWay.Cross) -240f + 480f * (since / 2.6f).coerceAtMost(1f).let { 1f - (1f - it) * (1f - it) } else 0f
    val dy = when (sign.way) { SignWay.Bob -> 16f * sin(since * 2.4f); SignWay.Rise -> -46f * (1f - exp(-since)); SignWay.Fall -> 30f * (1f - exp(-since)); else -> 0f }
    val lit = if (sign.way == SignWay.Flash && since < 0.5f && (since * 1_000f / 70f).toInt() % 2 == 1) 0.15f else 1f
    val size = LARGE * signSize(t) * (1f + beat)
    // Dark enough that the letters over it can be read on any picture, and with an edge that is not the letters' colour.
    shape(sign, shape, x + dx, y + dy, size, turn, ink, alpha * lit * if (onPink) 0.16f else 0.34f, filled = true)
    shape(sign, shape, x + dx, y + dy, size, turn, if (onPink) ink else FanartInk.Light, alpha * lit * 0.8f, filled = false)
    if (sign == Sign.Clock) hands(x + dx, y + dy, size / 24f, since, if (onPink) ink else FanartInk.Light, alpha)
}

private fun DrawScope.shape(sign: Sign, path: Path, x: Float, y: Float, size: Float, turn: Float, ink: Color, alpha: Float, filled: Boolean) {
    if (size <= 1f || alpha <= 0.004f) return
    val k = size / 24f
    withTransform({
        translate(x, y)
        rotate(turn, Offset.Zero)
        scale(k, k, Offset.Zero)
        translate(-12f, -12f)
    }) {
        when {
            SignShapes.lined(sign) -> if (filled && size > 200f) Unit else drawPath(path, ink, alpha = alpha, style = Stroke(if (filled) 1.7f else 0.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            filled -> drawPath(path, ink, alpha = alpha)
            else -> drawPath(path, ink, alpha = alpha, style = Stroke(9f / k, join = StrokeJoin.Round))
        }
    }
}

/** Time goes by: the large hand goes round once in two seconds. */
private fun DrawScope.hands(x: Float, y: Float, k: Float, since: Float, ink: Color, alpha: Float) {
    fun hand(degrees: Float, long: Float, wide: Float) {
        val a = (degrees - 90f) * PI.toFloat() / 180f
        drawLine(ink, Offset(x, y), Offset(x + cos(a) * long * k, y + sin(a) * long * k), wide * k, StrokeCap.Round, alpha = alpha * 0.9f)
    }
    hand(300f + since * 15f, 4.6f, 1.1f)
    hand(60f + since * 180f, 7f, 0.8f)
}
