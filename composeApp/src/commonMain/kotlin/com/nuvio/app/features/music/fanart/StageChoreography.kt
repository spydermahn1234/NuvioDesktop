package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.StageCinema.Beat

/** A score in playback time. Seeking and pausing never require restarting a timer. */
internal object StageChoreography {
    enum class Lead { Pile, Phrase, Montage, Treatment, Finale }
    data class Span(val lead: Lead, val start: Long, val end: Long, val hit: Long = start, val allowsPops: Boolean = false, val world: Boolean = false) {
        fun owns(ms: Long) = ms >= start && ms < end
        fun crosses(a: Long, b: Long) = a < end && b > start
    }

    private val lockedActs = setOf(Act.Count, Act.Fill, Act.Duel, Act.Rhyme, Act.Window,
        Act.Loved, Act.Stop, Act.Inside, Act.Mouth, Act.Monument, Act.Rapid) + StageWorlds.acts

    fun phrases(scenes: List<Scene>, acts: List<Act>): List<Span> = buildList {
        var i = 0
        while (i < scenes.size) {
            val act = acts.getOrNull(i)
            val first = i++
            if (act == null || act !in lockedActs) continue
            while (i < scenes.size && acts.getOrNull(i) == act) i++
            val tail = if (act == Act.Duel) 450L else FanartShowRules.GO_MS
            add(Span(Lead.Phrase, scenes[first].inMs, scenes[i - 1].outMs + tail, allowsPops = act == Act.Monument || act in StageWorlds.acts, world = act in StageWorlds.acts))
        }
    }

    // Use an even beat count within the available gap. Never retime a sung syllable.
    fun align(cue: StageTreatments.Cue, beats: List<Long>): StageTreatments.Cue {
        if (cue.kind == StageTreatments.KindOf.Letters || beats.isEmpty()) return cue
        val first = beats.binarySearch(cue.fromMs).let { if (it < 0) -it - 1 else it }
        val start = beats.getOrNull(first) ?: return cue
        val minimum = if (cue.kind == StageTreatments.KindOf.ContactSheet) 2400L else 2000L
        for (count in listOf(16, 12, 8, 6, 4, 2)) {
            val end = beats.getOrNull(first + count) ?: continue
            if (end > cue.toMs || end - start < minimum) continue
            if ((first until first + count).any { beats[it + 1] - beats[it] !in 180L..1200L }) continue
            return cue.copy(fromMs = start, toMs = end, cutMs = beats[first + count / 2])
        }
        return cue
    }

    fun pile(p: PileRules.Pile, beats: List<Long>): Span {
        // Leave the whole explosion intact, then admit the queued shot on the next nearby beat.
        val release = beats.firstOrNull { it >= p.endMs && it - p.endMs <= 450L } ?: p.endMs
        return Span(Lead.Pile, p.startMs, release, p.burstMs)
    }

    data class Plan(val spans: List<Span> = emptyList()) {
        fun at(ms: Long) = spans.firstOrNull { it.owns(ms) }
        // Monument reserves the camera, not the trivia: its measured foreground is available to the popup director.
        fun busy(a: Long, b: Long) = spans.any { !it.allowsPops && it.crosses(a, b) }
        fun holds(ms: Long) = spans.any { it.owns(ms) }
        fun travel(ms: Long): Float {
            val cue = at(ms) ?: return 1f
            if (cue.lead != Lead.Pile) {
                val distance = minOf(ms - cue.start, cue.end - ms)
                val reduction = when (cue.lead) {
                    Lead.Montage, Lead.Treatment -> .75f
                    Lead.Phrase -> .45f
                    else -> 0f
                }
                return 1f - reduction * smooth(distance / 400f)
            }
            // Ease to rest, hold the last fraction of the build, then move with the burst.
            val dt = ms - cue.hit
            return smooth(maxOf(-260L - dt, dt - 120L) / 950f)
        }
        fun reveal(ms: Long): Float {
            val cue = at(ms) ?: return 0f
            if (cue.lead != Lead.Pile) return 0f
            val dt = ms - cue.hit
            return smooth(dt / 360f) * (1f - smooth((dt - 480L) / 1020f))
        }
        // A chorus wipe hidden by a protected sequence must not appear halfway across the page.
        fun pageTime(ms: Long, choruses: List<LongRange>): Long? {
            val chorus = choruses.lastOrNull { ms >= it.first } ?: return ms
            val source = spans.firstOrNull { it.owns(chorus.first) } ?: return ms
            // Give the deferred photograph its dissolve before the colour wipe.
            val release = source.end + 700L
            if (ms < release || chorus.last - release < 2 * FanartShowRules.TURN_MS) return null
            return if (ms - release < FanartShowRules.TURN_MS) chorus.first + (ms - release) else ms
        }
    }

    // Snap the middle of the 700 ms photo dissolve to a nearby beat, without
    // crossing either neighbour or delaying a vocal entrance.
    fun photos(list: ShotList?, beats: List<Long>): ShotList? {
        if (list == null || beats.isEmpty()) return list
        val out = mutableListOf<Shot>()
        for ((index, shot) in list.shots.withIndex()) {
            val middle = shot.fromMs + 350L
            val i = beats.binarySearch(middle).let { if (it < 0) -it - 1 else it }
            val target = listOfNotNull(beats.getOrNull(i - 1), beats.getOrNull(i))
                .minByOrNull { kotlin.math.abs(it - middle) }
            val start = (target ?: middle) - 350L
            val next = list.shots.getOrNull(index + 1)
            val safe = index > 0 && kotlin.math.abs(start - shot.fromMs) <= 180L &&
                start - out.last().fromMs >= ShotRules.APART_MS &&
                (next == null || next.fromMs - start >= ShotRules.APART_MS)
            out += if (safe) shot.copy(fromMs = start) else shot
        }
        return ShotList(out)
    }

    // Respect the impact itself. Let motion fall away beforehand and recover on the hit.
    fun rest(impacts: List<Long>, now: Long): Float {
        val hit = impacts.firstOrNull { it > now } ?: return 0f
        return smooth((now - hit + 1250L) / 950f)
    }

    fun smooth(x: Float): Float = x.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    /** A phrase has one primary action. Spend only the remaining motion on secondary layers. */
    data class Mix(val camera: Float, val accents: Float, val pulse: Float)
    fun mix(beat: Beat, lead: Lead?, special: Boolean, still: Boolean, quiet: Float): Mix {
        val energy = when (beat) {
            Beat.Intro -> 25
            Beat.Break -> 40
            Beat.Outro -> 15
            Beat.Verse -> 55
            Beat.Build -> 70
            Beat.Chorus -> 85
            Beat.Finale -> 100
        }
        val budget = if (still) minOf(energy, 35) else energy
        val primary = when (lead) {
            Lead.Montage, Lead.Pile, Lead.Treatment, Lead.Finale, Lead.Phrase -> 100
            null -> if (special) 50 else 15
        }
        val room = ((budget - primary) / 50f).coerceIn(0f, 1f)
        val breathe = 1f - quiet.coerceIn(0f, 1f)
        return Mix(breathe, room * breathe, (budget / 100f) * breathe)
    }
}
