package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.trailer.YouTubeSearchHit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LiveVideosTest {
    private val songs = listOf("Hi Ren", "Chalk Outlines", "How To Be Me")
    private fun hit(id: String, title: String, channel: String, views: Long = 1, verified: Boolean = false, seconds: Int = 240) =
        YouTubeSearchHit(id, title, channel, verified, seconds, views)

    private fun pick(vararg hits: YouTubeSearchHit) = LiveVideoRules.pick(hits.toList(), "Ren", "UC1", songs)

    @Test
    fun aLiveVideoKeepsItsIdAndSaysThatItIsLive() {
        val found = pick(
            hit("a", "Ren X Chinchilla - Chalk Outlines (Live)", "Ren"),
            hit("b", "Ren - Hi Ren (Official Live Video)", "Ren"),
            hit("c", "Chalk Outlines (Live) - Ren & Chinchilla", "Some Festival", verified = true),
        )
        assertEquals(listOf("a", "b", "c"), found.map { it.videoId })
        assertEquals(listOf("Chalk Outlines (Live)", "Hi Ren (Live)", "Chalk Outlines (Live)"), found.map { it.title })
        assertEquals(listOf("Ren", "Chinchilla"), found[0].artists.map { it.name })
        assertEquals(listOf("Ren", "Chinchilla"), found[2].artists.map { it.name })
        assertEquals("UC1", found[0].artists.first().browseId)
        assertTrue(found.all { it.isVideo })
    }

    @Test
    fun whatIsNotLiveOrNotTheirsIsLeftOut() {
        assertEquals(
            emptyList(),
            pick(
                hit("1", "Ren X Chinchilla - Chalk Outlines (Official Lyrics Video)", "Ren"),
                hit("2", "Vocal Coach Reacts to Ren - Hi Ren (Live)", "A Coach", verified = true),
                hit("3", "Hi Ren - Ren (live cover)", "Somebody"),
                hit("4", "Renee sings live", "Renee", verified = true),
                hit("5", "Ren live stream: cooking", "Another Person"),
                hit("6", "Ren - Hi Ren (Live) #shorts", "Ren", seconds = 30),
            ).map { it.videoId },
        )
    }

    @Test
    fun aSongCalledLiveIsNotLiveForThat() {
        val hits = listOf(hit("1", "Oasis - Live Forever (Official Video)", "Oasis"), hit("2", "Oasis - Live Forever (Live at Knebworth)", "Oasis"))
        assertEquals(listOf("2"), LiveVideoRules.pick(hits, "Oasis", null, listOf("Live Forever")).map { it.videoId })
    }

    @Test
    fun theirOwnChannelComesFirstThenTheMostWatched() {
        val found = pick(
            hit("fan", "Ren - Hi Ren live in Brighton", "A Fan", views = 900),
            hit("small", "Hi Ren (Live)", "Ren", views = 5),
            hit("large", "How To Be Me (Live)", "RenMakesMusic", views = 50),
            hit("small", "Hi Ren (Live)", "Ren", views = 5),
        )
        assertEquals(listOf("large", "small", "fan"), found.map { it.videoId })
        assertEquals(listOf(1, 2, 3), found.map { it.trackNumber })
    }

    @Test
    fun theirChannelIsKnownByItsName() {
        for (own in listOf("Ren", "RenVEVO", "Ren - Topic", "RenMakesMusic", "Ren Official")) assertTrue(LiveVideoRules.isOwn(own, "Ren"), own)
        for (other in listOf("Renault", "Renee", "Ren Reacts", "Children")) assertFalse(LiveVideoRules.isOwn(other, "Ren"), other)
    }

    @Test
    fun aFewSongsHelpTheSearch() {
        assertEquals(listOf("Ren live", "Ren Hi Ren live", "Ren Chalk Outlines live"), LiveVideoRules.queries("Ren", listOf("Hi Ren", "Hi Ren (Live)", "Chalk Outlines")))
    }
}
