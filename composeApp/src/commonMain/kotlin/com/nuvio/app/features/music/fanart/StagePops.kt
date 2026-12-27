// FORK UI (Spyder): Nick's pop-ups on the Stage, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import co.touchlab.kermit.Logger
import com.nuvio.app.features.discover.DiscoverAiClient
import com.nuvio.app.features.discover.DiscoverAiPromptText
import com.nuvio.app.features.discover.DiscoverAiSettingsRepository
import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.genius.GeniusLines
import com.nuvio.app.features.music.genius.GeniusLink
import com.nuvio.app.features.music.genius.GeniusParse
import com.nuvio.app.features.music.genius.GeniusSong
import com.nuvio.app.features.music.library.CreditsStorage
import kotlin.math.sin
import kotlin.math.PI
import kotlin.math.exp
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/*
 * fork:pop-ups - facts about the song that pop up over the Stage while it plays, one short sentence each, as music television
 * did in the nineties (Nick, Dec 27 2026). What they say is from Genius (music/genius). The person's own AI makes the long
 * explanations short, once a song; without an AI the first sentence has to do. A bubble about a line comes with that line,
 * the others where nobody sings.
 */
internal enum class PopKind { Meaning, Artist, Story, Sample, Credit }

/** One bubble. [line]: the sung line it is about, from 0. */
internal data class StagePop(val text: String, val kind: PopKind, val line: Int? = null)

/** When it is on the page, and in which of the four [corner]s. */
internal data class TimedPop(val pop: StagePop, val fromMs: Long, val toMs: Long, val corner: Int)

/** One row of the Stage's Story page. */
internal data class StoryRow(val title: String, val fact: String, val text: String, val atMs: Long? = null, val link: GeniusLink? = null)

internal object PopRules {
    /** Three rows of a bubble. */
    const val MOST_CHARS = 125
    private const val FIRST_MS = 5_000L
    private const val END_MS = 12_000L
    /** From one bubble to the next. */
    private const val STEP_MS = 12_000L
    private const val REST_MS = 2_000L
    private const val AFTER_LINE_MS = 300L
    /** A bubble may be this much late for its line. */
    private const val LATE_MS = 4_000L
    /** Left low, right high, right low, left high. */
    const val CORNERS = 4

    fun stayMs(text: String): Long = (2_200L + 62L * text.length).coerceIn(4_000L, 9_500L)

    private val SENTENCE = Regex("(?<=[.!?…][\"”’')]?)\\s+(?=[\\p{Lu}\\p{N}\"“‘'(])")

    /** As many whole sentences from the beginning as a bubble takes; null when the first one is too long already. */
    fun shorten(text: String, most: Int = MOST_CHARS): String? {
        var out = ""
        for (s in sentences(text)) {
            val next = if (out.isEmpty()) s else "$out $s"
            if (next.length > most) break
            out = next
        }
        return out.takeIf { it.length >= 12 }
    }

    private fun sentences(text: String) = text.replace(Regex("\\s+"), " ").trim().split(SENTENCE).filter { it.isNotBlank() }

    private fun names(all: List<String>, most: Int = 3): String {
        val some = all.take(most)
        return if (all.size > most) some.joinToString(", ") + " and ${all.size - most} more" else if (some.size < 2) some.joinToString() else some.dropLast(1).joinToString(", ") + " and " + some.last()
    }

    /** What there is to say about the song itself, the best first. */
    fun facts(song: GeniusSong): List<StagePop> = buildList {
        for (how in GeniusLink.Tie.entries) {
            val all = song.links.filter { it.how == how }
            val out = how == GeniusLink.Tie.Samples || how == GeniusLink.Tie.Interpolates || how == GeniusLink.Tie.CoverOf || how == GeniusLink.Tie.RemixOf
            all.take(if (out) 3 else 1).forEach { l ->
                val more = all.size - 1
                add(StagePop("${how.said} “${l.title}” by ${l.artist}" + (if (!out && more > 0) ", and $more more" else "") + ".", PopKind.Sample))
            }
        }
        sentences(song.about).filter { it.length in 25..MOST_CHARS }.take(5).forEach { add(StagePop(it, PopKind.Story)) }
        val same = song.writers.isNotEmpty() && song.writers.toSet() == song.producers.toSet()
        if (same) add(StagePop("Written and produced by ${names(song.writers)}.", PopKind.Credit))
        else {
            if (song.writers.isNotEmpty()) add(StagePop("Written by ${names(song.writers)}.", PopKind.Credit))
            if (song.producers.isNotEmpty()) add(StagePop("Produced by ${names(song.producers)}.", PopKind.Credit))
        }
        if (song.recordedAt.isNotBlank()) add(StagePop("Recorded at ${song.recordedAt}.", PopKind.Credit))
        if (song.released.isNotBlank()) add(StagePop("Released on ${song.released}.", PopKind.Credit))
    }.filter { it.text.length <= MOST_CHARS + 25 }.distinctBy { it.text }

    /** Without an AI: the first words of each explanation, the artist's own and the best liked before the others. */
    fun plain(song: GeniusSong, lines: List<String>): List<StagePop> =
        GeniusLines.explained(song, lines).sortedWith(compareByDescending<Pair<Int, com.nuvio.app.features.music.genius.GeniusNote>> { it.second.byArtist }.thenByDescending { it.second.votes })
            .mapNotNull { (line, n) -> shorten(n.text)?.let { StagePop(it, if (n.byArtist) PopKind.Artist else PopKind.Meaning, line) } } + facts(song)

    /** [pops] in time; the first ones have their place before the later ones. */
    fun schedule(pops: List<StagePop>, lines: List<LyricLine>, durationMs: Long): List<TimedPop> {
        val sung = lines.filter { it.text.isNotBlank() }
        val last = durationMs - END_MS
        val placed = ArrayList<Triple<Long, Long, StagePop>>()
        fun free(from: Long, to: Long) = from >= FIRST_MS && to <= last &&
            placed.none { (a, b, _) -> kotlin.math.abs(a - from) < STEP_MS || from < b + REST_MS && a < to + REST_MS }
        for (p in pops) {
            val at = p.line?.let { sung.getOrNull(it)?.timeMs } ?: continue
            val stay = stayMs(p.text)
            val from = (at + AFTER_LINE_MS..at + LATE_MS step 500L).firstOrNull { free(it, it + stay) } ?: continue
            placed += Triple(from, from + stay, p)
        }
        // The facts, over what is left of the song, and first of all where nobody sings.
        val facts = ArrayDeque(pops.filter { it.line == null })
        fun quiet(at: Long): Boolean {
            val i = sung.indexOfLast { it.timeMs <= at }
            val next = sung.getOrNull(i + 1)?.timeMs ?: Long.MAX_VALUE
            return next - at > 4_000L && (i < 0 || at - sung[i].timeMs > 5_000L)
        }
        val longest = facts.maxOfOrNull { stayMs(it.text) } ?: 0L
        val room = (FIRST_MS..maxOf(FIRST_MS, last) step 1_000L).filter { free(it, it + longest) }
        val slots = ArrayList<Long>()
        for (t in room.filter(::quiet) + room) if (slots.none { kotlin.math.abs(it - t) < longest + STEP_MS }) slots += t
        slots.sort()
        val use = if (slots.size <= facts.size) slots else facts.indices.map { slots[((it + 0.5f) * slots.size / facts.size).toInt()] }
        for (t in use) facts.removeFirstOrNull()?.let { placed += Triple(t, t + stayMs(it.text), it) }
        return placed.sortedBy { it.first }.mapIndexed { i, (from, to, p) -> TimedPop(p, from, to, i % CORNERS) }
    }

    /** [new] in place of [old] at [now]: what is on the page, or was, stays as it is. */
    fun swap(old: List<TimedPop>, new: List<TimedPop>, now: Long): List<TimedPop> {
        val kept = old.filter { it.fromMs <= now + 500L }
        val from = maxOf(now + 500L, (kept.lastOrNull()?.toMs ?: 0L) + REST_MS)
        val said = kept.map { it.pop.text }.toSet()
        return kept + new.filter { it.fromMs >= from && it.pop.text !in said }
    }

    /** The Story page: the explained lines in their order, then the other songs, then who made it. */
    fun story(song: GeniusSong, lines: List<LyricLine>): List<StoryRow> {
        val sung = lines.filter { it.text.isNotBlank() }
        val notes = GeniusLines.explained(song, sung.map { it.text }).map { (i, n) ->
            StoryRow(short(sung[i].text), if (n.byArtist) "by the artist" else FanartMusicRules.time(sung[i].timeMs), n.text, atMs = sung[i].timeMs)
        }
        // Where the words have no times, the explained pieces themselves.
        val loose = if (sung.isEmpty()) song.notes.map { StoryRow(short(it.fragment.lines().first()), if (it.byArtist) "by the artist" else "", it.text) } else emptyList()
        return buildList {
            if (song.about.isNotBlank()) add(StoryRow("The song", song.released, song.about))
            addAll(notes + loose)
            song.links.take(40).forEach { add(StoryRow(short(it.title), "${it.artist}, ${it.how.word}", "Press OK to play it.", link = it)) }
            val made = facts(song).filter { it.kind == PopKind.Credit }
            if (made.isNotEmpty()) add(StoryRow("Who made it", "", made.joinToString(" ") { it.text }))
        }
    }

    private fun short(s: String): String = s.trim().let { if (it.length <= 38) it else it.take(37).substringBeforeLast(' ').trimEnd(',', ' ') + "…" }

    // ---- The AI. ----

    const val SYSTEM =
        "You write the little bubbles that pop up over a music video with a fact in them, as music television did in the nineties: short, dry and a bit funny, " +
            "but always true. You use only what is given to you and add nothing you think you know. Reply with one JSON object and nothing else."

    fun prompt(song: GeniusSong, lines: List<String>): String = buildString {
        append("Song: ").append(song.title).append("\nArtist: ").append(song.artist)
        append("\n\nWrite one bubble for each explained line worth one, at most 14, and at most 8 about the song itself. Leave out what only repeats the line, guesses, and praise.\n")
        append("Each bubble: your own words, plain English, one or two short sentences, at most 100 characters in all. Never quote more than a few words of the lyrics.\n")
        append("kind is \"meaning\" for a line, \"story\" for how the song came to be, \"sample\" for its ties to other songs, \"credit\" for who made it. line is the number of the line, or 0 for one about the song.\n")
        append("Best ones first. Return {\"pops\": [{\"line\": 12, \"kind\": \"meaning\", \"text\": \"...\"}]}\n\nExplained lines:\n")
        GeniusLines.explained(song, lines).sortedByDescending { it.second.votes }.take(30).sortedBy { it.first }.forEach { (i, n) ->
            append(i + 1).append(". \"").append(lines[i].take(120)).append("\"").append(if (n.byArtist) " (the artist explains it) " else " ").append("means: ").append(n.text.take(500)).append('\n')
        }
        append("\nAbout the song: ").append(song.about.take(1_800)).append('\n')
        facts(song).filter { it.kind != PopKind.Story }.forEach { append("- ").append(it.text).append('\n') }
    }

    private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; isLenient = true }

    /** Null when it is no such answer. */
    fun parse(reply: String, song: GeniusSong, lines: List<String>): List<StagePop>? {
        val from = reply.indexOf('{').takeIf { it >= 0 } ?: return null
        val to = reply.lastIndexOf('}').takeIf { it > from } ?: return null
        val answer = runCatching { json.decodeFromString(Answer.serializer(), reply.substring(from, to + 1)) }.getOrNull() ?: return null
        val own = GeniusLines.explained(song, lines).filter { it.second.byArtist }.map { it.first }.toSet()
        return answer.pops.mapNotNull { p ->
            val text = p.text.replace(Regex("\\s+"), " ").trim().takeIf { it.length in 8..MOST_CHARS } ?: return@mapNotNull null
            val line = (p.line - 1).takeIf { it in lines.indices }
            val kind = if (line != null) { if (line in own) PopKind.Artist else PopKind.Meaning } else PopKind.entries.firstOrNull { it.name.equals(p.kind, ignoreCase = true) && it != PopKind.Meaning && it != PopKind.Artist } ?: PopKind.Story
            StagePop(text, kind, line)
        }.distinctBy { it.text }
    }

    @kotlinx.serialization.Serializable
    internal data class Answer(val pops: List<One>) {
        @kotlinx.serialization.Serializable
        internal data class One(val line: Int = 0, val kind: String = "", val text: String = "")
    }

    fun encode(pops: List<StagePop>): String = json.encodeToString(Answer.serializer(), Answer(pops.map { Answer.One((it.line ?: -1) + 1, it.kind.name, it.text) }))

    fun decode(kept: String): List<StagePop>? = runCatching { json.decodeFromString(Answer.serializer(), kept) }.getOrNull()?.pops?.map { p ->
        StagePop(p.text, PopKind.entries.firstOrNull { it.name == p.kind } ?: PopKind.Story, (p.line - 1).takeIf { it >= 0 })
    }

    /** Other words, or other explanations, are another question. */
    fun key(song: GeniusSong, lines: List<String>): String = "pops1|${song.id}|${song.notes.size}|${lines.joinToString("\n").hashCode()}"

    // ---- How it moves. ----

    /** How large it is [since] it came, 1 when it has settled: it shoots out, past its size, and comes back. */
    fun size(since: Long): Float = when {
        since <= 0L -> 0f
        since >= POP_MS -> 1f
        else -> (since / POP_MS.toFloat()).let { t -> 1f - exp(-6f * t) * kotlin.math.cos(t * 3f * PI.toFloat()) }
    }

    const val POP_MS = 520L
    const val LEAVE_MS = 160L
}

/** The short ones an AI has written, kept for good. */
internal object StagePopWriter {
    private val log = Logger.withTag("StagePops")
    private val lock = Mutex()
    private val failed = HashSet<String>()

    fun kept(song: GeniusSong, lines: List<String>): List<StagePop>? = CreditsStorage.get(PopRules.key(song, lines))?.let(PopRules::decode)

    /** Null: there is no AI, it gave no answer, or there is too little to write about. */
    suspend fun write(song: GeniusSong, lines: List<String>): List<StagePop>? = lock.withLock {
        val key = PopRules.key(song, lines)
        kept(song, lines)?.let { return@withLock it }
        val settings = DiscoverAiSettingsRepository.snapshot()
        if (key in failed || !settings.isConfigured || song.notes.isEmpty() && song.about.length < 80) return@withLock null
        val pops = DiscoverAiClient.complete(settings, DiscoverAiPromptText(PopRules.SYSTEM, PopRules.prompt(song, lines)))
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; log.w { "Nobody wrote the pop-ups of ${song.title}: $it" } }.getOrNull()?.let { PopRules.parse(it, song, lines) }
        if (pops.isNullOrEmpty()) {
            failed += key
            return@withLock null
        }
        log.i { "${song.title}: ${pops.size} pop-ups written, ${pops.count { it.line != null }} about a line" }
        CreditsStorage.put(key, PopRules.encode(pops))
        pops
    }
}

/** The plop, made here so that no sound file ships: a drop that rises in pitch, and the small one before it. 16-bit, one channel. */
internal object PopSynth {
    const val RATE = 44_100
    private const val PEAK = 0.34

    fun plop(): ShortArray {
        val out = DoubleArray(RATE * 200 / 1_000)
        drop(out, 0, 0.045, 520.0, 900.0, 0.35)
        drop(out, RATE * 60 / 1_000, 0.11, 260.0, 780.0, 1.0)
        val top = out.maxOf { kotlin.math.abs(it) }
        return ShortArray(out.size) { (out[it] / top * PEAK * Short.MAX_VALUE).toInt().toShort() }
    }

    private fun drop(out: DoubleArray, at: Int, seconds: Double, from: Double, to: Double, gain: Double) {
        val n = (seconds * RATE).toInt()
        var turn = 0.0
        for (i in 0 until n) {
            val t = i / n.toDouble()
            turn += 2 * PI * (from + (to - from) * t * t) / RATE
            val edge = minOf(1.0, i / (0.002 * RATE)) * minOf(1.0, (n - i) / (0.006 * RATE))
            if (at + i < out.size) out[at + i] += sin(turn) * exp(-3.2 * t) * edge * gain
        }
    }
}

/** Plays it once, [gain] 0..1, and returns at once; never throws. */
internal expect object PopSound {
    fun play(gain: Double)
}
