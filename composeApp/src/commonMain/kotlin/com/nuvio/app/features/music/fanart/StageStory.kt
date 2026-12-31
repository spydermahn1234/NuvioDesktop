package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.StageCinema.Beat
import com.nuvio.app.features.music.parts.Part
import com.nuvio.app.features.music.parts.SongParts
import com.nuvio.app.features.music.visualiser.Onset
import com.nuvio.app.features.music.visualiser.TrackMap

/** A playback-time score. No lyrics, genre guesses or inferred moods leave the player. */
internal object StageStory {
    enum class Mood { Intimate, Tension, Anger, Release, Desperate, Resolve }
    enum class Driver { Voice, Rhythm, Bass, Melody, Atmosphere, Narrative }
    enum class Style { Rock, TripHop, HipHop, Soul, Electronic, Acoustic, Punk, Orchestral, Neutral }
    enum class Mark { Plain, Breath, Repeat, Quiet, Strong, Sustain }
    enum class Theme { Water, Fire, Distance, Light }
    data class Cue(val mood: Mood, val mark: Mark, val weight: Int, val size: Float,
                   val motif: Int, val total: Int, val echo: Pair<Int, Int>?, val theme: Theme?,
                   val strength: Float, val motion: Float, val decor: Float, val pulse: Float,
                   val production: StagePersonality.Production? = null)
    data class Plan(val driver: Driver, val style: Style, val peak: Long?, val cues: List<Cue>) {
        fun caption(i: Int): String {
            val c = cues.getOrNull(i) ?: return ""
            val motif = if (c.total > 1) " · hook " + c.motif + "/" + c.total else ""
            return "\n$driver · $style · " + c.mood + "\n" + c.mark + motif +
                (c.theme?.let { " · $it" } ?: "") + (peak?.let { " · peak " + it / 1000 + "s" } ?: "")
        }
    }

    private val themes = mapOf(
        Theme.Water to setOf("water","rain","rains","raining","ocean","sea","waves","drown","drowning","river","flood","tears"),
        Theme.Fire to setOf("fire","flame","flames","burn","burning","ashes","smoke","spark"),
        Theme.Distance to setOf("alone","lonely","apart","leaving","goodbye","distance","gone","separate","lost","away"),
        Theme.Light to setOf("light","lights","sunrise","dawn","shine","shining","bright","sun","stars")
    )
    private val anger = setOf("hate","rage","scream","screaming","fight","furious","angry")
    private val plea = setOf("please","beg","begging","help","desperate","save")
    private val calm = setOf("peace","home","forgive","free","finally","safe")
    private val common = setOf("that","this","there","what","with","your","have","just","from","they","when","will")

    private fun mean(map: TrackMap?, start: Long, end: Long): Float {
        if (map == null) return 0f
        var sum = 0f
        var n = 0
        for (ms in start.coerceAtLeast(0L) until minOf(end, map.analysedMs) step 100L) {
            sum += map.level(map.frameAt(ms))
            n++
        }
        return sum / n.coerceAtLeast(1)
    }

    private fun peak(story: StageCinema.Plan, map: TrackMap?, blocked: List<LongRange>): Long? {
        if (story.still) return null
        val options = story.cues.filter { it.beat in listOf(Beat.Chorus, Beat.Finale) && it.endMs-it.startMs >= 4000L }
        val candidates = (options.map { it.startMs } + story.impacts).distinct().filter { t ->
            t >= 12000 && t + 3000 < story.durationMs && blocked.none { it.first < t+2400 && it.last >= t-1800 }
        }
        return candidates.maxByOrNull { t ->
            val lift = mean(map, t, t+1800) - mean(map, t-1800, t)
            lift + (if (story.beat(t) == Beat.Finale) .32f else 0f) +
                (if (t in story.impacts) .1f else 0f) + .12f * t / story.durationMs
        }
    }

    /** Styles describe a treatment. The library supplies no genre field for a track. */
    private fun profile(story: StageCinema.Plan, scenes: List<Scene>, map: TrackMap?, parts: SongParts?): Pair<Driver, Style> {
        val lines = scenes.filter { it.kind == Kind.Line }
        val fast = lines.count { StageReview.fast(it) } / lines.size.coerceAtLeast(1).toFloat()
        val held = lines.count { line -> line.words.any { it.held } } / lines.size.coerceAtLeast(1).toFloat()
        val end = minOf(story.durationMs, map?.analysedMs ?: story.durationMs, 900000L)
        val seconds = end.coerceAtLeast(1000L) / 1000f
        val kicks = (map?.count(Onset.KICK, 0L, end) ?: 0) / seconds
        val snares = (map?.count(Onset.SNARE, 0L, end) ?: 0) / seconds
        val melody = (map?.count(Onset.MELODY, 0L, end) ?: 0) / seconds
        fun activity(part: Part): Float {
            if (parts == null) return 0f
            var total = 0f
            var count = 0
            for (t in 0L until end step 500L) if (parts.has(t)) { total += parts.level(part, t); count++ }
            return total / count.coerceAtLeast(1)
        }
        val voice = activity(Part.Voice)
        val bass = activity(Part.Bass)
        val drums = activity(Part.Drums)
        return when {
            fast > .44f && lines.size >= 4 -> Driver.Narrative to Style.HipHop
            story.still && held > .22f -> Driver.Voice to Style.Acoustic
            story.still -> Driver.Atmosphere to Style.Acoustic
            map == null && parts == null -> Driver.Narrative to Style.Neutral
            kicks + snares > 4f && snares > 1.2f -> Driver.Rhythm to Style.Punk
            bass > maxOf(voice, drums) + .06f && kicks < 1.6f -> Driver.Bass to Style.TripHop
            kicks >= 1.6f && (bass > voice || story.impacts.size >= 2) -> Driver.Bass to Style.Electronic
            voice > maxOf(bass, drums) || held > .32f -> Driver.Voice to Style.Soul
            kicks + snares > 1.65f || drums > .42f -> Driver.Rhythm to Style.Rock
            melody > .55f && kicks < .9f -> Driver.Melody to Style.Orchestral
            bass > .3f -> Driver.Bass to Style.TripHop
            else -> Driver.Atmosphere to Style.Acoustic
        }
    }

    fun plan(scenes: List<Scene>, story: StageCinema.Plan, map: TrackMap?, parts: SongParts?,
             blocked: List<LongRange> = emptyList(), old: Plan? = null, from: Int = 0, now: Long = 0L,
             production: StagePersonality.Production? = null): Plan {
        val (driver, style) = profile(story, scenes, map, parts)
        val candidate = peak(story, map, blocked)
        val peak = if (old != null && (old.peak?.let { it <= now + 3000 } == true ||
                candidate?.let { it <= now + 3000 } == true)) old.peak else candidate
        val tokens = scenes.map { s -> if (s.kind == Kind.Line) s.words.map { w ->
            w.text.lowercase().filter { it.isLetterOrDigit() }
        } else emptyList() }
        val keys = tokens.map { if (it.size >= 2 || (it.firstOrNull()?.length ?: 0) >= 5) it.joinToString(" ") else "" }
        val counts = keys.filter { it.isNotBlank() }.groupingBy { it }.eachCount()
        val seen = mutableMapOf<String, Int>()
        val hits = themes.mapValues { (_, words) -> tokens.indices.filter { i -> tokens[i].any { it in words } } }
        val themesByFrequency = hits.filterValues { it.size >= 2 }.entries.sortedByDescending { it.value.size }
        val theme = (if (production?.edition == 3 && !production.familiar)
            themesByFrequency.getOrNull(1) else null)?.key ?: themesByFrequency.firstOrNull()?.key
        val mentions = theme?.let { hits[it] }.orEmpty()
        var mentionsSoFar = 0
        var lastMention = -1
        val cues = scenes.mapIndexed { i, s ->
            val words = tokens[i]
            val key = keys[i]
            val total = counts[key] ?: 1
            val occurrence = (seen[key] ?: 0) + 1
            if (key.isNotBlank()) seen[key] = occurrence
            if (mentions.getOrNull(mentionsSoFar) == i) { mentionsSoFar++; lastMention = i }
            val active = theme?.takeIf { lastMention >= 0 && (i - lastMention <= 3 ||
                peak?.let { it in s.inMs..s.outMs } == true) }
            val strength = if (active == null) 0f else mentionsSoFar.toFloat() / mentions.size
            val start = s.words.firstOrNull()?.fromMs ?: s.inMs
            val beat = story.beat(start)
            val progress = (start.toFloat() / story.durationMs.coerceAtLeast(1)).coerceIn(0f,1f)
            val mood = when {
                beat == Beat.Outro || progress > .65f && words.any { it in calm } -> Mood.Resolve
                words.any { it in anger } -> Mood.Anger
                words.any { it in plea } || active == Theme.Distance && strength >= .65f -> Mood.Desperate
                beat == Beat.Build -> Mood.Tension
                beat == Beat.Chorus || beat == Beat.Finale -> Mood.Release
                else -> Mood.Intimate
            }
            val last = scenes.getOrNull(i-1)
            val gap = start - (last?.words?.lastOrNull()?.toMs ?: last?.outMs ?: start)
            val vocal = parts?.takeIf { it.has(start + 120L) }?.level(Part.Voice, start + 120L)
            val mark = when {
                s.kind != Kind.Line -> Mark.Plain
                s.words.any { it.held && it.toMs-it.fromMs >= 1200 } -> Mark.Sustain
                words.zipWithNext().any { (a,b) -> a.isNotEmpty() && a == b } || key.isNotBlank() && key == keys.getOrNull(i-1) -> Mark.Repeat
                vocal != null && vocal > .82f || s.words.lastOrNull()?.text?.endsWith("!") == true -> Mark.Strong
                vocal != null && vocal > .01f && vocal < .18f -> Mark.Quiet
                gap >= 750L || last?.kind == Kind.Rest -> Mark.Breath
                else -> Mark.Plain
            }
            val echo = if (last?.kind == Kind.Line && gap in -100L..500L && !StageReview.fast(s))
                words.indices.firstNotNullOfOrNull { j ->
                    val w = words[j]
                    val k = tokens[i-1].lastIndexOf(w)
                    if (w.length >= 4 && w !in common && k >= 0) k to j else null
                } else null
            val hero = peak != null && peak in s.inMs until s.outMs
            val force = mood == Mood.Anger || mood == Mood.Release || mark == Mark.Strong
            val gentle = mark == Mark.Quiet || mark == Mark.Breath || mood == Mood.Resolve
            val hard = style == Style.Rock || style == Style.Punk
            val weight = when {
                hero || force || total > 1 && occurrence == total -> 900
                gentle -> 500
                hard || progress > .65f || occurrence > 1 -> 800
                progress < .24f -> 500
                else -> 700
            }
            val size = when {
                hero || force || total > 1 && occurrence == total -> 1f
                StageReview.fast(s) -> .97f
                gentle || total > 1 && occurrence == 1 -> .86f
                style == Style.TripHop || style == Style.Acoustic -> .9f
                else -> .91f + .08f * progress
            }
            val motion = when {
                gentle || mark == Mark.Sustain -> .5f
                style == Style.Acoustic || style == Style.Soul -> .65f
                style == Style.HipHop -> .78f
                style == Style.TripHop -> .84f
                style == Style.Orchestral -> .5f + .5f * progress
                mood == Mood.Tension -> .94f
                else -> 1f
            }
            val decor = if (gentle || hero) .35f else if (driver == Driver.Voice || mood == Mood.Intimate) .66f else 1f
            val pulse = when {
                gentle || style == Style.TripHop -> .35f
                style == Style.Punk -> 1.12f
                hard || style == Style.Electronic || style == Style.HipHop || mark == Mark.Repeat -> 1f
                else -> .7f
            }
            if (i < from && old != null && i in old.cues.indices) old.cues[i]
            else {
                val variant = when {
                    hero || force || gentle || StageReview.fast(s) -> weight
                    production?.edition == 1 -> minOf(weight, 600)
                    production?.edition == 2 -> maxOf(weight, 800)
                    else -> weight
                }
                Cue(mood, mark, variant, size, occurrence, total, echo, active, strength, motion,
                    decor, pulse, production)
            }
        }
        return Plan(driver, style, peak, cues)
    }
}
