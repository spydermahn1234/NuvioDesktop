package com.nuvio.app.features.music.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConstellationInteractTest {
    private fun artist(id: String, vararg genres: String, name: String = id, tags: List<String> = emptyList()) =
        LibraryArtist(id = id, name = name, genres = genres.toList(), tags = tags)

    // endregion

    // region filter

    private val library = listOf(
        artist("a1", "shoegaze", "dream pop", name = "Slowdive"),
        artist("a2", "shoegaze", "ambient", name = "Ride"),
        artist("a3", "shoegaze", "noise rock", name = "Lush"),
        artist("b1", "death metal", "thrash metal", name = "Morbid Angel"),
        artist("b2", "death metal", "black metal", name = "Entombed"),
    )

    @Test
    fun queryMatchesNameGenreOrTagIgnoringCase() {
        val a = artist("x", "shoegaze", name = "Slowdive", tags = listOf("90s"))
        assertTrue(matchesQuery(a, "SLOW"))
        assertTrue(matchesQuery(a, " shoe "))
        assertTrue(matchesQuery(a, "90"))
        assertTrue(!matchesQuery(a, "jazz"))
        assertTrue(matchesQuery(a, "   "))
    }

    @Test
    fun topGenresAreDistinctAndLimited() {
        val a = artist("x", "shoegaze", "dream pop", "ambient", "noise rock", tags = listOf("shoegaze"))
        val top = topGenres(a, 3)
        assertEquals(3, top.size)
        assertEquals(top.size, top.map { genreKey(it) }.toSet().size)
        assertTrue(topGenres(artist("y")).isEmpty())
    }

    // endregion
}
