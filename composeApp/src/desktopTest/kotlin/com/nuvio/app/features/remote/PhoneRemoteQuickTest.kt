package com.nuvio.app.features.remote

import com.nuvio.app.features.auditorium.AuditoriumSettings
import com.nuvio.app.features.lights.LightsSettings
import com.nuvio.app.features.lights.LightsStartAction
import com.nuvio.app.features.player.PlayerSettingsUiState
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

    @Test
    fun theSettingsReadAsTheTvShowsThem() {
        val lightsOn = LightsSettings(enabled = true)
        val defaults = PhoneRemoteQuick.settingsOf(PlayerSettingsUiState(), 0, AuditoriumSettings(hall = false), lightsOn)
        // No Govee and no webhook: Lights out is greyed out on the TV, so it reads as off and not ready.
        assertEquals(false, defaults.lights)
        assertEquals(false, defaults.lightsReady)
        assertEquals(false, defaults.trailers)
        assertEquals("off", defaults.lightsStart)
        assertEquals(PlayerSettingsUiState().preferredSubtitleLanguage, defaults.subs)

        val set = PhoneRemoteQuick.settingsOf(
            PlayerSettingsUiState(streamAutoPlayNextEpisodeEnabled = true, skipIntroEnabled = false, preferredSubtitleLanguage = "en"),
            3,
            AuditoriumSettings(hall = true),
            lightsOn.copy(webhookStartUrl = "http://lights.local/start", startAction = LightsStartAction.Dim, dimPercent = 40),
        )
        assertEquals(sample.copy(lightsReady = true, auditorium = true), set)
    }
}
