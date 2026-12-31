package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.StageTreatments.KindOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.assertSame

class StagePersonalityTest {
    private fun pick(plays: Int, recent: Int = 0, pin: Int? = null, liked: Boolean = false) =
        StagePersonality.choose("Portishead", "album", 1, plays, liked, pin, recent)

    @Test fun tracksKeepTheirAlbumAndArtist() {
        val a = pick(0)
        val b = StagePersonality.choose(" PORTISHEAD ", "album", 7, 2, false, null, 0)
        assertEquals(a.signature, b.signature)
        assertEquals(a.accent, b.accent)
        assertEquals(a.motif, b.motif)
        assertEquals(7, b.chapter)
        assertTrue(a.signature.motion < StagePersonality.signature("Nirvana").motion)
    }

    @Test fun editionsAreRepeatableAndRespectPins() {
        val art = listOf("a","b","c","d")
        assertEquals(art, pick(0).gallery(art))
        assertEquals(4, (0..3).map { pick(it).gallery(art) }.distinct().size)
        assertEquals(0, pick(3,liked = true).edition)
        for (n in 0..3) for (mask in 0..15) {
            val a = pick(n, mask)
            assertEquals(a, pick(12, 0, a.code, true))
        }
    }

    @Test fun seekPauseAndReopenDoNotCountTwice() {
        val h = StagePersonality.History()
        val run = h.begin(1L,"track") { pick(0,it) }
        assertFalse(run.observe(50000, 8))
        assertFalse(run.observe(-500, 8))
        assertFalse(run.observe(0, 8))
        repeat(11) { assertFalse(run.observe(1000,0)) }
        assertSame(run, h.begin(1L,"track") { pick(1,it) })
        assertTrue(run.observe(1000,StagePersonality.BURST))
        assertFalse(run.observe(1000,0))
        val next = h.begin(2L,"new") { pick(0,it) }
        assertTrue(next.production.quietStart)
        repeat(12) { next.observe(1000,0) }
        assertFalse(h.begin(3L,"third") { pick(0,it) }.production.quietStart)
    }

    @Test fun tasteOutranksRecentHistoryAndNeverDeletesCandidates() {
        val p = pick(1,StagePersonality.flag(KindOf.RackFocus))
        val normal = p.priority(StageTaste())
        assertEquals(KindOf.entries.toSet(), normal.toSet())
        assertEquals(KindOf.RackFocus,normal.last())
        assertEquals(KindOf.RackFocus,p.priority(StageTaste(mapOf(StageTaste.RACK_FOCUS to 1))).first())
        assertEquals(KindOf.RackFocus,p.priority(StageTaste(mapOf(StageTaste.RACK_FOCUS to -1))).last())
    }

    @Test fun playbackHistoryHasABound() {
        val full = (0..511).associate { it.toString() to 1 }
        val next = StagePersonality.increment(StagePersonality.increment(full,"0"),"512")
        assertEquals(512,next.size)
        assertEquals(2,next["0"])
        assertFalse("1" in next)
    }
}
