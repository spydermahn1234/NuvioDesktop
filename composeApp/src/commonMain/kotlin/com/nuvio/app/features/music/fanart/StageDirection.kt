package com.nuvio.app.features.music.fanart

/** One score shared by the camera, artwork, instrumental layers and photo treatments.
 * All times are on the playback clock, so a seek needs no animation restart. */
internal class StageDirection(
    val peak: Long?,
    private val outro: Long?,
    private val reading: List<LongRange>,
) {
    companion object {
        fun plan(story: StageCinema.Plan, pops: List<TimedPop>, reduced: Boolean, narrative: StageStory.Plan? = null): StageDirection {
            val reading = pops.map { it.fromMs until it.toMs }
            val finale = story.cues.lastOrNull { it.beat == StageCinema.Beat.Finale }
                ?.takeIf { it.endMs - it.startMs >= 4_000L && it.startMs >= 12_000L }
            val peak = (if (narrative == null) finale?.startMs else narrative.peak)?.takeIf { t ->
                !reduced && !story.still && reading.none { it.first < t + 2400L && it.last >= t - 1800L }
            }
            val outro = story.cues.lastOrNull()?.takeIf {
                !reduced && it.beat == StageCinema.Beat.Outro && it.endMs - it.startMs >= 6000L
            }?.startMs
            return StageDirection(peak, outro, reading)
        }
    }

    fun reserved(from: Long, to: Long): Boolean =
        reading.any { it.first < to + 350L && it.last >= from - 350L } ||
            (peak != null && from < peak + 2400L && to > peak - 1800L)

    private fun ease(x: Float): Float = x.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    // Fade decorative layers out before a fact arrives. Lyrics always keep their clock.
    fun decor(now: Long): Float {
        var gain = 1f
        for (slot in reading) {
            if (now < slot.first - 350L || now > slot.last + 350L) continue
            gain = minOf(gain, ease(maxOf(slot.first - now, now - slot.last) / 350f))
        }
        if (peak != null) gain = minOf(gain, ease(maxOf(peak - 1350L - now, now - peak - 1900L) / 450f))
        if (outro != null) gain *= 1f - ease((now - outro) / 1800f)
        return gain
    }

    // Return the camera smoothly to neutral and hold for the last 320 ms before impact.
    fun travel(now: Long): Float {
        val settle = if (outro != null) 1f - ease((now - outro) / 3000f) else 1f
        if (peak == null) return settle
        return settle * ease(maxOf(peak - 320L - now, now - peak - 850L) / 1100f)
    }

    /** The two halves meet, hold briefly, then open from the centre on the downbeat.
     * Null means ordinary direction. Zero leaves the full photograph on screen. */
    fun curtain(now: Long): Float? {
        val t = now - (peak ?: return null)
        if (t < -840L) return null
        return if (t < 0L) ease((t + 840L) / 520f) else 1f - ease(t / 1150f)
    }
}
