package com.nuvio.app.core.ui

import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Tap versus hold on the select key. Real time rather than a virtual clock (the module has no
 * coroutines-test): a tap releases well inside the timeout, a hold waits well past it.
 */
class HoldToSelectStateTest {
    private var selects = 0
    private var holds = 0
    private val onSelect: () -> Unit = { selects++ }
    private val onHold: () -> Unit = { holds++ }

    @AfterTest
    fun reset() {
        HoldToSelect.enabled = true
        HoldToSelect.stopSwallowingRelease()
    }

    @Test
    fun `a press arriving after the swallow went stale is a new press`() {
        HoldToSelect.startSwallowingRelease()
        assertTrue(HoldToSelect.isLikelyRepeat())
        HoldToSelect.stopSwallowingRelease()
        assertFalse(HoldToSelect.isLikelyRepeat())
    }

    @Test
    fun `a menu knows whether a held key or a right-click opened it`() {
        ContextMenuInvocation.recordKeyboardInvocation(IntOffset(10, 20))
        assertEquals(IntOffset(10, 20), ContextMenuInvocation.consume())
        assertTrue(ContextMenuInvocation.lastConsumedFromKeyboard, "keyboard menus focus their first row")

        ContextMenuInvocation.recordSecondaryPress(IntOffset(30, 40))
        assertEquals(IntOffset(30, 40), ContextMenuInvocation.consume())
        assertFalse(ContextMenuInvocation.lastConsumedFromKeyboard, "right-click menus follow the cursor")

        // Nothing pending: a menu opened with no position is not a keyboard menu either.
        ContextMenuInvocation.consume()
        assertFalse(ContextMenuInvocation.lastConsumedFromKeyboard)
    }
}
