// FORK UI (Spyder): cinematic treatments, calculated from playback time; no external AI.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene

internal object StageTreatments {
    enum class KindOf { Letters, ContactSheet, RackFocus }
    data class Cue(val kind: KindOf, val first: Int, val last: Int, val fromMs: Long, val toMs: Long, val cutMs: Long = fromMs)
    data class Glyph(val character: Char, val reveal: Float, val erase: Float)
    data class Focus(val amount: Float, val towardFar: Float)
    private const val GAP_MS = 12_000L

    // Do not change the actual lyrics. Only small, unambiguous Latin-letter words with fixed matching slots.
    fun matches(a: String, b: String): Boolean =
        a.length == b.length && a.length in 3..8 && a != b &&
            a.all { it in 'A'..'Z' || it in 'a'..'z' } && b.all { it in 'A'..'Z' || it in 'a'..'z' } &&
            a.indices.count { a[it] == b[it] } >= 2

    fun plan(scenes: List<Scene>, acts: List<Act>, story: StageCinema.Plan, signed: Set<Int> = emptySet(),
             reduced: Boolean = false, photos: Int = 0, allowLetters: Boolean = true,
             allowSheet: Boolean = true, allowFocus: Boolean = true,
             priority: List<KindOf> = KindOf.entries.toList(), reverse: Boolean = false): List<Cue> {
        if (reduced) return emptyList()
        fun poster(i: Int) = acts.getOrNull(i) == Act.Poster
        val eligible = setOf(StageCinema.Beat.Verse, StageCinema.Beat.Break, StageCinema.Beat.Build)
        fun quiet(from: Long, to: Long) = story.impacts.none { it in from - 700L..to + 700L } &&
            story.beat(from) in eligible && story.beat(to - 1L) in eligible &&
            story.cues.none { it.startMs < to && from < it.endMs && it.beat !in eligible }
        val candidates = mutableListOf<Cue>()
        for (i in scenes.indices) {
            val a = scenes[i]
            val b = scenes.getOrNull(i + 1)
            val wa = a.words.singleOrNull()
            val wb = b?.words?.singleOrNull()
            if (allowLetters && a.kind == Kind.Line && b?.kind == Kind.Line && poster(i) && poster(i + 1) &&
                wa != null && wb != null && matches(wa.text, wb.text) &&
                a.outMs - a.inMs >= 1_100L && b.outMs - b.inMs >= 1_100L &&
                wb.fromMs - wa.toMs in -100L..1_400L && quiet(a.inMs, b.outMs)) {
                candidates += Cue(KindOf.Letters, i, i + 1, a.inMs, b.outMs, b.inMs)
            }
            if (a.kind == Kind.Rest && a.outMs - a.inMs >= 4_600L) {
                val from = a.inMs + 450L
                val to = minOf(a.outMs - 300L, from + 3_850L)
                if (quiet(from, to) && allowSheet && photos >= 3)
                    candidates += Cue(KindOf.ContactSheet, i, i, from, to)
            }
            if (allowFocus && a.kind == Kind.Line && poster(i) && i !in signed && a.words.isNotEmpty()) {
                val from = maxOf(a.inMs + 350L, a.words.first().fromMs)
                val to = minOf(a.outMs - 200L, a.words.last().toMs, from + 4_000L)
                if (to - from >= 3_100L && quiet(from, to)) candidates += Cue(KindOf.RackFocus, i, i, from, to)
            }
        }
        val out = mutableListOf<Cue>()
        // A lyric match is rare: prefer it over a focus change in the same musical passage.
        val sequence = if (reverse) candidates.asReversed() else candidates
        for (kind in priority) {
            for (cue in sequence.filter { it.kind == kind }) {
                if (out.none { it.fromMs < cue.toMs + GAP_MS && cue.fromMs < it.toMs + GAP_MS })
                    out += cue
            }
        }
        return out.sortedBy { it.fromMs }
    }

    /** A late analysis/photo result may only revise future cues; an active treatment is never replaced mid-phrase. */
    fun revise(previous: List<Cue>?, fresh: List<Cue>, nowMs: Long): List<Cue> {
        if (previous == null || nowMs < 100L) return fresh
        val boundary = nowMs + 1_500L
        val retained = previous.filter { it.fromMs <= boundary }
        return (retained + fresh.filter { candidate ->
            candidate.fromMs > boundary && retained.none { it.fromMs < candidate.toMs + GAP_MS && candidate.fromMs < it.toMs + GAP_MS }
        }).sortedBy { it.fromMs }
    }

    // No overlapping outgoing/incoming glyphs. Matching slots remain unchanged even at the exact cut.
    fun glyphs(a: String, b: String, cutMs: Long, atMs: Long): List<Glyph> {
        if (!matches(a, b)) return emptyList()
        return a.indices.map { i ->
            if (a[i] == b[i]) Glyph(a[i], 1f, 0f)
            else if (atMs < cutMs) Glyph(a[i], 1f, smooth((atMs - (cutMs - 170L)) / 170f))
            else Glyph(b[i], smooth((atMs - cutMs) / 170f), 0f)
        }
    }

    fun phase(cue: Cue, at: Long) = ((at - cue.fromMs).toFloat() / (cue.toMs - cue.fromMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
    fun envelope(p: Float) = smooth(p / 0.12f) * (1f - smooth((p - 0.89f) / 0.11f))
    fun sheetExpansion(p: Float) = smooth((p - 0.47f) / 0.28f)
    fun focus(p: Float): Focus = Focus(envelope(p), smooth((p - 0.19f) / 0.24f) * (1f - smooth((p - 0.64f) / 0.25f)))
    // Missing or nearly flat depth maps must never blur the picture just for the sake of it.
    fun focusPlanes(near: Float, far: Float): Pair<Float, Float>? =
        (near to far).takeIf { near.isFinite() && far.isFinite() && near in 0f..1f && far in 0f..1f && near - far >= 0.20f }

    fun blend(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun smooth(v: Float): Float = v.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
}
