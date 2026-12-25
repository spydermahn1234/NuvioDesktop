package com.nuvio.app.features.music.library

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class LadderProgressTest {
    private fun cand(id: String, name: String, votes: Map<String, Int>) = LadderCandidate(id = id, name = name, votes = votes)

    private fun rung(id: String, step: Int = 1, purity: Double = 0.5) = LadderRung(
        step = step, candidate = cand(id, "Artist $id", mapOf("shoegaze" to 1)), purity = purity, proximity = 0.4,
        anchorName = "Cocteau Twins", why = "why $id",
    )

    private val pool = listOf(
        cand("p1", "Pale Saints", mapOf("shoegaze" to 3, "dream pop" to 6)),
        cand("p2", "Lush", mapOf("shoegaze" to 5, "dream pop" to 5)),
        cand("p3", "Ride", mapOf("shoegaze" to 6, "dream pop" to 3)),
        cand("p4", "Slowdive", mapOf("shoegaze" to 9, "dream pop" to 4)),
        cand("p5", "Chapterhouse", mapOf("shoegaze" to 8, "dream pop" to 2)),
        cand("p6", "Swervedriver", mapOf("shoegaze" to 7)),
        cand("p7", "Catherine Wheel", mapOf("shoegaze" to 10)),
    )
    private val me = listOf(LibraryArtist(id = "l1", name = "Cocteau Twins", genres = listOf("dream pop")))
    private val request = LadderRequest.Genre("shoegaze")

    @Test
    fun keysIgnoreSpellingAndSeparateModes() {
        assertEquals(progressKey(LadderRequest.Genre("Post-Punk")), progressKey(LadderRequest.Genre("post punk")))
        assertFalse(
            progressKey(LadderRequest.Artist("A", LadderMode.Into)) == progressKey(LadderRequest.Artist("A", LadderMode.OutFrom)),
        )
        assertFalse(
            progressKey(LadderRequest.Artist("A", LadderMode.OutFrom, "dream pop")) ==
                progressKey(LadderRequest.Artist("A", LadderMode.OutFrom, "noise pop")),
        )
    }

}
