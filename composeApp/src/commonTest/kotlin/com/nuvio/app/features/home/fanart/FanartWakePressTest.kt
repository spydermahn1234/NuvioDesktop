package com.nuvio.app.features.home.fanart

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FanartWakePressTest {
    @Test fun heldWakeKeyConsumesTheWholePress() {
        val press = FanartWakePress<String>()
        press.begin("OK")
        assertTrue(press.consume("OK", down = true))
        assertTrue(press.consume("OK", down = true))
        assertTrue(press.consume("OK", down = false))
        assertFalse(press.consume("OK", down = true))
        assertFalse(press.consume("OK", down = false))
    }

    @Test fun otherKeysDoNotReleaseTheWakePress() {
        val press = FanartWakePress<String>()
        press.begin("OK")
        assertFalse(press.consume("LEFT", down = true))
        assertFalse(press.consume("LEFT", down = false))
        assertTrue(press.consume("OK", down = false))
    }

    @Test fun focusLossClearsThePress() {
        val press = FanartWakePress<String>()
        assertFalse(press.consume("OK", down = true))
        press.begin("OK")
        press.clear()
        assertFalse(press.consume("OK", down = false))
        assertFalse(press.consume("OK", down = true))
    }
}
