package com.nuvio.app.features.settings

import kotlin.test.Test
import kotlin.test.assertEquals

// fork:home-style settings - the menu screen's groups, breadcrumb and columns.
class HomeSettingsRulesTest {
    private data class Item(val name: String, val group: DesktopSettingsGroup)

    @Test
    fun groupsKeepTheShownOrder() {
        val items = listOf(
            Item("Addons", DesktopSettingsGroup.Sources),
            Item("Home", DesktopSettingsGroup.HomeAndLook),
            Item("Streams", DesktopSettingsGroup.Sources),
            Item("Player", DesktopSettingsGroup.Playback),
        )
        val groups = HomeSettingsRules.groups(items) { it.group }
        assertEquals(
            listOf(DesktopSettingsGroup.Sources, DesktopSettingsGroup.HomeAndLook, DesktopSettingsGroup.Playback),
            groups.map { it.group },
        )
        // A group split up by a reorder is still one column, in the shown order.
        assertEquals(listOf("Addons", "Streams"), groups.first().items.map { it.name })
    }

    @Test
    fun noItemsNoGroups() {
        assertEquals(emptyList(), HomeSettingsRules.groups(emptyList<Item>()) { it.group })
    }

    @Test
    fun crumbs() {
        assertEquals(listOf("SETTINGS"), HomeSettingsRules.crumbs(null))
        assertEquals(listOf("SETTINGS"), HomeSettingsRules.crumbs(" "))
        assertEquals(listOf("SETTINGS", "LIVE TV"), HomeSettingsRules.crumbs("Live TV"))
    }

    @Test
    fun columns() {
        assertEquals(1, HomeSettingsRules.columns(0))
        assertEquals(3, HomeSettingsRules.columns(3))
        assertEquals(4, HomeSettingsRules.columns(7))
    }

    @Test
    fun stacksFillEveryColumnEvenly() {
        // Sources 7, Home and look 4, Playback 4, Home theatre 3, More to watch 3, Account 2, System 2.
        val stacks = HomeSettingsRules.stack(listOf(7, 4, 4, 3, 3, 2, 2), 4)
        assertEquals(listOf(listOf(0), listOf(1, 5), listOf(2, 6), listOf(3, 4)), stacks)
    }
}
