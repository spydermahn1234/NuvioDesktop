// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.FanartShowRules.Word
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongShape
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow

/*
 * fork:stage-director - what each line of a song does in the show (Nick, Dec 27 2026; mockup: the page "Nuvio Stage show").
 * Most lines stay the poster. Its parts, drops and long notes (SongShape) say where something larger belongs, so two songs
 * do not look the same and one song always does. Like the show itself everything here comes from the place in the song: a
 * seek or a pause can never leave a piece behind. Pure; FanartActs.kt draws it.
 */
internal object FanartDirector {
    enum class Act {
        /** The line as it always was. */
        Poster,
        /** Each word falls onto the page on a kick. */
        Weight,
        /** The last word is a long note: the page goes black, and the picture is seen through the word. */
        Window,
        /** Retired fly-through; retain the ordinal for saved Stage taste and legacy directions. */
        Fly,
        /** fork:word-acts - the line does what it says. */
        Fall, Rise, Burn, Whisper, Turn, Shake,
        /** fork:word-signs - the line writes a shape: a heart, what never ends, an arch, a spiral. */
        Heart, Forever, Rainbow, Spiral,
        /** fork:word-signs - and more that it does where it stands. */
        Wave, Blow, Break, Grow, Echo, Swing, Jump, Blink, Run,
        /** fork:third-act - what the words say: rain runs down them, ice, the light goes out, an old film, everything stands still, two halves, a countdown. */
        Wet, Freeze, Night, Old, Stop, Mirror, Count,
        /** Retired neck-ring: retain its slot for saved Stage taste and legacy directions. */
        Orbit,
        /** With whoever is in the picture: out of their mouth, and their own shape. */
        Mouth, Fill,
        /** fork:third-act - rap: four lines with their rhymes, and one syllable at a time. */
        Rhyme, Rapid,
        /** fork:third-act - as large and as heavy as each word is loud. */
        Force,
        /** fork:words-inside - the line stands in the picture: behind what is held up, before whoever holds it, with its shadow on the wall. */
        Inside,
        /** fork:the-band - one word at a time, as heavy as the voice is loud, and each instrument beside it. */
        Band,
        /** fork:two-voices - a line two singers fight over: the slash gives the page to the one who sings. */
        Duel,
        /** fork:it-remembers - the line the person goes back to: it has the whole page. */
        Loved,
        /** Huge architectural word behind the real cutout, with the entire line clear in front. */
        Monument,
        /** Artist photographs become a set, bounded glyph apertures, or a genuine silhouette exposure. */
        Gallery, TypeArchitecture, DoubleExposure,
    }

    /** The slash goes through everything at [atMs]. [whole]: scene [scene] had been sung, and falls apart until [endMs]. */
    data class Cut(val atMs: Long, val endMs: Long, val scene: Int, val whole: Boolean)

    /** [portrait]: the scene after the last line, when it is long enough for all the words to write the picture. */
    class Show(val acts: List<Act>, val cuts: List<Cut>, val portrait: Int?) {
        fun describe(): String = Act.entries.filter { it != Act.Poster && it != Act.Fly && it != Act.Night && it != Act.Orbit }.map { a -> "${a.name.lowercase()} ${acts.count { it == a }}" }.plus("drops ${cuts.size}").joinToString(", ") + if (portrait != null) ", portrait" else ""
    }

    private const val WINDOW_LEAST_MS = 1_400L
    private const val WINDOWS_APART_MS = 35_000L
    private const val WEIGHT_EVERY = 4
    private const val WEIGHT_WORDS = 8
    private const val PORTRAIT_LEAST_MS = 5_000L

    /** Between two lines that do what they say there are at least this many others. */
    private const val WISH_EVERY = 3
    /** And before a line does the same thing again, this many. */
    private const val SAME_WISH_EVERY = 9
    /** Letters along a shape can be read only when there are not too many. */
    private val SHAPED = setOf(Act.Turn, Act.Heart, Act.Forever, Act.Rainbow, Act.Spiral)

    private const val BAND_LINES = 2
    private const val BAND_WORDS = 9
    private const val BAND_WORD_MS = 170L

    /**
     * [wishes]: what some of the lines (counted from the first sung one) say they do. [bandFrom]: from when the parts of the song are
     * known, null while they are not. [duel] and [loved]: the scenes that are those. [kicks]: how many there are between two moments.
     */
    fun plan(scenes: List<Scene>, shape: SongShape, wishes: Map<Int, Act> = emptyMap(), bandFrom: Long? = null, duel: Set<Int> = emptySet(), loved: Set<Int> = emptySet(), extras: StageExtras? = null, cinema: StageCinema.Plan? = null, kicks: (Long, Long) -> Int): Show {
        val acts = MutableList(scenes.size) { Act.Poster }
        val lines = scenes.indices.filter { scenes[it].kind == Kind.Line && scenes[it].words.isNotEmpty() }
        fun chorusAt(ms: Long) = shape.parts.firstOrNull { ms >= it.startMs && ms < it.endMs }?.takeIf { it.kind == SectionKind.Chorus }

        // Quiet passages keep the readable poster (or another intentional act); no future lyric tunnel.

        // fork:big-moment - before the great moment the words are small.
        val calm = extras?.moment?.takeIf { it.calmFrom < it.atMs }
        if (calm != null) for (i in lines) if (scenes[i].inMs >= calm.calmFrom - 600L && scenes[i].words.last().toMs <= calm.atMs + 300L) acts[i] = Act.Whisper

        for (i in duel) if (acts[i] == Act.Poster) acts[i] = Act.Duel
        for (i in loved) if (acts[i] == Act.Poster) acts[i] = Act.Loved

        // A hook can grow from ordinary type into a photograph. Save the aperture for
        // its last eligible held occurrence, keeping the existing impact and chorus guards.
        val returns = if (cinema == null) emptySet<Int>() else lines.filter { i ->
            val s = scenes[i]
            val w = s.words.last()
            acts[i] == Act.Poster && w.held && w.toMs - w.fromMs >= WINDOW_LEAST_MS &&
                w.text.count { it.isLetter() } in 2..10 &&
                chorusAt(w.fromMs)?.let { it.endMs > s.outMs + 900L } != true &&
                shape.drops.none { it in s.inMs - 500L..s.outMs + 500L }
        }.groupBy { i -> scenes[i].words.joinToString(" ") { it.text.lowercase().filter(Char::isLetterOrDigit) } }
            .values.flatMap { it.dropLast(1) }.toSet()
        var window = -WINDOWS_APART_MS
        for (i in lines) {
            val s = scenes[i]
            val w = s.words.last()
            if (i in returns || acts[i] != Act.Poster || !w.held || w.toMs - w.fromMs < WINDOW_LEAST_MS || w.text.count { it.isLetter() } !in 2..10) continue
            // In a chorus the page is in the accent colour: only its last line may take it away.
            if (chorusAt(w.fromMs)?.let { it.endMs > s.outMs + 900L } == true) continue
            if (w.fromMs - window < WINDOWS_APART_MS || shape.drops.any { it in s.inMs - 500L..s.outMs + 500L }) continue
            acts[i] = Act.Window
            window = w.fromMs
        }

        var wished = -WISH_EVERY
        val same = HashMap<Act, Int>()
        lines.forEachIndexed { n, i ->
            val wish = wishes[n]?.takeUnless { it == Act.Fly || it == Act.Night || it == Act.Orbit } ?: return@forEachIndexed
            val liked = (extras?.taste?.score(wish) ?: 0).coerceAtLeast(0)
            if (i - (same[wish] ?: -SAME_WISH_EVERY) < SAME_WISH_EVERY - 2 * liked) return@forEachIndexed
            if (acts[i] != Act.Poster || i - wished < if (liked > 0) 1 else WISH_EVERY) return@forEachIndexed
            if (wish in SHAPED && scenes[i].words.sumOf { it.text.length + 1 } > 42) return@forEachIndexed
            acts[i] = wish
            wished = i
            same[wish] = i
        }

        if (extras != null) {
            third(scenes, shape, lines, acts, extras, bandFrom)
            // These sustained photographic phrases earn their own opportunities rather than
            // competing for a rare ninth-line portrait slot. Keep the music and taste guards.
            StageWorlds.reserve(scenes, acts, extras.worldFrom, extras.worldAlready) { act, i ->
                val scene = scenes[i]
                extras.taste.takes(act, i) && extras.allows(act, scene.inMs) &&
                    shape.drops.none { it in scene.inMs - 950L..scene.outMs + 950L } &&
                    cinema?.allowsAccent(scene.words.first().fromMs, scene.words.last().toMs, null) != false
            }
        }

        // Each verse begins with the band: the lines after it are the page again.
        if (bandFrom != null) for (p in shape.parts.filter { it.kind == SectionKind.Verse }) {
            lines.filter { scenes[it].words.first().fromMs in p.startMs until p.endMs }.take(BAND_LINES).forEach { i ->
                val s = scenes[i]
                // A word that is there for less than a moment cannot be read alone.
                if (acts[i] == Act.Poster && s.inMs >= bandFrom && s.words.size in 1..BAND_WORDS && (s.words.last().toMs - s.words.first().fromMs) / s.words.size >= BAND_WORD_MS) acts[i] = Act.Band
            }
        }

        // fork:stage-taste - what somebody wants less of is a poster again.
        val taste = extras?.taste
        if (taste != null) for (i in lines) if (!taste.takes(acts[i], i) && calm?.let { scenes[i].inMs in it.calmFrom - 600L until it.atMs } != true) acts[i] = Act.Poster

        var last = -WEIGHT_EVERY
        for (i in lines) {
            if (taste?.takes(Act.Weight, i) == false) continue
            val s = scenes[i]
            // Not beside a line that has something of its own to do.
            if (acts[i] != Act.Poster || s.words.size !in 2..WEIGHT_WORDS || acts.getOrNull(i - 1)?.let { it != Act.Poster && it != Act.Weight } == true) continue
            val from = s.words.first().fromMs
            val to = s.words.last().toMs
            val leadsUp = shape.builds.any { from < it.last && to > it.first }
            if (!leadsUp && (i - last < WEIGHT_EVERY || chorusAt(from) != null || kicks(from, to) < 3)) continue
            acts[i] = Act.Weight
            last = i
        }

        // Stage 2.0: let narrative and intentional word choices survive, but reserve decorative acts for musical phrases.
        // The established planner remains the source of valid acts (including face, rap and taste checks).
        if (cinema != null) {
            // The closing chorus may earn a photographic word reveal, but only with a genuinely held, readable word.
            // Never interrupt a user-loved line, rap/duet page, an intentional lyric act, or a nearby window.
            val climax = lines.lastOrNull { i ->
                val s = scenes[i]; val word = s.words.last()
                cinema.beat(word.fromMs) == StageCinema.Beat.Finale && extras?.person == true &&
                    acts[i] !in NARRATIVE && wishes[lines.indexOf(i)] == null && word.held &&
                    word.toMs - word.fromMs >= WINDOW_LEAST_MS && word.text.count { it.isLetter() } in 2..10 &&
                    cinema.impacts.none { it in s.inMs-500L..s.outMs+500L } &&
                    lines.none { j -> acts[j] == Act.Window && kotlin.math.abs(scenes[j].words.last().fromMs - word.fromMs) < WINDOWS_APART_MS }
            }
            if (climax != null) acts[climax] = Act.Window
            var previousAccent: Long? = null
            lines.forEachIndexed { n, i ->
                val act = acts[i]
                if (act == Act.Poster) return@forEachIndexed
                val s = scenes[i]
                val from = s.words.first().fromMs
                val to = s.words.last().toMs
                val narrative = act in NARRATIVE || wishes[n] == act || act in StageWorlds.acts
                if (!narrative && !cinema.allowsAccent(from, to, previousAccent)) acts[i] = Act.Poster
                else if (act !in QUIET_ACTS) previousAccent = from
            }
        }
        val cuts = shape.drops.filter { cinema?.permitsImpact(it) != false }.map { d ->
            val i = FanartShowRules.sceneAt(scenes, d - 80L)
            val s = scenes[i]
            val whole = s.kind != Kind.Rest && s.words.isNotEmpty() && acts[i] in listOf(Act.Poster, Act.Weight, Act.Shake) && s.words.none { it.toMs > d + 250L }
            val next = scenes.getOrNull(i + 1)?.inMs ?: Long.MAX_VALUE
            Cut(d, d + (next - d).coerceIn(CUT_LEAST_MS, CUT_MOST_MS), i, whole)
        }
        val end = scenes.lastIndex.takeIf { it > 0 && scenes[it].kind == Kind.Title && scenes[it].outMs - scenes[it].inMs >= PORTRAIT_LEAST_MS && lines.isNotEmpty() }
        return Show(acts, cuts, end)
    }

    /** fork:third-act - rap has its own pages, the last chorus does everything, and between them there is somebody in the picture. */
    private fun third(scenes: List<Scene>, shape: SongShape, lines: List<Int>, acts: MutableList<Act>, extras: StageExtras, bandFrom: Long?) {
        fun chorus(i: Int) = Growth.at(extras.choruses, scenes[i].words.first().fromMs)
        fun free(i: Int) = acts[i] == Act.Poster && shape.drops.none { it in scenes[i].inMs - 400L..scenes[i].outMs + 400L }
        fun allows(act: Act, i: Int) = extras.allows(act, scenes[i].inMs)
        // Four lines of rap that rhyme are one page; after it at least as many go by as before.
        var k = 0
        while (k + RapRules.PAGE_LINES <= lines.size) {
            val page = lines.subList(k, k + RapRules.PAGE_LINES)
            val together = page.zipWithNext().all { (a, b) -> b == a + 1 } && page.all { free(it) && chorus(it).of < 2 }
            // A page of four lines keeps its picture.
            if (together && extras.changes.none { it > scenes[page.first()].inMs && it < scenes[page.last()].outMs } && RapRules.isRap(scenes, page) && RapRules.rhymes(scenes, page) != null) {
                page.forEach { acts[it] = Act.Rhyme }
                k += RapRules.PAGE_LINES * 2
            } else k++
        }
        var fast = -3
        for (i in lines) if (free(i) && i - fast >= 3 && scenes[i].words.size >= 4 && RapRules.speed(scenes[i]) >= RapRules.FAST) { acts[i] = Act.Rapid; fast = i }

        // The last chorus earns its spectacle; densely sung lines need room to be read.
        val end = lines.filter { chorus(it).last }
        var n = 0
        var lastHighlight: Long? = null
        for (i in end.filter(::free)) {
            val s = scenes[i]
            val from = s.words.first().fromMs
            if (!StageWork.highlight(from, s.words.last().toMs, lastHighlight)) continue
            while (!allows(StageExtras.FINALE[n % StageExtras.FINALE.size], i)) n++
            acts[i] = StageExtras.FINALE[n++ % StageExtras.FINALE.size]
            lastHighlight = from
        }
        for ((_, own) in lines.filter { chorus(it).let { c -> c.of >= 2 && !c.last } }.groupBy { chorus(it).number }) own.drop(1).firstOrNull { free(it) && allows(Act.Fill, it) }?.let { acts[it] = Act.Fill }

        var person = -StageExtras.PERSON_EVERY / 2
        var round = 0
        var force = -StageExtras.FORCE_EVERY / 2
        for (i in lines) {
            if (!free(i) || chorus(i).of >= 2 || acts.getOrNull(i - 1)?.let { it != Act.Poster && it != Act.Weight } == true) continue
            val s = scenes[i]
            val long = s.words.last().toMs - s.words.first().fromMs
            // By turns, but only what the picture of this line can do.
            val turn = TURNS.indices.map { TURNS[(round + it) % TURNS.size] }.filter { extras.taste.takes(it, i) }.sortedByDescending { extras.taste.score(it) }
            val with = if (i - person >= StageExtras.PERSON_EVERY - 2 * TURNS.maxOf { extras.taste.score(it) }.coerceAtLeast(0) && s.words.size in 3..10 && long >= 1_300L) turn.firstOrNull { allows(it, i) && (it != Act.Monument || MonumentRules.keyword(s) != null) && (it !in StageWorlds.acts || StageWorlds.eligible(it,s)) } else null
            if (with != null) {
                acts[i] = with
                round = TURNS.indexOf(with) + 1
                person = i
            } else if (bandFrom != null && s.inMs >= bandFrom && i - force >= StageExtras.FORCE_EVERY - extras.taste.score(Act.Force).coerceAtLeast(0) && s.words.size in 3..9 && long >= 1_200L) {
                acts[i] = Act.Force
                force = i
            }
        }
    }

    // Sustained storytelling is not treated as a parade of one-word visual tricks.
    private val NARRATIVE = setOf(Act.Rhyme, Act.Rapid, Act.Duel, Act.Loved, Act.Whisper, Act.Stop, Act.Window)
    private val QUIET_ACTS = setOf(Act.Whisper, Act.Rhyme, Act.Duel, Act.Rapid)

    /** These need somebody who can be cut out of the picture. */
    val PERSON = setOf(Act.Mouth, Act.Fill, Act.Inside, Act.Monument) + StageWorlds.acts
    private val TURNS = listOf(Act.Monument, Act.Mouth, Act.Inside)

    /** Retired acts and a distant mouth must never reach the old ring renderer. */
    fun portraitFallback(act: Act, near: Boolean): Act =
        if (act == Act.Orbit || (act == Act.Mouth && !near)) Act.Poster else act

    // ---- The drop. ----

    private const val CUT_LEAST_MS = 420L
    private const val CUT_MOST_MS = 1_300L
    const val SWEEP_MS = 260L
    const val FLASH_MS = 80L

    /** How far the halves of a letter are apart along the slash, and how far they have fallen (in pages), [through] the cut. */
    fun apart(through: Float): Float = 1f - (1f - (through * 3.4f).coerceIn(0f, 1f)).pow(3)
    fun fallen(through: Float): Float = ((through - 0.4f) / 0.6f).coerceIn(0f, 1f).let { it * it }

    /** 0..1, always the same for [n]: every piece has its own way. */
    fun chance(n: Int): Float {
        var x = n * 374_761_393 + 668_265_263
        x = (x xor (x ushr 13)) * 1_274_126_177
        return ((x xor (x ushr 16)) and 0xFFFF) / 65_535f
    }

    // ---- Weight. ----

    const val FALL_MS = 140L
    /** A word lands on the kick beside it, at most this far from where it is sung. */
    const val KICK_REACH_MS = 180L

    /** How high over its place a word is, 1 at the top, [untilMs] before it lands. */
    fun above(untilMs: Long): Float = (untilMs / FALL_MS.toFloat()).coerceIn(0f, 1f).let { 1f - (1f - it) * (1f - it) }

    /** How tall it is after it has landed: it gives, and springs back. */
    fun squash(sinceMs: Long): Float = if (sinceMs < 0L) 1.15f else (sinceMs / 1_000f).let { 1f - exp(-it * 10f) * kotlin.math.cos(it * 28f) * 0.3f }

    // ---- The window. ----

    const val OPEN_MS = 130L
    private const val DIVE_MS = 700L

    /** What is known of a window at one moment: [black] how much of the page is, [size] of the word, [dive] 0..1 into its letter. */
    data class Window(val black: Float, val size: Float, val dive: Float)

    fun window(w: Word, outMs: Long, atMs: Long): Window? {
        if (atMs < w.fromMs || atMs >= outMs) return null
        val dive = ((atMs - (outMs - DIVE_MS)) / DIVE_MS.toFloat()).coerceIn(0f, 1f)
        return Window(((atMs - w.fromMs) / OPEN_MS.toFloat()).coerceIn(0f, 1f), 0.74f + 0.36f * smooth(FanartShowRules.sung(w, atMs)), dive)
    }

    /** How bright the picture is under a window, 0 as dark as always, 1 as it is: only once the page is black, and back slowly. */
    fun windowLight(w: Word, outMs: Long, atMs: Long): Float = when {
        atMs < w.fromMs + OPEN_MS -> 0f
        atMs < outMs -> 1f
        else -> 1f - smooth((atMs - outMs) / 500f)
    }

    /** Letters with an upright on their left: the way through a word goes into it, and it fills the page. */
    fun wayThrough(text: String): Int? = text.indices.firstOrNull { text[it] in "bhklmnpruBDEFHIKLMNPR" }

    // ---- The portrait. ----

    const val CELL_WIDE = 11f
    const val CELL_HIGH = 15f
    private const val WRITTEN = 0.56f

    /** How many of [all] letters are written: one at a time first, and faster and faster. */
    fun written(through: Float, all: Int): Float {
        val k = ln(all / 6f + 1f)
        return (6f * exp(k * (through / WRITTEN).coerceIn(0f, 1f)) - 6f).coerceIn(0f, all.toFloat())
    }

    /** 0: every letter is as bright as the next; 1: each has the light of the picture under it. */
    fun shaded(through: Float): Float = smooth((through - 0.26f) / 0.24f)

    /** 0 the words, 1 the photograph. */
    fun photo(through: Float): Float = smooth((through - 0.76f) / 0.14f)

    /** The light of a picture, spread so that a dark one can be seen in letters too. */
    fun levels(light: FloatArray): FloatArray {
        if (light.isEmpty()) return light
        val sorted = light.sortedArray()
        val low = sorted[sorted.size * 3 / 100]
        val high = maxOf(low + 0.08f, sorted[(sorted.size - 1) * 985 / 1_000])
        return FloatArray(light.size) { 0.04f + 0.96f * ((light[it] - low) / (high - low)).coerceIn(0f, 1f).pow(0.8f) }
    }

    fun smooth(x: Float): Float = x.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
}

