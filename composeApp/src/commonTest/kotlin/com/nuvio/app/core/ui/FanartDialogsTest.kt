// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.core.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FanartDialogsTest {
    @Test
    fun `a menu steps over what cannot be done and stops at its ends`() {
        val enabled = listOf(true, false, false, true, false)
        assertEquals(3, fanartMenuStep(0, 1, enabled))
        assertEquals(3, fanartMenuStep(3, 1, enabled))
        assertEquals(0, fanartMenuStep(3, -1, enabled))
        assertEquals(0, fanartMenuStep(0, -1, enabled))
        assertEquals(0, fanartMenuStep(0, 1, emptyList()))
    }

    @Test
    fun `the bar's words get smaller when there are many`() {
        val few = listOf("Home", "Library", "Live TV", "Settings")
        val all = listOf("Home", "Search", "What to watch", "Discover", "Library", "Live TV", "YouTube", "Music", "Games", "Settings")
        assertEquals(37, fanartBarSize(few))
        assertTrue(fanartBarSize(all) in 26..32)
        assertEquals(37, fanartBarSize(emptyList()))
    }
}
