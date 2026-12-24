package com.nuvio.app.features.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Nick, Dec 24 2026: the phone remote has what he uses, so 21 of the 42 shortcuts have no key. */
class ShortcutsWithoutAKeyTest {
    @Test
    fun elevenPlayerActionsHaveNone() {
        val none = PlayerShortcutAction.entries.filter { PlayerShortcutsRepository.defaultKeyCode(it) == NO_KEY }
        assertEquals(11, none.size)
        val kept = PlayerShortcutAction.entries - none.toSet()
        assertEquals(kept.size, kept.map(PlayerShortcutsRepository::defaultKeyCode).distinct().size)
    }

    @Test
    fun tenAppActionsHaveNoneAndNoneAnswersToATypedCharacter() {
        AppShortcutAction.entries.forEach(AppShortcutsRepository::resetToDefault)
        assertEquals(10, AppShortcutAction.entries.count { AppShortcutsRepository.keyCode(it) == NO_KEY })
        // A typed character is sent with code 0 (GamepadKeyInjector.typeCharacter).
        assertNull(AppShortcutsRepository.actionForKeyCode(0))
        assertNull(PlayerShortcutsRepository.actionForKeyCode(0))
        assertEquals("No key", playerShortcutKeyCodeLabel(NO_KEY))
    }
}
