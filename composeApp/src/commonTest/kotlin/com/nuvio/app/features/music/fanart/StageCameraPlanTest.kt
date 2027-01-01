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

    private val filmStory = StageCinema.plan(SongShape(listOf(
        SongSection(0, 8_000, SectionKind.Intro),
        SongSection(8_000, 40_000, SectionKind.Instrumental),
        SongSection(40_000, 48_000, SectionKind.Chorus),
        SongSection(48_000, 56_000, SectionKind.Verse),
        SongSection(56_000, 64_000, SectionKind.Chorus),
        SongSection(64_000, 72_000, SectionKind.Outro),
    )), 72_000)

    @Test fun wholeFilmAvoidsLoopsWithoutChangingTheMusicalAnchorsOrCutTimes() {
        val gallery = listOf("opening", "b", "c", "fresh-one", "fresh-two", "refrain", "finale")
        val portraits = gallery.associateWith { face(.23f) }
        val list = ShotList(listOf(Shot(0,"opening","opening"), Shot(8000,"b","part"),
            Shot(16000,"c","long part"), Shot(24000,"b","long part"), Shot(32000,"c","long part"),
            Shot(40000,"refrain","chorus"), Shot(48000,"b","verse"),
            Shot(56000,"finale","last chorus"), Shot(64000,"opening","opening reprise")))
        fun edit() = StageCameraPlan.edit(list, gallery, portraits, emptyMap(), 1080f, filmStory)!!
        val result = edit()
        assertEquals(result.shots, edit().shots)
        assertEquals(list.shots.map { it.fromMs }, result.shots.map { it.fromMs })
        for (at in listOf(0L, 40000L, 56000L, 64000L)) {
            assertEquals(list.at(at), result.at(at))
        }
        assertTrue(result.shots.filter { it.fromMs in 8000L..32000L }.map { it.url }.distinct().size > 2)
        assertTrue(result.shots.any { it.why.endsWith("film edit") })
        assertTrue(result.shots.filter { it.why.endsWith("film edit") }.all {
            StageQuality.framingGrade(portraits[it.url], PictureFrame.NONE).clear
        })
    }

    @Test fun approachingTheRefrainCanOutweighTheBestIsolatedCut() {
        val story = StageCinema.plan(SongShape(listOf(
            SongSection(0, 20_000, SectionKind.Intro),
            SongSection(20_000, 40_000, SectionKind.Chorus),
        )), 40_000)
        val wide = face(.15f)
        val pictures = mapOf("opening" to wide.copy(faces = wide.faces + Box(.65f,.2f,.78f,.35f)),
            "planned-wide" to wide, "medium" to face(.165f), "refrain" to wide)
        val opening = Shot(0,"opening","opening")
        val ordinary = Shot(8000,"planned-wide","part")
        val refrain = Shot(19000,"refrain","chorus")
        val urls = pictures.keys.toList()
        val short = StageCameraPlan.edit(ShotList(listOf(opening, ordinary)), urls, pictures, emptyMap(), 1080f, story)!!
        // With no next cut, the original is the best isolated choice.
        assertEquals("planned-wide", short.at(8000)?.url)
        val film = StageCameraPlan.edit(ShotList(listOf(opening, ordinary, refrain)), urls, pictures, emptyMap(), 1080f, story)!!
        // On the path into a wide hero shot, use the slightly closer preceding portrait.
        assertEquals("medium", film.at(8000)?.url)
        assertEquals(refrain, film.at(19000))
    }

    @Test fun unknownUnsafeOrNonCoverGalleryCannotReplaceSafeOriginals() {
        val gallery = listOf("opening", "a", "b", "unknown", "cropped", "blank-edge", "refrain")
        val portraits = gallery.filter { it != "unknown" }.associateWith {
            if (it == "cropped") face(.23f,.97f) else face(.23f)
        }
        val frames = mapOf("blank-edge" to PictureFrame(1f,120f,0f))
        val list = ShotList(listOf(Shot(0,"opening","opening"), Shot(8000,"a","part"),
            Shot(16000,"b","part"), Shot(24000,"a","part"), Shot(32000,"b","part"),
            Shot(40000,"refrain","chorus")))
        assertEquals(list.shots, StageCameraPlan.edit(list, gallery, portraits, frames, 1080f, filmStory)!!.shots)
    }

    @Test fun lateFilmPlanJoinsWithoutReplacingCommittedShotOrUpcomingCut() {
        val gallery = listOf("opening", "b", "c", "fresh-one", "fresh-two", "refrain")
        val portraits = gallery.associateWith { face(.23f) }
        val list = ShotList(listOf(Shot(0,"opening","opening"), Shot(8000,"b","part"),
            Shot(16000,"c","part"), Shot(24000,"b","part"), Shot(32000,"c","part"),
            Shot(40000,"refrain","chorus")))
        val edited = StageCameraPlan.edit(list, gallery, portraits, emptyMap(), 1080f, filmStory)!!
        // At 14 seconds the third slot is already inside the existing ahead lock.
        val joined = ShotRules.join(list, edited, 14_000, gallery)!!
        assertEquals(list.at(14000), joined.at(14000))
        assertEquals(list.at(16000), joined.at(16000))
        assertEquals(list.at(40000), joined.at(40000))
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
