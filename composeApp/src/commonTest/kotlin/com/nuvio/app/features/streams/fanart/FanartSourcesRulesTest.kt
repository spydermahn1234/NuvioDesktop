package com.nuvio.app.features.streams.fanart

import com.nuvio.app.features.debrid.DebridStreamLanguage
import com.nuvio.app.features.streams.HomePickerSection
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamTraitDetector
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:fanart-look - the source list's words and order. */
class FanartSourcesRulesTest {
    private fun line(name: String, section: HomePickerSection = HomePickerSection.Ready, size: Long? = null, key: String = name): SourceLine {
        val stream = StreamItem(name = name, title = name, addonName = "Torrentio", addonId = "t")
        return FanartSourcesRules.line(stream, StreamTraitDetector.detect(stream), section, size, 3_600, null, key)
    }

    @Test
    fun aReleaseNameBecomesPlainWords() {
        val uhd = line("The.Crossing.S02E04.2160p.WEB-DL.DV.HDR10.DDP5.1.Atmos.H.265-HARBR", size = 14L shl 30)
        assertEquals("4K Dolby Vision", uhd.title)
        assertEquals("Atmos", uhd.sound)
        assertEquals(SourceQuality.Uhd, uhd.quality)
        assertEquals("14.0 GB", uhd.size)
        assertTrue(uhd.release == "WEB" && "Torrentio" in uhd.facts && "33 Mbit a second" in uhd.facts, uhd.facts.toString())
        assertEquals("1080p", line("The.Crossing.S02E04.1080p.BluRay.x264-SALTY").title)
        assertEquals("Filmed in a cinema", line("The.Crossing.2024.1080p.HDCAM.x264").title)
        // Nothing known: the add-on's own first words, never an empty line.
        assertEquals("Play it here", line("Play it here").title)
    }

    @Test
    fun whatIsNotReadyComesLastAndSaysSo() {
        val later = line("The.Crossing.2160p.WEB-DL", HomePickerSection.Download)
        val now = line("The.Crossing.1080p.WEB-DL")
        assertFalse(later.ready)
        assertTrue(later.note.startsWith("Not ready"))
        assertEquals(listOf(now, later), FanartSourcesRules.readyFirst(listOf(later, now)) { it.ready })
        assertEquals(listOf(SourceQuality.All, SourceQuality.Uhd, SourceQuality.Hd), FanartSourcesRules.tabs(listOf(later, now)))
        assertEquals(listOf(now), FanartSourcesRules.within(listOf(later, now), SourceQuality.Hd))
    }

    @Test
    fun theLineInFocusIsKeptByWhatItIsOnceAKeyWasPressed() {
        assertEquals(0, FanartSourcesRules.keep(listOf("a", "b", "c"), "c", 2, touched = false))
        assertEquals(1, FanartSourcesRules.keep(listOf("x", "b", "a"), "b", 0, touched = true))
        assertEquals(1, FanartSourcesRules.keep(listOf("x", "y"), "gone", 5, touched = true))
        assertEquals(0, FanartSourcesRules.keep(emptyList(), "b", 3, touched = true))
    }

    @Test
    fun languagesAndAddonsAreSaidShortly() {
        assertEquals("English, French", FanartSourcesRules.language(listOf(DebridStreamLanguage.EN, DebridStreamLanguage.FR)))
        assertEquals("English + 2", FanartSourcesRules.language(listOf(DebridStreamLanguage.EN, DebridStreamLanguage.FR, DebridStreamLanguage.DE)))
        assertEquals("Several", FanartSourcesRules.language(listOf(DebridStreamLanguage.MULTI)))
        assertEquals("Still looking in Comet and Torrentio", FanartSourcesRules.looking(listOf("Comet", "Torrentio")))
        assertEquals("1 source", FanartSourcesRules.count(1))
        assertNull(FanartSourcesRules.rate(null, 60))
    }
}
