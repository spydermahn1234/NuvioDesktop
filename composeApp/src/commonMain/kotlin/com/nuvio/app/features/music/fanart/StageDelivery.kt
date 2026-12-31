package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.parts.PARTS_FRAME_MS
import com.nuvio.app.features.music.parts.Part
import com.nuvio.app.features.music.parts.SongParts
import kotlin.math.abs

/** Vowel groups are a timing estimate, never a transcription. Keep the provider's outer timestamps. */
internal object StageDelivery {
    data class Beat(val start: Float, val end: Float, val left: Float, val right: Float, val force: Float)
    class Plan(val beats: List<Beat>, val measured: Boolean) {
        fun active(t: Float) = beats.firstOrNull { t >= it.start && t < it.end }
        fun sweep(t: Float): Float {
            val b = active(t) ?: return t
            val u = ((t-b.start)/(b.end-b.start)).coerceIn(0f,1f)
            val smooth = u + (StageDynamics.ease(u)-u)*.36f
            return b.left+(b.right-b.left)*smooth
        }
    }

    fun prepare(w: FanartShowRules.Word, ends: List<Float>, parts: SongParts?): Plan? {
        val voice = parts?.takeIf { it.has(w.fromMs) && it.has(w.toMs-1) }
        return plan(w.text,w.toMs-w.fromMs,ends,voice?.let { source ->
            { ms: Long -> source.level(Part.Voice,w.fromMs+ms) }
        })
    }

    fun plan(text: String, ms: Long, ends: List<Float>, level: ((Long)->Float)?): Plan? {
        if (ms !in 240L..12000L || text.length !in 2..48 || ends.size != text.length ||
            ends.last() <= 0f || ends.any { !it.isFinite() } || ends.zipWithNext().any { it.first > it.second }) return null
        val lower = text.lowercase()
        if (lower.length != text.length || lower.any { it.isLetter() && it !in 'a'..'z' || it.isSurrogate() }) return null
        val vowels = "aeiouy"
        val last = lower.indexOfLast { it.isLetter() }
        val peaks = lower.indices.filter { i ->
            lower[i] in vowels && (i == 0 || lower[i-1] !in vowels) &&
                !(i == last && i >= 3 && lower[i] == 'e' && lower[i-1] != 'l' && lower.take(i).any { it in vowels })
        }
        if (peaks.isEmpty() || peaks.size > 7 || ms < peaks.size*115L) return null
        val edges = listOf(0f) + peaks.zipWithNext { a,b -> ends[(a+b-1)/2]/ends.last() } + 1f
        if (edges.zipWithNext().any { it.second-it.first < .045f }) return null
        val times = FloatArray(edges.size) { i -> .62f*i/peaks.size + .38f*edges[i] }
        val step = PARTS_FRAME_MS.toLong()
        if (level != null) for (i in 1 until times.lastIndex) {
            val guess = times[i]*ms
            val radius = minOf(115f,ms*.19f/peaks.size)
            var best = Float.MAX_VALUE
            var t = guess
            var sample = (guess-radius).toLong().coerceAtLeast(step)
            while (sample <= guess+radius && sample+step < ms) {
                val cost = level(sample) + .16f*abs(sample-guess)/radius -
                    .18f*(level(sample+step)-level(sample))
                if (cost < best) { best = cost; t = sample.toFloat() }
                sample += step
            }
            times[i] = t/ms
        }
        return Plan(peaks.indices.map { i ->
            val start = times[i]
            val end = times[i+1]
            val force = if (level == null) .36f else (1..5).maxOf { n ->
                level(((start+(end-start)*n/6f)*ms).toLong())
            }.coerceIn(0f,1f)
            Beat(start,end,edges[i],edges[i+1],force)
        },level != null)
    }
}
