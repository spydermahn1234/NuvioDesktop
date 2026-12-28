package com.nuvio.app.features.music.parts

import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException

/** fork:clean-close */
class ModelGateTest {
    @Test
    fun closingWaitsForWhatRunsAndLetsNothingElseBegin() {
        val gate = ModelGate()
        val inside = CountDownLatch(1)
        val go = CountDownLatch(1)
        val done = AtomicBoolean()
        val running = thread { gate.run { inside.countDown(); go.await(); done.set(true) } }
        inside.await()
        assertFalse(gate.closed(50))
        assertFailsWith<CancellationException> { gate.run { error("must not run") } }
        gate.free { error("must not run") }
        go.countDown()
        assertTrue(gate.closed(5_000))
        assertTrue(done.get())
        running.join()
    }

    @Test
    fun anOpenGateIsNotInTheWay() {
        val gate = ModelGate()
        assertEquals(3, gate.run { gate.run { 3 } })
        var freed = false
        gate.free { freed = true }
        assertTrue(freed)
    }

    @Test
    fun mpvsWordsForATakenDevice() {
        assertTrue(com.nuvio.app.features.music.isNoSoundDevice("Playback loading failed: audio output initialization failed"))
        assertFalse(com.nuvio.app.features.music.isNoSoundDevice("Playback loading failed: loading failed"))
    }
}
