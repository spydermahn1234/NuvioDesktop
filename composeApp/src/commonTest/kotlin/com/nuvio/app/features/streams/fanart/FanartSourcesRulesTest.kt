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

    private fun sized(name: String, gb: Double, seconds: Long, key: String): SourceLine {
        val stream = StreamItem(name = name, title = name, addonName = "Torrentio", addonId = "t")
        return FanartSourcesRules.line(stream, StreamTraitDetector.detect(stream), HomePickerSection.Ready, (gb * (1L shl 30)).toLong(), seconds, null, key)
    }

    @Test
    fun whatIsFarTooLargeForItsLengthIsAPack() {
        // Nick's 26-minute film, Dec 25.
        val pack = sized("The.Lantern.1080p.BluRay.x264-SALTY", 68.0, 1_540, "a")
        assertTrue(pack.pack)
        assertEquals("Pack", pack.size)
        assertTrue("68.0 GB in all" in pack.facts && pack.facts.none { "Mbit" in it } && pack.note.isNotEmpty(), pack.toString())
        // A whole 4K disc is large as well, and is one film.
        assertFalse(sized("The.Lantern.2160p.BluRay.REMUX.DV.FLAC-HARBR", 16.3, 1_540, "b").pack)
        assertFalse(sized("The.Lantern.2160p.BluRay.REMUX-HARBR", 90.0, 7_200, "c").pack)
        // Without a length nobody can say.
        assertFalse(FanartSourcesRules.isPack(StreamTraitDetector.detect(StreamItem(name = "x", addonName = "a", addonId = "a")), 68L shl 30, null))
    }

    @Test
    fun linesThatSayTheSameAreOneAndKeepTheFocus() {
        val a = sized("The.Lantern.1080p.BluRay.x264-SALTY", 1.5, 1_540, "a")
        val b = sized("The.Lantern.2160p.BluRay.x265-HARBR", 4.3, 1_540, "b")
        val c = sized("The.Lantern.1080p.BluRay.x264-OTHER", 1.5, 1_540, "c")
        val one = FanartSourcesRules.together(listOf(b, a, c))
        assertEquals(listOf("b", "a"), one.map { it.key })
        assertEquals(listOf("c"), one[1].copies.map { it.key })
        assertEquals("a", FanartSourcesRules.lineOf(one, "c"))
        assertEquals("gone", FanartSourcesRules.lineOf(one, "gone"))
        // Without sizes they stay apart.
        assertEquals(2, FanartSourcesRules.together(listOf(line("One"), line("Two"))).size)
        assertEquals("b", FanartSourcesRules.best(one, ranked = true))
        assertNull(FanartSourcesRules.best(one, ranked = false))
        assertNull(FanartSourcesRules.best(listOf(line("Later", HomePickerSection.Download)), ranked = true))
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

    @Test
    fun theBestPictureComesFirstWhicheverAddonFoundIt() {
        val lines = listOf(
            line("The.Crossing.720p.WEB-DL", key = "720"), line("The.Crossing.480p.WEB-DL", key = "480"), line("The.Crossing.2160p.HDCAM", key = "cam"),
            line("The.Crossing.2160p.BluRay", HomePickerSection.Download, key = "later"), line("The.Crossing.1080p.BluRay", key = "1080"),
            line("The.Crossing.2160p.WEB-DL", key = "4k a"), line("The.Crossing.2160p.BluRay", key = "4k b"),
        )
        assertEquals(listOf("4k a", "4k b", "1080", "720", "480", "cam", "later"), FanartSourcesRules.bestFirst(lines).map { it.key })
    }
}
