package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartDirector.Show
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.StageCinema.Beat
import kotlin.math.abs

/** Rehearse optional directions in song time. Never move words or drop cues. */
internal object StageReview {
    private val busy = setOf(Act.Shake, Act.Spiral, Act.Blow, Act.Break, Act.Swing, Act.Jump, Act.Blink, Act.Run, Act.Turn)
    private val portrait = setOf(Act.Mouth, Act.Inside, Act.Monument) + StageWorlds.acts
    private val retired = setOf(Act.Fly, Act.Night, Act.Orbit)
    private val backups = setOf(Act.Weight, Act.Force, Act.Grow, Act.Echo, Act.Wave)
    private val protectedActs = setOf(Act.Count, Act.Fill, Act.Duel, Act.Rhyme, Act.Window,
        Act.Loved, Act.Stop, Act.Rapid, Act.Whisper) + StageWorlds.acts
    data class Decision(val proposed: Act, val act: Act, val confidence: String, val reason: String)
    data class Report(val show: Show, val decisions: List<Decision>) {
        val changes = decisions.count { it.proposed != it.act }
    }

    fun fast(s: Scene): Boolean {
        if (s.words.size < 3) return false
        val ms = (s.outMs - s.inMs).coerceAtLeast(1L)
        return s.words.size * 1000L > 4 * ms || s.words.sumOf { it.text.length } * 1000L > 19 * ms
    }

    fun ceiling(light: Float?) = .32f - .09f * (((light ?: .6f) - .5f) * 2f).coerceIn(0f, 1f)

    fun rehearse(scenes: List<Scene>, proposed: Show, beats: List<Long>, reduced: Boolean,
                 shots: ShotList?, art: String?, looks: Map<String, PictureFacts>,
                 frames: Map<String, PictureFrame>, tall: Float, previous: Report?, from: Int,
                 cinema: StageCinema.Plan? = null, taste: StageTaste = StageTaste(), alternates: () -> List<Show> = { emptyList() }): Report {
        val joined = previous?.let { PlanRules.join(it.show, proposed, scenes, from) } ?: proposed
        var lastMotion = -10000L
        val kept = mutableListOf<Decision>()
        val candidates by lazy { alternates().filter { it.acts.size == scenes.size }.take(2) }
        val choices = scenes.mapIndexed { i, s ->
            val a = joined.acts[i]
            val old = previous?.decisions?.getOrNull(i)
            val url = shots?.at(s.inMs)?.url ?: art
            val facts = looks[url]
            val visual = a in portrait
            // A live depth map and cutout can be ready before the gallery index. InsideRules validates both at draw time.
            val liveDepth = a in setOf(Act.Inside, Act.Monument) && url != null && facts == null
            val clear = !visual || liveDepth || (facts != null && facts.allows(a) &&
                StageQuality.framingGrade(facts, frames[url] ?: PictureFrame.NONE, tall).clear)
            val onset = s.words.firstOrNull()?.fromMs ?: s.inMs
            val k = beats.binarySearch(onset).let { if (it < 0) -it - 1 else it }
            val timed = beats.size >= 4 && (k - 1..k).any { n ->
                beats.getOrNull(n)?.let { abs(it - onset) <= 240L } == true
            }
            val dense = fast(s)
            val confidence = when {
                a in retired || !clear || (!timed && (dense || a in busy)) -> "low"
                timed && !dense -> "high"
                else -> "medium"
            }
            val reject = when {
                a == Act.Orbit -> "retired neck-ring"
                a in retired -> "retired effect"
                a == Act.Monument && MonumentRules.keyword(s) == null -> "no room for a monument"
                a in StageWorlds.acts && !StageWorlds.eligible(a,s) -> "no room for this camera act"
                reduced && a != Act.Poster -> "reduced motion"
                !clear -> if (facts == null) "portrait unverified" else "unsafe portrait"
                a !in busy -> null
                s.outMs - s.inMs < 750L -> "too short to finish"
                dense -> "fast vocal"
                s.inMs - lastMotion < 1400L -> "let movement settle"
                !timed && s.outMs - s.inMs < 1600L -> "no nearby beat"
                else -> null
            }
            val why = when {
                reduced -> "reduced motion"
                reject != null -> "Skipped $a · $reject"
                liveDepth -> "check depth at playback"
                visual -> "verified portrait"
                dense && a == Act.Poster -> "room for fast vocals"
                a in busy && timed -> "motion near a beat"
                a == Act.Poster -> "clear reading space"
                else -> "song direction"
            }
            val choice = if (old != null && a !in retired && old.act !in retired && (i < from || a != proposed.acts[i])) old
                else {
                    val take = if (reject == null || reduced || i < from || a in retired || a in protectedActs ||
                        s.kind != FanartShowRules.Kind.Line || s.words.size !in 2..8 || dense || !timed || cinema == null ||
                        s.words.last().toMs - onset < 1000L || !cinema.allowsAccent(onset, s.words.last().toMs, null) ||
                        joined.cuts.any { it.atMs < s.outMs + 950L && it.endMs > s.inMs - 950L } ||
                        scenes.indices.any { j ->
                            val other = if (j < i) kept[j].act else joined.acts[j]
                            val start = scenes[j].words.firstOrNull()?.fromMs ?: scenes[j].inMs
                            j != i && other != Act.Poster && (abs(start - onset) < 5000L ||
                                (scenes[j].inMs < s.outMs + FanartShowRules.GO_MS && scenes[j].outMs + FanartShowRules.GO_MS > s.inMs))
                        }) null else candidates.map { it.acts[i] }.distinct().filter { alt ->
                            alt != a && alt in backups && taste.takes(alt, i) && scenes.indices.none { j ->
                                j != i && abs(j - i) < 9 && (if (j < i) kept[j].act else joined.acts[j]) == alt
                            }
                        }.maxByOrNull { alt ->
                            val fit = when (cinema.beat(onset)) {
                                Beat.Build -> if (alt == Act.Weight) 2 else 0
                                Beat.Verse -> if (alt == Act.Force || alt == Act.Weight) 2 else 0
                                Beat.Chorus, Beat.Finale -> if (alt in setOf(Act.Grow, Act.Echo, Act.Wave)) 2 else 0
                                else -> 0
                            }
                            taste.score(alt) * 3 + fit
                        }
                    if (take != null) Decision(a, take, "high", "Skipped $a · $reject; alternate $take · clear timed take")
                    else Decision(a, if (reject == null) a else Act.Poster, confidence, why)
                }
            if (choice.act in busy) lastMotion = s.outMs
            kept += choice
            choice
        }
        val acts = choices.map { it.act }
        val locks = StageChoreography.phrases(scenes, acts)
        val cuts = buildList<FanartDirector.Cut> {
            for (cut in joined.cuts) {
                if (cut.scene < from && previous != null) add(cut)
                else if (!reduced && cut.endMs > cut.atMs && cut.scene in scenes.indices &&
                    (lastOrNull()?.endMs ?: Long.MIN_VALUE) <= cut.atMs &&
                    locks.none { it.crosses(cut.atMs, cut.endMs) }) add(cut)
            }
        }
        return Report(Show(acts, cuts, joined.portrait), choices)
    }

    fun photos(plan: ShotList?, arts: List<String>, looks: Map<String, PictureFacts>,
               frames: Map<String, PictureFrame>, tall: Float): ShotList? {
        if (plan == null || looks.isEmpty()) return plan
        val grade = arts.associateWith { StageQuality.framingGrade(looks[it], frames[it] ?: PictureFrame.NONE, tall) }
        val shots = plan.shots.toMutableList()
        for (i in 1..shots.lastIndex) {
            val shot = shots[i]
            if ("chorus" in shot.why || shot.why == "opening reprise") continue
            val bad = looks[shot.url]?.faces?.isNotEmpty() == true && grade[shot.url]?.clear != true
            val repeat = i >= 3 && shot.url == shots[i - 2].url && shots[i - 1].url == shots[i - 3].url
            if (!bad && !repeat) continue
            val avoid = shots.subList(maxOf(0, i - 3), minOf(i + 2, shots.size)).map { it.url }
            val light = looks[shot.url]?.light ?: .5f
            val better = arts.filter { it !in avoid && grade[it]?.clear == true }
                .minByOrNull { abs(looks.getValue(it).light - light) } ?: continue
            shots[i] = shot.copy(url = better, why = shot.why + if (bad) " · safer crop" else " · varied shot")
        }
        return ShotList(shots)
    }

    fun describe(report: Report, i: Int, active: String, beat: Beat, now: Long, plan: StageChoreography.Plan,
                 shots: ShotList?, facts: PictureFacts?, frame: PictureFrame, tall: Float, motion: Float): String {
        val d = report.decisions.getOrNull(i)
        val lock = plan.at(now)
        val mood = when (beat) {
            Beat.Intro -> "anticipation"
            Beat.Verse -> "intimacy"
            Beat.Build -> "tension"
            Beat.Chorus -> "release"
            Beat.Break -> "breathing room"
            Beat.Finale -> "climax"
            Beat.Outro -> "resolution"
        }
        fun eta(ms: Long) = ((ms - now).coerceAtLeast(0L) / 100L).let { "${it / 10}.${it % 10}s" }
        val shot = shots?.after(now)
        val next = plan.spans.filter { it.start > now }.minByOrNull { it.start }
        val upcoming = when {
            lock != null && lock.hit > now -> "${lock.lead} impact in ${eta(lock.hit)}"
            lock != null -> "${lock.lead} releases in ${eta(lock.end)}"
            next != null && (shot == null || next.start <= shot.fromMs) -> "${next.lead} in ${eta(next.start)}"
            shot != null -> "${shot.why} in ${eta(shot.fromMs)}"
            else -> "hold"
        }
        val crop = if (facts == null || facts.faces.isEmpty()) "unknown" else "${StageQuality.framingGrade(facts, frame, tall).score.toInt()}/100"
        val reason = when {
            active == "Word pile" -> "Hold through the burst"
            lock != null && lock.lead != StageChoreography.Lead.Phrase -> "Protected ${lock.lead}"
            d == null -> "between lines"
            active == "Poster" && d.act != Act.Poster -> "Skipped ${d.act} · live layout check"
            else -> d.reason
        }
        return "$beat · $mood    /    $active\n$reason\nNext · $upcoming\n" +
            "Lock · ${lock?.lead ?: "none"}    Motion · ${(motion.coerceIn(0f, 1f) * 100).toInt()}%\n" +
            "Confidence · ${d?.confidence ?: "pending"}    Crop · $crop\nRevised lines · ${report.changes}"
    }
}
