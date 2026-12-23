package com.nuvio.app.features.seenpeople
// FORK (Spyder): "You know this face", not in UmbraProjects. See CLAUDE.md.

import com.nuvio.app.features.watched.WatchedItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SeenPeopleRulesTest {
    private fun film(id: Int, title: String, year: Int? = null, order: Int? = 0) = PersonRole(id, false, title, year, order)
    private fun show(id: Int, title: String, episodes: Int?) = PersonRole(id, true, title, episodes = episodes)
    private fun seen(id: String, name: String, year: Int? = null, at: Long = 1) = SeenTitle(id, false, name, year, at)

    @Test
    fun `two ways to write a title are one`() {
        assertEquals(SeenPeopleRules.nameKey("The Fast & the Furious"), SeenPeopleRules.nameKey("Fast and the Furious, The".removeSuffix(", The")))
        assertEquals(SeenPeopleRules.nameKey("Spider-Man: No Way Home"), SeenPeopleRules.nameKey("Spider Man No Way Home"))
        assertEquals("the", SeenPeopleRules.nameKey("The"))
        assertEquals("", SeenPeopleRules.nameKey("..."))
    }

    @Test
    fun `an id decides before a name`() {
        assertTrue(SeenPeopleRules.looksLike(film(7, "Heat"), seen("tmdb:7", "Fuego")))
        assertFalse(SeenPeopleRules.looksLike(film(7, "Heat"), seen("tmdb:8", "Heat")))
        assertFalse(SeenPeopleRules.looksLike(show(7, "Heat", 9), seen("tmdb:7", "Heat")))
    }

    @Test
    fun `the same name from another year is another film`() {
        assertTrue(SeenPeopleRules.looksLike(film(7, "Heat", 1995), seen("tt1", "Heat", 1996)))
        assertFalse(SeenPeopleRules.looksLike(film(7, "Heat", 1995), seen("tt1", "Heat", 1986)))
        assertTrue(SeenPeopleRules.looksLike(film(7, "Heat", 1995), seen("tt1", "Heat")))
    }

    @Test
    fun `the biggest part comes first, then what you saw last, and never the film that plays`() {
        val roles = listOf(film(1, "A", order = 9), film(2, "B", order = 0), film(3, "C", order = 0), film(4, "D", order = 0), film(5, "E", order = 40))
        val mine = listOf(seen("tmdb:1", "A"), seen("tmdb:2", "B", at = 5), seen("tmdb:3", "C", at = 9), seen("tmdb:4", "D"), seen("tmdb:5", "E"))
        val found = SeenPeopleRules.candidates(roles, mine, playingTmdbId = 4, playingIsShow = false)
        assertEquals(listOf(3, 2, 1), found.map { it.role.tmdbId })
    }

    @Test
    fun `a show counts only when you cannot have missed them`() {
        fun show(episodes: Int, whole: Boolean = false) = SeenTitle("tt9", true, "Keepers", episodes = episodes, whole = whole)
        assertTrue(SeenPeopleRules.surelySeen(20, show(5), 24))
        assertFalse(SeenPeopleRules.surelySeen(19, show(5), 24))
        assertTrue(SeenPeopleRules.surelySeen(6, show(0, whole = true), null))
        assertFalse(SeenPeopleRules.surelySeen(1, show(24, whole = true), 24)) // a guest
        assertFalse(SeenPeopleRules.surelySeen(20, show(5), null))
        assertFalse(SeenPeopleRules.surelySeen(null, show(24), 24))
    }

    @Test
    fun `the line`() {
        assertEquals(SeenLine("You saw him in", listOf("Keepers", "Low Water Mark")), SeenPeopleRules.line(2, listOf("Keepers", "Low Water Mark", "Third")))
        assertEquals("You saw her in", SeenPeopleRules.line(1, listOf("Keepers"))?.lead)
        assertEquals("You saw them in", SeenPeopleRules.line(0, listOf("Keepers"))?.lead)
        assertNull(SeenPeopleRules.line(2, listOf(" ")))
    }

    @Test
    fun `watched rows become titles`() {
        fun row(id: String, type: String, name: String, s: Int? = null, e: Int? = null, year: String? = null, at: Long = 10) =
            WatchedItem(id = id, type = type, name = name, releaseInfo = year, season = s, episode = e, markedAtEpochMs = at)
        val titles = SeenPeople.seenTitles(
            items = listOf(
                row("tt1", "movie", "Rainfall", year = "2024"),
                row("tt2", "series", "Cast Off", 1, 1), row("tt2", "series", "Fog Rules", 1, 2, at = 30),
                row("tt2", "series", "Fog Rules", 1, 2), row("tt2", "series", "Special", 0, 1),
                row("tt3", "series", "Keepers", year = "2021-2024"), row("x", "channel", "News"),
            ),
            progress = emptyList(),
            names = { mapOf(("series" to "tt2") to "The Crossing") },
        ).associateBy { it.id }
        assertEquals(setOf("tt1", "tt2", "tt3"), titles.keys)
        assertEquals(2024, titles.getValue("tt1").year)
        assertEquals(SeenTitle("tt2", true, "The Crossing", null, 30, episodes = 2, whole = false), titles.getValue("tt2"))
        assertTrue(titles.getValue("tt3").whole)
    }
}
