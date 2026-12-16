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
}
