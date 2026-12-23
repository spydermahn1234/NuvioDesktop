package com.nuvio.app.features.music.fanart

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:fanart-look - the pages of a text, the names on the sound map, and what a details page remembers. */
class FanartMusicDetailsTest {
    private val sentence = "They recorded every song on one boat, at night, and the boat still leaks a little when it rains."

    private fun words(text: String) = text.split(Regex("""\s+""")).filter { it.isNotEmpty() }

    @Test
    fun aLongTextIsReadToTheEndAndNoPageIsTooLong() {
        val text = (1..9).joinToString("\n\n") { p -> List(p) { "$sentence $p." }.joinToString(" ") } + "\n\n" + "word ".repeat(400) + "\n" + "x".repeat(1500)
        val pages = FanartDetailRules.pages(text)
        assertTrue(pages.size > 3)
        assertTrue(pages.all { it.length <= FanartDetailRules.PAGE }, pages.map { it.length }.toString())
        assertTrue(pages.none { it.isBlank() })
        assertEquals(words(text).joinToString(""), words(pages.joinToString(" ")).joinToString(""))
    }

    @Test
    fun aPageEndsAtASentenceWhereItCan() {
        val pages = FanartDetailRules.pages(List(30) { sentence }.joinToString(" "))
        assertTrue(pages.all { it.endsWith(".") })
        assertTrue(pages.dropLast(1).all { it.length > FanartDetailRules.PAGE / 2 })
        assertEquals(listOf("Short."), FanartDetailRules.pages("  Short.  \n\n "))
        assertEquals(emptyList(), FanartDetailRules.pages(" \n "))
    }

    @Test
    fun namesOnTheMapStayInItAndOffEachOther() {
        val points = (0 until 14).map { i -> if (i == 5) null else ((i * 37 % 100) / 100f) to ((i * 61 % 100) / 100f) } + List(4) { 0.5f to 0.5f }
        val sides = FanartDetailRules.mapNames(points, order = listOf(3, 9), width = 780f, height = 580f, name = 210f, line = 40f)
        assertEquals(points.size, sides.size)
        assertNull(sides[5])
        assertTrue(sides[3] != null, "the first in the order has a name")
        val boxes = sides.mapIndexedNotNull { i, right ->
            val (x, y) = points[i] ?: return@mapIndexedNotNull null
            if (right == null) null else (if (right) x * 780f + 24f else x * 780f - 24f - 210f) to y * 580f
        }
        assertTrue(boxes.all { it.first >= 0f && it.first + 210f <= 780f })
        for (a in boxes.indices) for (b in 0 until a) {
            assertTrue(abs(boxes[a].first - boxes[b].first) >= 210f || abs(boxes[a].second - boxes[b].second) >= 40f, "two names on one place")
        }
        // Songs that all sit on one point: one or two names, not four on top of each other.
        assertTrue(sides.takeLast(4).count { it != null } <= 2)
    }

    @Test
    fun howFarARecordIs() {
        assertEquals("1 year before", FanartDetailRules.gap(1990, 1989))
        assertEquals("12 years after", FanartDetailRules.gap(1990, 2002))
        assertEquals("the same year", FanartDetailRules.gap(1990, 1990))
    }

    @Test
    fun eachWordKeepsItsRowAndLeavingThePageForgetsThem() {
        val state = FanartMusicState(MusicPlace.Front)
        val page = MusicPlace.Details("a", artist = false)
        state.go(MusicPlace.Album("a"))
        state.set(4)
        state.go(page)
        state.setDetailRow(page, 3)
        state.setDetailLens(page, 2)
        assertEquals(0, state.detailRow(page))
        state.setDetailRow(page, 7)
        state.setDetailLens(page, 0)
        assertEquals(3, state.detailRow(page))
        // An album opened from it comes back to the same row.
        state.go(MusicPlace.Album("b"))
        state.back()
        assertEquals(3, state.detailRow(page))
        state.back()
        assertEquals(4, state.index())
        state.go(page)
        assertEquals(0, state.detailLens(page))
        assertEquals(0, state.detailRow(page))
    }
}
