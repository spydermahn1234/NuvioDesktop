package com.nuvio.app.features.streams

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// fork:picker home-style - the wording of the home-style source picker.
class HomePickerRulesTest {
    private val clock: (Int) -> String = { m ->
        val d = ((m % 1440) + 1440) % 1440
        "${(d / 60).toString().padStart(2, '0')}:${(d % 60).toString().padStart(2, '0')}"
    }

    @Test
    fun factsGiveResumeLeftAndFinish() {
        // 58:33 in, 2/3 of the way: 29 minutes left (rounded), finished 29 minutes after 19:46.
        val position = (58 * 60 + 33) * 1000L
        val total = position * 3 / 2
        val facts = HomePickerRules.facts(position, position.toFloat() / total, 19 * 60 + 46, clock)
        assertEquals("RESUME FROM 58:33  ·  29M LEFT  ·  FINISH BY 20:15", facts)
    }

    @Test
    fun factsLeaveOutWhatIsUnknown() {
        assertEquals("", HomePickerRules.facts(null, null, 0, clock))
        assertEquals("RESUME FROM 1:02:05", HomePickerRules.facts(3_725_000L, null, 0, clock))
    }

    @Test
    fun factsGoPastMidnight() {
        val facts = HomePickerRules.facts(60 * 60_000L, 0.5f, 23 * 60 + 30, clock)
        assertTrue(facts.endsWith("1H 0M LEFT  ·  FINISH BY 00:30"), facts)
    }

    @Test
    fun lengthLabels() {
        assertEquals("1h 26m", HomePickerRules.lengthLabel(86 * 60 + 36L))
        assertEquals("48m", HomePickerRules.lengthLabel(48 * 60L))
    }

    @Test
    fun playClocks() {
        assertEquals("58:33", HomePickerRules.playClock((58 * 60 + 33) * 1000L))
        assertEquals("0:05", HomePickerRules.playClock(5_000L))
    }

    @Test
    fun rowFromAReleaseName() {
        val stream = StreamItem(
            name = "A.Room.For.Romeo.Brass.1999.1080p.BluRay.REMUX.AVC.DTS-HD.MA.5.1-GROUP",
            addonName = "AIOStreams",
            addonId = "addon:aio",
        )
        val row = HomePickerRules.row(
            traits = StreamTraitDetector.detect(stream),
            addonName = stream.addonName,
            fallbackName = stream.name,
            cacheState = StreamDebridCacheState.CACHED,
            cacheService = "TB",
            maxSize = null,
        )
        assertTrue(row.headline.contains("1080P"), row.headline)
        assertEquals("AIOSTREAMS", row.from)
        assertEquals("READY · TB", row.state)
        assertTrue(row.ready)
        assertEquals(0f, row.bar)
    }

    @Test
    fun notCachedIsNotReady() {
        val stream = StreamItem(name = "Film.2001.720p.WEBRip.x264-X", addonName = "Torrentio", addonId = "addon:t")
        val row = HomePickerRules.row(
            traits = StreamTraitDetector.detect(stream),
            addonName = stream.addonName,
            fallbackName = stream.name,
            cacheState = StreamDebridCacheState.NOT_CACHED,
            cacheService = "TB",
            maxSize = null,
        )
        assertEquals("NOT CACHED", row.state)
        assertTrue(!row.ready)
    }

    @Test
    fun cachedIsReadyAndUncachedTorrentsNeedDownloading() {
        fun sec(
            state: StreamDebridCacheState? = null,
            tagged: Boolean = false,
            direct: Boolean = false,
            torrent: Boolean = false,
            usenet: Boolean = false,
            link: Boolean = false,
        ) = HomePickerRules.section(state, tagged, direct, torrent, usenet, link)
        assertEquals(HomePickerSection.Ready, sec(state = StreamDebridCacheState.CACHED, torrent = true))
        assertEquals(HomePickerSection.Download, sec(state = StreamDebridCacheState.NOT_CACHED, link = true))
        assertEquals(HomePickerSection.Ready, sec(tagged = true, link = true))
        assertEquals(HomePickerSection.Ready, sec(direct = true))
        assertEquals(HomePickerSection.Download, sec(torrent = true))
        assertEquals(HomePickerSection.Download, sec(usenet = true, link = true))
        assertEquals(HomePickerSection.Ready, sec(link = true))
        assertEquals(HomePickerSection.Other, sec())
    }

    @Test
    fun headingsGoWhereTheSectionChangesWithoutMovingRows() {
        val r = HomePickerSection.Ready
        val d = HomePickerSection.Download
        assertEquals(listOf(0, 3), HomePickerRules.headingPlaces(listOf(r, r, r, d, d)))
        assertEquals(listOf(0, 1, 2), HomePickerRules.headingPlaces(listOf(r, d, r)))
        assertEquals(emptyList(), HomePickerRules.headingPlaces(emptyList()))
    }

    @Test
    fun aTagAnotherAlreadySaysIsLeftOff() {
        assertEquals("HDR Only", HomePickerRules.tidyTags(listOf("HDR Only", "HDR")))
        assertEquals("HDR DV", HomePickerRules.tidyTags(listOf("HDR", "DV")))
        assertEquals("HDR", HomePickerRules.tidyTags(listOf("HDR", "HDR")))
    }

    @Test
    fun refreshIsOneWord() {
        assertEquals("Refresh", HomePickerRules.buttonWord("Refresh streams"))
        assertEquals("Close", HomePickerRules.buttonWord("Close"))
    }
}
