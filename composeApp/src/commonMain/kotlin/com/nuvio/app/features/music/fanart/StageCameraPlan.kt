package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.StageCinema.Beat
import com.nuvio.app.features.music.fanart.StageCinema.Lens
import kotlin.math.abs

/** Editorial decisions use the existing local image analysis. No extra downloads or inference. */
internal object StageCameraPlan {
    enum class Scale { Extreme, Close, Medium, Wide, Group, Environment, Performance, Detail, Unknown }
    data class Source(val type: String, val date: String?, val subject: String?)
    private val words = Regex("[^a-z0-9]+")
    private val dateTag = Regex("""(?:^|[-_])(?:taken|shot)[-_]((?:19|20)[0-9]{2})(?:[-_.]|$)""")

    // Only explicit filename hints count. Never turn an upload timestamp or a CDN id into a photo date.
    fun source(url: String): Source {
        val name = url.substringBefore('?').substringBefore('#').substringAfterLast('/').lowercase()
        val tags = name.split(words)
        val type = when {
            "concert" in tags || "gig" in tags -> "concert"
            "promo" in tags || "promotional" in tags -> "promo"
            "studio" in tags -> "studio"
            "candid" in tags -> "candid"
            else -> "unknown"
        }
        return Source(type, dateTag.find(name)?.groupValues?.get(1),
            tags.firstOrNull { it == "guitar" || it == "microphone" || it == "silhouette" })
    }

    fun scale(f: PictureFacts?, src: Source): Scale {
        if (f == null) return Scale.Unknown
        if (f.faces.size > 1) return Scale.Group
        val h = f.face?.let { (it.bottom - it.top) / 1080f } ?: 0f
        return when {
            h >= .56f -> Scale.Extreme
            h >= .32f -> Scale.Close
            src.type == "concert" -> Scale.Performance
            h >= .16f -> Scale.Medium
            h > 0f -> Scale.Wide
            f.cover > .55f || src.subject != null -> Scale.Detail
            f.person -> Scale.Unknown
            else -> Scale.Environment
        }
    }

    fun caption(url: String?, facts: PictureFacts?, sustained: Boolean): String {
        val src = source(url.orEmpty())
        val origin = if (src.type == "unknown") "" else " · " + src.type
        return "\nShot · " + scale(facts, src).name + origin + (src.date?.let { " · $it" } ?: "") +
            (if (sustained) " · long take" else "") + (if (facts?.eyes != null) " · eyes" else "")
    }

    fun opening(arts: List<String>, facts: Map<String, PictureFacts>, song: String?): String? {
        val establishing = arts.filter { url ->
            val f = facts[url] ?: return@filter false
            when (scale(f, source(url))) {
                Scale.Wide, Scale.Group -> StageQuality.framingGrade(f, StageQuality.frame(f)).clear
                Scale.Environment -> f.width >= 1280 && f.width > f.height
                else -> false
            }
        }
        return StageArts.first(establishing.ifEmpty { arts }, song)
    }

    // One sustained verse, with a small allowance for the incoming and outgoing dissolves.
    fun take(story: StageCinema.Plan): LongRange? = story.cues.firstOrNull { cue ->
        cue.beat == Beat.Verse && cue.endMs - cue.startMs in 16000L..54000L &&
            story.impacts.none { it in cue.startMs until cue.endMs }
    }?.let { (it.startMs + 1400L) until (it.endMs - 1400L) }

    private data class ShotInfo(val scale: Scale, val source: Source, val x: Float, val eye: Float,
                                val light: Float, val cover: Float, val safe: Boolean, val marks: StageVision.Eyes?)

    private fun score(a: ShotInfo, b: ShotInfo, beat: Beat, cue: StageStory.Cue?, styleHint: StageStory.Style?): Float {
        val change = if (a.scale == b.scale) 0f else .52f
        val role = when (beat) {
            Beat.Verse -> if (b.scale == Scale.Medium || b.scale == Scale.Close) .8f else 0f
            Beat.Build -> if (b.scale == Scale.Close || b.scale == Scale.Extreme) .9f else 0f
            Beat.Break -> if (b.scale == Scale.Wide || b.scale == Scale.Group || b.scale == Scale.Performance) .7f else 0f
            else -> 0f
        }
        val subject = if (a.source.subject != null && a.source.subject == b.source.subject) .7f else 0f
        val era = if (a.source.date != null && a.source.date == b.source.date) .25f else 0f
        val style = if (a.source.type != "unknown" && a.source.type == b.source.type) .2f else 0f
        val direction = when {
            cue?.theme == StageStory.Theme.Distance && b.scale == Scale.Wide -> cue.strength * 1.35f
            cue?.mood == StageStory.Mood.Anger && b.scale == Scale.Performance -> .9f
            cue?.mood == StageStory.Mood.Desperate && b.scale == Scale.Close -> .95f
            styleHint == StageStory.Style.Soul && b.scale == Scale.Close -> .85f
            styleHint == StageStory.Style.Orchestral && b.scale == Scale.Group -> .9f
            styleHint == StageStory.Style.TripHop && b.light < .45f -> .62f
            styleHint == StageStory.Style.Rock && b.scale == Scale.Performance -> .75f
            else -> 0f
        }
        val pose = if (a.marks != null && b.marks != null)
            abs(a.marks.tilt - b.marks.tilt) * 1.3f + abs(a.marks.turn - b.marks.turn) * .56f else 0f
        return direction - pose + role + change + subject + era + style - abs(a.x - b.x) * 2f -
            abs(a.eye - b.eye) * 3f - abs(a.light - b.light) - abs(a.cover - b.cover) * .4f
    }

    fun edit(plan: ShotList?, arts: List<String>, facts: Map<String, PictureFacts>, frames: Map<String, PictureFrame>,
             tall: Float, story: StageCinema.Plan, narrative: StageStory.Plan? = null,
             scenes: List<FanartShowRules.Scene> = emptyList()): ShotList? {
        if (plan == null || plan.shots.isEmpty()) return plan
        val take = take(story)
        val info = arts.mapNotNull { url ->
            val f = facts[url] ?: return@mapNotNull null
            val frame = frames[url] ?: PictureFrame.NONE
            val head = StageQuality.faces(f, frame, tall).firstOrNull() ?: return@mapNotNull null
            val src = source(url)
            val marks = StageVision.Projection(f, frame, tall).eyes
            url to ShotInfo(scale(f, src), src, (marks?.x ?: ((head.left + head.right) * .5f)) / 1920f,
                (marks?.y ?: (head.top * .6f + head.bottom * .4f)) / tall, f.light, f.cover,
                StageQuality.framingGrade(f, frame, tall).clear, marks)
        }.toMap()
        val result = mutableListOf(plan.shots.first())
        val motifs = plan.shots.filter { "chorus" in it.why || "opening" in it.why }.map { it.url }.toSet()
        for (i in 1..plan.shots.lastIndex) {
            val shot = plan.shots[i]
            val hero = "chorus" in shot.why || "opening" in shot.why || shot.why == "drop"
            if (!hero && take != null && shot.fromMs in take) continue
            val prior = info[result.last().url]
            val chosen = info[shot.url]
            var use = shot
            if (!hero && prior != null && prior.safe && chosen != null && chosen.safe) {
                val beat = story.beat(shot.fromMs + 1200L)
                val cue = narrative?.cues?.getOrNull(FanartShowRules.sceneAt(scenes, shot.fromMs + 1200L))
                fun rank(f: ShotInfo) = score(prior, f, beat, cue, narrative?.style)
                val avoid = result.takeLast(3).map { it.url } + listOfNotNull(plan.shots.getOrNull(i + 1)?.url)
                val best = info.entries.filter { (url, f) ->
                    f.safe && url !in avoid && url !in motifs && abs(f.light - chosen.light) < .22f &&
                        abs(f.eye - prior.eye) < .12f && abs(f.x - prior.x) < .18f
                }.maxByOrNull { rank(it.value) }
                if (best != null && rank(best.value) > rank(chosen) + .32f)
                    use = shot.copy(url = best.key, why = shot.why + " · match cut")
            }
            if (use.url != result.last().url) result += use
        }
        return ShotList(result)
    }

    // Playback time is the only clock. Carry a single horizontal move across the dissolve,
    // and draw in before the entrance, releasing over the following beat.
    fun lens(base: Lens, story: StageCinema.Plan, shots: ShotList?, ms: Long): Lens {
        var push = base.push
        var x = base.x
        // Keep a long verse alive even once the normal 18-second move settles.
        val verse = story.cue(ms)
        if (verse != null && verse.beat == Beat.Verse && verse.endMs - verse.startMs >= 16000L) {
            val u = ((ms - verse.startMs).toFloat() / (verse.endMs - verse.startMs)).coerceIn(0f, 1f)
            push += StageChoreography.smooth(1f - abs(2f * u - 1f)) * (if (story.still) .01f else .026f)
        }
        val entry = story.cues.firstOrNull { it.startMs > 0L && ms in (it.startMs - 1250L)..(it.startMs + 650L) &&
            (it.beat == Beat.Verse || it.beat == Beat.Chorus || it.beat == Beat.Finale) }
        if (entry != null) {
            val t = ms - entry.startMs
            val weight = StageChoreography.smooth(if (t <= 0) 1f + t / 1250f else 1f - t / 650f)
            push += weight * (if (story.still) .009f else .022f)
        }
        val cut = shots?.shots?.firstOrNull { it.fromMs > 0 && abs(ms - it.fromMs - 350L) < 2200L }
        if (cut != null) {
            val center = cut.fromMs + 350L
            val t = (ms - center) / 2200f
            val before = story.cue(center - 2200L)?.lens(center - 2200L)?.x ?: base.x
            val after = story.cue(center + 2200L)?.lens(center + 2200L)?.x ?: base.x
            val sign = if (after < before) -1f else 1f
            val line = (before + after) * .5f + t * sign * (if (story.still) 4f else 10f)
            x += (line - x) * StageChoreography.smooth((1f - abs(t)) * 1.8f)
        }
        return base.copy(push = push.coerceIn(0f, .20f), x = x.coerceIn(-50f, 50f))
    }
}
