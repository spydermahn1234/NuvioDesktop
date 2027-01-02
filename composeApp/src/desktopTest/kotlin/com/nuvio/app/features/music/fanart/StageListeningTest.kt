package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.parts.Part
import com.nuvio.app.features.music.parts.SongParts
import com.nuvio.app.features.music.visualiser.MAP_BANDS
import com.nuvio.app.features.music.visualiser.Onset
import com.nuvio.app.features.music.visualiser.SongShape
import com.nuvio.app.features.music.visualiser.TrackMap
import kotlin.test.*

class StageListeningTest {
    private val frames = 480
    private val shape = SongShape(emptyList())
    private fun audio(hits: List<Int> = emptyList(), rise: Boolean = false, complete: Boolean = true): TrackMap {
        val level = ByteArray(frames) { if (rise && it < 240) 75 else 120 }
        val onsets = ByteArray(frames)
        hits.forEach { onsets[it] = Onset.KICK.toByte() }
        return TrackMap(frames, ByteArray(frames * MAP_BANDS), level, level, level, onsets, null, complete)
    }

    private fun stems(voice: Boolean, complete: Boolean = true): SongParts {
        val levels = Part.entries.map { part ->
            ByteArray(frames) { i ->
                when {
                    part == Part.Bass -> 110
                    part == Part.Voice && voice && i !in 80 until 320 -> 100
                    else -> 0
                }
            }
        }
        return SongParts(frames, levels, ByteArray(frames), complete)
    }

    @Test fun corroboratesDrumReturnAndRewinds() {
        val kicks = listOf(240, 260, 280)
        val plan = assertNotNull(StageListening.plan(audio(kicks, true), null, shape, 12000L))
        assertEquals(listOf(6000L), plan.arrivals)
        val lead = plan.frame(5600L)
        assertTrue(lead.camera < .6f && lead.light < .7f)
        assertTrue(plan.frame(6700L).light > 1f)
        assertEquals(lead, plan.frame(5600L))
        assertEquals(StageListening.Frame(), plan.frame(8000L))
        assertTrue(StageListening.plan(audio(kicks), null, shape, 12000L)!!.arrivals.isEmpty())
        assertTrue(StageListening.plan(audio(listOf(240), true), null, shape, 12000L)!!.arrivals.isEmpty())
    }

    @Test fun vocalEvidenceAndInstrumentalLighting() {
        val plan = StageListening.plan(audio(), stems(true), shape, 12000L)!!
        assertEquals("Bass", plan.frame(5000L).label)
        assertTrue(plan.frame(5000L).light > 1f)
        assertEquals("Voice entry", plan.frame(7900L).label)
        assertTrue(plan.frame(8000L).light < 1f)
        for (unusable in listOf(null, stems(false), stems(true, false))) {
            assertEquals(StageListening.Frame(), StageListening.plan(audio(), unusable, shape, 12000L)!!.frame(5000L))
        }
    }

    @Test fun silenceAndGuards() {
        assertNull(StageListening.plan(audio(complete = false), null, shape, 12000L))
        assertNull(StageListening.plan(audio(), null, SongShape(emptyList(), still = true), 12000L))
        val track = audio()
        track.level.fill(0, 80, 240)
        val plan = StageListening.plan(track, null, shape, 24000L)!!
        assertEquals("Quiet", plan.frame(4000L).label)
        val reading = StageDirection(null, null, listOf(3000L..5000L))
        assertEquals(1f, plan.cameraAt(4000L, reading, StageChoreography.Plan()))
        val reserved = StageChoreography.Plan(listOf(StageChoreography.Span(StageChoreography.Lead.Pile, 3500L, 4500L)))
        assertEquals(1f, plan.cameraAt(4000L, StageDirection(null, null, emptyList()), reserved))
        assertEquals(StageListening.Frame(), plan.frame(13000L))
    }
}
