package com.nuvio.app.features.music.fanart

import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import kotlin.test.*

class ByteVisionTest {
    @Test fun offersAreShortLivedAndNeverApproveThemselves() {
        val key = "a".repeat(32)
        val offer = assertNotNull(VisionOffer.parse("$key|motion|1500", 1000))
        assertTrue(offer.motion)
        assertNull(VisionOffer.parse("$key|motion|1000", 1000))
        assertNull(VisionOffer.parse("$key|still|601001", 1000))
        assertNull(VisionOffer.parse("$key|desktop|1500", 1000))
        assertNull(VisionOffer.parse("$key|motion|1500|other", 1000))
        val state = ByteVision()
        val live = offer.copy(until = System.currentTimeMillis() + 30000)
        state.offer = live
        assertNull(state.approved)
        state.approve(live)
        assertEquals(live, state.approved)
        state.approved = null
        state.offer = live
        state.approve(live)
        assertNull(state.approved)
    }

    @Test fun frameClockReportsHitchesSeparatelyFromSamplingRate() {
        val timing = VisionTiming()
        listOf(0L, 16666667L, 33333333L, 83333333L).forEach { timing.frame(it) }
        assertEquals(36, timing.fps)
        assertEquals(2, timing.missed60)
        assertEquals(50, timing.longestMs)
    }

    @Test fun archiveContainsOnlyReviewFiles() {
        val result = ByteArrayOutputStream()
        val report = """{"frames":[{"t":0},{"t":120}]}"""
        writeReview(result, report.encodeToByteArray(), listOf(byteArrayOf(1), byteArrayOf(2)))
        val files = mutableMapOf<String, ByteArray>()
        ZipInputStream(result.toByteArray().inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                files[entry.name] = zip.readBytes()
            }
        }
        assertEquals(setOf("frame1.jpg", "frame2.jpg", "report.json", "review.html"), files.keys)
        assertEquals(report, files.getValue("report.json").decodeToString())
        val html = files.getValue("review.html").decodeToString()
        assertTrue("times=[0,120]" in html)
        assertFalse("https:" in html)
    }
}
