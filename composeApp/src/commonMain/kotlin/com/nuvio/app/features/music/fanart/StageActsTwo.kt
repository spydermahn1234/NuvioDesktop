// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.MusicPlayer
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.FanartShowRules.Word
import com.nuvio.app.features.music.library.CreditsStorage
import com.nuvio.app.features.music.library.MusicPlayLog

/** fork:two-voices - two singers fight for the page: the slash gives room to the one who sings. The pure part. */
internal object DuelRules {
    /** Line by line: 0 the first voice, 1 the second, 2 both. Null: there is only one, or nobody knows. [second]: what the AI said. */
    fun voices(lines: List<LyricLine>, second: Set<Int>): List<Int>? {
        val sung = lines.filter { it.text.isNotBlank() }
        val named = sung.mapNotNull { it.singer }.distinct().filter { it != ALL }
        if (named.size >= 2) return sung.map { l -> when (l.singer) { ALL -> 2; null, named[0] -> 0; else -> 1 } }
        return if (second.isEmpty()) null else sung.indices.map { if (it in second) 1 else 0 }
    }

    /** What Apple's lyrics call everybody together. */
    private const val ALL = "v1000"
    private const val NEAR = 4
    private const val LEAST_SWITCHES = 2
    private const val MOST_WORDS = 12

    /** Which of the lines ([scenes] by [lines]) are fought over: where the voice changes, and soon changes again. */
    fun lines(scenes: List<Scene>, lines: List<Int>, voices: List<Int>): Set<Int> {
        val n = minOf(lines.size, voices.size)
        val switches = (1 until n).filter { voices[it] != voices[it - 1] }
        val out = HashSet<Int>()
        var from = 0
        while (from < switches.size) {
            var to = from
            while (to + 1 < switches.size && switches[to + 1] - switches[to] <= NEAR) to++
            // A second voice that sings everything from here on is no fight.
            if (to - from + 1 >= LEAST_SWITCHES) {
                val end = (switches[to] until n).takeWhile { voices[it] == voices[switches[to]] }.take(2).last()
                for (k in switches[from] - 1..end) if (scenes[lines[k]].words.size <= MOST_WORDS) out += lines[k]
            }
            from = to + 1
        }
        return out
    }

    /** Where the slash stands, in the page's units, when a voice has the page. */
    fun place(voice: Int): Float = when (voice) { 0 -> 1_430f; 1 -> 490f; else -> PAGE / 2f }
    const val AWAY = -330f
    private const val MOVE_MS = 450f

    /** Every move of the slash: when, and where to. */
    fun moves(scenes: List<Scene>, acts: List<FanartDirector.Act>, voiceOf: (Int) -> Int): List<Pair<Long, Float>> = buildList {
        for (i in scenes.indices) if (acts[i] == FanartDirector.Act.Duel) {
            add(scenes[i].inMs to place(voiceOf(i)))
            if (acts.getOrNull(i + 1) != FanartDirector.Act.Duel) add(scenes[i].outMs to AWAY)
        }
    }

    /** Where it is at [atMs]; null while nobody fights. */
    fun edge(moves: List<Pair<Long, Float>>, atMs: Long): Float? {
        val i = moves.indexOfLast { it.first <= atMs }
        if (i < 0) return null
        val x = 1f - ((atMs - moves[i].first) / MOVE_MS).coerceIn(0f, 1f)
        val before = moves.getOrNull(i - 1)?.second ?: AWAY
        val at = before + (moves[i].second - before) * (1f - x * x * x)
        return at.takeIf { it > AWAY + 1f }
    }

    /** [widths] of words at size 1 in rows no wider than [room]: the largest they can be, and which words are in which row. */
    fun rows(widths: List<Float>, room: Float, high: Float, most: Float): Pair<Float, List<IntRange>> {
        var best = 0f to listOf(widths.indices)
        for (count in 1..minOf(4, widths.size)) {
            val share = (widths.sum() + FanartShowRules.GAP * (widths.size - 1)) / count
            val rows = ArrayList<IntRange>()
            var from = 0
            var wide = 0f
            for (i in widths.indices) {
                if (i > from && wide + widths[i] / 2f > share && rows.size < count - 1) { rows += from until i; from = i; wide = 0f }
                wide += widths[i] + FanartShowRules.GAP
            }
            rows += from until widths.size
            val widest = rows.maxOf { r -> r.sumOf { widths[it].toDouble() }.toFloat() + FanartShowRules.GAP * (r.last - r.first) }
            val size = minOf(room / widest, high / (rows.size * LEAD), most)
            if (size > best.first) best = size to rows
        }
        return best
    }

    const val LEAD = 0.88f
}

/** fork:it-remembers - what this song has been to the person: [plays] of it, and the places they went back to hear again. */
internal class SongMemory(val plays: Int, private val again: List<LongRange>) {
    /** The line they go back to most; at first the one the song itself repeats most. Null while the song is new. */
    fun loved(scenes: List<Scene>): Set<Int> {
        if (plays < KNOWN) return emptySet()
        val lines = scenes.indices.filter { scenes[it].kind == Kind.Line && scenes[it].words.size in 1..MOST_WORDS }
        fun text(i: Int) = scenes[i].words.joinToString(" ") { it.text }.lowercase().filter { it.isLetterOrDigit() || it == ' ' }
        val heard = lines.groupBy(::text).mapValues { (_, at) -> at.sumOf { i -> again.count { r -> scenes[i].words.first().fromMs in r } } }
        val most = heard.maxByOrNull { it.value }?.takeIf { it.value >= 2 }?.key
            ?: lines.groupBy(::text).filter { it.value.size >= 3 }.maxByOrNull { it.value.size * 100 - it.key.length }?.key ?: return emptySet()
        // The last time it comes first: that is where a song has earned it. More of them as it is played more.
        return lines.filter { text(it) == most }.reversed().filterIndexed { n, _ -> n % 2 == 0 }.take(if (plays >= OLD) 3 else 1).toSet()
    }

    companion object {
        const val KNOWN = 10
        const val OLD = 30
        private const val MOST_WORDS = 7
        val NEW = SongMemory(0, emptyList())
    }
}

/** fork:it-remembers - keeps where somebody went back in a song. The plays are the play log's. */
internal object StageMemory {
    private const val MOST = 60
    private const val BACK_MS = 2_000L

    private fun norm(s: String?) = s.orEmpty().lowercase().filter { it.isLetterOrDigit() }
    private fun key(title: String, artist: String?) = "again1|${norm(artist)}|${norm(title)}"

    fun of(title: String, artist: String?): SongMemory {
        val plays = MusicPlayLog.entries.value.count { norm(it.title) == norm(title) && (artist.isNullOrBlank() || norm(it.artist) == norm(artist)) }
        return SongMemory(plays, decode(CreditsStorage.get(key(title, artist))))
    }

    fun decode(kept: String?): List<LongRange> = kept.orEmpty().split(',').mapNotNull { p ->
        val a = p.substringBefore('-').toLongOrNull() ?: return@mapNotNull null
        val b = p.substringAfter('-', "").toLongOrNull() ?: return@mapNotNull null
        if (b > a) a..b else null
    }

    fun encode(all: List<LongRange>): String = all.takeLast(MOST).joinToString(",") { "${it.first}-${it.last}" }

    /** For the life of the app: a jump back within a song is somebody who wants to hear that again. */
    suspend fun run(player: MusicPlayer) {
        var load = -1L
        var before = 0L
        player.state.collect { s ->
            val at = s.positionMs
            if (s.loadId == load && s.isPlaying && before - at in BACK_MS..90_000L && at > 1_500L) s.track?.let { t ->
                val key = key(t.title, t.artists.firstOrNull()?.name ?: s.album?.artists?.firstOrNull()?.name)
                CreditsStorage.put(key, encode(decode(CreditsStorage.get(key)) + listOf(at..before)))
            }
            load = s.loadId
            before = at
        }
    }
}

/**
 * fork:album-film - an album played in its order is one film: song [number] of [of]. [follows]: another song comes after this one, and
 * its last word opens it; without one the album itself is the end. [songs]: every song of it and its length in seconds.
 */
internal data class AlbumFilm(val number: Int, val of: Int, val follows: Boolean, val songs: List<Pair<String, Int>>)

internal object FilmRules {
    private const val END_MS = 4_600L
    private const val LEAST_MS = 3_200L
    private const val ALBUM_MS = 6_500L
    private const val HOLE = "abdegopqABDOPQR0689"

    /** When the end of the song begins, for a song of [durationMs]: after its last word has gone. Null: it is sung to its end. */
    fun ending(scenes: List<Scene>, durationMs: Long, film: AlbumFilm?): Long? {
        if (film == null || durationMs < 45_000L) return null
        val last = scenes.lastOrNull { it.kind == Kind.Line } ?: return null
        val from = maxOf(durationMs - if (film.follows) END_MS else ALBUM_MS, last.outMs + 200L)
        return from.takeIf { durationMs - it >= LEAST_MS }
    }

    /** The word the next song is seen through: the last that is long enough to be read and has an opening in it. */
    fun word(scenes: List<Scene>): String? {
        val words = scenes.lastOrNull { it.kind == Kind.Line }?.words.orEmpty().map { w -> w.text.trim { !it.isLetterOrDigit() } }.filter { it.length in 2..10 }
        return words.lastOrNull { w -> w.length >= 3 && w.any { it in HOLE } } ?: words.lastOrNull()
    }

    fun window(word: String, fromMs: Long, durationMs: Long): Word = Word(word, fromMs, fromMs + (durationMs - fromMs) / 2)
}

/** fork:album-film - for each of [videoIds], how loud it is in [parts] steps, 0..1; null for a song that has not been read yet. */
internal expect fun albumLoudness(videoIds: List<String>, parts: Int): List<FloatArray?>
