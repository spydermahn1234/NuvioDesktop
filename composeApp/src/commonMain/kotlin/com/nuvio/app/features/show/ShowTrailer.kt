// FORK (Spyder): fork:the-show, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.show

import androidx.compose.ui.graphics.Color
import com.nuvio.app.features.home.fanart.FanartCutRules
import com.nuvio.app.features.home.fanart.FanartInk
import kotlin.math.floor
import kotlin.math.pow

/**
 * fork:the-show - the trailer of what is new, drawn from the beat it is at: words, each feature for two beats, faster and faster, a stop, and all of
 * them at once. With a song of the user's the beats are that song's, and the drop is its own.
 */
internal class ShowTrailer(private val pen: ShowPen, private val scenes: ShowScenes) {
    private fun push(b: Float): Float = if (pen.calm) 0f else (1f - (b - floor(b))).pow(3)

    fun draw(b: Float, items: List<ShowItem>, cuts: ShowCuts, now: Long) = with(pen) {
        fill(Color.Black)
        val beat = push(b)
        val word = b.toInt()
        val mid = h / 2f
        when {
            items.isEmpty() -> Unit
            b < 2f -> { val p = FanartCutRules.out(b / 1.6f); if (p > 0f) d.drawContext.let { it.canvas.save(); it.canvas.clipRect(-400f, -10f, 2_320f, h * p); slash(960f, 26f); it.canvas.restore() } }
            b < 6f -> {
                val s = SAYS[(word - 2).coerceIn(0, 3)]
                val day = word % 2 == 1 && !calm
                val size = fit(s, 640, Black, 1_640f)
                if (day) fill(FanartInk.Light)
                word(s, 960f, mid + size * 0.35f, size, Black, side = ShowSide.Middle, color = if (day) Color.Black else FanartInk.Light, scale = 1f + 0.06f * beat, lift = false)
            }
            b < ShowCuts.WORDS -> {
                fill(accent)
                val n = "${items.size}"
                word(n, 500f, mid + 350f, 1_000, Black, side = ShowSide.Middle, color = Color.Black, scale = 1f + 0.04f * beat)
                val r = FanartCutRules.out((b - 7f) * 2f)
                word(if (items.size == 1) "new thing" else "new things", 880f + (1f - r) * 200f, mid + 100f, 180, Black, r, color = Color.Black)
            }
            b < cuts.build -> feature(b, items, cuts, now, beat)
            b < cuts.rest -> {
                val k = cuts.quick(b)
                val into = (b - cuts.build) / ShowCuts.QUICK - k
                val whole = (b - cuts.build) / 4f
                moved(z = if (calm) 1f else 1.05f + whole * 0.7f + into * 0.1f) { scenes.best(items[(items.size - 1 - k).mod(items.size)], now) }
                fill(Color.Black, 0.12f + 0.2f * whole)
                val s = GOES[k]
                val size = fit(s, 380, Black, 1_500f)
                word(s, 960f, mid + size * 0.35f, size, Black, side = ShowSide.Middle)
            }
            b < cuts.drop -> for (j in 0 until 3) { val gone = (b - cuts.rest) / 2f > j / 3f; mark(850f + j * 80f, mid + 60f, 120f, if (gone) 1f else 0.25f, if (gone) accent else FanartInk.Light) }
            b < cuts.drop + 6 -> {
                val s = b - cuts.drop
                moved(z = 1f + 0.035f * beat) { slices(items, now, if (s > 4f) FanartCutRules.both((s - 4f) / 1.9f) else 0f) { FanartCutRules.both((s - it * 0.1f) / 0.7f) } }
                val all = FanartCutRules.out((s - 1.5f) * 2f) * (1f - u((s - 4f) * 2f))
                fill(Color.Black, 0.35f * all)
                if (items.size > 1) word("All ${number(items.size)}", 960f, mid + 105f, 300, Black, all, ShowSide.Middle, scale = 1f + 0.02f * beat)
                word("Nuvio", 960f, mid + 105f, 300, Black, u(FanartCutRules.both((s - 4f) / 1.9f) * 3f - 0.6f), ShowSide.Middle)
            }
            else -> word("Nuvio", 960f, mid + 105f, 300, Black, side = ShowSide.Middle)
        }
    }

    private fun feature(b: Float, items: List<ShowItem>, cuts: ShowCuts, now: Long, beat: Float) = with(pen) {
        val k = cuts.feature(b) ?: return@with
        val item = items[k]
        val into = (b - ShowCuts.WORDS) - k * 2
        val q = if (calm) 1f else u(into / 0.62f)
        fun paint() {
            moved(z = 1.02f + 0.025f * into + 0.03f * beat) { scenes.best(item, now) }
            fill(Color.Black, 0.25f)
            val size = fit(item.label, 250, Black, 1_700f, item.serif)
            word(item.label, 90f - 30f * into, h - 120f, size, Black, serif = item.serif)
        }
        if (k == 0 || q >= 1f) { paint(); return@with }
        scenes.best(items[k - 1], now)
        // Three cuts by turns: from the right, from the left, and opening from the middle.
        if (k % 3 == 2) { val open = FanartCutRules.both(q) * (960f + lean); band(960f - open, 960f + open) { paint() } }
        else { val dir = if (k % 3 == 1) 1 else -1; val x = slashX(q, dir); half(x, dir > 0) { paint() }; slash(x, slashWide(q)) }
    }

    /** All of them side by side, each behind its own slash; [open]: they part in the middle. */
    fun slices(items: List<ShowItem>, now: Long, open: Float = 0f, came: (Int) -> Float) = with(pen) {
        if (items.isEmpty()) return@with
        val w = (1920f + lean) / items.size
        items.forEachIndexed { i, item ->
            val r = came(i)
            if (r <= 0f) return@forEachIndexed
            val x = -lean / 2f + i * w
            val apart = open * (960f + lean) * if (i < items.size / 2f) -1f else 1f
            moved(dx = apart) { band(x + 5f, x + w - 5f) { moved(dx = x + w / 2f - 960f - ShowScenes.focus(item) * SLICE, dy = h * (1f - r) * if (i % 2 == 0) -1f else 1f) { wide(item, now) } } }
        }
    }

    private fun wide(item: ShowItem, now: Long) = pen.moved(z = SLICE) { scenes.best(item, now) }

    companion object {
        /** A picture is so much larger in a slice, so that the one part of it that shows is far from its edge. */
        private const val SLICE = 1.35f
        private val SAYS = listOf("Since", "your", "last", "build")
        private val GOES = listOf("Switch", "it", "on", "right", "here")
        fun number(n: Int): String = ShowRules.count(n).substringBefore(' ').lowercase()
    }
}
