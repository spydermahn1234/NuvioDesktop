// FORK UI (Spyder): Stage 2.0. Local, playback-position-driven cinematic choreography.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongShape
import kotlin.math.abs

/** One visual language for a whole song, not a separate animation for every word. */
internal object StageCinema {
    enum class Beat { Intro, Verse, Build, Chorus, Break, Finale, Outro }

    /** The lens is expressed in Stage page units, independent of the screen and renderer. */
    data class Lens(val push: Float, val x: Float, val y: Float) {
        fun blend(to: Lens, fraction: Float): Lens = Lens(
            push + (to.push - push) * fraction,
            x + (to.x - x) * fraction,
            y + (to.y - y) * fraction,
        )
        companion object { val Still = Lens(0f, 0f, 0f) }
    }

    data class Tone(val light: Float, val energy: Float) {
        fun blend(to: Tone, fraction: Float) = Tone(light+(to.light-light)*fraction, energy+(to.energy-energy)*fraction)
    }

    data class Cue(val startMs: Long, val endMs: Long, val beat: Beat, val from: Lens, val to: Lens,
        val travelMs: Long, val fromTone: Tone, val toTone: Tone) {
        fun lens(atMs: Long): Lens = from.blend(to, smooth((atMs - startMs).toFloat() / travelMs.coerceAtLeast(1L)))
        fun tone(atMs: Long): Tone = fromTone.blend(toTone, smooth((atMs-startMs)/900f))
    }

    data class Frame(val beat: Beat, val lens: Lens, val kick: Float, val light: Float, val settled: Float) {
        /** A small image-plane move only when no depth/foreground is available. */
        fun flat(share: Float): Lens {
            val amount = share.coerceIn(0f, 1f)
            return Lens(lens.push * 0.38f * amount, lens.x * 0.25f * amount, lens.y * 0.25f * amount)
        }
    }

    class Plan internal constructor(val durationMs: Long, val cues: List<Cue>, val impacts: List<Long>, val still: Boolean) {
        fun cue(atMs: Long): Cue? {
            val at = atMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
            return cues.lastOrNull { it.startMs <= at } ?: cues.firstOrNull()
        }

        fun beat(atMs: Long): Beat = cue(atMs)?.beat ?: Beat.Break

        fun frame(atMs: Long, percussion: Float = 0f, bass: Float = 0f, voice: Float = 0f, reduced: Boolean = false): Frame {
            val at = atMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
            val c = cue(at)
            val beat = c?.beat ?: Beat.Break
            if (reduced) return Frame(beat, Lens.Still, 0f, 1f, 1f)
            val tone = c?.tone(at) ?: Tone(0.72f,0f)
            val intensity = tone.energy
            val kick = safe(percussion) * intensity
            val lens = c?.lens(at) ?: Lens.Still
            // Slow bass breath and voice light, not a new zoom on every beat. Once a break settles it is truly still.
            val musical = if (intensity == 0f) lens else lens.copy(push = (lens.push + 0.015f * safe(bass) * intensity).coerceAtMost(0.20f))
            val settled = c?.let { smooth((at-it.startMs)/900f) } ?: 1f
            return Frame(beat, musical, kick, (tone.light + 0.045f * safe(voice)*intensity).coerceIn(0.68f, 1.06f), settled)
        }

        fun impactAt(atMs: Long, windowMs: Long): Long? = impacts.lastOrNull { atMs >= it && atMs - it < windowMs }
        fun permitsImpact(atMs: Long): Boolean = atMs in impacts

        /** Protect the musical quiet and the space around a large transition. */
        fun allowsAccent(atMs: Long, endMs: Long, lastMs: Long?): Boolean {
            if (endMs - atMs < 1_000L || impacts.any { abs(it - atMs) < 950L }) return false
            val gap = when (beat(atMs)) {
                Beat.Intro, Beat.Break, Beat.Outro -> return false
                Beat.Verse -> 5_000L
                Beat.Build, Beat.Chorus -> 4_300L
                Beat.Finale -> 3_200L
            }
            return lastMs == null || atMs - lastMs >= gap
        }
    }

    /** Only known sections, builds and quiet stretches define the arc. No invented chorus or drop. */
    fun plan(shape: SongShape, durationMs: Long): Plan {
        val end = durationMs.coerceAtLeast(0L)
        if (end == 0L) return Plan(0L, emptyList(), emptyList(), shape.still)
        val parts = shape.parts.filter { it.endMs > it.startMs && it.endMs > 0L && it.startMs < end }.sortedBy { it.startMs }
        val choruses = parts.filter { it.kind == SectionKind.Chorus }
        val lastChorus = choruses.lastOrNull()?.takeIf { choruses.size > 1 }
        val quiet = shape.quiet.filter { it.last > it.first && it.last > 0L && it.first < end }
        val builds = shape.builds.filter { it.last - it.first >= 1_400L && it.last > 0L && it.first < end }
        val edges = buildSet<Long> {
            add(0L); add(end)
            parts.forEach { add(it.startMs.coerceIn(0L,end)); add(it.endMs.coerceIn(0L,end)) }
            quiet.forEach { add(it.first.coerceIn(0L,end)); add(it.last.coerceIn(0L,end)) }
            builds.forEach { add(it.first.coerceIn(0L,end)); add(it.last.coerceIn(0L,end)) }
        }.sorted()
        data class Range(val start: Long, val end: Long, val beat: Beat)
        val ranges = mutableListOf<Range>()
        edges.zipWithNext().forEach { (a,b) ->
            if (b <= a) return@forEach
            val p = parts.lastOrNull { a >= it.startMs && a < it.endMs }
            val beat = when {
                builds.any { a >= it.first && a < it.last } && p?.kind != SectionKind.Chorus -> Beat.Build
                quiet.any { a >= it.first && a < it.last } && p?.kind != SectionKind.Chorus -> Beat.Break
                p == lastChorus && lastChorus != null -> Beat.Finale
                p?.kind == SectionKind.Chorus -> Beat.Chorus
                p?.kind == SectionKind.Intro -> Beat.Intro
                p?.kind == SectionKind.Outro -> Beat.Outro
                p?.kind == SectionKind.Instrumental -> Beat.Break
                p?.kind == SectionKind.Verse -> Beat.Verse
                else -> Beat.Break
            }
            if (ranges.lastOrNull()?.beat == beat) ranges[ranges.lastIndex] = ranges.last().copy(end=b) else ranges += Range(a,b,beat)
        }
        var from = Lens.Still
        var tone = targetTone(ranges.firstOrNull()?.beat ?: Beat.Break, shape.still)
        val cues = ranges.mapIndexed { i, r ->
            val to = target(r.beat, i, shape.still)
            Cue(r.start,r.end,r.beat,from,to,travel(r.beat,r.end-r.start),tone,targetTone(r.beat, shape.still)).also {
                from = it.lens(r.end); tone = it.tone(r.end)
            }
        }
        // One editorial punctuation per major moment. The chorus already has an accent wipe, never double-flash it.
        val impacts = mutableListOf<Long>()
        shape.drops.distinct().sorted().filter { it in 0 until end }.forEach { d ->
            val role = cues.lastOrNull { it.startMs <= d }?.beat
            val chorusEdge = cues.any { it.beat in setOf(Beat.Chorus, Beat.Finale) && (abs(it.startMs-d)<1_450L || abs(it.endMs-d)<1_450L) }
            if (!shape.still && !chorusEdge && role !in setOf(Beat.Intro,Beat.Break,Beat.Outro) && (impacts.lastOrNull()?.let { d-it>=8_000L } != false)) impacts += d
        }
        return Plan(end,cues,impacts,shape.still)
    }

    /** A late sound-analysis result only changes a future section. Preserve the current pose, even after a seek. */
    fun revise(previous: Plan?, fresh: Plan, atMs: Long): Plan {
        if (previous == null || previous.cues.isEmpty() || previous.durationMs != fresh.durationMs || atMs < 100L) return fresh
        if (previous.cues == fresh.cues && previous.impacts == fresh.impacts && previous.still == fresh.still) return previous
        val boundary = fresh.cues.firstOrNull { it.startMs > atMs + 2_500L }?.startMs ?: return previous
        val kept = previous.cues.filter { it.startMs < boundary }.map { it.copy(endMs = minOf(it.endMs,boundary)) }
        var from = kept.lastOrNull()?.lens(boundary) ?: Lens.Still
        var tone = kept.lastOrNull()?.tone(boundary) ?: Tone(0.72f,0f)
        val next = fresh.cues.filter { it.startMs >= boundary }.map { c -> c.copy(from=from, fromTone=tone).also {
            from=it.lens(c.endMs); tone=it.tone(c.endMs)
        } }
        val impacts = (previous.impacts.filter { it < boundary } + fresh.impacts.filter { it >= boundary }).fold(mutableListOf<Long>()) { acc, d -> if(acc.lastOrNull()?.let { d-it>=8_000L } != false) acc += d; acc }
        return Plan(fresh.durationMs,kept+next,impacts,fresh.still)
    }

    /** Small deliberate entrances/exits; the two lyric layers use the same pose. */
    fun phrase(beat: Beat, come: Float, gone: Float, reduced: Boolean): Lens {
        if (reduced) return Lens.Still
        val a = smooth(come); val b = smooth(gone)
        val direction = when(beat) { Beat.Build -> -1f; Beat.Break, Beat.Outro -> 0f; else -> 1f }
        return Lens((-(1f-a)*0.045f + b*0.045f), direction*(-22f*(1f-a)+16f*b), 20f*(1f-a)-12f*b)
    }

    private fun travel(beat: Beat, length: Long): Long = when (beat) {
        Beat.Chorus, Beat.Finale -> minOf(length, 1_500L)
        Beat.Build -> minOf(length, 8_000L)
        else -> minOf(length, 18_000L)
    }.coerceAtLeast(1L)

    private fun target(beat: Beat, n: Int, still: Boolean): Lens {
        val side = if (n % 2 == 0) 1f else -1f
        val pose = when(beat) {
            Beat.Intro -> Lens(0.055f, 14f*side, 4f)
            Beat.Verse -> Lens(0.105f, 46f*side, -8f)
            Beat.Build -> Lens(0.165f, 14f*side, -16f)
            Beat.Chorus -> Lens(0.035f, 0f, 0f)
            Beat.Break -> Lens(0.015f, -12f*side, 5f)
            Beat.Finale -> Lens(0.135f, 0f, -8f)
            Beat.Outro -> Lens(0.005f, 0f, 0f)
        }
        return if (still) Lens.Still.blend(pose,0.52f) else pose
    }

    private fun targetTone(beat: Beat, still: Boolean): Tone {
        val tone = when (beat) {
            Beat.Intro -> Tone(0.78f,0f)
            Beat.Break, Beat.Outro -> Tone(0.72f,0f)
            Beat.Verse -> Tone(0.94f,0.25f)
            Beat.Build -> Tone(0.90f,0.45f)
            Beat.Chorus, Beat.Finale -> Tone(1f,0.65f)
        }
        return if (still) tone.copy(energy=tone.energy*0.35f) else tone
    }

    private fun smooth(v: Float): Float = safe(v).let { it*it*(3f-2f*it) }
    private fun safe(v: Float): Float = if(v.isFinite()) v.coerceIn(0f,1f) else 0f
}
