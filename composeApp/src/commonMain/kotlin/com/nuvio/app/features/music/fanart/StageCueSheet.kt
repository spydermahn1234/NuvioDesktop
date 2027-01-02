package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.tonight.StudioCue
import kotlin.math.abs

/** Absolute playback times. No fired flags to reset on a seek or replay. */
internal data class StageCueSheet(
    val styles: Map<Int, String> = emptyMap(), // scene index, including title and rests
    val acts: Map<Int, FanartDirector.Act> = emptyMap(), // sung line ordinal
    val photos: List<Long> = emptyList(),
    val reveal: Long? = null,
) {
    companion object {
        fun local(story: StageCinema.Plan) = story.cues.mapNotNull { section ->
            val action = when (section.beat) {
                StageCinema.Beat.Verse, StageCinema.Beat.Outro -> "Hush"
                StageCinema.Beat.Chorus -> "Lift"
                StageCinema.Beat.Break -> "Photo"
                StageCinema.Beat.Finale -> "Reveal"
                else -> return@mapNotNull null
            }
            StudioCue(section.startMs, action)
        }.take(24)

        fun plan(cues: List<StudioCue>, scenes: List<FanartShowRules.Scene>, duration: Long,
                 blocked: List<LongRange>): StageCueSheet {
            val lines = scenes.indices.filter { scenes[it].kind == FanartShowRules.Kind.Line && scenes[it].words.isNotEmpty() }
            val styles = mutableMapOf<Int, String>()
            val acts = mutableMapOf<Int, FanartDirector.Act>()
            val photos = mutableListOf<Long>()
            fun clear(a: Long, b: Long) = blocked.none { it.first < b && it.last >= a }
            val reveal = cues.firstOrNull { it.action == "Reveal" && it.atMs >= 12000L &&
                it.atMs + 2400L <= duration && clear(it.atMs - 1800L, it.atMs + 2400L) }?.atMs
            for ((at, action) in cues) {
                if (at !in 0L until duration || action == "Reveal" || !clear(at - 350L, at + 350L)) continue
                if (action == "Photo") {
                    if (at >= ShotRules.APART_MS && duration - at >= 3000L &&
                        at - (photos.lastOrNull() ?: 0L) >= ShotRules.APART_MS &&
                        (reveal == null || abs(at - reveal) >= 3000L)) photos.add(at)
                    continue
                }
                // A section marker may lead the first vocal, but cannot spill across a long instrumental.
                val n = lines.indexOfFirst { i -> scenes[i].words.last().toMs > at }
                if (n < 0) continue
                val i = lines[n]
                val scene = scenes[i]
                if (scene.words.first().fromMs > at + 1800L || !clear(scene.inMs, scene.outMs)) continue
                if (action == "Hush" || action == "Lift") styles[i] = action
                else if (reveal == null || scene.outMs <= reveal - 1800L || scene.inMs >= reveal + 2400L) {
                    if (action in setOf("Rise", "Fall", "Echo", "Freeze")) acts[n] = FanartDirector.Act.valueOf(action)
                }
            }
            return StageCueSheet(styles, acts, photos, reveal)
        }
    }

    fun direct(base: StageStory.Plan): StageStory.Plan = base.copy(peak = reveal ?: base.peak,
        cues = base.cues.mapIndexed { i, c ->
            when (styles[i]) {
                "Hush" -> c.copy(mark = StageStory.Mark.Quiet, weight = 500, size = minOf(c.size, .88f),
                    motion = minOf(c.motion, .45f), decor = minOf(c.decor, .35f), pulse = minOf(c.pulse, .5f))
                "Lift" -> c.copy(mark = StageStory.Mark.Strong, weight = 900, size = 1f)
                else -> c
            }
        })

    /** Retain the reviewed photo order. Insert a gallery alternative only where there is room. */
    fun edit(base: ShotList, gallery: List<String>, peak: Long?): ShotList {
        if (photos.isEmpty() || gallery.size < 2) return base
        val shots = base.shots.toMutableList()
        for (at in photos) {
            if (peak != null && abs(peak - at) < 3000L) continue
            val near = shots.indices.filter { abs(shots[it].fromMs - at) < ShotRules.APART_MS }
            if (near.size == 1 && near.first() > 0) {
                val i = near.first()
                shots[i] = shots[i].copy(fromMs = at, why = "cue")
            } else if (near.isEmpty()) {
                val i = shots.indexOfFirst { it.fromMs > at }.let { if (it < 0) shots.size else it }
                val next = gallery.firstOrNull { it != shots.getOrNull(i - 1)?.url && it != shots.getOrNull(i)?.url }
                if (next != null) shots.add(i, Shot(at, next, "cue"))
            }
        }
        return ShotList(shots)
    }
}
