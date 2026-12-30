// FORK (Spyder): fork:the-show, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.show

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.nuvio.app.features.home.fanart.FanartAccent
import com.nuvio.app.features.home.fanart.FanartAccentRules
import com.nuvio.app.features.home.fanart.FanartCutRules
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartView
import kotlin.math.abs
import kotlin.math.exp

/** A number that goes to where it is wanted, the same on every screen whatever its rate. */
private class Ease(var v: Float) {
    fun to(want: Float, dtMs: Float): Float { v += (want - v) * (1f - exp(-dtMs / 90f)); if (abs(want - v) < 0.0008f) v = want; return v }
}

/** fork:the-show - one frame of the show: the page that is up, or the way from one to the next. */
internal class ShowDraw(private val pen: ShowPen, private val desk: ShowDesk, private val hands: ShowHands, private val see: () -> ShowSee, private val beat: () -> Float) {
    // Read the live Compose inputs once for this draw, not once for every picture and label.
    private lateinit var frameSee: ShowSee
    private val scenes = ShowScenes(pen) { frameSee }
    private val trailer = ShowTrailer(pen, scenes)
    private var last = 0L
    private var dt = 16f
    private val eases = HashMap<String, Ease>()
    private var easing = false
    private var settledColour: Int? = null
    private fun ease(key: String, want: Float, first: Float = want): Float =
        eases.getOrPut(key) { Ease(first) }.to(want, dt).also { if (it != want) easing = true }

    fun wakeColour() { settledColour = null }

    fun idleColour(page: ShowPage?, transitioning: Boolean, accent: Int): Boolean =
        ShowFramePolicy.canIdle(page, transitioning, accent, settledColour)

    private var previousPages: List<ShowPage>? = null
    private var frameFeatures: List<ShowItem> = emptyList()
    private var cuts = ShowCuts(1)
    private var dy = 0f

    fun frame(d: DrawScope, now: Long) {
        val unit = minOf(d.size.width / 1920f, d.size.height / 1080f)
        if (unit <= 0f) return
        frameSee = see()
        easing = false
        settledColour = null
        val pages = desk.pages
        if (pages !== previousPages) {
            previousPages = pages
            frameFeatures = pages.filterIsInstance<ShowPage.Scene>().map { it.item }
            cuts = ShowCuts(frameFeatures.size.coerceAtLeast(1))
        }
        pen.d = d
        pen.h = d.size.height / unit
        pen.unit = unit
        pen.left = (d.size.width - 1920f * unit) / 2f
        dy = pen.h - 1080f
        dt = (now - last).coerceIn(0L, 100L).toFloat()
        last = now
        pen.hits.clear()
        d.drawContext.let { ctx ->
            val w = desk.way
            // Home is not under it any more, or not yet away.
            if (pen.left > 1f && (w == null || w.from != null && w.to != null)) d.drawRect(Color.Black)
            ctx.canvas.save()
            if (pen.left > 1f) { ctx.canvas.clipRect(pen.left, 0f, pen.left + 1920f * unit, d.size.height); ctx.canvas.translate(pen.left, 0f) }
            ctx.canvas.scale(unit, unit)
            if (w == null) page(desk.page, now, (now - desk.since).toFloat()) else way(w, now)
            ctx.canvas.restore()
        }
    }

    // ---- One page. ----

    private fun page(p: ShowPage?, now: Long, ms: Float) = with(pen) {
        when (p) {
            null -> Unit
            ShowPage.Trailer -> trailer.draw(beat(), features(), cuts, now)
            ShowPage.Reveal -> reveal(now, ms)
            is ShowPage.Setup -> setup(p.step, now, ms)
            is ShowPage.Scene -> {
                val on = since(p.item, now)
                scenes.switched(p.item, now, on)
                scenes.demo(p.item, now, on, ms)
                val a = rise(ms, 0f)
                where("New", p.item.part, a)
                clock(frameSee.nowMinute, a)
                if (p.item == ShowItem.Stage) { title(p.item.label, 137f, h - 244f, 96, ms); lines(p.item.lines, 140f, h - 186f, 38, 54f, ms, 250f) }
                else { title(p.item.label, 136f, 470f + dy / 3f, fit(p.item.label, 150, Black, 1_060f, p.item.serif), ms, p.item.serif); lines(p.item.lines, 140f, 552f + dy / 3f, 42, 56f, ms, 250f) }
                foot(desk.words(p), desk.word, ms)
                progress(ms)
            }
        }
    }

    private fun features(): List<ShowItem> = frameFeatures

    /** For how long it is on; long, when it was on before the show; negative while it is off. */
    private fun since(item: ShowItem, now: Long): Float = if (!item.ready && !hands.on(item)) -1f else desk.onSince[item]?.let { (now - it).toFloat() } ?: 60_000f

    /** One slash for each page of the show: in the accent once the feature is on. */
    private fun progress(ms: Float, ink: Color = FanartInk.Light) = with(pen) {
        val all = desk.pages.withIndex().filter { it.value is ShowPage.Scene || it.value is ShowPage.Setup }
        val a = rise(ms, 700f)
        all.forEachIndexed { k, (i, p) ->
            val on = p is ShowPage.Scene && (p.item.ready || hands.on(p.item)) || p is ShowPage.Setup && i < desk.at
            mark(1_850f - (all.size - k) * 32f, h - 90f, if (i == desk.at) 62f else 40f, a * if (i == desk.at || on) 1f else 0.4f, if (on) accent else ink)
        }
    }

    // ---- The first setup. ----

    private fun setup(step: ShowStep, now: Long, ms: Float) {
        when (step) {
            ShowStep.Titles -> titles(now, ms)
            ShowStep.Colour -> colour(ms)
            ShowStep.Places -> places(now, ms)
            else -> rows(step, now, ms)
        }
    }

    private fun titles(now: Long, ms: Float) = with(pen) {
        val view = FanartView.entries[hands.view().coerceIn(FanartView.entries.indices)]
        val flat = ease("flat", if (view.words) 0f else 1f)
        scenes.home(now, 1f - flat, mix(0.35f, 1f, flat))
        val own = scenes.titles()
        val names = (own.map { it.name } + MADE_UP).distinct().take(7)
        fun art(i: Int) = own.getOrNull(i)?.let { scenes.picture(it.art) } ?: scenes.picture("show/${listOf("harbour", "north", "ferry", "signal", "pines")[i % 5]}-back")
        fun card(i: Int, x: Float, y: Float, w: Float, high: Float, a: Float) = d.drawContext.let { ctx ->
            ctx.canvas.save()
            ctx.canvas.clipRect(Rect(x, y, x + w, y + high))
            moved(x + w / 2f - 960f, y + high / 2f - h / 2f, maxOf(w / 1920f, high / h) * 1.02f) { picture(art(i), 1f, a = a) }
            ctx.canvas.restore()
        }
        FanartView.entries.forEach { v ->
            val a = ease("view ${v.name}", if (v == view) 1f else 0f) * rise(ms, 200f)
            if (a < 0.01f) return@forEach
            when (v) {
                FanartView.List, FanartView.LowList -> {
                    val n = if (v == FanartView.List) 6 else 3
                    val focus = if (v == FanartView.List) 2 else 0
                    names.take(n).forEachIndexed { i, s -> val hot = i == focus; word(s, 1_010f + (1f - a) * 60f, (if (v == FanartView.List) 300f else h - 420f) + i * 92f, fit(s, if (hot) 78 else 52, if (hot) Black else Light, 840f), if (hot) Black else Light, a) }
                }
                FanartView.Strip -> { var x = 860f; for (i in 0 until 4) { val w = if (i == 0) 520f else 200f; card(i, x, 300f + (1f - a) * 60f, w, 440f + dy / 2f, a); x += w + 24f }; mark(860f, 836f + dy / 2f, 44f, a); word(names[0], 896f, 832f + dy / 2f, fit(names[0], 52, Black, 860f), Black, a) }
                FanartView.Grid -> for (i in 0 until 8) card(i, 860f + i % 4 * 250f, 270f + i / 4 * 280f + (1f - a) * 60f, 232f, 262f, a * if (i == 1) 1f else 0.6f)
                FanartView.Billboard -> { card(0, 860f, 270f + (1f - a) * 60f, 1_000f, 420f + dy / 2f, a); word(names[0], 860f, 830f + dy / 2f, fit(names[0], 130, Black, 1_000f), Black, a) }
            }
        }
        val a = rise(ms, 0f)
        where("Setup", ShowDesk.name(ShowStep.Titles), a)
        clock(frameSee.nowMinute, a)
        title(view.label, 136f, 520f + dy / 3f, 150, if (ms < 700f) ms else 700f)
        lines(listOf(VIEWS.getValue(view)), 140f, 600f + dy / 3f, 40, 54f, ms, 250f)
        word("‹  another one  ›", 140f, 690f + dy / 3f, 38, Semi, rise(ms, 500f))
        foot(desk.words(ShowPage.Setup(ShowStep.Titles)), desk.word, ms)
        progress(ms)
    }

    private fun colour(ms: Float) = with(pen) {
        fill(Color.Black)
        val at = hands.accent().coerceIn(FanartAccent.entries.indices)
        val n = FanartAccent.entries.size
        val thin = 120f
        val wide = 1920f + lean - thin * (n - 1)
        var x = -lean / 2f
        FanartAccent.entries.forEachIndexed { i, c ->
            val w = mix(thin, wide, ease("accent $i", if (i == at) 1f else 0f))
            val r = rise(ms, i * 55f, 600f)
            band(x, x + w + 1f) { bar(-400f, h * (1f - r) * if (i % 2 == 0) -1f else 1f, 2_720f, h, FanartAccentRules.color(c.code)) }
            x += w
        }
        val left = ease("accent x", -lean / 2f + thin * at + 330f)
        val a = rise(ms, 500f)
        word("Every slash in Nuvio", left + 40f, h / 2f - 74f, 40, Semi, a, color = Color.Black)
        word(FanartAccent.entries[at].label, left, h / 2f + 100f, 200, Black, a, color = Color.Black)
        word("‹  another colour  ›", left - 20f, h / 2f + 190f, 40, Semi, a, color = Color.Black)
        val words = desk.words(ShowPage.Setup(ShowStep.Colour))
        foot(words, desk.word, ms, x0 = left - 100f, color = Color.Black)
        if (ShowFramePolicy.colourComplete(ms, n, words.size, easing)) settledColour = at
    }

    private fun places(now: Long, ms: Float) = with(pen) {
        fill(Color.Black)
        val all = hands.places()
        if (all.isEmpty()) return@with
        val thin = 262f
        val open = all.indices.map { ease("place $it", if (it == desk.row) 1f else 0f, if (it == 0) 1f else 0f) }
        val room = 1920f + lean - thin * all.size - lean
        val sum = open.sum()
        val big = room / maxOf(1f, sum)
        val rest = (room - big * sum).coerceAtLeast(0f) / all.size
        var x = -lean / 2f
        all.forEachIndexed { i, p ->
            val w = thin + rest + big * open[i] + if (i == 0 || i == all.lastIndex) lean / 2f else 0f
            val r = rise(ms, i * 70f, 700f)
            val on = ease("place on $i", if (p.on) 1f else 0f)
            val mid = x + w / 2f - 960f
            band(x + 4f, x + w - 4f) { moved(dx = mid * 0.45f, dy = h * (1f - r) * if (i % 2 == 0) -1f else 1f) { scenes.place(p.label, now, on) }; fill(Color.Black, mix(0.8f, 0.34f, on)) }
            hits += Triple(Rect(x + 60f, 160f, x + w - 60f, h - 200f), false, i)
            val hot = i == desk.row
            val a = rise(ms, 300f + i * 70f) * if (p.on) 1f else 0.6f
            val left = if (i > 0) x + if (hot) 60f else 8f else if (hot) 140f else 40f
            word(p.label, left, h / 2f + 100f, if (hot) fit(p.label, 120, Black, w - 150f) else 32, if (hot) Black else Light, a)
            if (hot) word(if (p.on) "On the Home line" else "Not on the Home line", left + 4f, h / 2f + 166f, 38, Light, a)
            x += w
        }
        val a = rise(ms, 0f)
        where("Setup", ShowDesk.name(ShowStep.Places), a)
        clock(frameSee.nowMinute, a)
        foot(desk.words(ShowPage.Setup(ShowStep.Places)), if (desk.row >= all.size) desk.word else -1, ms)
        if (desk.row < all.size) word("OK switches it on or off, Down goes on", 760f, h - 92f, 36, Light, rise(ms, 900f) * 0.85f)
        progress(ms)
    }

    private fun rows(step: ShowStep, now: Long, ms: Float) = with(pen) {
        val rows = hands.rows(step)
        val share = if (rows.isEmpty()) 0f else rows.count { it.good } / rows.size.toFloat()
        scenes.behind(step, now, ease("share ${step.name}", share))
        val a = rise(ms, 0f)
        where("Setup", ShowDesk.name(step), a)
        clock(frameSee.nowMinute, a)
        val pitch = 82f
        val top = 236f
        val lit = desk.word < 0
        rows.forEachIndexed { i, r ->
            val f = ease("row ${step.name} ${r.id}", if (lit && i == desk.row) 1f else 0f)
            val come = rise(ms, 200f + i * 55f)
            val y = top + i * pitch + (1f - come) * 30f
            val hot = f > 0.5f
            // At rest thin, in focus heavy, as everywhere: the one fades into the other.
            if (f < 1f) word(r.label, 140f, y, 50, Light, come * (1f - f))
            if (f > 0f) word(r.label, 140f, y + 4f * f, 70, Black, come * f)
            val w = mix(width(r.label, 50, Light), width(r.label, 70, Black), f)
            mark(140f + w + 22f, y + 5f, 44f, come, if (r.good || hot) accent else FanartInk.Light)
            word(r.value, 140f + w + 62f, y, 46, if (r.good) Semi else Light, come * if (r.good || hot) 1f else 0.7f)
            hits += Triple(Rect(100f, y - 60f, 1_500f, y + 20f), false, i)
        }
        rows.getOrNull(desk.row)?.takeIf { lit }?.let { r ->
            val text = r.help
            // Two lines at the most: the words of a help are broken here once.
            val at = if (width(text, 36, Light) <= 1_500f) -1 else text.lastIndexOf(' ', (text.length * 1_500f / width(text, 36, Light)).toInt())
            word(if (at < 0) text else text.take(at), 140f, h - 214f, 36, Light, rise(ms, 500f))
            if (at >= 0) word(text.drop(at + 1), 140f, h - 168f, 36, Light, rise(ms, 500f))
        }
        foot(desk.words(ShowPage.Setup(step)), desk.word, ms)
        progress(ms)
    }

    // ---- The end. ----

    private fun reveal(now: Long, ms: Float) = with(pen) {
        fill(Color.Black)
        val on = features().filter { it.ready || hands.on(it) }
        val all = on.ifEmpty { listOf(ShowItem.Stage, ShowItem.Curator, ShowItem.Underground) }
        trailer.slices(all, now) { FanartCutRules.both((ms - it * 110f) / 620f) }
        val into = ms - 1_500f
        fill(Color.Black, 0.55f * FanartCutRules.out(into / 700f))
        val cut = (ms - 400f - all.size * 110f) / 900f
        if (!calm && cut in 0f..1f) slash(slashX(cut, -1), slashWide(cut))
        if (into < 0f) return@with
        val switched = features().filter { !it.ready && hands.on(it) }
        val mid = h / 2f
        val setup = desk.pages.any { it is ShowPage.Setup }
        if (switched.isEmpty()) {
            title(if (setup) "Nuvio is ready" else "Nothing was switched on", 136f, mid, 124, into - 200f)
            lines(listOf("The show stays in Settings, under Account."), 140f, mid + 84f, 40, 54f, into, 600f)
        } else {
            val n = "${switched.size}"
            word(n, 130f, mid + 180f, 560, Black, u(into / 120f), scale = maxOf(0.3f, pop(into / 520f)))
            val x = 170f + width(n, 560, Black)
            title(if (switched.size == 1) "new thing is on" else "new things are on", x, mid + 20f, 110, into - 250f)
            val names = switched.map { it.label }.chunked(3).map { it.joinToString(", ") }
            lines(names.mapIndexed { i, s -> s + if (i < names.lastIndex) "," else "" }, x + 4f, mid + 100f, 40, 54f, into, 600f)
        }
        foot(desk.words(ShowPage.Reveal), desk.word, into, 900f)
    }

    // ---- The ways. ----

    /** The page as its picture only, for what brings it in. */
    private fun bare(p: ShowPage?, now: Long) {
        when (p) {
            is ShowPage.Scene -> scenes.art(p.item, now, if (since(p.item, now) < 0f) -1f else 60_000f)
            null -> Unit
            is ShowPage.Setup -> when (p.step) {
                ShowStep.Titles -> { pen.fill(Color.Black); if (FanartView.entries.getOrNull(hands.view())?.words != false) scenes.home(now, 1f, 0.35f) }
                ShowStep.Colour, ShowStep.Places -> pen.fill(Color.Black)
                else -> { val rows = hands.rows(p.step); scenes.behind(p.step, now, if (rows.isEmpty()) 0f else rows.count { it.good } / rows.size.toFloat()) }
            }
            else -> pen.fill(Color.Black)
        }
    }

    private fun way(w: ShowWay, now: Long) = with(pen) {
        val p = u((now - w.at) / w.kind.ms.toFloat())
        val old = (now - w.fromSince).toFloat() + 60_000f * if (w.from is ShowPage.Scene || w.from is ShowPage.Setup || w.from == ShowPage.Reveal) 1f else 0f
        when {
            calm || w.kind == ShowWayKind.Fade -> when {
                w.from == null -> layer(p) { bare(w.to, now) }
                w.to == null -> layer(1f - p) { page(w.from, now, old) }
                else -> { page(w.from, now, old); layer(p) { bare(w.to, now) } }
            }
            // Over Home itself, which is still there.
            w.kind == ShowWayKind.Open -> { val x = slashX(p, 1); half(x, true) { bare(w.to, now) }; slash(x, slashWide(p)) }
            w.kind == ShowWayKind.Doors -> {
                val gap = FanartCutRules.both(p) * (960f + lean)
                moved(dx = -gap) { half(960f, false) { page(w.from, now, old) } }
                moved(dx = gap) { half(960f, true) { page(w.from, now, old) } }
                slash(960f - gap, 16f * (1f - p))
                slash(960f + gap, 16f * (1f - p))
            }
            w.kind == ShowWayKind.Slash -> {
                val x = slashX(p, w.dir)
                if (w.to == null) half(x, w.dir < 0) { page(w.from, now, old) }
                else {
                    moved(dx = -w.dir * 110f * FanartCutRules.both(p)) { page(w.from, now, old) }
                    half(x, w.dir > 0) { fill(Color.Black); bare(w.to, now) }
                }
                slash(x, slashWide(p))
            }
            else -> through(w, p, now, old)
        }
        hits.clear()
    }

    /** The page goes black, the next name stands there with its own picture in it, and the camera goes through a letter. */
    private fun through(w: ShowWay, p: Float, now: Long, old: Float) = with(pen) {
        val item = (w.to as? ShowPage.Scene)?.item
        val q = u((p - 0.3f) / 0.7f)
        val gone = u(p / 0.16f)
        if (gone < 1f) page(w.from, now, old) else fill(Color.Black)
        fill(Color.Black, gone)
        val shown = FanartCutRules.out((p - 0.08f) / 0.16f)
        if (shown <= 0f) return@with
        // It is promised in all its colours, and loses them on the way in: they come back with the switch.
        fun inside() {
            if (item == null) { bare(w.to, now); return }
            val drained = u((q - 0.7f) / 0.3f)
            if (drained < 1f) scenes.best(item, now)
            if (drained > 0f) layer(drained) { bare(w.to, now) }
        }
        through(item?.label ?: "Nuvio", item?.serif == true, q, shown, u((p - 0.2f) / 0.16f)) { inside() }
        if (q > 0.93f) layer((q - 0.93f) / 0.07f) { bare(w.to, now) }
    }

    companion object {
        private val MADE_UP = listOf("Harbour lights", "The night train north", "A house in the pines", "Signal", "Last ferry", "Low water", "Ring road")
        val VIEWS = mapOf(
            FanartView.List to "Names over a full picture.", FanartView.LowList to "A few names, and more of the picture.", FanartView.Strip to "Pictures in one row.",
            FanartView.Grid to "Many at once.", FanartView.Billboard to "One title, very large.",
        )
    }
}
