// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

class YearSettingsTest {
    private val repo = YearSettingsRepository

    @BeforeTest
    @AfterTest
    fun reset() {
        repo.persist = null
        repo.load("{}")
    }

    @Test
    fun offByDefaultAndChangesPersistAndLoadBack() {
        assertFalse(YearSettings().enabled)
        assertEquals(YearSettings(enabled = false), repo.state.value)
        var saved: String? = null
        repo.persist = { saved = it }
        repo.setEnabled(true)
        val payload = assertNotNull(saved)
        reset()
        repo.load(payload)
        assertEquals(YearSettings(enabled = true), repo.state.value)
        // Broken payloads and unknown keys keep what is there; loading never saves.
        repo.persist = { error("load saved") }
        for (bad in listOf(null, "", "not json")) repo.load(bad)
        repo.load("""{"enabled":true,"someFutureSwitch":1}""")
        assertEquals(YearSettings(enabled = true), repo.state.value)
    }
}
