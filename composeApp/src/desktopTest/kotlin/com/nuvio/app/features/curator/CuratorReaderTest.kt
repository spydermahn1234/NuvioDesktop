// FORK (Spyder): fork:curator, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.curator

import com.nuvio.app.features.curator.CuratorFixtures.answer
import com.nuvio.app.features.discover.DiscoverAiPromptText
import com.nuvio.app.features.discover.DiscoverAiProvider
import com.nuvio.app.features.discover.DiscoverAiSettings
import com.nuvio.app.features.underground.UgAlbum
import com.nuvio.app.features.underground.UgDraft
import com.nuvio.app.features.underground.UgIssueRules
import com.nuvio.app.features.underground.UgKind
import com.nuvio.app.features.underground.UgRef
import com.nuvio.app.features.underground.UgStop
import com.nuvio.app.features.underground.UndergroundCurator
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

/** The stops of a journey in The Underground as an issue. All works are made up. */
@OptIn(ExperimentalCoroutinesApi::class)
class CuratorReaderTest {
    private fun film(n: Int, kind: UgKind = UgKind.Film, genres: List<String> = emptyList()) = UgStop(UgRef(kind, "tmdb:$n", "Work $n", "19${70 + n}-02-01", genres = genres))
    private val band = UgStop(UgRef(UgKind.Artist, "deezer:7", "The Band"), UgAlbum("MPREb_1", "The Record", "1994", cover = "cover"))
    private val five = UgDraft("d", "  Doors  at night ", listOf(film(3), film(1, UgKind.Series), film(2, genres = listOf("Documentary")), band, film(4)))

    @Test
    fun theReaderIsThereAndTakesFourToEight() {
        // Another test may have taken it away; what counts is that it does not refuse a good issue.
        val reader = CuratorReader
        assertNull(UgIssueRules.problem(five, reader))
        assertEquals("The Curator needs 4 picks. Add 1 more", UgIssueRules.problem(five.copy(stops = five.stops.take(3)), reader))
        assertEquals("Choose a record for The Band", UgIssueRules.problem(five.copy(stops = five.stops.map { it.copy(album = null) }), reader))
        assertTrue(reader.asksItself)
        UndergroundCurator.reader?.let { assertSame<Any>(reader, it) }
    }

    @Test
    fun aStopIsTheSameWork() {
        val wish = assertNotNull(CuratorReader.wish(five))
        assertEquals("Doors at night", wish.subject)
        assertEquals(5, wish.length)
        assertEquals(listOf("tmdb:3", "tmdb:1", "tmdb:2", "MPREb_1", "tmdb:4"), wish.chosen.map { it.mediaId })
        assertEquals(listOf(CuratorKind.Film, CuratorKind.Series, CuratorKind.Documentary, CuratorKind.Album, CuratorKind.Film), wish.chosen.map { it.kind })
        assertEquals(listOf("movie", "series", "movie", "album", "movie"), wish.chosen.map { it.type })
        assertEquals(1973, wish.chosen[0].year)
        assertEquals("The Band", wish.chosen[3].artist)
        assertEquals("The Record", wish.chosen[3].title)
        assertNull(CuratorReader.wish(five.copy(stops = five.stops.take(3))))
        assertNull(CuratorReader.wish(five.copy(stops = five.stops + film(3))), "one is there twice")
        assertNull(CuratorReader.wish(five.copy(stops = five.stops + UgStop(UgRef(UgKind.Artist, "deezer:8", "Another")))), "an artist is no work")
        assertNull(CuratorReader.wish(five.copy(stops = (1..9).map { film(it) })))
    }

    @Test
    fun theFormKeepsWhatItHeldBefore() {
        val before = CuratorShelf(draft = CuratorDraft("Heists"))
        val wish = CuratorReader.wish(five)!!
        val handed = before.copy(handed = wish)
        assertEquals(wish, handed.form)
        val edited = handed.withForm { it.copy(subject = "Doors") }
        assertEquals("Doors", edited.form.subject)
        assertEquals(wish.chosen, edited.form.chosen)
        assertEquals("Heists", edited.copy(handed = null).form.subject)
        // The wish of before is still known by the same signature, and other picks are another wish.
        assertFalse(CuratorRules.signature(before.draft, "en").endsWith("|"))
        assertNotEquals(CuratorRules.signature(wish, "en"), CuratorRules.signature(wish.copy(chosen = wish.chosen.reversed()), "en"))
    }

    @Test
    fun oneRequestAboutExactlyThoseWorksInTheirOrder() = runTest {
        val disk = FakeDisk()
        val archive = CuratorArchive(disk).also { it.open(1) }
        val wish = CuratorReader.wish(five)!!
        archive.change { it.copy(draft = CuratorDraft("Heists"), handed = wish) }
        var prompt: DiscoverAiPromptText? = null
        var requests = 0
        var clock = 1_800_000_000_000L
        val maker = CuratorMaker(
            scope = this, archive = archive, asker = { CuratorAsker(DiscoverAiSettings(provider = DiscoverAiProvider.ChatGpt, chatGptAccount = "somebody", consentGiven = true), 1, "en") },
            find = { _, _, _ -> error("nothing is searched for") },
            ask = { _, asked, single -> check(single.claim()); requests++; prompt = asked; Result.success(answer(listOf("c5", "c2", "c1", "c4", "c3"))) },
            restSeconds = { 0 }, offline = { false }, signIns = { 0 }, note = {}, nowMs = { clock++ }, today = { LocalDate.of(2027, 1, 6) },
        )
        assertEquals(0, requests, "the way to the form asks nothing")
        maker.create(archive.state.value.shelf.form)
        advanceUntilIdle()
        assertIs<CuratorWork.Done>(maker.work.value)
        assertEquals(1, requests)
        assertTrue("\"count\":5" in prompt!!.user)
        assertTrue("Write about every one of them" in prompt!!.system)
        assertFalse("tmdb:" in prompt!!.user, "no ids leave this PC")
        val issue = archive.state.value.issues.first()
        assertEquals(wish.chosen.map { it.mediaId }, issue.text.picks.map { issue.ref(it.key)!!.mediaId })
        assertNull(archive.state.value.shelf.handed)
        assertEquals("Heists", archive.state.value.shelf.draft.subject)
        // It is all there after a start.
        assertEquals(5, CuratorArchive(disk).also { it.open(1) }.state.value.issues.first().text.picks.size)
    }
}
