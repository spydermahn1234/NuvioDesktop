package com.nuvio.app.features.tonight

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TonightFinishedTest {
    private val day = 24 * 60 * 60_000L
    private val now = 1_000 * day

    private fun title(genre: String, saved: Boolean = true) = TonightTitle(
        type = "movie", id = genre, name = genre, kind = TonightKind.Film, genres = listOf(genre),
        origins = if (saved) setOf(TonightOrigin.Library) else emptySet(),
    )

    private fun finished(genre: String, daysAgo: Int, count: Int) =
        List(count) { TonightFinished(listOf(genre), now - daysAgo * day) }

    private fun TonightTaste.of(genre: String) = score(title(genre, saved = false))

    @Test
    fun finishedGenresOutrankMerelySavedOnes() {
        val pool = List(20) { title("Horror") }
        val taste = TonightTaste.fromFinished(finished("Comedy", 1, 5), pool, now)
        assertTrue(taste.of("Comedy") > taste.of("Horror"))
    }

    @Test
    fun recentFinishesOutrankOldOnes() {
        val history = finished("Comedy", 1, 3) + finished("Drama", 240, 6)
        val taste = TonightTaste.fromFinished(history, emptyList(), now)
        assertTrue(taste.of("Comedy") > taste.of("Drama"))
    }

    @Test
    fun withLittleHistoryThePoolDecides() {
        val pool = listOf(title("Horror"))
        for (history in listOf(emptyList(), finished("Comedy", 1, 4))) {
            val taste = TonightTaste.fromFinished(history, pool, now)
            assertEquals(1f, taste.of("Horror"))
            assertEquals(0f, taste.of("Comedy"))
        }
    }

    @Test
    fun moodFollowsRecentFinishesAndWeeknightsAreLighter() {
        val heavy = finished("Drama", 2, 3) + finished("Comedy", 30, 10)
        val light = finished("Comedy", 2, 3)
        assertEquals(-1f, tonightMood(heavy, weekendNight = true, nowEpochMs = now))
        assertEquals(1f, tonightMood(light, weekendNight = true, nowEpochMs = now))
        assertTrue(tonightMood(heavy, weekendNight = false, nowEpochMs = now) > -1f)
        assertEquals(0f, tonightMood(emptyList(), weekendNight = true, nowEpochMs = now))
        assertTrue(tonightMood(emptyList(), weekendNight = false, nowEpochMs = now) > 0f)
    }

    @Test
    fun finishesAreOnePerTitleNewestFirstAndCapped() {
        val marks = (1..70).map { TonightFinishMark("movie", "f$it", it * day) } +
            TonightFinishMark("series", "s", 100 * day) + TonightFinishMark("series", "s", 200 * day) +
            TonightFinishMark("tv", "channel", 300 * day)
        val newest = tonightNewestFinishes(marks)
        assertEquals(60, newest.size)
        assertEquals(TonightFinishMark("series", "s", 200 * day), newest.first())
        assertEquals("f70", newest[1].id)
    }
}
