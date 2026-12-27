package com.nuvio.app.features.music.fanart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StageProofTest {
    private val all = listOf("a", "b", "c", "d", "bad")

    @Test
    fun aPictureLeftOutBeforeTheStartIsProvedByTheOthers() {
        val proof = StageProof()
        assertNull(proof.look("a", all, setOf("bad")))
        assertNull(proof.look("a", all, setOf("bad")))
        assertNull(proof.look("b", all, setOf("bad")))
        assertEquals(true, proof.look("c", all, setOf("bad"))?.first)
    }

    @Test
    fun oneLeftOutSinceTheStartSaysNothingAboutARestart() {
        val proof = StageProof()
        proof.look("a", all, emptySet())
        for (art in listOf("b", "c", "d")) assertNull(proof.look(art, all, setOf("bad")))
        assertEquals(false, proof.look("bad", all, setOf("bad"))?.first)
    }
}
