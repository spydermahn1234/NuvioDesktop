// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FanartSettingsRulesTest {
    @Test
    fun `a choice has ends and does not wrap`() {
        assertEquals(1, FanartSettingsRules.step(0, 1, 3))
        assertNull(FanartSettingsRules.step(0, -1, 3))
        assertNull(FanartSettingsRules.step(2, 1, 3))
        assertNull(FanartSettingsRules.step(0, 1, 0))
        // A stored value that is no longer one of the choices.
        assertNull(FanartSettingsRules.step(-1, 1, 3))
    }

    @Test
    fun `a slider goes in whole steps and stays inside its ends`() {
        assertEquals(5, FanartSettingsRules.slide(0, 1, 5, -50..50))
        assertEquals(50, FanartSettingsRules.slide(48, 1, 5, -50..50))
        assertEquals(-50, FanartSettingsRules.slide(-50, -1, 5, -50..50))
        assertEquals(1, FanartSettingsRules.slide(0, 1, 0, 0..9))
    }

    @Test
    fun `a click on the line lands on a step`() {
        assertEquals(0, FanartSettingsRules.slideTo(0.51f, 5, -50..50))
        assertEquals(-50, FanartSettingsRules.slideTo(-1f, 5, -50..50))
        assertEquals(50, FanartSettingsRules.slideTo(2f, 5, -50..50))
        assertEquals(0.5f, FanartSettingsRules.share(0, -50..50))
        assertEquals(0f, FanartSettingsRules.share(3, 3..3))
    }

    @Test
    fun `a letter goes to the next choice that starts with it`() {
        val labels = listOf("Dutch", "English", "Estonian", "French")
        assertEquals(1, FanartSettingsRules.jump(labels, 0, 'e'))
        assertEquals(2, FanartSettingsRules.jump(labels, 1, 'e'))
        assertEquals(1, FanartSettingsRules.jump(labels, 2, 'E'))
        assertNull(FanartSettingsRules.jump(labels, 0, 'z'))
        assertNull(FanartSettingsRules.jump(emptyList(), 0, 'a'))
    }

    @Test
    fun `a name in focus is never set smaller than at rest`() {
        listOf("HDR", "A name of about thirty-five letters", "A very long name that nobody would ever want to read twice").forEach {
            val (thin, heavy) = FanartSettingsRules.nameSize(it)
            assertTrue(heavy > thin)
        }
    }
}
