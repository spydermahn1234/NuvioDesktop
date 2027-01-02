package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.parts.Part
import com.nuvio.app.features.music.parts.SongParts
import com.nuvio.app.features.music.visualiser.MAP_FRAME_MS
import com.nuvio.app.features.music.visualiser.Onset
import com.nuvio.app.features.music.visualiser.SongShape
import com.nuvio.app.features.music.visualiser.TrackMap

/** Read only the finished local analysis. All envelopes are functions of playback time. */
internal class StageListening private constructor(
    private val end: Long,
    private val passages: List<Passage>,
    val arrivals: List<Long>,
    private val vocals: List<Long>
) {
    private data class Passage(val start: Long, val stop: Long, val kind: String)
    data class Frame(val camera: Float = 1f, val light: Float = 1f, val label: String = "")

    fun cameraAt(now: Long, direction: StageDirection, choreography: StageChoreography.Plan): Float =
        1f + (frame(now).camera - 1f) * direction.decor(now) * LivingArtRules.clearance(now, choreography.spans)

    fun frame(now: Long): Frame {
        if (now < 0L || now >= end) return neutral
        val passage = passageAt(now)
        val index = arrivals.binarySearch(now)
        val next = if (index >= 0) index else -index - 1
        val hit = arrivals.getOrNull(next - 1)?.takeIf { now - it < 1600L } ?: arrivals.getOrNull(next)
        if (hit != null) {
            val delta = now - hit
            if (delta in -2200L..1599L) {
                // Draw back over two seconds, hold briefly, then restore travel on the attack.
                val hold = smooth((delta + 2200L) / 1900f) * (1f - smooth(delta / 700f))
                val release = smooth(delta / 380f) * (1f - smooth((delta - 380L) / 1220f))
                return Frame(passage.camera * (1f - .54f * hold), passage.light * (1f - .42f * hold + .18f * release),
                    if (delta < 0L) "Preparing drop" else "Drums return")
            }
        }
        val vocalIndex = vocals.binarySearch(now)
        val after = if (vocalIndex >= 0) vocalIndex else -vocalIndex - 1
        val entry = vocals.getOrNull(after - 1)?.takeIf { now - it < 850L } ?: vocals.getOrNull(after)
        if (entry != null && now - entry in -1100L..849L) {
            val settle = smooth((now - entry + 1100L) / 900f) * (1f - smooth((now - entry) / 850f))
            return Frame(passage.camera * (1f - .26f * settle), passage.light * (1f - .22f * settle), "Voice entry")
        }
        return passage
    }

    private fun passageAt(now: Long): Frame {
        val at = passages.binarySearch { p -> when {
            now < p.start -> 1
            now >= p.stop -> -1
            else -> 0
        } }
        val part = passages.getOrNull(at) ?: return neutral
        val amount = smooth((now - part.start) / 950f) * smooth((part.stop - now) / 1200f)
        return when (part.kind) {
            "Quiet" -> Frame(1f - .72f * amount, 1f - .68f * amount, part.kind)
            "Bass" -> Frame(1f - .12f * amount, 1f + .24f * amount, part.kind)
            else -> Frame(1f - .22f * amount, 1f + .16f * amount, part.kind)
        }
    }

    companion object {
        private const val STEP = 250L
        private val neutral = Frame()
        private fun smooth(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

        fun plan(map: TrackMap?, parts: SongParts?, shape: SongShape, duration: Long): StageListening? {
            if (map == null || !map.complete || shape.still) return null
            val end = minOf(duration, map.analysedMs)
            if (end < 4000L) return null
            val stems = parts?.takeIf { it.complete }
            val count = (end / STEP).toInt()
            val levels = FloatArray(count) { i -> map.meanOver(map.level, (i + 1) * STEP - 1L, STEP) }
            val reference = levels.sorted()[count * 3 / 4]
            if (reference < .04f) return null
            val sung = BooleanArray(count) { i ->
                stems != null && stems.has((i + 1) * STEP - 1L) && stems.sung(i * STEP, (i + 1) * STEP) >= .2f
            }
            // A missing or empty vocal stem is not evidence of an instrumental.
            val hasVoice = sung.count { it } >= 4
            val kinds = Array(count) { i ->
                val t = i * STEP
                when {
                    levels[i] < reference * .22f -> "Quiet"
                    stems == null || !hasVoice || !stems.has(t + STEP - 1L) || sung[i] -> ""
                    maxOf(stems.level(Part.Bass, t + 125L), stems.level(Part.Drums, t + 125L),
                        stems.level(Part.Others, t + 125L)) >= .22f -> "Instrumental"
                    else -> ""
                }
            }
            val spans = mutableListOf<Passage>()
            var i = 0
            while (i < count) {
                val start = i
                val kind = kinds[i++]
                while (i < count && kinds[i] == kind) i++
                if (kind.isEmpty() || i - start < (if (kind == "Quiet") 9 else 16)) continue
                val bass = kind == "Instrumental" && stems != null &&
                    (start until i).count { stems.level(Part.Bass, it * STEP + 125L) > .55f } * 2 >= i - start
                spans.add(Passage(start * STEP, i * STEP, if (bass) "Bass" else kind))
            }

            // Validate section candidates against actual attacks. Also catch short drum re-entries
            // that do not meet the much longer bar requirements of the song section analyser.
            val hits = mutableListOf<Long>()
            val drums = Onset.KICK or Onset.SNARE
            for (f in 0 until map.frames) {
                if (!map.hits(f, Onset.KICK)) continue
                val t = f.toLong() * MAP_FRAME_MS
                if (t < 2500L || t + 1800L > end || t - (hits.lastOrNull() ?: -8000L) < 8000L) continue
                val drop = shape.drops.any { kotlin.math.abs(it - t) <= 200L }
                if (!drop && map.count(drums, t - 2000L, t) > 0) continue
                if (map.count(drums, t, t + 1600L) < 3) continue
                val before = map.meanOver(map.level, t - 1L, 1200L)
                val after = map.meanOver(map.level, t + 1199L, 1200L)
                if (after >= reference * .75f && after - before >= reference * (if (drop) .1f else .28f))
                    hits.add(t)
            }
            // Require sustained singing after a measured instrumental, never infer it from lyric timestamps.
            val vocals = spans.filter { it.kind != "Quiet" }.map { it.stop }.filter { start ->
                val from = (start / STEP).toInt()
                from + 4 <= count && (from until from + 4).count { sung[it] } >= 3 &&
                    hits.none { it in (start - 2800L)..(start + 3100L) }
            }
            return StageListening(end, spans, hits, vocals)
        }
    }
}
