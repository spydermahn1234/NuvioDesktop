package com.nuvio.app.features.lights

import com.nuvio.app.features.player.PlayerBedtime
import com.nuvio.app.features.player.PlayerBedtimeRules
import com.nuvio.app.features.watchprogress.WatchProgressClock
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** fork:bedtime - "Stop after this episode" survives the player reopening on the same show's next episode only. */
class PlayerBedtimeCarryTest {
    @AfterTest
    fun reset() = PlayerBedtime.set(false)

    @Test
    fun rulesKeepItOnlyForAReopenOnTheSameShow() {
        assertTrue(PlayerBedtimeRules.keepOnClose(armed = true, carriedFor = "tt1"))
        assertFalse(PlayerBedtimeRules.keepOnClose(armed = true, carriedFor = null))
        assertFalse(PlayerBedtimeRules.keepOnClose(armed = false, carriedFor = "tt1"))
        assertTrue(PlayerBedtimeRules.keepOnOpen(armed = true, carriedFor = "tt1", openingFor = "tt1", sinceCarryMs = 30_000))
        assertFalse(PlayerBedtimeRules.keepOnOpen(armed = true, carriedFor = "tt1", openingFor = "tt2", sinceCarryMs = 30_000))
        assertFalse(PlayerBedtimeRules.keepOnOpen(armed = true, carriedFor = null, openingFor = "tt1", sinceCarryMs = 30_000))
        val late = PlayerBedtimeRules.CARRY_WINDOW_MS + 1
        assertFalse(PlayerBedtimeRules.keepOnOpen(armed = true, carriedFor = "tt1", openingFor = "tt1", sinceCarryMs = late))
    }

    @Test
    fun nextEpisodeReopeningThePlayerKeepsBedtime() {
        PlayerBedtime.playerOpened("tt1")
        PlayerBedtime.set(true)
        PlayerBedtime.carryTo("tt1")
        PlayerBedtime.playerClosed()
        assertTrue(PlayerBedtime.armed.value)
        PlayerBedtime.playerOpened("tt1")
        assertTrue(PlayerBedtime.armed.value)
        // Carried once: leaving that player now clears it.
        PlayerBedtime.playerClosed()
        assertFalse(PlayerBedtime.armed.value)
    }

    @Test
    fun aCarryOpenedAfterTheWindowClearsBedtime() {
        PlayerBedtime.set(true)
        PlayerBedtime.carryTo("tt1")
        PlayerBedtime.playerClosed()
        assertTrue(PlayerBedtime.armed.value)
        // Backed out of the streams screen; the same show is played much later.
        PlayerBedtime.playerOpened("tt1", nowMs = WatchProgressClock.nowEpochMs() + PlayerBedtimeRules.CARRY_WINDOW_MS + 1)
        assertFalse(PlayerBedtime.armed.value)
    }

    @Test
    fun leavingThePlayerClearsBedtime() {
        PlayerBedtime.playerOpened("tt1")
        PlayerBedtime.set(true)
        PlayerBedtime.playerClosed()
        assertFalse(PlayerBedtime.armed.value)
    }

    @Test
    fun aCarryThatOpensAnotherTitleClearsBedtime() {
        PlayerBedtime.set(true)
        PlayerBedtime.carryTo("tt1")
        PlayerBedtime.playerClosed()
        PlayerBedtime.playerOpened("tt2")
        assertFalse(PlayerBedtime.armed.value)
    }

    @Test
    fun carryWithoutBedtimeDoesNothing() {
        PlayerBedtime.carryTo("tt1")
        PlayerBedtime.playerClosed()
        PlayerBedtime.playerOpened("tt1")
        assertFalse(PlayerBedtime.armed.value)
    }
}
