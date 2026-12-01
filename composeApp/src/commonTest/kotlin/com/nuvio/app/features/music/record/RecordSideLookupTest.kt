// FORK (Spyder): Nick's Side A, side B, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.record

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecordSideLookupTest {

    @Test
    fun searchPicksTheFirstVinylReleaseOverACd() {
        val body = """
            {"releases":[
              {"id":"cd-1","title":"Album","media":[{"format":"CD","track-count":5}]},
              {"id":"digital-1","title":"Album","media":[{"format":"Digital Media"}]},
              {"id":"vinyl-1","title":"Album","media":[{"format":"12\" Vinyl","track-count":5}]},
              {"id":"vinyl-2","title":"Album","media":[{"format":"Vinyl"}]}
            ]}
        """.trimIndent()
        assertEquals("vinyl-1", parseMbVinylSearchId(body))
    }

    @Test
    fun searchWithoutVinylGivesNull() {
        assertNull(parseMbVinylSearchId("""{"releases":[{"id":"cd-1","media":[{"format":"CD"}]}]}"""))
        assertNull(parseMbVinylSearchId("not json"))
    }

    @Test
    fun oneLpReleaseGivesSideLetters() {
        val body = """
            {"id":"vinyl-1","media":[{"position":1,"format":"12\" Vinyl","tracks":[
              {"number":"A1","title":"One","length":200000},
              {"number":"A2","title":"Two","length":210000},
              {"number":"A3","title":"Three","length":null},
              {"number":"B1","title":"Four","length":190000},
              {"number":"B2","title":"Five","length":180000}
            ]}]}
        """.trimIndent()
        val tracks = parseMbVinylTracks(body)
        assertEquals(listOf('A', 'A', 'A', 'B', 'B'), tracks.map { it.sideLetter })
        assertEquals(listOf("One", "Two", "Three", "Four", "Five"), tracks.map { it.title })
        assertTrue(tracks.all { it.medium == 1 })
        assertEquals(200_000L, tracks[0].lengthMs)
        assertNull(tracks[2].lengthMs)
    }

    @Test
    fun digitOnlyNumbersHaveNoSideLetter() {
        val body = """{"media":[{"position":1,"tracks":[{"number":"1","title":"One"},{"number":"2","title":"Two"}]}]}"""
        val tracks = parseMbVinylTracks(body)
        assertEquals(2, tracks.size)
        assertTrue(tracks.all { it.sideLetter == null })
    }
}
