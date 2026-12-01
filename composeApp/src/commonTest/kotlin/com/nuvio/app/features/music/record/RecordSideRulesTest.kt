// FORK (Spyder): Nick's Side A, side B, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.record

import com.nuvio.app.features.music.MusicTrack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecordSideRulesTest {
    private fun track(title: String, seconds: Int = 200, n: Int = 1) = MusicTrack("v$title", title, emptyList(), seconds, n, true)
    private fun album(vararg titles: String) = titles.mapIndexed { i, t -> track(t, n = i + 1) }
    private fun vinyl(side: Char?, title: String, medium: Int = 1) = MbVinylTrack(side, medium, title, 200_000L)

    @Test
    fun oneLpAlbumSplitsIntoAAndB() {
        val tracks = album("One", "Two", "Three", "Four", "Five")
        val lp = listOf(vinyl('A', "One"), vinyl('A', "Two"), vinyl('A', "Three"), vinyl('B', "Four"), vinyl('B', "Five"))
        val sides = assertNotNull(RecordSideRules.fromVinyl(lp, tracks))
        assertTrue(sides.fromVinyl)
        assertEquals(listOf(RecordSide('A', listOf(0, 1, 2)), RecordSide('B', listOf(3, 4))), sides.sides)
    }

    @Test
    fun twoLpAlbumHasFourSides() {
        val tracks = album("a", "b", "c", "d", "e", "f", "g", "h")
        val lp = listOf(
            vinyl('A', "a"), vinyl('A', "b"), vinyl('B', "c"), vinyl('B', "d"),
            vinyl('C', "e", 2), vinyl('C', "f", 2), vinyl('d', "g", 2), vinyl('D', "h", 2),
        )
        val sides = assertNotNull(RecordSideRules.fromVinyl(lp, tracks))
        assertEquals(listOf('A', 'B', 'C', 'D'), sides.sides.map { it.letter })
        assertEquals(listOf(listOf(0, 1), listOf(2, 3), listOf(4, 5), listOf(6, 7)), sides.sides.map { it.trackIndices })
    }

    @Test
    fun titlesMatchWhenTheCountsDiffer() {
        // The vinyl has a bonus track the album lacks; titles differ by case, punctuation and a remaster tag.
        val tracks = album("Hello, World (2011 Remaster)", "Second Song", "Third")
        val lp = listOf(vinyl('A', "hello world"), vinyl('A', "Second song"), vinyl('B', "Vinyl-only bonus"), vinyl('B', "THIRD"))
        val sides = assertNotNull(RecordSideRules.fromVinyl(lp, tracks))
        assertEquals(listOf(RecordSide('A', listOf(0, 1)), RecordSide('B', listOf(2))), sides.sides)
    }

    @Test
    fun unmatchedVinylFallsBackToSplit() {
        val tracks = album("One", "Two", "Three", "Four")
        val unmatched = listOf(vinyl('A', "Other"), vinyl('B', "Thing"), vinyl('B', "Else"))
        assertNull(RecordSideRules.fromVinyl(unmatched, tracks))
        val noLetters = tracks.map { vinyl(null, it.title) }
        assertNull(RecordSideRules.fromVinyl(noLetters, tracks))
        assertNull(RecordSideRules.fromVinyl(emptyList(), tracks))
        val sides = RecordSideRules.sidesFor(unmatched, tracks)
        assertFalse(sides.fromVinyl)
        assertEquals(RecordSideRules.split(tracks), sides)
        assertEquals(RecordSideRules.split(tracks), RecordSideRules.sidesFor(null, tracks))
    }

    @Test
    fun splitBreaksNearestHalfByDuration() {
        // 600 s total, running totals 100, 200, 500: 200 is nearest half (300), so the break is after the second track.
        val tracks = listOf(track("a", 100), track("b", 100), track("c", 300), track("d", 100))
        val sides = RecordSideRules.split(tracks)
        assertEquals(listOf(RecordSide('A', listOf(0, 1)), RecordSide('B', listOf(2, 3))), sides.sides)
        // A long opener still leaves at least one track on side B.
        val long = listOf(track("a", 3000), track("b", 100))
        assertEquals(listOf(listOf(0), listOf(1)), RecordSideRules.split(long).sides.map { it.trackIndices })
        // Unknown durations split by count.
        val zero = listOf(track("a", 0), track("b", 0), track("c", 0))
        assertEquals(listOf(listOf(0, 1), listOf(2)), RecordSideRules.split(zero).sides.map { it.trackIndices })
    }

    @Test
    fun oneTrackAlbumHasOneSideAndNoBreak() {
        val sides = RecordSideRules.split(listOf(track("Only")))
        assertEquals(listOf(RecordSide('A', listOf(0))), sides.sides)
        assertFalse(RecordSideRules.breakAfter(sides, 0))
        assertTrue(RecordSideRules.split(emptyList()).sides.isEmpty())
    }

    @Test
    fun breakAfterOnlyAtTheEndOfASideThatIsNotTheLast() {
        val sides = RecordSides(listOf(RecordSide('A', listOf(0, 1)), RecordSide('B', listOf(2, 3))), fromVinyl = true)
        assertEquals(listOf(false, true, false, false), (0..3).map { RecordSideRules.breakAfter(sides, it) })
        assertFalse(RecordSideRules.breakAfter(sides, 9))
        assertEquals(1, RecordSideRules.sideOf(sides, 3))
        assertNull(RecordSideRules.sideOf(sides, 9))
    }

    @Test
    fun labelTextNumbersWithinTheSide() {
        val sides = RecordSides(listOf(RecordSide('A', listOf(0, 1)), RecordSide('B', listOf(2, 3))), fromVinyl = false)
        assertEquals("SIDE A · 1. Opener", RecordSideRules.labelText(sides, 0, "Opener"))
        assertEquals("SIDE B · 2. Closer", RecordSideRules.labelText(sides, 3, "Closer"))
        assertEquals("Stray", RecordSideRules.labelText(sides, 7, "Stray"))
    }
}
