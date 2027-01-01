package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartDirector.Show
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.FanartShowRules.Word
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongSection
import com.nuvio.app.features.music.visualiser.SongShape
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StageMultipleTakesTest {
    private val shape = SongShape(listOf(SongSection(0L, 24000L, SectionKind.Verse)))
    private val cinema = StageCinema.plan(shape, 24000L)
    private val grid = (0L..24000L step 500L).toList()
    private fun line(at: Long) = Scene(Kind.Line, at, at + 2800L,
        listOf(Word("bright", at + 500L, at + 1100L), Word("music", at + 1100L, at + 1700L), Word("again", at + 1700L, at + 2400L)))
    private fun review(scenes: List<Scene>, primary: Show, other: List<Show>, beats: List<Long> = grid,
                       prior: StageReview.Report? = null, from: Int = 0, reduced: Boolean = false,
                       taste: StageTaste = StageTaste()) = StageReview.rehearse(scenes, primary, beats, reduced, null, null,
        emptyMap(), emptyMap(), 1080f, prior, from, cinema, taste) { other }
    private fun show(vararg acts: Act) = Show(acts.toList(), emptyList(), null)

    @Test fun actualPlannerOffersASecondTakeForMissingPortrait() {
        val scenes = listOf(line(0L))
        val first = FanartDirector.plan(scenes, shape, mapOf(0 to Act.Mouth), extras=StageExtras(), cinema=cinema) { _, _ -> 3 }
        val other = FanartDirector.plan(scenes, shape, extras=StageExtras(), cinema=cinema) { _, _ -> 3 }
        assertEquals(Act.Mouth, first.acts.single())
        assertEquals(Act.Weight, other.acts.single())
        val report = review(scenes, first, listOf(other))
        assertEquals(Act.Weight, report.show.acts.single())
        assertTrue(report.decisions.single().reason.contains("alternate Weight"))
    }
    @Test fun takesRespectBeatTasteReductionAndRetiredEffects() {
        val s = listOf(line(0L)); val first = show(Act.Mouth); val alternate = listOf(show(Act.Weight))
        assertEquals(Act.Poster, review(s, first, alternate, beats=emptyList()).show.acts.single())
        assertEquals(Act.Poster, review(s, first, alternate, reduced=true).show.acts.single())
        assertEquals(Act.Poster, review(s, first, alternate, taste=StageTaste(mapOf("Weight" to -3))).show.acts.single())
        for (a in listOf(Act.Orbit, Act.Fly, Act.Night)) assertEquals(Act.Poster, review(s,show(a),alternate).show.acts.single())
        assertEquals(Act.Poster, review(s, first, listOf(show(Act.Orbit),show(Act.Inside))).show.acts.single())
    }
    @Test fun existingAcceptedAndFrozenShotsAreNotReplaced() {
        val s = listOf(line(0L)); val alt = listOf(show(Act.Weight))
        assertEquals(Act.Fall, review(s,show(Act.Fall),alt).show.acts.single())
        val first = review(s,show(Act.Mouth),emptyList())
        assertEquals(Act.Poster, review(s,show(Act.Mouth),alt,prior=first,from=1).show.acts.single())
        val preserved = review(s,show(Act.Mouth),alt)
        assertEquals(Act.Weight, review(s,show(Act.Fall),emptyList(),prior=preserved,from=1).show.acts.single())
    }
    @Test fun neighbouringAccentAndCutBlockAlternative() {
        val s = listOf(line(0L),line(3500L))
        val first = show(Act.Mouth,Act.Fall); val alt=listOf(show(Act.Weight,Act.Poster))
        assertEquals(listOf(Act.Poster,Act.Fall),review(s,first,alt).show.acts)
        val cut = FanartDirector.Cut(2100L,2600L,0,false)
        assertEquals(Act.Poster, review(s.take(1),Show(listOf(Act.Mouth),listOf(cut),null),listOf(show(Act.Weight))).show.acts.single())
    }
    @Test fun alternativesPreferExplicitTasteOnlyAmongClearedCandidates() {
        val s = listOf(line(0L)); val first=show(Act.Mouth)
        val alt=listOf(show(Act.Weight),show(Act.Force))
        assertEquals(Act.Force, review(s,first,alt,taste=StageTaste(mapOf("Force" to 2))).show.acts.single())
        assertEquals(Act.Weight, review(s,first,alt,taste=StageTaste(mapOf("Force" to -3))).show.acts.single())
    }
}
