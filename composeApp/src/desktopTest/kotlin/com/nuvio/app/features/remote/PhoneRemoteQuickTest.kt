package com.nuvio.app.features.remote

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhoneRemoteQuickTest {
    private val sample = QuickSettings(
        binge = true,
        skipIntro = false,
        subs = "en",
        trailers = true,
        auditorium = false,
        lights = true,
        lightsReady = false,
        lightsStart = "dim",
        dim = 40,
    )

    @Test
    fun theQuickLineCarriesEverySettingAndTheSubtitleChoices() {
        assertEquals(
            "QUICK binge=1;skip_intro=0;subs=en;trailers=1;auditorium=0;lights=1;lights_ready=0;lights_start=dim;dim=40 " +
                "none,device,original,en,pt-br",
            PhoneRemoteQuick.quickLine(sample, listOf("none", "device", "original", "en", "pt-br")),
        )
        assertTrue(PhoneRemoteQuick.quickLine(sample, emptyList()).endsWith("dim=40 -"))
    }

    @Test
    fun theSubtitleChoicesMatchThePlaybackSettings() {
        val choices = PhoneRemoteQuick.subsChoices()
        assertEquals(listOf("none", "device", "original"), choices.take(3))
        assertTrue("en" in choices)
        assertTrue("pt-br" in choices)
        assertEquals(choices.distinct(), choices)
    }

    @Test
    fun askingAndEachAllowedSetParse() {
        assertEquals(RemoteMessage.QuickRequest, PhoneRemoteProtocol.parse("QUICK"))
        assertEquals(RemoteMessage.QuickSet(QuickKey.Binge, "1"), PhoneRemoteProtocol.parse("QUICK_SET binge 1"))
        assertEquals(RemoteMessage.QuickSet(QuickKey.LightsStart, "dim"), PhoneRemoteProtocol.parse("QUICK_SET lights_start dim"))
        assertEquals(RemoteMessage.QuickSet(QuickKey.Dim, "40"), PhoneRemoteProtocol.parse("QUICK_SET dim 40"))
        assertEquals(RemoteMessage.QuickSet(QuickKey.Subs, "en"), PhoneRemoteProtocol.parse("QUICK_SET subs en"))
    }

    @Test
    fun anythingOffTheListOrOutOfRangeIsIgnored() {
        listOf(
            "QUICK_SET volume 5",
            "QUICK_SET enabled 1",
            "QUICK_SET lights_ready 1",
            "QUICK_SET BINGE 1",
            "QUICK_SET binge 2",
            "QUICK_SET dim 0",
            "QUICK_SET dim 101",
            "QUICK_SET lights_start blink",
            "QUICK_SET subs zz-nope",
            "QUICK_SET binge",
        ).forEach { assertNull(PhoneRemoteProtocol.parse(it), it) }
    }
}
