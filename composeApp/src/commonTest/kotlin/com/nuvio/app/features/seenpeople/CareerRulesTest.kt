package com.nuvio.app.features.seenpeople
// FORK (Spyder): "Whole career", not in UmbraProjects. See CLAUDE.md.

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CareerRulesTest {
    private fun film(id: Int, date: String?, part: String? = null, show: Boolean = false) = PersonRole(id, show, "T$id", date = date, part = part)

    @Test
    fun `films that are out, once each, in order`() {
        val person = PersonRoles(2, listOf(
            film(3, "2020-01-01"), film(1, "1999-05-05"), film(1, "1999-05-05", "Twin"), film(4, "2027-01-01"), film(5, null),
            film(6, "2001-01-01", "Man at bar (uncredited)"), film(7, "2002-01-01", show = true),
        ), directed = listOf(film(9, "2010-01-01")))
        assertEquals(listOf(1, 3), CareerRules.films(person, directs = false, today = "2026-12-23").map { it.tmdbId })
        assertEquals(listOf(9), CareerRules.films(person, directs = true, today = "2026-12-23").map { it.tmdbId })
        assertEquals(listOf(9), CareerRules.films(person.copy(roles = emptyList()), directs = false, today = "2026-12-23").map { it.tmdbId })
    }

    @Test
    fun `nothing is said without a career or without a film you saw`() {
        fun career(films: Int, vararg seen: Int) = Career((1..films).map { CareerFilm(it, "T$it", "2000") }, seen.toSet())
        assertTrue(CareerRules.shows(career(52, 1, 2)))
        assertFalse(CareerRules.shows(career(52)))
        assertFalse(CareerRules.shows(career(2, 1)))
        assertFalse(CareerRules.shows(null))
        assertEquals(1, career(5, 2, 99).seen) // a seen id that is not one of the films
    }

    @Test
    fun `the lines always fit and never touch`() {
        for (n in listOf(2, 12, 52, 120, 300)) {
            val (step, thick) = CareerRules.lines(n, 1010f)
            assertTrue(step * (n - 1) <= 1010.5f, "$n lines are too wide")
            assertTrue(thick < step, "$n lines touch")
        }
        assertEquals(0f, CareerRules.lines(1, 1010f).first)
    }
}
