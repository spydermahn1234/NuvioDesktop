package com.nuvio.app.features.music.parts

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** fork:the-band - a graphics card may end Nuvio once, never twice. */
class CardTrialTest {
    private val mark = File(Files.createTempDirectory("card-trial").toFile(), "webgpu/trying")

    @Test
    fun aCardThatEndedNuvioIsNotUsedAgain() {
        val first = CardTrial(mark)
        assertFalse(first.endedNuvio)
        first.begin()
        // Nuvio ends here, and nothing of it runs any more.
        assertTrue(CardTrial(mark).endedNuvio)
        first.over()
    }

    @Test
    fun aRightAnswerOrAnOrdinaryFaultLeavesNoMark() {
        val trial = CardTrial(mark)
        trial.begin()
        assertTrue(mark.exists())
        trial.over()
        assertFalse(mark.exists())
        trial.begin()
        assertFalse(mark.exists(), "Once trusted, always trusted while Nuvio runs")
        assertFalse(CardTrial(mark).endedNuvio)
    }

    @Test
    fun theEndOfOneThatNeverBeganLeavesTheMarkOfAnother() {
        mark.parentFile.mkdirs()
        mark.writeText("x")
        val trial = CardTrial(mark)
        trial.over()
        assertTrue(CardTrial(mark).endedNuvio)
    }
}
