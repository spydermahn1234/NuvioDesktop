package com.spydermahn.nuvioremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickLineTest {
    // The exact line PhoneRemoteQuickTest on the PC side produces.
    private val pcLine = "QUICK binge=1;skip_intro=0;subs=en;trailers=1;auditorium=0;lights=1;lights_ready=0;lights_start=dim;dim=40 " +
        "none,device,original,en,pt-br"

    private val pcSettings = QuickSettings(
        binge = true,
        skipIntro = false,
        subs = "en",
        trailers = true,
        auditorium = false,
        lights = true,
        lightsReady = false,
        lightsStart = "dim",
        dim = 40,
        subsChoices = listOf("none", "device", "original", "en", "pt-br"),
    )

    @Test
    fun readsThePcsLine() {
        assertEquals(ServerLine.Quick(pcSettings), ServerLine.parse(pcLine, 0L))
        assertEquals(
            ServerLine.Quick(pcSettings.copy(subsChoices = emptyList())),
            QuickLines.parse(pcLine.substringBeforeLast(' ') + " -"),
        )
    }

    @Test
    fun anUnknownPairFromANewerPcIsSkipped() {
        assertEquals(ServerLine.Quick(pcSettings), QuickLines.parse(pcLine.replace("dim=40", "dim=40;volume=7")))
    }

    @Test
    fun aMissingOrBadSettingIsNotAQuickLine() {
        assertEquals(ServerLine.Other, ServerLine.parse(pcLine.replace("binge=1;", ""), 0L))
        assertEquals(ServerLine.Other, ServerLine.parse(pcLine.replace("lights_ready=0;", ""), 0L))
        assertEquals(ServerLine.Other, ServerLine.parse(pcLine.replace("dim=40", "dim=0"), 0L))
        assertEquals(ServerLine.Other, ServerLine.parse(pcLine.replace("lights_start=dim", "lights_start=blink"), 0L))
        assertEquals(ServerLine.Other, ServerLine.parse("QUICK", 0L))
    }

    @Test
    fun setLinesAndTheKeysMatchThePc() {
        assertEquals("QUICK_SET binge 1", QuickLines.setLine(QuickKey.Binge, "1"))
        assertEquals("QUICK_SET lights_start dim", QuickLines.setLine(QuickKey.LightsStart, "dim"))
        assertEquals("QUICK_SET subs pt-br", QuickLines.setLine(QuickKey.Subs, "pt-br"))
        assertEquals(
            listOf("binge", "skip_intro", "subs", "trailers", "auditorium", "lights", "lights_start", "dim"),
            QuickKey.entries.map { it.wire },
        )
    }

    @Test
    fun aChangeShowsAtOnceUnlessThePcWouldRefuseIt() {
        assertEquals(pcSettings.copy(dim = 25), QuickLines.applied(pcSettings, QuickKey.Dim, "25"))
        assertEquals(pcSettings, QuickLines.applied(pcSettings, QuickKey.Dim, "101"))
        assertEquals(pcSettings, QuickLines.applied(pcSettings, QuickKey.Subs, "zz-nope"))
        // Nothing set up for Lights out: it can go off but not on.
        val off = QuickLines.applied(pcSettings, QuickKey.Lights, "0")
        assertEquals(off, QuickLines.applied(off, QuickKey.Lights, "1"))
    }

    @Test
    fun subtitleLanguagesAreNamedAsOnTheTv() {
        assertEquals("None", QuickLines.subtitleLabel("none"))
        assertEquals("Device language", QuickLines.subtitleLabel("device"))
        assertEquals("Portuguese (Brazil)", QuickLines.subtitleLabel("pt-br"))
        assertTrue(QuickLines.subtitleLabel("en").startsWith("English"))
    }
}
