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
import kotlin.math.cos
import kotlin.math.sin

/*
 * fork:fourth-act - seven more things the Stage does (Nick, Dec 29 2026; mockup: the page "Nuvio Stage: fourth act"): a light that moves
 * over the picture, faces that stay in their place when the picture changes, words that stand in the picture, one idea for each song,
 * a page where nobody sings, one great moment, and a Director who learns. The rules of all of them, pure; everything comes from the
 * place in the song. FanartActsFour.kt draws them, and StagePlace.desktop.kt the light.
 */

/** How a picture lies on the page: [scale] times as large as it takes to fill it, and moved by [x], [y] (page units). It always fills it. */
internal data class PictureFrame(val scale: Float = 1f, val x: Float = 0f, val y: Float = 0f) {
    /** Where a point of the page lies with this frame. */
    fun of(px: Float, py: Float, tall: Float): Pair<Float, Float> = (PAGE / 2f + (px - PAGE / 2f) * scale + x) to (tall / 2f + (py - tall / 2f) * scale + y)
    /** And back. */
    fun from(px: Float, py: Float, tall: Float): Pair<Float, Float> = (PAGE / 2f + (px - PAGE / 2f - x) / scale) to (tall / 2f + (py - tall / 2f - y) / scale)

    companion object { val NONE = PictureFrame() }
}

/** fork:match-cut - every face of an artist's pictures in one place and at one size, as far as each picture allows. */
internal object MatchRules {
    /** Larger than this and a picture is soft. */
    const val MOST = 1.4f
    private const val TALL = 1080f

    fun frames(looks: Map<String, PictureFacts>): Map<String, PictureFrame> {
        val faces = looks.filterValues { it.whole }.mapValues { it.value.face!! }
        if (faces.size < 2) return emptyMap()
        fun middle(of: (Box) -> Float) = faces.values.map(of).sorted().let { it[it.size / 2] }
        // As near to the middle of the page as they are on the whole; the Stage is the same on both sides.
        val x = PAGE / 2f + (middle { (it.left + it.right) / 2f } - PAGE / 2f) * 0.5f
        val y = middle { (it.top + it.bottom) / 2f }
        val high = middle { it.bottom - it.top }
        return faces.mapValues { (_, f) -> frame(f, x, y, high) }
    }

    private fun frame(f: Box, x: Float, y: Float, high: Float): PictureFrame {
        val fx = (f.left + f.right) / 2f - PAGE / 2f
        val fy = (f.top + f.bottom) / 2f - TALL / 2f
        val least = (high / (f.bottom - f.top)).coerceIn(1f, MOST)
        fun at(s: Float): PictureFrame {
            val roomX = (s - 1f) * PAGE / 2f
            val roomY = (s - 1f) * TALL / 2f
            return PictureFrame(s, (x - PAGE / 2f - fx * s).coerceIn(-roomX, roomX), (y - TALL / 2f - fy * s).coerceIn(-roomY, roomY))
        }
        fun away(p: PictureFrame) = abs(fx * p.scale + p.x - (x - PAGE / 2f)) + abs(fy * p.scale + p.y - (y - TALL / 2f))
        // A little larger where that is what brings the face to its place.
        var best = at(least)
        var s = least
        while (away(best) > 12f && s < MOST) {
            s += 0.02f
            val next = at(minOf(s, MOST))
            if (away(next) < away(best)) best = next
        }
        return best
    }
}

/** The light over the picture: where it is on the page, how near ([z], in the picture's depth: 1 is the nearest thing in it), and how much of it there is. */
internal data class StageLight(val x: Float, val y: Float, val z: Float, val amount: Float, val hitX: Float = 0f, val hitY: Float = 0f, val hit: Float = 0f)

internal object LightRules {
    /** Slowly round whoever is there; in a chorus a second light comes from the other side with the drum. [kick] 0..1. */
    fun at(ms: Long, parts: List<SongSection>, kick: Float, amount: Float): StageLight {
        val s = ms / 1_000f
        val x = PAGE / 2f + 1_000f * sin(s * 0.36f)
        val y = 250f + 240f * sin(s * 0.23f + 1f)
        val chorus = parts.lastOrNull { ms >= it.startMs }?.kind == SectionKind.Chorus
        return StageLight(x, y, 1.75f + 0.45f * cos(s * 0.36f), amount, PAGE - x, 420f, (if (chorus) 0.95f else 0.3f) * kick * amount)
    }
}

/** fork:solo-page - nobody sings for a while: the kicks send rings through the picture, and the bass and the drums move it. */
internal object SoloRules {
    const val LEAST_MS = 6_000L
    /** The slashes that count down to the voice, at the end of it. */
    const val COUNT_MS = 3_500L
    const val RING_MS = 1_100L
    const val RINGS = 4
    private const val EDGE_MS = 500f

    /** How much of it there is at [ms] in [s]. */
    fun there(s: Scene?, ms: Long): Float {
        if (s == null || s.kind != Kind.Rest || s.outMs - s.inMs < LEAST_MS) return 0f
        return FanartDirector.smooth((ms - s.inMs) / EDGE_MS) * (1f - FanartDirector.smooth((ms - s.outMs + EDGE_MS.toLong()) / EDGE_MS))
    }

    /** How far the counting slashes are, 0..1; null while there is still long to go. */
    fun counted(s: Scene, ms: Long): Float? = ((ms - s.outMs + COUNT_MS) / COUNT_MS.toFloat()).takeIf { it > 0f }?.coerceAtMost(1f)

    /** How far each ring has come (half a page is 1), the newest first. [since]: how long ago the last kick before a moment was. */
    fun rings(ms: Long, since: (Long) -> Long?): List<Float> = buildList {
        var at = ms
        while (size < RINGS) {
            val ago = since(at) ?: break
            val kick = at - ago
            if (ms - kick >= RING_MS) break
            add((ms - kick) / RING_MS.toFloat() * REACH)
            at = kick - 60L
        }
    }
    const val REACH = 1.7f
}

/** fork:big-moment - the most important second of a song. [calmFrom]: from here on the Stage holds its breath. */
internal data class StageMoment(val atMs: Long, val calmFrom: Long, val endMs: Long) {
    /** 0..1 before it. */
    fun calm(ms: Long): Float = if (ms < calmFrom || ms >= atMs) 0f else FanartDirector.smooth((ms - calmFrom) / 1_400f)
    /** 1 when it comes, and gone by [endMs]. */
    fun burst(ms: Long): Float = if (ms < atMs || ms >= endMs) 0f else 1f - (ms - atMs) / (endMs - atMs).toFloat()
}

internal object MomentRules {
    private const val CALM_MS = 8_000L
    private const val LAST_MS = 4_600L
    private const val NEAR_MS = 3_000L

    /** The last chorus, at its drop when it has one; in a song without choruses the last drop of its second half. Null: it has no such moment. */
    fun of(shape: SongShape, durationMs: Long): StageMoment? {
        val choruses = Growth.of(shape)
        val last = choruses.lastOrNull()?.takeIf { choruses.size >= 2 }?.first
        val at = if (last != null) shape.drops.firstOrNull { abs(it - last) <= NEAR_MS } ?: last else shape.drops.lastOrNull { it > durationMs * 45 / 100 } ?: return null
        if (at < 45_000L || durationMs - at < 8_000L) return null
        // Not into the chorus before it.
        val before = choruses.lastOrNull { it.last <= at + 500L && it.first < at - 1_000L }?.last ?: 0L
        val from = maxOf(at - CALM_MS, minOf(before, at))
        return StageMoment(at, if (at - from < 3_000L) at else from, at + LAST_MS)
    }

    private const val PICTURES = 5
    private const val APART_MS = 340.0

    /** The faces that go by at the moment itself, one on each beat; the picture that belongs there comes last. Empty: too few faces. */
    fun faces(moment: StageMoment, beats: List<Double>, arts: List<String>, looks: Map<String, PictureFacts>, then: String?): List<Shot> {
        val faces = arts.filter { it != then && (looks[it]?.close ?: 0f) >= 0.2f }.sortedByDescending { looks[it]!!.close }.take(PICTURES - 1)
        if (faces.size < 2) return emptyList()
        val after = beats.filter { it >= moment.atMs - 60 }.take(40)
        val times = ArrayList<Long>()
        times += moment.atMs
        for (b in after) if (b - times.last() >= APART_MS) times += b.toLong()
        while (times.size <= faces.size) times += times.last() + 480L
        // One after another as far apart in light as can be: a cut has to be seen.
        val order = ArrayList<String>()
        val left = faces.toMutableList()
        var light = then?.let { looks[it]?.light } ?: 0.5f
        while (left.isNotEmpty()) { val n = left.maxBy { abs(looks[it]!!.light - light) }; left -= n; order += n; light = looks[n]!!.light }
        return order.mapIndexed { i, u -> Shot(times[i], u, "moment") } + Shot(times[order.size], "", "end")
    }
}

/** fork:song-idea - what a song is about, as a picture that comes back in every chorus and has grown each time. */
internal enum class SongIdea(val about: String, val words: Set<String>) {
    Water("the sea, a river, drowning, swimming, a flood", setOf("water", "ocean", "sea", "river", "drown", "drowning", "tide", "waves", "swim", "swimming", "flood", "shore", "underwater")),
    Fire("fire, burning, heat, ashes", setOf("fire", "burn", "burning", "burns", "flame", "flames", "ashes", "spark", "blaze")),
    Road("a road, driving, leaving, a journey, running away", setOf("road", "highway", "drive", "driving", "car", "miles", "wheels", "street", "train")),
    Stars("the night sky, stars, space, the moon", setOf("stars", "star", "sky", "moon", "moonlight", "space", "universe", "galaxy", "constellations")),
    Rain("rain, tears, a storm", setOf("rain", "raining", "storm", "tears", "cry", "crying", "thunder", "umbrella"));

    companion object {
        fun named(name: String?): SongIdea? = entries.firstOrNull { it.name.equals(name?.trim(), ignoreCase = true) }
        private const val LEAST = 4

        /** Without the AI: only where the words say it again and again. */
        fun plain(lines: List<String>): SongIdea? {
            val said = lines.flatMap { it.lowercase().split(Regex("[^a-z]+")) }
            return entries.map { i -> i to said.count { it in i.words } }.maxByOrNull { it.second }?.takeIf { it.second >= LEAST }?.first
        }
    }
}

internal object IdeaRules {
    private const val COME_MS = 2_400f
    private const val GO_MS = 1_800f

    /** How much of it there is, 0..1: from [choruses] to chorus more, and none between them. */
    fun level(choruses: List<LongRange>, ms: Long): Float {
        val i = choruses.indexOfLast { ms >= it.first }
        if (i < 0) return 0f
        val c = choruses[i]
        val full = if (choruses.size < 2) 0.6f else 0.34f + 0.66f * i / (choruses.size - 1f)
        return full * FanartDirector.smooth((ms - c.first) / COME_MS) * (1f - FanartDirector.smooth((ms - c.last) / GO_MS))
    }
}

/** fork:words-inside - how deep in the picture a line stands, and where on the page. */
internal class InsidePlace(val depth: Float, val box: Box)

internal object InsideRules {
    /** Nearer than the face by this much is in front of the words. */
    private const val BEFORE = 0.04f
    private const val BEHIND = 0.18f
    private const val LEAST_HIGH = 230f

    /** [depth] of a part of the page (its middle value) and the [share] of one that is nearer than something. Null: the picture has no room for it. */
    fun of(face: Box, faces: List<Box>, tall: Float, depth: (Box) -> Float, share: (Box, Float) -> Float): InsidePlace? {
        val at = depth(face)
        val under = Box(110f, maxOf(face.bottom + 50f, 420f), PAGE - 110f, minOf(1_000f, tall - 70f))
        // Something is held in front of them: a guitar, a microphone, a hand. The words stand between it and whoever holds it.
        if (under.bottom - under.top >= LEAST_HIGH && at <= 0.94f && share(under, at + BEFORE) in 0.02f..0.5f) return InsidePlace(at + BEFORE, under)
        // Else beside them, on the way to the wall.
        val beside = RoomRules.best(faces, 3.2f, 2f, 330f).first
        val wide = beside.copy(left = if (beside.left > PAGE / 2f) beside.left - 60f else beside.left, right = if (beside.right < PAGE / 2f) beside.right + 60f else beside.right)
        val z = at - BEHIND
        return InsidePlace(z, wide).takeIf { depth(beside) < z - 0.08f }
    }
}

/** fork:stage-taste - what somebody wants more or less of: an [Act] or one of [MORE]. -3 never, 0 as it comes, 3 as often as can be. */
internal class StageTaste(private val scores: Map<String, Int> = emptyMap()) {
    fun score(key: String): Int = (scores[key] ?: 0).coerceIn(-MOST, MOST)
    fun score(act: Act): Int = score(act.name)
    /** Whether [act] is done where it was planned: always the same for the same line. */
    fun takes(act: Act, line: Int): Boolean = act != Act.Orbit && score(act).let { it >= 0 || FanartDirector.chance(line * 31 + act.ordinal * 7) < KEPT[-it] }
    /** How strong something is that is there the whole time. */
    fun share(key: String): Float = when (score(key)) { -3 -> 0f; -2 -> 0.35f; -1 -> 0.65f; 0 -> 1f; else -> 1f + 0.12f * score(key) }

    override fun equals(other: Any?) = other is StageTaste && other.scores == scores
    override fun hashCode() = scores.hashCode()

    companion object {
        const val MOST = 3
        private val KEPT = floatArrayOf(1f, 0.5f, 0.2f, 0f)
        const val LIGHT = "Light" // Legacy saved preference; moving light is retired.
        const val LETTER_MATCH = "LetterMatch"
        const val CONTACT_SHEET = "ContactSheet"
        const val RACK_FOCUS = "RackFocus"
        const val MOMENT = "Moment"
        const val SOLO = "Solo"
        const val IDEA = "Idea"
        const val PORTRAIT = "Portrait"
        private val LABELS = mapOf(
            LETTER_MATCH to "letter match cuts", CONTACT_SHEET to "contact sheet sequences", RACK_FOCUS to "rack focus", MOMENT to "the one big moment", SOLO to "instrumental camera motion", IDEA to "the idea of the song in each chorus",
            Act.Weight.name to "words that fall on the drum", Act.Window.name to "the picture through a word", Act.Orbit.name to "retired neck-ring",
            Act.Monument.name to "monumental words in the picture", Act.Gallery.name to "infinite photographic gallery",
            Act.TypeArchitecture.name to "photographs inside monumental type", Act.DoubleExposure.name to "double-exposure portraits", Act.Mouth.name to "words out of the mouth", Act.Fill.name to "the singer made of words", Act.Rhyme.name to "rhymes in colour", Act.Rapid.name to "one syllable at a time",
            Act.Force.name to "words as loud as the voice", Act.Band.name to "the band", Act.Duel.name to "two voices", Act.Loved.name to "the line you love", Act.Inside.name to "words inside the photo",
        )
        fun label(key: String): String = LABELS[key] ?: "lines that ${key.lowercase()}"

        fun changed(scores: Map<String, Int>, key: String, by: Int): Map<String, Int> {
            val to = ((scores[key] ?: 0) + by).coerceIn(-MOST, MOST)
            return if (to == 0) scores - key else scores + (key to to)
        }
    }
}
