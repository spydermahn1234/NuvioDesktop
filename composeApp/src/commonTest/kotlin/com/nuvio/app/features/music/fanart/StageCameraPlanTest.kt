package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongSection
import com.nuvio.app.features.music.visualiser.SongShape
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.math.abs

class StageCameraPlanTest {
    private val story = StageCinema.plan(SongShape(listOf(
        SongSection(0, 10000, SectionKind.Intro),
        SongSection(10000, 42000, SectionKind.Verse),
        SongSection(42000, 60000, SectionKind.Chorus)
    ), drops = emptyList(), builds = emptyList(), quiet = emptyList()), 60000)
    private fun face(h: Float, x: Float = .5f) = PictureFacts(true,
        listOf(Box(x - .08f, .2f, x + .08f, .2f + h)), .5f, .3f, 1920, 1080)
    private val art = mapOf("wide" to face(.1f), "near" to face(.38f), "side" to face(.1f, .8f))

    @Test fun chooseWideThenMatchAndHold() {
        val urls = art.keys.toList()
        assertEquals("wide", StageCameraPlan.opening(urls, art.filterKeys { it != "side" }, "song"))
        val list = ShotList(listOf(Shot(0,"wide","opening"), Shot(9000,"side","verse"),
            Shot(24000,"other","verse"), Shot(41100,"wide","chorus")))
        val result = StageCameraPlan.edit(list, urls, art, emptyMap(), 1080f, story)!!
        assertEquals(listOf("wide","near","wide"), result.shots.map { it.url })
        assertEquals(listOf(0L,9000L,41100L), result.shots.map { it.fromMs })
    }

    @Test fun noDatesFromUploadIds() {
        assertNull(StageCameraPlan.source("cdn/1995/123.jpg?year=2020").date)
        val source = StageCameraPlan.source("cdn/concert-shot-1995-guitar.jpg")
        assertEquals("concert", source.type)
        assertEquals("1995", source.date)
        assertEquals("guitar", source.subject)
    }

    @Test fun continuousDissolveAndAnticipation() {
        val list = ShotList(listOf(Shot(0,"wide","opening"),Shot(9000,"near","verse")))
        fun pose(ms: Long) = StageCameraPlan.lens(story.frame(ms).lens, story, list, ms)
        assertTrue(pose(9600).push > story.frame(9600).lens.push)
        val a = pose(9100).x
        val b = pose(9350).x
        val c = pose(9600).x
        assertTrue((b-a)*(c-b) > 0f)
        for (ms in 6000L..13000L step 10L) {
            assertTrue(abs(pose(ms).x - pose(ms-10).x) < 1f)
            assertTrue(pose(ms).push in 0f..0.20f)
        }
    }
}
