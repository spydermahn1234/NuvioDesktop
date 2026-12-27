package com.nuvio.app.features.music.visualiser
// FORK UI (Spyder): Nick's Now Playing stage, not in UmbraProjects. See CLAUDE.md.

import com.nuvio.app.features.music.LyricLine
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** fork:song-shape - the parts, the drops and the quiet stretches of a song made here: bars of 2 s, four beats each. */
class SongShapeTest {
    /** One letter a bar: q quiet and no drums, v a verse with a kick on every beat, c a loud chorus. */
    private fun map(song: String, complete: Boolean = true): TrackMap {
        val perBar = 2_000 / MAP_FRAME_MS
        val n = song.length * perBar
        val bands = ByteArray(n * MAP_BANDS)
        val level = ByteArray(n)
        val onsets = ByteArray(n)
        for (f in 0 until n) {
            val kind = song[f / perBar]
            level[f] = when (kind) { 'q' -> 110; 'v' -> 150; else -> 200 }.toByte()
            for (b in 0 until MAP_BANDS) bands[f * MAP_BANDS + b] = when { kind == 'q' -> if (b < 3) 20 else 90; kind == 'v' -> 140; else -> 210 }.toByte()
            if (kind != 'q' && f % (perBar / 4) == 0) onsets[f] = Onset.KICK.toByte()
        }
        val beats = song.length * 4
        val grid = BeatGrid(DoubleArray(beats) { it * 500.0 }, ByteArray(beats) { (it % 4).toByte() })
        return TrackMap(n, bands, level, level, level, onsets, grid, complete)
    }

    private fun near(expected: Long, actual: Long) = assertTrue(abs(expected - actual) <= 150, "$expected, not $actual")

    @Test
    fun everythingComesInAtTheDrop() {
        val shape = songShape(map("vvvvvvvvqqqqccccccccvvvvvvvv"), emptyList(), 56_000)
        assertEquals(1, shape.drops.size)
        near(24_000, shape.drops.single())
        assertTrue(shape.builds.single().last == 24_000L && shape.builds.single().first < 24_000L)
        assertEquals(1, shape.quiet.size)
        near(16_000, shape.quiet.single().first)
    }

    @Test
    fun aSongThatIsTheSameAllThroughHasNoDrop() {
        val shape = songShape(map("v".repeat(30)), emptyList(), 60_000)
        assertEquals(emptyList(), shape.drops)
        assertEquals(emptyList(), shape.quiet)
    }

    @Test
    fun aChorusBeginsWhereTheSoundChangesNotWhereItsFirstWordIs() {
        // The hook begins a second and a half late in the bar where the chorus came in, at 24 s.
        fun hook(from: Long) = listOf(LyricLine(from, "hold the light for me"), LyricLine(from + 4_000, "hold the light for me"), LyricLine(from + 8_000, "hold the light for me"))
        val lines = listOf(LyricLine(2_000, "low water by the door"), LyricLine(8_000, "a boat without a name"), LyricLine(14_000, "somebody counts the stairs"), LyricLine(20_000, "and nobody goes home")) +
            hook(25_500) + listOf(LyricLine(42_000, "the wire hums all night"), LyricLine(48_000, "a kettle and a chair"), LyricLine(54_000, "the paper turns to grey")) + hook(65_500)
        val parts = songShape(map("vvvvvvvvvvvvccccccccvvvvvvvvvvvvcccccccc"), lines, 80_000).parts
        val chorus = parts.filter { it.kind == SectionKind.Chorus }
        assertEquals(2, chorus.size)
        near(24_000, chorus[0].startMs)
        near(64_000, chorus[1].startMs)
        parts.zipWithNext().forEach { (a, b) -> assertEquals(a.endMs, b.startMs) }
    }

    @Test
    fun halfAMapChangesNothing() {
        val lines = listOf(LyricLine(5_000, "low water by the door"), LyricLine(9_000, "a boat without a name"))
        assertEquals(songSections(lines, 40_000), songShape(map("vvvvvvvvqqqqcccccccc", complete = false), lines, 40_000).parts)
        assertEquals(songSections(lines, 40_000), songShape(null, lines, 40_000).parts)
    }
}
