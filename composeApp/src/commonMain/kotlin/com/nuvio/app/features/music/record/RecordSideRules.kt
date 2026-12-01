// FORK (Spyder): Nick's Side A, side B, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.record

import com.nuvio.app.features.music.MusicTrack
import kotlin.math.abs

/** fork:side-a-side-b - one side of the record: its letter and the album's track indices on it, in order. */
data class RecordSide(val letter: Char, val trackIndices: List<Int>)

/** The album cut into sides; [fromVinyl] is true when the sides came from a real vinyl release, false for [RecordSideRules.split]. */
data class RecordSides(val sides: List<RecordSide>, val fromVinyl: Boolean)

/** A record on the platter: which side plays ([side], an index into [RecordSides.sides]) and whether it waits to be turned over. */
data class RecordPlayState(val sides: RecordSides, val side: Int = 0, val awaitingFlip: Boolean = false)

/** A MusicBrainz vinyl track: [sideLetter] from its number ("B3" -> 'B', null when none); [medium] is the LP, from 1. */
data class MbVinylTrack(val sideLetter: Char?, val medium: Int, val title: String, val lengthMs: Long?)

/** fork:side-a-side-b - pure rules: which tracks go on which side, where the record stops, and the label's line. */
object RecordSideRules {

    /**
     * Sides from a vinyl release's track list, or null when they can't be trusted: an empty list, a track without a
     * side letter, an album track that can't be matched, or sides that would not play in the album's order.
     * Tracks are matched by order when the counts agree, else by normalised title.
     */
    fun fromVinyl(vinyl: List<MbVinylTrack>, album: List<MusicTrack>): RecordSides? {
        if (vinyl.isEmpty() || album.isEmpty()) return null
        if (vinyl.any { it.sideLetter == null }) return null
        val letters: List<Char> = if (vinyl.size == album.size) {
            vinyl.map { it.sideLetter!!.uppercaseChar() }
        } else {
            val used = BooleanArray(vinyl.size)
            val keys = vinyl.map { normalise(it.title) }
            album.map { track ->
                val key = normalise(track.title)
                if (key.isEmpty()) return null
                val at = keys.indices.firstOrNull { !used[it] && keys[it] == key } ?: return null
                used[at] = true
                vinyl[at].sideLetter!!.uppercaseChar()
            }
        }
        // The player plays the album in order, so each side must be one run and the letters must only go up.
        for (i in 1 until letters.size) if (letters[i] < letters[i - 1]) return null
        val sides = letters.indices.groupBy { letters[it] }.map { (letter, indices) -> RecordSide(letter, indices) }
        return RecordSides(sides, fromVinyl = true)
    }

    /** The fallback: two sides, broken where the running durationSeconds ends nearest half; one track, one side. */
    fun split(album: List<MusicTrack>): RecordSides {
        val n = album.size
        if (n == 0) return RecordSides(emptyList(), fromVinyl = false)
        if (n == 1) return RecordSides(listOf(RecordSide('A', listOf(0))), fromVinyl = false)
        val total = album.sumOf { it.durationSeconds.coerceAtLeast(0).toLong() }
        val breakAt = if (total <= 0L) {
            (n + 1) / 2 - 1
        } else {
            var best = 0; var bestGap = Long.MAX_VALUE; var running = 0L
            for (k in 0 until n - 1) {
                running += album[k].durationSeconds.coerceAtLeast(0)
                val gap = abs(2 * running - total)
                if (gap < bestGap) { bestGap = gap; best = k }
            }
            best
        }
        return RecordSides(
            listOf(RecordSide('A', (0..breakAt).toList()), RecordSide('B', (breakAt + 1 until n).toList())),
            fromVinyl = false,
        )
    }

    fun sidesFor(vinyl: List<MbVinylTrack>?, album: List<MusicTrack>): RecordSides =
        vinyl?.let { fromVinyl(it, album) } ?: split(album)

    /** The index of the side [trackIndex] is on, or null when it is on none. */
    fun sideOf(sides: RecordSides, trackIndex: Int): Int? =
        sides.sides.indexOfFirst { trackIndex in it.trackIndices }.takeIf { it >= 0 }

    /** True when [trackIndex] is the last track of a side that is not the last side: the record stops to be turned over. */
    fun breakAfter(sides: RecordSides, trackIndex: Int): Boolean {
        val side = sideOf(sides, trackIndex) ?: return false
        return side < sides.sides.lastIndex && sides.sides[side].trackIndices.last() == trackIndex
    }

    /** The label's line, "SIDE A · 1. Track name", numbered within the side; just [title] when the track is on no side. */
    fun labelText(sides: RecordSides, trackIndex: Int, title: String): String {
        val side = sideOf(sides, trackIndex)?.let { sides.sides[it] } ?: return title
        return "SIDE ${side.letter} · ${side.trackIndices.indexOf(trackIndex) + 1}. $title"
    }

    /** Lower case letters and digits only, with "(...)" and "[...]" dropped: "Song (2011 Remaster)" -> "song". */
    internal fun normalise(title: String): String =
        title.replace(Regex("""\([^)]*\)|\[[^\]]*]"""), "")
            .lowercase()
            .filter { it.isLetterOrDigit() }
}
