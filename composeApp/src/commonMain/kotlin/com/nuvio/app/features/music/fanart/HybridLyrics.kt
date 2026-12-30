// FORK UI (Spyder): Lyrics 2.0. Stable typesetting, driven by the existing playback clock.
package com.nuvio.app.features.music.fanart

import kotlin.math.min

internal object HybridLyrics {
    enum class Style { Rap, Editorial, Quiet, Build, Monumental }
    data class Metric(val width: Float, val height: Float, val baseline: Float)
    data class Slot(val index: Int, val x: Float, val y: Float, val scale: Float, val width: Float, val height: Float)
    data class Page(val style: Style, val slots: List<Slot>, val box: FanartShowRules.Box, val anchor: Int, val faceSafe: Boolean)
    data class Emphasis(val progress: Float, val active: Boolean)

    /** Dense vocal phrasing takes precedence even over a chorus or a requested special act. */
    fun style(scene: FanartShowRules.Scene, beat: StageCinema.Beat): Style {
        val words = scene.words
        val span = if (words.isEmpty()) 0L else words.last().toMs - words.first().fromMs
        if (words.size >= 4 && (span <= 0L || words.size * 1000f / span >= 3.2f || RapRules.speed(scene) >= RapRules.FAST)) return Style.Rap
        return when (beat) {
            StageCinema.Beat.Chorus, StageCinema.Beat.Finale -> Style.Monumental
            StageCinema.Beat.Build -> Style.Build
            StageCinema.Beat.Intro, StageCinema.Beat.Break, StageCinema.Beat.Outro -> Style.Quiet
            StageCinema.Beat.Verse -> Style.Editorial
        }
    }

    // Existing illustrative acts are punctuation, not the default visual language. Legacy ordinals remain intact.
    private val punctuation = setOf(
        FanartDirector.Act.Window, FanartDirector.Act.Fall, FanartDirector.Act.Rise,
        FanartDirector.Act.Heart, FanartDirector.Act.Forever, FanartDirector.Act.Rainbow, FanartDirector.Act.Spiral,
        FanartDirector.Act.Wave, FanartDirector.Act.Wet, FanartDirector.Act.Freeze,
        FanartDirector.Act.Inside, FanartDirector.Act.Mirror, FanartDirector.Act.Turn,
        FanartDirector.Act.Burn, FanartDirector.Act.Shake, FanartDirector.Act.Blow, FanartDirector.Act.Break,
        FanartDirector.Act.Grow, FanartDirector.Act.Echo, FanartDirector.Act.Swing, FanartDirector.Act.Jump,
        FanartDirector.Act.Blink, FanartDirector.Act.Run, FanartDirector.Act.Old, FanartDirector.Act.Count,
        FanartDirector.Act.Orbit, FanartDirector.Act.Mouth, FanartDirector.Act.Fill,
    )

    fun direct(scenes: List<FanartShowRules.Scene>, old: FanartDirector.Show, cinema: StageCinema.Plan): FanartDirector.Show {
        var lastAccent: Long? = null
        val acts = scenes.mapIndexed { i, s ->
            val act = old.acts.getOrElse(i) { FanartDirector.Act.Poster }
            if (s.kind != FanartShowRules.Kind.Line) return@mapIndexed act
            val beat = cinema.beat(s.words.firstOrNull()?.fromMs ?: s.inMs)
            val keep = act in punctuation && canIllustrate(s, beat) && (lastAccent?.let { s.inMs - it >= 12_000L } != false)
            if (keep) { lastAccent = s.inMs; act } else FanartDirector.Act.Poster
        }
        // A musical section can still have an editorial accent, but never explode a bar into fragments.
        val cuts = old.cuts.filter { c ->
            val s = scenes.getOrNull(c.scene)
            s != null && (s.kind != FanartShowRules.Kind.Line || acts[c.scene] != FanartDirector.Act.Poster)
        }.map { it.copy(whole = false) }
        return FanartDirector.Show(acts, cuts, old.portrait)
    }

    fun anchor(scene: FanartShowRules.Scene, style: Style): Int {
        if (style != Style.Rap) {
            // Only genuinely timed held notes get to displace the final-word cadence.
            val held = scene.words.indices.filter { i -> scene.words[i].held && scene.words[i].text.any { it.isLetter() } }
                .maxByOrNull { i -> scene.words[i].toMs - scene.words[i].fromMs }
            if (held != null) return held
        }
        return scene.words.indexOfLast { w -> w.text.any { it.isLetterOrDigit() } }.coerceAtLeast(0)
    }

    fun canIllustrate(scene: FanartShowRules.Scene, beat: StageCinema.Beat): Boolean =
        scene.words.size in 1..3 && scene.outMs - scene.inMs >= 2_200L && style(scene, beat) != Style.Rap

    /** No made-up beat grid; use the same provided/interpolated word intervals as the existing lyric parser. */
    fun emphasis(word: FanartShowRules.Word, now: Long): Emphasis = Emphasis(
        FanartShowRules.sung(word, now), now >= word.fromMs && now < word.toMs,
    )

    // Only one whole bar owns the page at its boundary. Both the video and fanart renderers use this selection.
    fun owns(scene: FanartShowRules.Scene, now: Long): Boolean =
        scene.kind == FanartShowRules.Kind.Line && now >= scene.inMs && now < scene.outMs

    /** No competing sign, outgoing poster or legacy scene may be rendered under an active typography page. */
    fun <T : Any> legacy(active: Boolean, priorHybrid: Boolean, previous: () -> T?, current: () -> T?): List<T> =
        if (active) emptyList() else listOfNotNull(if (priorHybrid) null else previous(), current())

    private fun width(b: FanartShowRules.Box) = b.right - b.left
    private fun height(b: FanartShowRules.Box) = b.bottom - b.top
    private data class Region(val box: FanartShowRules.Box, val align: Float, val safe: Boolean)
    private data class Row(val start: Int, val end: Int, val width: Float, val above: Float, val below: Float)

    /**
     * Fit complete contiguous words, using measured line boxes (including ascenders, descenders, accents).
     * Reserve fixed slots for the entire bar before a word is sung. A bounded search finds the largest
     * fitting size, not a per-frame font animation. Face-safe regions are preferred; a matte lower panel
     * is the explicit fallback when a face fills the frame or crops are unknown.
     */
    fun layout(metrics: List<Metric>, style: Style, anchor: Int, tall: Float, faces: List<FanartShowRules.Box>): Page? {
        if (metrics.isEmpty() || tall <= 0f || !tall.isFinite() || metrics.any {
                it.width <= 0f || it.height <= 0f || !it.width.isFinite() || !it.height.isFinite() ||
                    !it.baseline.isFinite() || it.baseline !in 0f..it.height
            }) return null
        val safe = FanartShowRules.Box(88f, tall * 0.14f, PAGE - 88f, tall * 0.84f)
        val padded = faces.filter { it.area > 0f }.map {
            FanartShowRules.Box(it.left - 52f, it.top - 40f, it.right + 52f, it.bottom + 40f)
        }
        val left = padded.minOfOrNull { it.left } ?: safe.right
        val right = padded.maxOfOrNull { it.right } ?: safe.left
        val top = padded.minOfOrNull { it.top } ?: safe.bottom
        val bottom = padded.maxOfOrNull { it.bottom } ?: safe.top
        val center = style == Style.Monumental
        val regions = listOf(
            safe.copy(right = min(safe.right, left)) to if (center) 0.5f else 0f,
            safe.copy(left = maxOf(safe.left, right)) to if (center) 0.5f else 1f,
            safe.copy(top = maxOf(safe.top, bottom)) to if (center) 0.5f else 0f,
            safe.copy(bottom = min(safe.bottom, top)) to if (center) 0.5f else 0f,
        ).distinct().filter { (box, _) -> width(box) >= 200f && height(box) >= tall * 0.17f && padded.none { it.shared(box) > 0.1f } }
            .map { (box, align) -> Region(box, align, true) }
        val candidates = if (padded.isEmpty()) listOf(Region(safe, if (center) 0.5f else 0f, true))
            else regions
        val fallback = Region(safe.copy(top = tall * 0.44f), if (center) 0.5f else 0f, false)
        val accentSize = when (style) {
            Style.Rap -> 1.38f; Style.Build -> 1.43f; Style.Monumental -> 1.55f
            Style.Editorial -> 1.20f; Style.Quiet -> 1.10f
        }
        val maxScale = when (style) {
            Style.Quiet -> 1.05f; Style.Rap -> 1.4f; Style.Editorial -> 1.50f
            Style.Build -> 1.65f; Style.Monumental -> 2.10f
        }
        val weights = metrics.indices.map { if (it == anchor && metrics.size > 1) accentSize else 1f }
        // Actual row descent and fixed underline allowance. No word may cross another row or edge.
        fun rows(b: FanartShowRules.Box, factor: Float, isolate: Boolean): List<Row>? {
            val out = ArrayList<Row>()
            val gap = 40f * factor
            var start = 0; var wide = 0f; var above = 0f; var below = 0f
            fun flush(end: Int) {
                out += Row(start, end, wide, above, below)
                start = end; wide = 0f; above = 0f; below = 0f
            }
            for (i in metrics.indices) {
                val m = metrics[i]; val k = factor * weights[i]
                val w = m.width * k
                if (w > width(b)) return null
                if (i > start && (wide + gap + w > width(b) || isolate && i == anchor)) flush(i)
                wide += (if (i > start) gap else 0f) + w
                above = maxOf(above, m.baseline * k)
                below = maxOf(below, (m.height - m.baseline) * k + 13f * factor)
            }
            flush(metrics.size)
            val h = out.sumOf { (it.above + it.below).toDouble() }.toFloat() + (out.size - 1) * 16f * factor
            return out.takeIf { h <= height(b) }
        }
        data class Fit(val region: Region, val rows: List<Row>, val factor: Float, val isolate: Boolean)
        fun fit(region: Region, isolate: Boolean): Fit? {
            var lo = 0f; var hi = maxScale
            repeat(18) {
                val k = (hi + lo) / 2f
                if (rows(region.box, k, isolate) != null) lo = k else hi = k
            }
            if (lo <= 0f) return null
            return rows(region.box, lo, isolate)?.let { Fit(region, it, lo, isolate) }
        }
        fun best(regions: List<Region>): Fit? = regions.flatMap { r ->
            listOfNotNull(fit(r, false), fit(r, true).takeIf { anchor == metrics.lastIndex && metrics.size > 1 })
        }.maxByOrNull { it.factor * (if (it.isolate && style != Style.Quiet) 1.10f else 1f) }
        val faceFit = best(candidates)
        val chosen = faceFit?.takeIf { it.factor >= 0.32f } ?: best(listOf(fallback)) ?: faceFit ?: return null
        val b = chosen.region.box
        val k = chosen.factor
        val h = chosen.rows.sumOf { (it.above + it.below).toDouble() }.toFloat() + (chosen.rows.size - 1) * 16f * k
        var y = b.top + (height(b) - h) * if (style == Style.Quiet) 0.70f else 0.5f
        val slots = ArrayList<Slot>(metrics.size)
        for (row in chosen.rows) {
            var x = b.left + (width(b) - row.width) * chosen.region.align
            for (i in row.start until row.end) {
                val m = metrics[i]; val scale = k * weights[i]
                slots += Slot(i, x, y + row.above - m.baseline * scale, scale, m.width * scale, m.height * scale)
                x += m.width * scale + 40f * k
            }
            y += row.above + row.below + 16f * k
        }
        // Tight matte rather than covering the whole photo; leave room for the underline.
        val box = FanartShowRules.Box(
            maxOf(b.left, slots.minOf { it.x } - 14f),
            maxOf(b.top, slots.minOf { it.y } - 8f),
            min(b.right, slots.maxOf { it.x + it.width } + 14f),
            min(b.bottom, slots.maxOf { it.y + it.height } + 13f * k + 8f),
        )
        return Page(style, slots, box, anchor, chosen.region.safe)
    }
}
