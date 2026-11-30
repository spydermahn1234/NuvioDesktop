// FORK (Spyder): Nick's intermission, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.intermission

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class IntermissionSettingsTest {
    private val repo = IntermissionSettingsRepository

    @BeforeTest
    @AfterTest
    fun reset() {
        repo.persist = null
        repo.load("{}")
    }

    @Test
    fun offByDefaultWithTenMinutes() {
        assertEquals(IntermissionSettings(enabled = false, minutes = 10), repo.state.value)
    }

    @Test
    fun aBadLengthIsIgnoredAndNotSaved() {
        var saves = 0
        repo.persist = { saves++ }
        for (m in listOf(15, 0, 7, 20, -5)) repo.setMinutes(m) // only the 15 is taken
        assertEquals(15, repo.state.value.minutes)
        assertEquals(1, saves)
        // A bad stored length reads as the default.
        repo.load("""{"enabled":true,"minutes":7}""")
        assertEquals(IntermissionSettings(enabled = true, minutes = 10), repo.state.value)
    }

    @Test
    fun changesPersistAndLoadBack() {
        var saved: String? = null
        repo.persist = { saved = it }
        repo.setEnabled(true)
        repo.setMinutes(5)
        val payload = assertNotNull(saved)
        reset() // back to the defaults, then load what was saved
        repo.load(payload)
        assertEquals(IntermissionSettings(enabled = true, minutes = 5), repo.state.value)
        // Broken payloads and unknown keys keep what is there; loading never saves.
        repo.persist = { error("load saved") }
        for (bad in listOf(null, "", "not json")) repo.load(bad)
        repo.load("""{"enabled":true,"minutes":5,"someFutureSwitch":1}""")
        assertEquals(IntermissionSettings(enabled = true, minutes = 5), repo.state.value)
    }
}
