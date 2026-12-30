package com.nuvio.app.features.music.fanart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class StageFrameBufferTest {
    private class Frame(val time: Long) { var releases = 0 }

    @Test fun seekingRetainsOnlyTheDisplayedFrameUntilReplacement() {
        val a = Frame(0); val b = Frame(40); val c = Frame(80); val d = Frame(10_000)
        val buffer = StageFrameBuffer<Frame>({ it.time }, { it.releases++ })
        listOf(a, b, c).forEach { assertTrue(buffer.add(it)) }
        assertSame(b, buffer.at(40))
        buffer.seek()
        assertEquals(listOf(1, 0, 1), listOf(a, b, c).map { it.releases })
        assertNull(buffer.at(10_000))
        assertTrue(buffer.add(d))
        // Readiness polling isn't drawing: it must not release the previous visible frame.
        assertTrue(buffer.availableAt(10_000))
        assertEquals(0, b.releases)
        assertSame(d, buffer.at(10_000))
        assertEquals(1, b.releases)
        buffer.close()
        buffer.close()
        assertEquals(listOf(1, 1, 1, 1), listOf(a, b, c, d).map { it.releases })
    }

    @Test fun dropDoesNotReleaseTheDisplayedFrameAndCloseRefusesLateFrames() {
        val a = Frame(0); val b = Frame(40); val c = Frame(80); val late = Frame(120)
        val buffer = StageFrameBuffer<Frame>({ it.time }, { it.releases++ })
        listOf(a, b, c).forEach { buffer.add(it) }
        assertSame(a, buffer.at(0))
        buffer.dropBefore(100)
        assertEquals(listOf(0, 1, 0), listOf(a, b, c).map { it.releases })
        buffer.close()
        assertFalse(buffer.add(late))
        assertFalse(buffer.availableAt(120))
        assertNull(buffer.at(120))
        assertEquals(listOf(1, 1, 1, 1), listOf(a, b, c, late).map { it.releases })
    }

    @Test fun backwardsSeekAfterEofReopensEvenInsideOriginalSource() {
        assertFalse(StageFrameBuffer.restartAtEnd(99_000, 100_000))
        assertTrue(StageFrameBuffer.restartAtEnd(20_000, 100_000))
    }
}
