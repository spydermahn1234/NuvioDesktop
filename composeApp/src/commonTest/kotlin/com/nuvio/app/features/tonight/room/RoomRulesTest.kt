// FORK (Spyder): fork:read-the-room, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.tonight.room

import com.nuvio.app.features.tonight.TonightKind
import com.nuvio.app.features.tonight.TonightOrigin
import com.nuvio.app.features.tonight.TonightTaste
import com.nuvio.app.features.tonight.TonightTitle
import com.nuvio.app.features.tonight.minutesTonight
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal fun roomFilm(id: String, minutes: Int? = 90, genre: String = "Drama", left: Int? = null, watched: Boolean = false, origin: TonightOrigin = TonightOrigin.Library, rating: Double? = 7.0) = TonightTitle(
    "movie", id, "Film $id", TonightKind.Film, year = 2010, genres = listOf(genre), runtimeMinutes = minutes, resumeMinutesLeft = left, started = left != null, watched = watched, rating = rating, origins = setOf(origin),
)

internal val roomGenres = listOf("Comedy", "Drama", "Documentary", "Horror", "Romance", "Science Fiction")
internal val roomPool: List<TonightTitle> = (0 until 60).map { roomFilm("t$it", 60 + it * 2, roomGenres[it % 6], origin = if (it % 2 == 0) TonightOrigin.Library else TonightOrigin.Trending) }

class RoomRulesTest {
    private fun wish(pool: List<TonightTitle> = roomPool, minutes: Int? = 100) = RoomWish(pool, minutes)

    @Test
    fun onlyWholeTitlesThatEndInTime() {
        val pool = listOf(
            roomFilm("a", 100), roomFilm("b", 101), roomFilm("c", null), roomFilm("d", 0), roomFilm("resumed", 180, left = 40),
            TonightTitle("series", "s", "S", TonightKind.Show, runtimeMinutes = 45, origins = setOf(TonightOrigin.Library)),
            // The length of a whole series is not that of an episode.
            TonightTitle("series", "l", "L", TonightKind.Show, runtimeMinutes = 467, origins = setOf(TonightOrigin.Library)),
        )
        assertEquals(setOf("a", "resumed", "s"), RoomRules.eligible(wish(pool)).map { it.id }.toSet())
        assertEquals(setOf("resumed", "s"), RoomRules.eligible(wish(pool, 99)).map { it.id }.toSet())
        // 19 minutes: the picker's own bedtime lets everything through then, this does not.
        assertTrue(RoomRules.eligible(wish(pool, 19)).isEmpty())
        assertEquals(7, RoomRules.eligible(wish(pool, null)).size)
        assertEquals(1, RoomRules.eligible(wish(listOf(roomFilm("a"), roomFilm("a"), roomFilm("x").copy(name = "Film a")))).size, "one film under two ids")
    }

    @Test
    fun threeDifferentTitlesAndTheSameOnesAgain() {
        val first = RoomRules.deal(wish(), "1|2026-12-29", 5)
        assertEquals(3, first.map { it.title.key }.distinct().size)
        assertEquals(RoomSlot.entries.toList(), first.map { it.slot })
        assertTrue(first.all { it.title.minutesTonight()!! <= 100 })
        assertEquals(3, first.map { it.title.genres.first() }.distinct().size)
        repeat(5) { assertEquals(first, RoomRules.deal(wish(roomPool.shuffled()), "1|2026-12-29", 5)) }
        assertNotEquals(first, RoomRules.deal(wish(), "1|2026-12-30", 5))
        for (n in 0..2) assertEquals(n, RoomRules.deal(wish(roomPool.take(n)), "x", 5).size, "never a title that is not there")
    }

    @Test
    fun oneInPlaceOfAnotherLeavesTheRest() {
        val hand = RoomRules.deal(wish(), "s", 5)
        val of = hand[1].title
        val next = RoomRules.after(wish(), of, RoomReason.DontFancy)
        val after = RoomRules.deal(next, "s2", 5, hand.filter { it.slot != hand[1].slot }, listOf(hand[1].slot))
        assertEquals(hand[0], after[0])
        assertEquals(hand[2], after[2])
        assertTrue(after[1].title.key !in hand.map { it.title.key })
    }

    @Test
    fun tooLongIsStrictlyShorterOrNothing() {
        val pool = listOf(roomFilm("moon", 97), roomFilm("same", 97), roomFilm("air", 88))
        val moon = pool[0]
        val next = RoomRules.after(wish(pool), moon, RoomReason.TooLong)
        assertEquals("air", RoomRules.one(next)?.id)
        val last = RoomRules.after(next, pool[2], RoomReason.TooLong)
        assertNull(RoomRules.one(last))
    }

    @Test
    fun theOtherReasonsLeanAndNeverLoosenARule() {
        val sad = roomFilm("sad", 95, "War")
        val pool = listOf(sad, roomFilm("war2", 99, "War", rating = 9.0), roomFilm("fun", 85, "Comedy", rating = 5.0), roomFilm("long", 140, "Comedy"))
        assertEquals("fun", RoomRules.one(RoomRules.after(wish(pool), sad, RoomReason.TooSerious))?.id)
        assertEquals("fun", RoomRules.one(RoomRules.after(wish(pool), sad, RoomReason.Different))?.id)
        val known = listOf(sad, roomFilm("old", 95, "War", watched = true, rating = 9.0), roomFilm("new", 95, "War", origin = TonightOrigin.Trending, rating = 5.0))
        assertEquals("new", RoomRules.one(RoomRules.after(wish(known), sad, RoomReason.TooFamiliar))?.id)
        for (r in RoomReason.entries) assertTrue(RoomRules.eligible(RoomRules.after(wish(), roomPool[3], r)).none { it.key == roomPool[3].key || it.minutesTonight()!! > 100 })
    }

    @Test
    fun withoutHistoryNothingSaysWhatWasWatched() {
        val pool = listOf(
            roomFilm("begun", 100, left = 20), roomFilm("seen", watched = true), roomFilm("only", origin = TonightOrigin.ContinueWatching), roomFilm("because", origin = TonightOrigin.Recommended),
            roomFilm("both").copy(origins = setOf(TonightOrigin.Library, TonightOrigin.ContinueWatching), recommendedBy = "Because you watched Fargo", nextEpisodeLabel = "S1 E2"),
        )
        val neutral = RoomRules.neutral(pool, history = false)
        assertEquals(listOf("begun", "seen", "both"), neutral.map { it.id })
        assertTrue(neutral.all { !it.started && !it.watched && it.resumeMinutesLeft == null && it.recommendedBy == null && it.nextEpisodeLabel == null && TonightOrigin.ContinueWatching !in it.origins })
        assertEquals(100, neutral[0].minutesTonight())
        assertEquals(pool, RoomRules.neutral(pool, history = true))
        // And taste says the same of all.
        assertEquals(0.5f, TonightTaste.Empty.score(neutral[0]))
    }

    @Test
    fun whatIsSaidIsAboutTheTitles() {
        val comedy = roomFilm("c", 90, "Comedy")
        val war = roomFilm("w", 150, "War")
        assertEquals(0.5f, RoomRules.intent(comedy, RoomChoices()))
        for (i in listOf(RoomIntent.Easy, RoomIntent.Gentle, RoomIntent.DateNight, RoomIntent.Quick)) assertTrue(RoomRules.intent(comedy, RoomChoices(intent = i)) > RoomRules.intent(war, RoomChoices(intent = i)), i.name)
        assertTrue(RoomRules.intent(war, RoomChoices(intent = RoomIntent.Focus)) > RoomRules.intent(comedy, RoomChoices(intent = RoomIntent.Focus)))
        assertTrue(RoomRules.intent(comedy, RoomChoices(energy = RoomEnergy.Low)) > RoomRules.intent(war, RoomChoices(energy = RoomEnergy.Low)))
        for (e in listOf(null) + RoomEnergy.entries) for (m in listOf(null) + RoomMood.entries) for (i in listOf(null) + RoomIntent.entries) for (t in roomPool) assertTrue(RoomRules.intent(t, RoomChoices(e, m, i)) in 0f..1f)
    }

    /** choices.json of the handoff: a was turned down, c has a veto, d is a minute too long and nobody knows e's length. */
    @Test
    fun theHandoffsSharedChoice() {
        class Row(val key: String, val minutes: Int?, val veto: Boolean, val a: Float, val b: Float)
        val rows = listOf(Row("a", 97, false, 0.8f, 0.7f), Row("b", 88, false, 0.85f, 0.85f), Row("c", 90, true, 0.99f, 0.99f), Row("d", 101, false, 0.98f, 0.99f), Row("e", null, false, 0.92f, 0.9f), Row("f", 89, false, 0.94f, 0.51f))
        val open = RoomRules.eligible(RoomWish(rows.map { roomFilm(it.key, it.minutes) }, 100, rejected = setOf("movie:a"))).map { it.id }
        val shared = rows.filter { it.key in open && !it.veto }.map { RoomShared(it.key, it.key, it.a, it.b) }
        assertEquals(listOf("b", "f"), shared.map { it.key })
        val joint = RoomRules.joint(shared)
        assertEquals(RoomWay.Both to "b", joint.first().let { it.first to it.second.key })
        assertEquals(2, joint.map { it.second.key }.distinct().size)
    }

    @Test
    fun aVetoAlwaysWins() {
        val a = RoomPerson(likes = listOf("Horror"))
        val b = RoomPerson(likes = listOf("Comedy"), avoid = "Horror")
        val shared = RoomRules.shared(wish(), a, b)
        assertTrue(shared.isNotEmpty() && shared.none { "Horror" in it.item.genres })
        assertTrue(RoomRules.joint(RoomRules.shared(wish(roomPool.filter { "Horror" in it.genres }), a, b)).isEmpty())
        assertNull(RoomRules.fits(roomFilm("h", genre = "horror"), b))
        assertEquals(0.5f, RoomRules.fits(roomFilm("h"), RoomPerson()))
    }
}
