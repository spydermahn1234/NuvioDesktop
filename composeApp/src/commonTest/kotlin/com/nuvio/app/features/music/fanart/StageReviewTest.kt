package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartDirector.Show
import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.FanartShowRules.Word
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StageReviewTest {
    private val grid = (0L..8000L step 500L).toList()
    private val face = PictureFacts(true, listOf(Box(.4f, .2f, .6f, .6f)), .5f, .3f, 1920, 1080)
    private fun line(start: Long, count: Int = 1) = Scene(Kind.Line, start, start + 1200L,
        List(count) { Word("test", start + it * 150L, start + it * 150L + 140L) })

    private fun review(acts: List<Act>, beats: List<Long> = grid, prior: StageReview.Report? = null) =
        StageReview.rehearse(acts.indices.map { line(it * 1500L, if (it == 2) 6 else 1) },
            Show(acts, emptyList(), null), beats, false, null, null, emptyMap(), emptyMap(),
            1080f, prior, if (prior == null) 0 else 1)

    @Test fun restraintIsLocal() {
        val r = review(listOf(Act.Shake, Act.Jump, Act.Turn, Act.Spiral, Act.Orbit))
        assertEquals(listOf(Act.Shake, Act.Poster, Act.Poster, Act.Spiral, Act.Poster), r.show.acts)
        assertEquals(3, r.changes)
        assertEquals("high", r.decisions.first().confidence)
        assertEquals("low", r.decisions.last().confidence)
        assertTrue(r.decisions.last().reason.contains("retired neck-ring"))
        assertEquals(Act.Poster, review(listOf(Act.Shake), emptyList()).show.acts.single())
        assertEquals(Act.Shake, review(listOf(Act.Blink), prior = review(listOf(Act.Shake))).show.acts.single())
    }

    @Test fun retiredRingCannotReturnThroughLegacyDirection() {
        assertEquals(Act.Poster, FanartDirector.portraitFallback(Act.Orbit, true))
        assertEquals(Act.Poster, FanartDirector.portraitFallback(Act.Orbit, false))
        assertEquals(Act.Poster, FanartDirector.portraitFallback(Act.Mouth, false))
        assertEquals(Act.Mouth, FanartDirector.portraitFallback(Act.Mouth, true))
        assertEquals(Act.Inside, FanartDirector.portraitFallback(Act.Inside, false))
        assertTrue(!face.allows(Act.Orbit))
        val legacy = StageReview.Report(Show(listOf(Act.Orbit), emptyList(), null),
            listOf(StageReview.Decision(Act.Orbit, Act.Orbit, "high", "old direction")))
        assertEquals(Act.Poster, review(listOf(Act.Mouth), prior = legacy).show.acts.single())
    }

    @Test fun countdownRejectsCompetingCut() {
        val show = Show(listOf(Act.Count, Act.Count), listOf(FanartDirector.Cut(1300L, 1800L, 0, true)), null)
        val r = StageReview.rehearse(listOf(line(0), line(1500)), show, grid, false, null, null,
            emptyMap(), emptyMap(), 1080f, null, 0)
        assertEquals(show.acts, r.show.acts)
        assertTrue(r.show.cuts.isEmpty())
    }

    @Test fun keepMotifAndChangeAccidentalRepeatOnly() {
        fun shots(why: String) = ShotList(listOf("a","b","a","b").mapIndexed { i, url ->
            Shot(i * 8000L, url, if (i == 3) why else "verse")
        })
        val art = listOf("a","b","c")
        fun last(why: String) = StageReview.photos(shots(why), art, art.associateWith { face },
            emptyMap(), 1080f)!!.shots.last()
        assertEquals("c", last("verse").url)
        assertEquals("b", last("chorus").url)
        assertEquals(24000L, last("verse").fromMs)
    }

    @Test fun contrastAndSpacing() {
        assertTrue(StageReview.ceiling(1f) < StageReview.ceiling(0f))
        val cells = FanartShowRules.poster(List(7) { 1.4f }, quick = true)
        assertEquals(7, cells.size)
        for ((a,b) in cells.zipWithNext()) if (a.row == b.row)
            assertTrue(b.x - a.x - a.width >= .24f * a.size)
    }
}
