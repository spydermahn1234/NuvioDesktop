// FORK (Spyder): Nick's Side A, side B, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.record

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RecordSettingsTest {
    private val repo = RecordSettingsRepository

    @BeforeTest
    @AfterTest
    fun reset() {
        repo.persist = null
        repo.load("{}")
    }

    @Test
    fun offByDefaultWithCrackleOn() {
        assertFalse(RecordSettings().enabled)
        assertTrue(RecordSettings().crackle)
        assertEquals(RecordSettings(enabled = false, crackle = true), repo.state.value)
    }

    @Test
    fun changesPersistAndLoadBack() {
        var saved: String? = null
        repo.persist = { saved = it }
        repo.setEnabled(true)
        repo.setCrackle(false)
        val payload = assertNotNull(saved)
        reset()
        repo.load(payload)
        assertEquals(RecordSettings(enabled = true, crackle = false), repo.state.value)
        // Broken payloads and unknown keys keep what is there; loading never saves.
        repo.persist = { error("load saved") }
        for (bad in listOf(null, "", "not json")) repo.load(bad)
        repo.load("""{"enabled":true,"crackle":false,"someFutureSwitch":1}""")
        assertEquals(RecordSettings(enabled = true, crackle = false), repo.state.value)
    }
}
