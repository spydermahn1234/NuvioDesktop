// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongSection
import com.nuvio.app.features.music.visualiser.SongShape
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * fork:shot-list - the Director knows the pictures (Nick, Dec 29 2026). What is in each picture of an artist is found out once
 * ([PictureFacts]); then every part of the song gets the picture that suits it ([ShotRules]): the picture changes between two
 * lines, where the song changes, and a line that needs a face is only given to a picture that has one. All of it is worked
 * out from the song, so a song has the same pictures each time and a seek leads to the right one. Pure.
 */

/**
 * What the Director wants to know of a picture of [width] x [height]. [person]: somebody can be cut out of it. [faces]: as shares of it, the
 * largest first. [light]: how bright it is. [cover]: how much of it the person hides. All 0..1.
 */
internal data class PictureFacts(val person: Boolean, val faces: List<Box>, val light: Float, val cover: Float, val width: Int, val height: Int,
    val eyes: StageVision.Eyes? = null, val field: StageVision.Field? = null) {
    /** The first face where it is on a page 1920 wide and 1080 high, which the picture fills. */
    val face: Box? = faces.firstOrNull()?.let { f ->
        val s = max(PAGE / width, TALL / height)
        val x = (PAGE - width * s) / 2f
        val y = (TALL - height * s) / 2f
        Box(x + f.left * width * s, y + f.top * height * s, x + f.right * width * s, y + f.bottom * height * s)
    }

    /** A face that words can go round. */
    val whole: Boolean = face != null && face.left > 120f && face.right < PAGE - 120f &&
        face.top >= 0f && face.bottom <= TALL && face.right - face.left < 900f

    /** 0 nobody's face, 1 a close-up. One that leaves the page is none. */
    val close: Float = if (!whole) 0f else ((face!!.bottom - face.top) / CLOSE_UP).coerceIn(0f, 1f)

    /** Whether a line that does [act] works on this picture. */
    fun allows(act: Act): Boolean = when (act) {
        Act.Orbit -> false // Retired; even a valid portrait cannot request it.
        Act.Monument -> person && faces.isNotEmpty() && cover in .08f.. .68f
        Act.Gallery, Act.TypeArchitecture -> faces.isNotEmpty()
        Act.DoubleExposure -> person && faces.isNotEmpty() && cover in .12f.. .82f
        Act.Fill -> person
        Act.Inside -> whole
        Act.Mouth -> whole && (face!!.bottom - face.top >= FACE_NEAR)
        else -> true
    }

    fun encode(): String = listOf(if (person) "1" else "0", (light * 1_000).roundToInt(), (cover * 1_000).roundToInt(), width, height).joinToString(";") + ";" +
        faces.joinToString("|") { f -> listOf(f.left, f.top, f.right, f.bottom).joinToString(",") { (it * 10_000).roundToInt().toString() } } +
        ";" + eyes?.encode().orEmpty() + ";" + field?.encode().orEmpty()

    companion object {
        const val FACE_NEAR = 190f
        private const val CLOSE_UP = 460f
        private const val TALL = 1080f

        fun decode(kept: String): PictureFacts? = runCatching {
            val p = kept.split(';')
            val faces = p[5].split('|').filter { it.isNotEmpty() }.map { f -> f.split(',').map { it.toInt() / 10_000f }.let { (l, t, r, b) -> Box(l, t, r, b) } }
            PictureFacts(p[0] == "1", faces, p[1].toInt() / 1_000f, p[2].toInt() / 1_000f, p[3].toInt(), p[4].toInt(),
                StageVision.decodeEyes(p.getOrNull(6)), StageVision.decodeField(p.getOrNull(7))).takeIf { it.width > 0 && it.height > 0 }
        }.getOrNull()
    }
}

/** From [fromMs] the picture at [url] is on the page. [why]: for nuvio.log. */
internal data class Shot(val fromMs: Long, val url: String, val why: String)

internal class ShotList(val shots: List<Shot>) {
    fun at(ms: Long): Shot? = shots.lastOrNull { it.fromMs <= ms } ?: shots.firstOrNull()

    /** The next other picture after [ms]. */
    fun after(ms: Long): Shot? = at(ms)?.let { now -> shots.firstOrNull { it.fromMs > ms && it.url != now.url } }

    /** For nuvio.log: [arts] gives each picture its number, as the Stage's menu does. */
    fun describe(arts: List<String>, facts: Map<String, PictureFacts>): String = shots.joinToString(", ") { s ->
        val f = facts[s.url]
        "${s.fromMs / 60_000}:${(s.fromMs / 1_000 % 60).toString().padStart(2, '0')} #${arts.indexOf(s.url) + 1} ${s.why}" +
            if (f == null) " (not looked at)" else " (${if (f.close >= 0.4f) "face" else if (f.person) "person" else "nobody"}, light ${(f.light * 100).roundToInt()})"
    }
}

internal object ShotRules {
    /** Less than this between two pictures is a flicker. */
    const val APART_MS = 7_000L
    /** A part longer than this has more than one picture, each about [EACH_MS]. */
    private const val LONG_MS = 32_000L
    private const val EACH_MS = 22_000L
    /** The picture begins to change this long before its line: then whoever was there has gone, and the line is set for the new one. */
    const val LEAD_MS = 300L
    /** A chorus turns the page only with somebody on it, so they have to be there before it. */
    const val CHORUS_LEAD_MS = 900L
    /** From here on whoever is in a new picture is there. */
    const val SETTLED_MS = 1_300L
    /** So near before the next change nothing is planned anew. */
    const val AHEAD_MS = 2_500L

    private val DARK = setOf(Act.Night, Act.Freeze, Act.Whisper, Act.Wet, Act.Old, Act.Fall)
    private val BRIGHT = setOf(Act.Burn, Act.Jump, Act.Rise, Act.Rainbow, Act.Grow, Act.Run, Act.Blink)

    private enum class Place(val label: String, val weight: Int) { Final("last chorus", 5), Chorus("chorus", 4), Drop("drop", 3), Quiet("quiet", 2), Part("part", 1), Long("long part", 0) }

    private class Slot(val ms: Long, val place: Place, val light: Float, val why: String)

    /**
     * Which picture is there when. [arts] in the gallery's order; the song begins with [first]. [says]: what the lines of the song
     * (scenes) say they do, which tells dark from bright. Null: there is nothing to choose from.
     */
    fun plan(scenes: List<Scene>, shape: SongShape, arts: List<String>, first: String, facts: Map<String, PictureFacts>, says: Map<Int, Act> = emptyMap(), cinematic: Boolean = false, production: StagePersonality.Production? = null): ShotList? {
        val lines = scenes.indices.filter { scenes[it].kind == Kind.Line }
        if (arts.size < 2 || lines.isEmpty()) return null
        val slots = slots(scenes, shape, lines, says, cinematic)
        val ranks = arts.mapNotNull { a -> facts[a]?.let { a to it.light } }.sortedBy { it.second }.let { l -> l.mapIndexed { i, (a, _) -> a to if (l.size < 2) 0.5f else i / (l.size - 1f) }.toMap() }
        // The local quality verdict is computed once per artwork, not per slot or frame.
        val penalties = arts.associateWith { StageQuality.artPenalty(facts[it]) }
        val chosen = HashMap<Slot, String>()
        val used = HashMap<String, Int>().also { it[first] = 1 }
        val from = arts.indexOf(first).coerceAtLeast(0)
        // Recurring hooks can return to the same portrait, while the finale still earns its own best close-up.
        var chorusMotif: String? = null
        // What matters most chooses first; what is beside it then takes another.
        for (s in slots.sortedWith(compareByDescending<Slot> { it.place.weight }.thenBy { it.ms })) {
            val i = slots.indexOf(s)
            val beside = setOfNotNull(if (i == 0) first else chosen[slots[i - 1]], slots.getOrNull(i + 1)?.let { chosen[it] })
            // Two pictures on both sides of a third one that does not exist: then it is the one before that must differ.
            val free = arts.filter { it !in beside }.ifEmpty { arts.filter { it != if (i == 0) first else chosen[slots[i - 1]] } }.ifEmpty { arts }
            fun preference(url: String): Float {
                val f = facts[url] ?: return 0f
                val p = production ?: return 0f
                if (s.place == Place.Final || s.place == Place.Chorus) return 0f
                return when (p.edition) {
                    1 -> .6f * f.close
                    2 -> if (f.faces.size > 1) .44f else .25f * f.light
                    3 -> .38f * (1f - f.light)
                    else -> when (p.signature) {
                        StagePersonality.Signature.Theatre -> .36f * f.close
                        StagePersonality.Signature.Noir, StagePersonality.Signature.Industrial -> .35f * (1f - f.light)
                        StagePersonality.Signature.Geometry -> .32f * f.light
                        else -> 0f
                    }
                }
            }
            val candidate = free.maxWith(compareBy<String> { score(s, facts[it], ranks[it], used[it] ?: 0) + preference(it) - penalties.getValue(it) }.thenBy { -((arts.indexOf(it) - from).mod(arts.size)) })
            val motif = chorusMotif?.takeIf { cinematic && s.place == Place.Chorus && it in free && facts[it]?.person == true }
                ?.takeIf { score(s, facts[it], ranks[it], 0) - penalties.getValue(it) >= score(s, facts[candidate], ranks[candidate], 0) - penalties.getValue(candidate) - 0.65f }
            // A recurring portrait gives way to the whole group at the last chorus.
            // Only promote a group when the real cover crop keeps every face safe.
            val wide = if (cinematic && s.place == Place.Final) free.filter { url ->
                val f = facts[url]
                f != null && f.faces.size > 1 && StageQuality.framingGrade(f, StageQuality.frame(f)).clear
            }.maxByOrNull { score(s, facts[it], ranks[it], used[it] ?: 0) - penalties.getValue(it) } else null
            val best = wide ?: motif ?: candidate
            if (cinematic && s.place == Place.Chorus && chorusMotif == null && facts[best]?.person == true) chorusMotif = best
            chosen[s] = best
            used[best] = (used[best] ?: 0) + 1
        }
        val all = listOf(Shot(0L, first, "opening")) + slots.map { Shot(it.ms, chosen[it]!!, it.why) }
        val sequence = all.filterIndexed { i, s -> i == 0 || all[i - 1].url != s.url }
        if (!cinematic) return ShotList(sequence)
        val outro = shape.parts.maxByOrNull { it.startMs }?.takeIf {
            it.kind == SectionKind.Outro && it.endMs - it.startMs >= 6000L
        }?.startMs
        return ShotList(bookend(sequence, outro))
    }

    internal fun bookend(sequence: List<Shot>, outro: Long?): List<Shot> {
        if (outro == null || sequence.size < 2) return sequence
        val kept = sequence.filter { it.fromMs < outro - CHORUS_LEAD_MS }
        val last = kept.lastOrNull() ?: return sequence
        if (outro - last.fromMs < APART_MS) return sequence
        if (last.url == sequence.first().url) return kept
        return kept + Shot(outro, sequence.first().url, "opening reprise")
    }

    private fun score(s: Slot, f: PictureFacts?, light: Float?, used: Int): Float {
        // A picture nobody has looked at yet is no worse than an average one.
        if (f == null || light == null) return -0.5f - used * AGAIN
        val somebody = if (f.person) 1f else 0f
        val fits = when (s.place) {
            Place.Final -> 1.2f * somebody + 2.2f * f.close
            Place.Chorus -> 1.6f * somebody + 0.5f * f.close
            Place.Drop -> 0.6f * somebody + 0.3f * f.close
            // Room for the words, and nobody has to be there.
            Place.Quiet -> 0.3f * (1f - f.cover)
            Place.Part, Place.Long -> 0.35f * somebody + 0.2f * (1f - f.cover)
        }
        return fits - 1.3f * abs(light - s.light) - used * AGAIN
    }

    /** A picture that has been there is only taken again when the others are much worse. */
    private const val AGAIN = 0.9f

    /** Where the picture may change, in the order of the song. */
    private fun slots(scenes: List<Scene>, shape: SongShape, lines: List<Int>, says: Map<Int, Act>, cinematic: Boolean): List<Slot> {
        val choruses = Growth.of(shape)
        val end = scenes[lines.last()].outMs
        val starts = scenes.indices.drop(1).map { scenes[it].inMs }
        /** The line that begins nearest to [ms]. */
        fun begins(ms: Long, reach: Long): Long? = starts.minByOrNull { abs(it - ms) }?.takeIf { abs(it - ms) <= reach }
        fun quiet(ms: Long) = shape.quiet.any { ms >= it.first - 1_000 && ms < it.last }
        /** How bright a picture the words from [a] to [b] want. */
        fun light(a: Long, b: Long, usual: Float): Pair<Float, String> {
            val said = says.filterKeys { scenes[it].inMs in a - 500 until b }.values
            val dark = said.count { it in DARK }
            val bright = said.count { it in BRIGHT }
            return if (dark > bright) 0.1f to ", dark words" else if (bright > dark) 0.9f to ", bright words" else usual to ""
        }
        val wanted = ArrayList<Slot>()
        choruses.forEachIndexed { i, c ->
            val last = i == choruses.lastIndex && choruses.size >= 2
            val (l, words) = light(c.first, c.last, 0.7f)
            val place = if (last) Place.Final else Place.Chorus
            if (last && cinematic && !shape.still && c.first >= APART_MS + 3200L) {
                // Finish the dissolve and segmentation before the two curtains close.
                wanted += Slot(c.first - 3200L, place, l, place.label + words)
            } else begins(c.first, 4_000)?.let { wanted += Slot(it - CHORUS_LEAD_MS, place, l, place.label + words) }
        }
        // A drop needs no line: the slash that cuts the page brings the picture.
        for (d in shape.drops) wanted += Slot(d - LEAD_MS, Place.Drop, 0.8f, Place.Drop.label)
        val parts = shape.parts.ifEmpty { listOf(SongSection(0L, end, SectionKind.Verse)) }
        for (p in parts) if (p.kind != SectionKind.Chorus) {
            val long = p.endMs - p.startMs
            val n = if (long <= LONG_MS) 1 else (long / EACH_MS.toFloat()).roundToInt().coerceAtLeast(2)
            for (k in 0 until n) {
                val a = p.startMs + long * k / n
                val b = p.startMs + long * (k + 1) / n
                val still = quiet(a)
                val (l, words) = light(a, b, if (still) 0.1f else 0.45f)
                val place = if (still) Place.Quiet else if (k == 0) Place.Part else Place.Long
                begins(a, if (k == 0) 5_000 else 8_000)?.let { wanted += Slot(it - LEAD_MS, place, l, (if (still) "quiet" else p.kind.label.lowercase()) + words) }
            }
        }
        for (q in shape.quiet) begins(q.first, 4_000)?.let { wanted += Slot(it - LEAD_MS, Place.Quiet, 0.1f, Place.Quiet.label) }
        val kept = ArrayList<Slot>()
        for (s in wanted.sortedWith(compareByDescending<Slot> { it.place.weight }.thenBy { it.ms })) {
            // Inside a chorus the page is in the accent colour, and whoever stands on it stays.
            if (s.place.weight < Place.Chorus.weight && choruses.any { s.ms > it.first - 2_000 && s.ms < it.last - 1_500 }) continue
            if (s.ms < APART_MS || s.ms > end || kept.any { abs(it.ms - s.ms) < APART_MS }) continue
            kept += s
        }
        return kept.sortedBy { it.ms }
    }

    /** [fresh] from its next change on: what is on the page at [atMs] stays until then. [arts]: a picture that was left out is not there. */
    fun join(old: ShotList?, fresh: ShotList?, atMs: Long, arts: List<String>): ShotList? {
        if (old == null || fresh == null) return fresh
        val before = old.shots.filter { it.fromMs <= atMs + AHEAD_MS && it.url in arts }
        val last = before.lastOrNull() ?: return fresh
        val all = before + fresh.shots.filter { it.fromMs > maxOf(atMs + AHEAD_MS, last.fromMs + APART_MS) }
        return ShotList(all.filterIndexed { i, s -> i == 0 || all[i - 1].url != s.url })
    }
}

/** fork:shot-list - what is planned stays planned: a better plan (the AI has answered, the sound has been read) begins with the next part of the song. */
internal object PlanRules {
    private const val ONE_PART_MS = 12_000L

    /** The first scene that may do something else than was planned, with the song at [atMs]. */
    fun from(scenes: List<Scene>, shape: SongShape, atMs: Long): Int {
        val first = scenes.indexOfFirst { it.kind == Kind.Line }
        // Nobody has sung yet.
        if (first < 0 || atMs < scenes[first].inMs - 500L) return 0
        val part = shape.parts.map { it.startMs }.filter { it > atMs + ShotRules.AHEAD_MS }.minOrNull() ?: if (shape.parts.size <= 1) atMs + ONE_PART_MS else return scenes.size
        return scenes.indexOfFirst { it.inMs >= part - 600L }.let { if (it < 0) scenes.size else it }
    }

    fun join(old: FanartDirector.Show, fresh: FanartDirector.Show, scenes: List<Scene>, from: Int): FanartDirector.Show {
        if (old.acts.size != scenes.size || fresh.acts.size != scenes.size) return fresh
        var b = from
        // Do not splice a new direction through a multi-line exchange or countdown.
        val grouped = setOf(Act.Rhyme, Act.Duel, Act.Count, Act.Fill)
        fun inside(acts: List<Act>) = b in 1..scenes.lastIndex && acts[b] in grouped && acts[b - 1] == acts[b]
        while (inside(old.acts) || inside(fresh.acts)) b++
        if (b <= 0) return fresh
        return FanartDirector.Show(old.acts.take(b) + fresh.acts.drop(b), old.cuts.filter { it.scene < b } + fresh.cuts.filter { it.scene >= b }, fresh.portrait)
    }
}

/** fork:director-camera - one move of the camera: into the picture from [fromMs] to [peakMs], and back by [endMs]. */
internal data class CameraMove(val fromMs: Long, val peakMs: Long, val endMs: Long, val depth: Float)

/** fork:director-camera - the camera goes in on a long note and before a drop, and is thrown back when everything comes in. */
internal object CameraRules {
    private const val LONG_NOTE_MS = 1_400L
    private const val NOTE_BACK_MS = 1_100L
    private const val NOTES_APART_MS = 14_000L
    const val NOTE_DEPTH = 0.13f
    private const val BUILD_MS = 7_000L
    private const val DROP_BACK_MS = 380L
    const val DROP_DEPTH = 0.15f
    /** After a drop the camera stands far away, and comes back in slowly. */
    private const val AWAY_MS = 6_000L

    fun moves(scenes: List<Scene>, shape: SongShape, includeDrops: Boolean = true): List<CameraMove> {
        val drops = (if (includeDrops) shape.drops else emptyList()).mapIndexed { i, d -> CameraMove(maxOf(shape.builds.getOrNull(i)?.first ?: 0L, d - BUILD_MS).coerceAtMost(d - 1_500L), d, d + DROP_BACK_MS, DROP_DEPTH) }
        val out = ArrayList<CameraMove>()
        for (s in scenes) {
            if (s.kind != Kind.Line) continue
            val w = s.words.lastOrNull()?.takeIf { it.held && it.toMs - it.fromMs >= LONG_NOTE_MS } ?: continue
            if (out.isNotEmpty() && w.fromMs - out.last().fromMs < NOTES_APART_MS) continue
            if (drops.any { w.fromMs < it.endMs && w.toMs + NOTE_BACK_MS > it.fromMs }) continue
            out += CameraMove(w.fromMs, w.toMs, w.toMs + NOTE_BACK_MS, NOTE_DEPTH)
        }
        return (out + drops).sortedBy { it.fromMs }
    }

    private fun part(m: CameraMove, ms: Long): Float = when {
        ms <= m.fromMs || ms >= m.endMs -> 0f
        ms <= m.peakMs -> FanartDirector.smooth((ms - m.fromMs) / (m.peakMs - m.fromMs).toFloat())
        else -> 1f - FanartDirector.smooth((ms - m.peakMs) / (m.endMs - m.peakMs).toFloat())
    }

    /** [camera], which goes through the parts of the song, with the [moves] on top, towards a point ([x], [y]) beside the middle of the page. */
    fun at(camera: StageCamera, moves: List<CameraMove>, drops: List<Long>, ms: Long, x: Float, y: Float): StageCamera {
        val more = moves.maxOfOrNull { it.depth * part(it, ms) } ?: 0f
        val drop = drops.lastOrNull { ms >= it }
        val away = if (drop == null) 0f else FanartDirector.smooth((ms - drop) / DROP_BACK_MS.toFloat()) * (1f - FanartDirector.smooth((ms - drop - DROP_BACK_MS) / AWAY_MS.toFloat()))
        return camera.copy(push = camera.push * (1f - 0.85f * away) + more, toX = x, toY = y)
    }
}
