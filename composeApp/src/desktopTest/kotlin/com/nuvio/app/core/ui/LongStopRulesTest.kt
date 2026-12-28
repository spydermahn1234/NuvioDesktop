package com.nuvio.app.core.ui

import com.nuvio.app.features.music.parts.ModelGate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** fork:long-stops */
class LongStopRulesTest {
    private fun at(cls: String, method: String) = StackTraceElement(cls, method, null, 1)

    @Test
    fun aThreadThatOnlyWaitsIsLeftOut() {
        assertFalse(LongStopRules.works(Thread.State.RUNNABLE, arrayOf(at("sun.nio.ch.WEPoll", "wait"))))
        assertFalse(LongStopRules.works(Thread.State.WAITING, arrayOf(at("a.B", "c"))))
        assertTrue(LongStopRules.works(Thread.State.RUNNABLE, arrayOf(at("ai.onnxruntime.OrtSession", "run"))))
    }

    @Test
    fun theLineNamesWhatWasSeenMostAndWhereItCameFrom() {
        val stack = arrayOf(at("org.jetbrains.skiko.redrawer.Direct3DRedrawer", "swap"), at("x.Y", "z"), at("com.nuvio.app.MainKt", "main"))
        val line = LongStopRules.line(stack, 2)
        assertEquals("Direct3DRedrawer.swap < Y.z < ... MainKt.main", line)
        assertEquals("612 ms | UI: 2x $line || 1x a | others: none at work | graphics card: people 31 ms", LongStopRules.said(612, listOf("a", line, line), emptyList(), "people 31 ms"))
    }

    @Test
    fun theGateSaysWhatHadItsTurn() {
        val gate = ModelGate()
        val from = System.nanoTime()
        gate.run("people") { Thread.sleep(30) }
        val to = System.nanoTime()
        gate.run("parts 3") { Thread.sleep(5) }
        assertTrue(Regex("people \\d+ ms").matches(gate.during(from, to)), gate.during(from, to))
        assertEquals("", gate.during(from - 2_000_000, from - 1_000_000))
    }
}
