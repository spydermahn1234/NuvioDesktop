package com.nuvio.app.features.streams.fanart

import com.nuvio.app.features.streams.HomePickerSection
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamTraitDetector
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** fork:prove-it - a list that is right is called right, and one that is wrong is not. */
class SourcesProofTest {
    private fun line(name: String, gb: Int, section: HomePickerSection = HomePickerSection.Ready, key: String = name + gb): SourceLine {
        val stream = StreamItem(name = name, title = name, addonName = "Torrentio", addonId = "t")
        return FanartSourcesRules.line(stream, StreamTraitDetector.detect(stream), section, gb.toLong() shl 30, 7_200, null, key)
    }

    private val uhd = line("A.Film.2024.2160p.WEB-DL", 14)
    private val hd = line("A.Film.2024.1080p.WEB-DL", 6)
    private val low = line("A.Film.2024.720p.WEB-DL", 2)

    @Test
    fun theOrderOfThePageIsRight() {
        val lines = FanartSourcesRules.bestFirst(listOf(low, hd, uhd, line("A.Film.2160p.WEB-DL", 20, HomePickerSection.Download)))
        assertNull(SourcesProof.outOfOrder(lines))
        assertEquals(uhd, SourcesProof.outOfOrder(listOf(hd, uhd, low)))
    }

    @Test
    fun theSameLineTwiceIsFound() {
        assertNull(SourcesProof.twice(listOf(uhd, hd, low)))
        val again = line("A.Film.2024.1080p.WEB-DL", 6, key = "elsewhere")
        assertEquals(again, SourcesProof.twice(listOf(uhd, hd, again)))
        assertNull(SourcesProof.twice(FanartSourcesRules.together(listOf(uhd, hd, again))))
    }
}
