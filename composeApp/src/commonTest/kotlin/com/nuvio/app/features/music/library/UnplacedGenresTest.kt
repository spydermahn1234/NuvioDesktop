package com.nuvio.app.features.music.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UnplacedGenresTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 1_000_000_000_000L

    private fun artist(
        id: String,
        name: String = id,
        genres: List<String> = emptyList(),
        sources: List<String> = emptyList(),
        releases: List<LibraryRelease> = emptyList(),
        foundVia: String? = null,
    ) = LibraryArtist(id = id, name = name, genres = genres, sources = sources, releases = releases, foundVia = foundVia)

    private fun release(title: String, vararg genres: String) =
        LibraryRelease(key = title, title = title, kind = ReleaseKind.Album, genres = genres.toList())

    // region backoff

    @Test
    fun retryDelayGrowsThreeSevenFourteenDaysAndStaysThere() {
        assertEquals(0L, tagRetryDelayMs(0))
        assertEquals(3 * day, tagRetryDelayMs(1))
        assertEquals(7 * day, tagRetryDelayMs(2))
        assertEquals(14 * day, tagRetryDelayMs(3))
        assertEquals(14 * day, tagRetryDelayMs(9))
    }

    @Test
    fun aReliableEmptyLookupIsRecordedAndWaitedOut() {
        val missed = artist("x").withTagCheck(now, reliable = true)
        assertEquals(1, missed.tagMisses)
        assertEquals(now, missed.tagsCheckedAtEpochMs)
        assertEquals(3 * day, missed.retryTagsInMs(now))
        assertEquals(day, missed.retryTagsInMs(now + 2 * day))
        assertTrue(missed.canRetryTags(now + 3 * day))
        assertFalse(missed.canRetryTags(now + 3 * day - 1))
    }

    @Test
    fun anOutageIsNotAMiss() {
        val after = artist("x").withTagCheck(now, reliable = false)
        assertEquals(0, after.tagMisses)
        assertTrue(after.canRetryTags(now))
    }

    @Test
    fun aSecondLookupInsideTheWaitDoesNotMakeTheWaitLonger() {
        val first = artist("x").withTagCheck(now, reliable = true)
        assertEquals(first, first.withTagCheck(now + day, reliable = true))
        val second = first.withTagCheck(now + 3 * day, reliable = true)
        assertEquals(2, second.tagMisses)
        assertEquals(7 * day, second.retryTagsInMs(now + 3 * day))
    }

    @Test
    fun findingGenresClearsTheRecord() {
        val missed = artist("x").withTagCheck(now, reliable = true)
        val found = missed.copy(genres = listOf("uk garage")).withTagCheck(now + 5 * day, reliable = true)
        assertEquals(0, found.tagMisses)
        assertEquals(0L, found.tagsCheckedAtEpochMs)
        assertTrue(found.canRetryTags(now + 5 * day))
    }

    @Test
    fun aClockSetBackCannotLockTheRetryForLongerThanOneDelay() {
        val missed = artist("x").withTagCheck(now, reliable = true)
        assertEquals(3 * day, missed.retryTagsInMs(now - 400 * day))
    }

    @Test
    fun aMusicBrainzAnswerOrANamesakeVerdictIsReliable() {
        assertTrue(artist("x", sources = listOf("MusicBrainz")).lookupWasReliable())
        assertTrue(artist("x").copy(channelMismatch = true).lookupWasReliable())
        assertFalse(artist("x", sources = listOf("Deezer")).lookupWasReliable())
    }

    // endregion

    // region choosing

    @Test
    fun typedGenresAreCleanedDeduplicatedAndCapped() {
        assertEquals(listOf("uk garage", "bassline"), parseGenreInput("UK Garage, bassline; Bassline"))
        assertEquals(3, parseGenreInput("jazz, funk, soul, house, techno").size)
        assertTrue(parseGenreInput("  , ;").isEmpty())
    }

    @Test
    fun aPickedGenreLeadsAndIsNotRepeated() {
        val once = withManualGenre(listOf("jazz"), "bassline")
        assertEquals(listOf("bassline", "jazz"), once)
        assertEquals(once, withManualGenre(once, "Bassline"))
        assertEquals(listOf("jazz", "bassline"), withManualGenre(once, "jazz"))
        assertEquals(listOf("jazz"), withManualGenre(listOf("jazz"), "  "))
    }

    @Test
    fun typedTextAddsInFrontOrChangesNothing() {
        assertEquals(listOf("funk", "soul", "jazz"), withManualGenres(listOf("jazz"), "funk, soul"))
        assertEquals(listOf("jazz"), withManualGenres(listOf("jazz"), " ; "))
    }

    @Test
    fun aChosenGenreGivesAnUnplacedArtistAPlaceAndMovesTheKey() {
        val library = listOf(
            artist("a1", genres = listOf("shoegaze")),
            artist("a2", genres = listOf("shoegaze")),
            artist("a3", genres = listOf("shoegaze")),
            artist("n1"),
        )
        assertEquals(listOf("n1"), buildConstellationGraph(library).untagged.map { it.id })
        val chosen = library.map { if (it.id == "n1") it.copy(manualGenres = listOf("shoegaze")) else it }
        val graph = buildConstellationGraph(chosen)
        assertTrue(graph.untagged.isEmpty())
        assertTrue("n1" in graph.stars.map { it.id })
    }

    @Test
    fun aChosenGenreDoesNotCountAsALookupFinding() {
        val chosen = artist("n1").copy(manualGenres = listOf("shoegaze"))
        assertFalse(chosen.hasLookedUpGenres())
        assertEquals(1, chosen.withTagCheck(now, reliable = true).tagMisses)
    }

    // endregion

    // region suggesting

    // endregion
}
