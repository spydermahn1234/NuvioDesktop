package com.nuvio.app.features.music

import com.nuvio.app.features.trailer.YouTubeSearchHit
import kotlin.test.Test
import kotlin.test.assertEquals

/** fork:video-bot-check - another upload stands in for a song's sound only when it is that recording (Nick's log, Dec 27 2026). */
class SameRecordingTest {
    private fun hit(title: String, channel: String, seconds: Int) = YouTubeSearchHit(title, title, channel, false, seconds, 1_000_000)
    private fun kept(title: String, artist: String, seconds: Int, vararg hits: YouTubeSearchHit) =
        rankMusicVideoHits(hits.toList(), title, artist, seconds, sameRecording = true).map { it.title }

    @Test
    fun otherRecordingsAndOtherSongsAreLeftOut() {
        assertEquals(
            listOf("Ed Sheeran - The A Team [Official Audio]"),
            kept(
                "The A Team", "Ed Sheeran", 258,
                hit("Ed Sheeran  - The A Team | Later... with Jools Holland (2011)", "BBC Music", 234),
                hit("Ed Sheeran - The A Team (Live at the Ruby Sessions)", "Ruby", 260),
                hit("Ed Sheeran - The A Team [Official Audio]", "Ed Sheeran", 258),
            ),
        )
        assertEquals(emptyList(), kept("Drunk", "Ed Sheeran", 200, hit("Beyonce ft Ed Sheeran  Drunk in Love", "x", 215)))
        assertEquals(
            emptyList(),
            kept("Paranoid Android", "Radiohead", 384, hit("Radiohead - Paranoid Android | Later... with Jools Holland (1997)", "BBC Music", 380)),
        )
    }

    @Test
    fun aSharperVideoIsTheVideo() {
        fun sharp(vararg hits: YouTubeSearchHit) = sharpVideoHits(hits.toList(), "Smooth Criminal (2012 Remaster)", "Michael Jackson", 258).map { it.title }
        assertEquals(
            listOf("Michael Jackson - Smooth Criminal (Official Video - Shortened Version)"),
            sharp(
                hit("Michael Jackson - Smooth Criminal (Official Video)", "Michael Jackson", 565),
                hit("Michael Jackson - Smooth Criminal (Official Video - Shortened Version)", "Michael Jackson", 257),
                hit("Michael Jackson - Smooth Criminal 4K AI Upscaled Video", "x", 258),
                hit("Michael Jackson - Smooth Criminal HD", "x", 258),
                hit("Michael Jackson - Smooth Criminal Dance Tutorial Video", "x", 250),
            ),
        )
        assertEquals(1, sharp(hit("Michael Jackson - Smooth Criminal | Full Video HD 1080p", "x", 260)).size)
    }

    @Test
    fun ordinaryUploadsStay() {
        assertEquals(1, kept("Paranoid Android", "Radiohead", 384, hit("Paranoid Android", "Radiohead - Topic", 387)).size)
        assertEquals(1, kept("Bad (2012 Remaster)", "Michael Jackson", 247, hit("Michael Jackson - Bad (Audio) HQ", "x", 248)).size)
    }
}
