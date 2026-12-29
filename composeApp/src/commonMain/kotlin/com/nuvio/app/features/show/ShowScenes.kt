// FORK (Spyder): fork:the-show, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.show

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import com.nuvio.app.features.home.fanart.FanartCutRules
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartRules
import kotlin.math.floor
import kotlin.math.pow

/** A film or a series of the user's own, for the scenes that are about them. */
internal class ShowTitle(val name: String, val art: String, val series: Boolean)

/** All that a frame is drawn from besides the desk. */
internal class ShowSee(
    /** The pictures that are there by now, by name; those of the user's titles by their address. */
    val pictures: Map<String, ShowPicture>,
    val films: List<ShowTitle> = emptyList(),
    val series: List<ShowTitle> = emptyList(),
    /** The channels of the user's playlists; 0 while they are not loaded. */
    val channels: Int = 0,
    val bedMinute: Int = 23 * 60 + 30,
    /** Goal lights knows whose goals to wait for. */
    val team: Boolean = true,
    val nowMinute: Int = 20 * 60,
    val brightness: Int = 85,
)

/**
 * fork:the-show - what each feature looks like, before and after it is switched on. [art] is the picture with nothing on it: it also stands in the
 * letters, in the slices and in the trailer. [demo] is what moves on the page. [on]: since when it is on, in ms; negative while it is off.
 */
internal class ShowScenes(private val pen: ShowPen, private val see: () -> ShowSee) {
    private fun own(titles: List<ShowTitle>, i: Int = 0): ShowPicture? = titles.asSequence().drop(i).mapNotNull { see().pictures[it.art] }.firstOrNull()

    /** The far and the near half of one of the show's own pictures; [k] is how far the camera has gone in. */
    private fun depth(name: String, now: Long, colour: Float, k: Float = 0f, grow: Float = 0.2f, near: Float = 1.05f, dx: Float = 0f, dy: Float = 0f, between: (() -> Unit)? = null) = with(pen) {
        val m = drift(now)
        picture(see().pictures["show/$name-back"], 1.05f + 0.05f * k, m.x, m.y - 10f * k, colour)
        between?.invoke()
        picture(see().pictures["show/$name-front"], near + grow * k, dx - m.x * 1.6f, dy - m.y - grow * 260f * k, colour)
    }

    private fun full(p: ShowPicture?, now: Long, colour: Float, z: Float = 1.06f, dx: Float = 0f, dy: Float = 0f) = with(pen) { drift(now).let { picture(p, z, it.x + dx, it.y + dy, colour) } }

    /** Dark enough for words: what the page wants at least, and more where the picture itself is bright. */
    private fun dark(least: Float, p: ShowPicture? = null, words: Boolean = true) = pen.fill(Color.Black, maxOf(least, if (words) p?.dark ?: 0f else 0f))

    fun art(item: ShowItem, now: Long, on: Float, /** There are words over it. */ words: Boolean = true) = with(pen) {
        val lit = on >= 0f
        val s = on / 1_000f
        when (item) {
            ShowItem.Matchday -> {
                val p = see().pictures["matchday/stadium"]
                val k = FanartCutRules.out((s - 0.3f) / 4f)
                if (!lit) { full(p, now, 0f); dark(if (words) 0.62f else 0.4f) } else {
                    full(p, now, 1f, 1.06f + 0.07f * k, dx = -20f * k)
                    // The lights come on in three goes, and are too bright for a moment.
                    if (!calm && s < 1.1f) { dark(when { s < 0.35f -> 0.55f; s < 0.45f -> 0f; s < 0.6f -> 0.45f; else -> 0f }, words = false); if (s > 0.6f) layer(0.5f * (1.1f - s) / 0.5f, BlendMode.Screen) { full(p, now, 1f, 1.06f + 0.07f * k, dx = -20f * k) } }
                }
            }
            ShowItem.Room -> {
                val p = own(see().films)
                val k = FanartCutRules.out((s - 0.2f) / 5f)
                if (p == null) { depth("pines", now, if (lit) 1f else 0.1f, if (lit) k else 0f, grow = 0.3f); dark(if (!words) 0.15f else if (lit) 0.5f else 0.74f) }
                else { full(p, now, if (lit) 1f else 0f, 1.06f + 0.06f * if (lit) k else 0f); dark(if (!words) 0.1f else if (lit) 0.45f else 0.74f, p, words) }
            }
            ShowItem.Guide -> { depth("harbour", now, if (lit) 1f else 0f, if (lit) FanartCutRules.out((s - 0.2f) / 5f) else 0f, grow = 0.12f); dark(if (!words) 0.05f else if (lit) 0.42f else 0.72f) }
            ShowItem.Sleep -> {
                val p = own(see().series)
                val k = if (lit) FanartCutRules.both((s - 0.9f) / 3f) else 0f
                if (p == null) depth("ferry", now, 1f, near = 1.36f, dx = 380f - 70f * k) else full(p, now, 1f)
                // Before, somebody is asleep and it plays; after, the screen goes dark.
                dark(if (words) 0.34f + 0.48f * k else 0.1f, if (k > 0f) null else p, words)
            }
            ShowItem.Goal -> {
                val hit = FanartCutRules.out((s - 0.3f) / 0.5f).takeIf { lit } ?: 0f
                full(see().pictures["matchday/duel"], now, if (lit) 1f else 0.15f, 1.06f + 0.12f * hit - 0.05f * if (lit) u(s / 5f) else 0f, dx = -60f * hit)
                dark(if (lit || !words) 0.04f else 0.5f)
            }
            ShowItem.Morning -> {
                val p = see().pictures["morning/seats"]
                val k = if (lit) FanartCutRules.out((s - 0.2f) / 4f) else 0f
                full(p, now, if (lit) 1f else 0f, 1.06f + 0.05f * k)
                if (lit) { if (!calm) layer(0.5f * k, BlendMode.Screen) { full(p, now, 1f, 1.06f + 0.05f * k) } } else dark(if (words) 0.6f else 0.3f)
            }
            ShowItem.Stage -> {
                val beat = if (calm) 0f else (1f - (now % SUNG) / SUNG.toFloat()).pow(3)
                depth("signal", now, 1f) {
                    if (words) SING[(now / SUNG % (SING.size + 3)).toInt().coerceAtMost(SING.lastIndex)].let { word(it, 960f, h - 390f, fit(it, 600, Black, 1_720f), Black, 0.92f, ShowSide.Middle, Color(0xFF1A0605), 1f + 0.05f * beat, lift = false) }
                }
                dark(if (words) 0.2f else 0.05f)
            }
            ShowItem.Curator -> {
                val p = own(see().films, 1) ?: own(see().films)
                if (p == null) depth("north", now, 1f) else full(p, now, 1f)
                dark(if (words) 0.62f else 0.1f, p, words)
            }
            ShowItem.Underground -> {
                val p = own(see().films, 3) ?: own(see().films)
                if (p == null) depth("pines", now, 0.8f) else full(p, now, 1f)
                dark(if (words) 0.6f else 0.15f, p, words)
            }
        }
    }

    /** With the slash on its way when the switch was just turned: what is passed is on. */
    fun switched(item: ShowItem, now: Long, on: Float) {
        val p = on / SWITCH_MS
        if (on < 0f || p >= 1f || pen.calm) return art(item, now, on)
        art(item, now, -1f)
        val x = pen.slashX(p, -1)
        pen.half(x, right = false) { art(item, now, on) }
        pen.slash(x, pen.slashWide(p))
    }

    /** Behind a page of lines: [share] of them are good, and the picture gets its colours and its light with them. */
    fun behind(step: ShowStep, now: Long, share: Float) {
        val p = when (step) { ShowStep.Film -> own(see().films, 2) ?: own(see().films); ShowStep.Evening -> own(see().series, 1) ?: own(see().films, 4); else -> null }
        if (p != null) full(p, now, 0.15f + 0.85f * share)
        else depth(when (step) { ShowStep.Film -> "ferry"; ShowStep.Evening -> "pines"; else -> "north" }, now, 0.15f + 0.85f * share, share, grow = 0.08f)
        dark(mix(0.72f, 0.5f, share), p)
    }

    fun titles(): List<ShowTitle> = (see().films + see().series).filter { see().pictures[it.art] != null }
    fun place(label: String, now: Long, colour: Float) {
        val name = when (label) { "Live TV" -> "harbour"; "What to watch" -> "pines"; "Music" -> "signal"; "YouTube" -> "ferry"; else -> "north" }
        depth(name, now, colour, near = 1.1f)
    }
    fun home(now: Long, colour: Float, least: Float) {
        val p = own(see().films)
        if (p != null) full(p, now, colour) else depth("north", now, colour)
        dark(least, p)
    }
    fun picture(art: String): ShowPicture? = see().pictures[art]

    /** The picture at its best, for where it stands with others. */
    fun best(item: ShowItem, now: Long) = art(item, now, if (item == ShowItem.Sleep) -1f else 9_000f, words = false)

    fun demo(item: ShowItem, now: Long, on: Float, ms: Float) = with(pen) {
        val a = rise(ms, 500f)
        val y = h - 262f
        val lit = on >= 0f
        when (item) {
            ShowItem.Matchday -> {
                val minute = if (lit) floor((on - 700f).coerceAtLeast(0f) * 0.024f).toInt().coerceAtMost(90) else -1
                val home = if (minute >= 74) 2 else if (minute >= 31) 1 else 0
                val away = if (minute >= 52) 1 else 0
                fun fresh(from: Int) = if (minute in from..from + 14) 1f + 0.5f * (1f - (minute - from) / 14f) else 1f
                var x = 140f + word("United", 140f, y, 58, Semi, a) + 62f
                word(if (lit) "$home" else "-", x, y + 8f, 92, Black, a, ShowSide.Middle, scale = maxOf(fresh(31), fresh(74)))
                mark(x + 54f, y + 12f, 76f, a)
                word(if (lit) "$away" else "-", x + 130f, y + 8f, 92, Black, a, ShowSide.Middle, scale = fresh(52))
                x += 192f
                x += word("Rovers", x, y, 58, Light, a) + 40f
                word(if (!lit) "Kick-off 20:00" else if (minute < 90) "$minute'" else "Full time", x, y, 40, Light, a)
                word("An example", 1860f, y, 34, Light, a * 0.8f, ShowSide.Right)
            }
            ShowItem.Room -> evening(on, ms, a, y)
            ShowItem.Guide -> {
                val all = see().channels
                val p = if (lit) FanartCutRules.both((on - 350f) / 1_300f) else 0f
                val n = if (all > 0) mix(all.toFloat(), 3f, p).toInt() else 3
                if (all > 0 || lit) {
                    // A long number has the room beside the name, no more; it grows as it gets shorter.
                    val small = if (all > 0) minOf(1f, 590f / width("$all", 310, Thin)) else 1f
                    word("$n", 1850f, 480f, 310, if (n == 3) Black else Thin, if (all > 0) a else u(p), ShowSide.Right, scale = mix(small, 1f, p))
                    word(if (n == 3) "for tonight" else "channels", 1844f, 548f, 40, Light, if (all > 0) a else u(p), ShowSide.Right)
                }
                listOf("Three picks" to "each with its reason", "Hidden channels" to "you never look at", "My channel" to "a whole evening that ends in time").forEachIndexed { i, (what, why) ->
                    val r = if (lit) FanartCutRules.out((on - 1_000f - i * 160f) / 500f) else 0f
                    val line = h - 328f + i * 62f
                    if (r > 0f) { mark(140f - (1f - r) * 60f, line + 5f, 40f, r); val w = word(what, 174f, line, 42, Semi, r); word(why, 174f + w + 24f, line, 36, Light, r) }
                }
            }
            ShowItem.Sleep -> {
                val name = see().series.firstOrNull { see().pictures[it.art] != null }?.name
                if (!lit) {
                    val episode = "Episode ${4 + (ms / 900f).toInt() % 6}"
                    word(name ?: "A series plays on", 140f, y - 78f, 38, Light, a)
                    val w = word(episode, 140f, y, 78, Black, a)
                    word("nobody is awake", 140f + w + 28f, y, 38, Light, a)
                } else {
                    val s = on / 1_000f - 0.5f
                    val asks = u(s * 4f) * (1f - u((s - 1.6f) / 0.3f))
                    word("Are you asleep?", 140f, y, 78, Black, asks)
                    bar(140f, y + 34f, 640f * (1f - u(s / 1.6f)), 6f, accent, asks)
                    val r = FanartCutRules.out((s - 1.9f) / 0.42f)
                    word("The screen is dark", 140f, y - 78f, 38, Light, r)
                    val w = word("Episode 4", 140f, y, 78, Black, r)
                    word("is where you go on", 140f + w + 28f, y, 38, Light, r)
                }
            }
            ShowItem.Goal -> {
                val s = on / 1_000f - 0.45f
                if (lit && s > 0f) {
                    // The lamps on both sides of the room: red, and slowly to white and back.
                    val away = u((5f - s) / 1f)
                    val open = FanartCutRules.out(s / 0.35f)
                    val lamp = if (!calm && (s / 0.8f).toInt() % 2 == 1) FanartInk.Light else Color(0xFFD81E2C)
                    band(-lean * 2f, -100f * open, lamp, away)
                    band(1920f - 120f * open, 1920f + lean, lamp, away)
                    word("Goal", 140f, h - 220f, 170, Black, u(s * 6f), scale = maxOf(0.2f, pop(s / 0.5f)))
                    if (!see().team) word("Choose your team under Live scores in Settings", 640f, h - 220f, 38, Light, FanartCutRules.out((s - 1f) / 0.5f))
                } else word("Your lights are ready", 140f, y, 42, Light, a)
            }
            ShowItem.Morning -> {
                val x = 140f + word("United", 140f, y, 58, Semi, a) + 40f
                for (i in 0 until 5) {
                    val s = on - 500f - i * 90f
                    val high = if (!lit) 1f else if (s <= 0f) 0f else maxOf(0.1f, pop(s / 400f))
                    mark(x + i * 46f, y + 18f, 100f * high, a, if (lit && i == 2) accent else FanartInk.Light)
                }
                val w = word("Rovers", x + 290f, y, 58, Light, a)
                word(if (lit) "The next match makes the first issue" else "The score is hidden", x + 330f + w, y, 38, Light, a)
            }
            ShowItem.Stage -> Unit
            ShowItem.Curator -> covers(ms)
            ShowItem.Underground -> {
                // Down to where it starts, and a little further.
                val p = FanartCutRules.both((ms - 700f) / 2_600f)
                val depth = (65f * p).toInt()
                word("$depth%", 1850f, h - 330f, 320, Black, a, ShowSide.Right)
                bar(1130f, h - 270f, 720f, 3f, FanartInk.Light, a * FanartRules.LINE_REST)
                bar(1130f, h - 272f, 720f * depth / 100f, 7f, FanartInk.Light, a)
                mark(1130f + 720f * depth / 100f - 8f, h - 238f, 66f, a)
                word(if (depth < 25) "Everybody knows it" else if (depth < 50) "Not everybody" else "Hidden gems", 140f, y, 46, Semi, a)
            }
        }
    }

    /** The evening as a line, up to the user's own bedtime. */
    private fun evening(on: Float, ms: Float, a: Float, y: Float) = with(pen) {
        val film = see().films.firstOrNull { see().pictures[it.art] != null }?.name?.takeIf { it.length <= 26 } ?: "The film"
        val plan = listOf("Music" to 18, "" to 8, film to 104, "Episode" to 22)
        val long = plan.sumOf { it.second }
        val whole = long + 18
        val end = see().bedMinute
        fun say(minute: Int) = "%02d:%02d".format(Math.floorMod(minute, 1440) / 60, Math.floorMod(minute, 1440) % 60)
        val wide = 1_440f
        bar(140f, y - 40f, wide * FanartCutRules.out(ms / 1_200f), 3f, FanartInk.Light, a * 0.4f)
        var x = 140f
        plan.forEachIndexed { i, (name, minutes) ->
            val w = minutes / whole.toFloat() * wide
            val p = if (on < 0f) 0f else FanartCutRules.both((on - 500f - i * 350f) / 500f)
            if (p > 0f) {
                bar(x, y - 45f, (w - 10f) * p, 12f, FanartInk.Light)
                if (name.isNotEmpty()) word(name, x, y - 72f + (1f - p) * 20f, if (i == 3) 32 else 36, if (i == 2) Black else Light, p)
            }
            x += w
        }
        word(say(end - whole), 140f, y + 18f, 36, Light, a)
        mark(x - 4f, y + 20f, 100f, a)
        word(say(end - 18), x + 28f, y + 18f, 40, Black, a)
        word("Bedtime ${say(end)}", 1860f, y + 18f, 36, Light, a, ShowSide.Right)
    }

    /** Three covers side by side, the middle one the widest, as on the Newsstand. */
    private fun covers(ms: Float) = with(pen) {
        val top = 330f
        val foot = h - 250f
        var x = 1_060f
        for (i in 0 until 3) {
            val w = if (i == 1) 325f else 200f
            val r = FanartCutRules.out((ms - 500f - i * 120f) / 600f)
            val p = see().films.drop(i).firstNotNullOfOrNull { see().pictures[it.art] } ?: see().pictures["show/${listOf("harbour", "signal", "north")[i]}-back"]
            if (r > 0f && p != null) d.drawContext.let { ctx ->
                ctx.canvas.save()
                ctx.canvas.clipRect(Rect(x, top + (1f - r) * 300f, x + w, foot))
                moved(dx = x + w / 2f - 960f, dy = (top + foot) / 2f - h / 2f, z = 0.72f) { picture(p, 1f) }
                ctx.canvas.restore()
            }
            x += w + 28f
        }
        mark(1_060f + 200f + 28f, foot + 74f, 44f, rise(ms, 1_000f))
        word("One argument, a handful of works", 1_060f + 200f + 64f, foot + 70f, 34, Light, rise(ms, 1_000f))
    }

    companion object {
        const val SWITCH_MS = 850f
        private const val SUNG = 640L
        private val SING = listOf("Stay", "with", "me", "until", "morning")
        /** Where the picture is looked at in a slice, from its middle. */
        fun focus(item: ShowItem): Float = when (item) {
            ShowItem.Matchday -> 420f; ShowItem.Room -> 60f; ShowItem.Guide -> -40f; ShowItem.Sleep -> 0f; ShowItem.Goal -> 640f; ShowItem.Morning -> 620f; ShowItem.Stage -> 60f; ShowItem.Curator, ShowItem.Underground -> 0f
        }
    }
}
