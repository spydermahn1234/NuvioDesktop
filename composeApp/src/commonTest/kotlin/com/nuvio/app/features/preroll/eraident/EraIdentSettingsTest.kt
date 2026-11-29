// FORK (Spyder): Nick's era idents, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.eraident

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class EraIdentSettingsTest {
    // The repository is a global object: every test starts from the defaults and leaves nothing behind.
    @BeforeTest
    fun reset() {
        EraIdentSettingsRepository.persist = null
        EraIdentSettingsRepository.load("{}")
    }

    @AfterTest
    fun tidy() {
        EraIdentSettingsRepository.persist = null
        EraIdentSettingsRepository.load("{}")
    }

    @Test
    fun defaults() {
        val d = EraIdentSettings()
        assertFalse(d.enabled)
        assertFalse(d.grainPreshow)
        assertEquals(d, EraIdentSettingsRepository.state.value)
    }

    @Test
    fun setEnabledPersistsOnceAndLoadsBack() {
        var saved: String? = null
        var saves = 0
        EraIdentSettingsRepository.persist = { saved = it; saves++ }

        EraIdentSettingsRepository.setEnabled(true)
        EraIdentSettingsRepository.setGrainPreshow(false)
        assertEquals(2, saves)
        assertEquals(EraIdentSettings(enabled = true), EraIdentSettingsRepository.state.value)
        val payload = assertNotNull(saved)
        assertTrue(payload.contains("\"enabled\":true"), payload)
        assertTrue(payload.contains("\"grainPreshow\":false"), payload)

        // Back to the defaults, then load what was saved.
        EraIdentSettingsRepository.persist = null
        EraIdentSettingsRepository.load("{}")
        assertEquals(EraIdentSettings(), EraIdentSettingsRepository.state.value)
        EraIdentSettingsRepository.load(payload)
        assertEquals(EraIdentSettings(enabled = true), EraIdentSettingsRepository.state.value)
    }

    @Test
    fun unknownKeysAreIgnored() {
        EraIdentSettingsRepository.load("""{"enabled":true,"someFutureSwitch":5}""")
        assertEquals(EraIdentSettings(enabled = true), EraIdentSettingsRepository.state.value)
    }

    @Test
    fun blankOrBrokenPayloadKeepsWhatIsThere() {
        EraIdentSettingsRepository.load("""{"enabled":true}""")
        for (bad in listOf(null, "", "   ", "not json")) EraIdentSettingsRepository.load(bad)
        assertEquals(EraIdentSettings(enabled = true), EraIdentSettingsRepository.state.value)
    }

    @Test
    fun loadingDoesNotPersist() {
        var saves = 0
        EraIdentSettingsRepository.persist = { saves++ }
        EraIdentSettingsRepository.load("""{"enabled":true}""")
        assertEquals(0, saves)
    }
}
