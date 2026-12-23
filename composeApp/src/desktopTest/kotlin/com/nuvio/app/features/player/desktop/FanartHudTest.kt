package com.nuvio.app.features.player.desktop

import com.nuvio.app.features.player.DesktopHudLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** fork:fanart-look - the player's fan-art layout (`player-ui/fanart.js` and `.css`), what can be checked without a browser. */
class FanartHudTest {
    private fun resource(name: String): String =
        checkNotNull(javaClass.classLoader.getResource("player-ui/$name")) { "missing player-ui/$name" }.readText()

    /** The player menu sends a layout by its place in the list, so the page's list and the enum are one order. */
    @Test
    fun theMenuListsTheLayoutsInTheEnumsOrder() {
        val list = resource("controls.js").substringAfter("const hudLayoutItems = [").substringBefore("].map(")
        val named = Regex("""\["([a-z]+)", "[^"]+", "player_hud_[a-z_]+"]""").findAll(list).map { it.groupValues[1] }.toList()
        assertEquals(DesktopHudLayout.entries.map { it.name.lowercase() }, named)
    }

    /** DESIGN.md: flat black, no gradient, no rounded corner. */
    @Test
    fun theLookHasNoGradientAndNoRoundedCorner() {
        val css = resource("fanart.css").replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), "")
        assertFalse("gradient(" in css)
        assertTrue(Regex("""border-radius:\s*([^;]+);""").findAll(css).all { it.groupValues[1].trim() == "0" })
    }

    /** The page is controls.js with fanart.js joined on, so the hooks it is called through have to stay in controls.js. */
    @Test
    fun theHooksAreInTheOldPage() {
        val js = resource("controls.js")
        listOf("render()", "takeModal(modal)", "closed()", "reset()", "volume(localVolume, localMuted)", "pill()", "clearance()").forEach { hook ->
            assertTrue("window.fanartHud.$hook" in js, hook)
        }
    }
}
