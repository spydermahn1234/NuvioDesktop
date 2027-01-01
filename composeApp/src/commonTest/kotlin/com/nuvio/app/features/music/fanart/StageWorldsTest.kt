package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.FanartShowRules.Word
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongSection
import com.nuvio.app.features.music.visualiser.SongShape
import kotlin.test.*

class StageWorldsTest {
    private val glyphs = listOf(.72f,1.45f,2.42f,1.8f).map { MonumentRules.Glyph(it,.94f,.23f) }
    private val source = StageWorlds.Photo(1600f,900f,listOf(Box(.46f,.18f,.57f,.38f)))
    private fun line(t:Long,each:Long=800L)=Scene(Kind.Line,t,t+each*4,
        listOf("I","RISE","THROUGH","STATIC").mapIndexed { n,w->Word(w,t+n*each,t+(n+1)*each) })
    @Test fun directorUsesOnlyFeasibleSlowWorldsAndKeepsOtherActs() {
        val lines=List(120) { line(1000L+it*4000L) }
        val shape=SongShape(listOf(SongSection(0,500000,SectionKind.Verse)))
        val good=FanartDirector.plan(lines,shape,extras=StageExtras(person=true,worldArts=4)) { _,_->0 }.acts
        assertTrue(StageWorlds.acts.all { it in good }, "$good")
        assertTrue(Act.Monument in good && Act.Mouth in good && Act.Inside in good)
        assertTrue(Act.Orbit !in good)
        val fewer=FanartDirector.plan(lines,shape,extras=StageExtras(person=true,worldArts=2)) { _,_->0 }.acts
        assertTrue(Act.Gallery !in fewer && Act.TypeArchitecture in fewer && Act.DoubleExposure in fewer)
        val no=FanartDirector.plan(lines,shape,extras=StageExtras(person=true,worldArts=1)) { _,_->0 }.acts
        assertEquals(setOf(Act.TypeArchitecture), no.filter { it in StageWorlds.acts }.toSet())
        val rap=List(100) { line(1000L+it*1000L,150L) }
        assertTrue(FanartDirector.plan(rap,shape,extras=StageExtras(person=true,worldArts=4)) { _,_->0 }.acts.none { it in StageWorlds.acts })
        val score=StageChoreography.Plan(StageChoreography.phrases(lines,good))
        for(a in StageWorlds.acts) {
            val s=lines[good.indexOf(a)]
            assertTrue(score.holds(s.inMs+20))
            assertFalse(score.busy(s.inMs+20,s.inMs+100))
        }
    }
    @Test fun realLengthSongsWithSinglePhotoGetAReadableWorldWithoutOverwritingLyrics() {
        val scenes=List(36) { line(1000L+it*4000L, 600L) }
        val acts=MutableList(scenes.size) { Act.Poster }
        acts[2]=Act.Loved
        acts[3]=Act.Rhyme
        StageWorlds.reserve(scenes,acts) { act,_ -> StageWorlds.required(act)<=1 }
        assertEquals(Act.Loved,acts[2])
        assertEquals(Act.Rhyme,acts[3])
        assertEquals(1,acts.count { it==Act.TypeArchitecture })
        assertTrue(acts.none { it==Act.Gallery || it==Act.DoubleExposure })
        assertTrue(scenes[acts.indexOf(Act.TypeArchitecture)].inMs<30_000L)
    }
    @Test fun eachRealWorldGetsItsOwnSpacedOpportunityAndRespectsEligibility() {
        val scenes=List(36) { line(1000L+it*4000L,800L) }
        val acts=MutableList(scenes.size){ Act.Poster }
        StageWorlds.reserve(scenes,acts) { act,i -> act!=Act.Gallery || i>=5 }
        val used=acts.indices.filter { acts[it] in StageWorlds.acts }
        assertEquals(StageWorlds.acts,used.map { acts[it] }.toSet())
        assertEquals(3,used.size)
        assertTrue(used.zipWithNext().all { (a,b) -> scenes[b].inMs-scenes[a].inMs>=24_000L })
        assertTrue(acts.indexOf(Act.Gallery)>=5)
    }
    @Test fun laterAnalysisGetsAFutureSlotInsteadOfSpendingItOnADeclinedPastLine() {
        val scenes=List(36) { line(1000L+it*4000L) }
        val acts=MutableList(scenes.size) { Act.Poster }
        StageWorlds.reserve(scenes,acts,from=14,already=mapOf(Act.Gallery to scenes[4].inMs)) { act,_ -> act!=Act.DoubleExposure }
        assertTrue(acts.take(14).all { it==Act.Poster })
        assertEquals(Act.TypeArchitecture,acts[14])
        assertTrue(Act.Gallery !in acts)
    }
    @Test fun singlePhotoWorldSurvivesTheRealCinemaAndReviewChain() {
        val scenes=List(36) { line(1000L+it*4000L,600L) }
        val shape=SongShape(listOf(SongSection(0L,145_000L,SectionKind.Verse)))
        val facts=PictureFacts(true,listOf(Box(.46f,.18f,.57f,.38f)),.4f,.4f,1600,900)
        val shots=ShotList(listOf(Shot(0L,"hero","opening")))
        val looks=mapOf("hero" to facts)
        val frames=mapOf("hero" to PictureFrame.NONE)
        val extra=StageExtras(person=true,shots=shots,looks=looks,worldArts=1)
        val proposed=FanartDirector.plan(scenes,shape,extras=extra,cinema=StageCinema.plan(shape,145_000L)) { _,_->0 }
        val reviewed=StageReview.rehearse(scenes,proposed,emptyList(),false,shots,"hero",looks,frames,1080f,null,0)
        assertEquals(1,reviewed.show.acts.count { it==Act.TypeArchitecture })
        assertTrue(reviewed.show.acts.none { it==Act.Gallery || it==Act.DoubleExposure })
        assertTrue(StageChoreography.phrases(scenes,reviewed.show.acts).any { it.allowsPops })
    }
    @Test fun galleryMovesOnlyThePhotosAndResolvesToTheSameFullFrame() {
        for(h in listOf(1080f,900f,800f)) {
            val first=StageWorlds.gallery(h,0f)
            val last=StageWorlds.gallery(h,1f)
            assertEquals(StageWorlds.page(h),first.hero.box)
            assertEquals(StageWorlds.page(h),last.hero.box)
            assertEquals(0f,last.left.alpha); assertEquals(0f,last.right.alpha)
            val middle=StageWorlds.gallery(h,.4f)
            assertTrue(middle.left.alpha>.9f && middle.right.alpha>.9f)
            assertTrue(middle.hero.box.area<StageWorlds.page(h).area*.7f)
            for(i in 0..30) {
                val f=StageWorlds.gallery(h,i/30f)
                for(p in listOf(f.left,f.hero,f.right)) {
                    assertTrue(StageWorlds.inside(p.box,StageWorlds.page(h)))
                    val crop=assertNotNull(StageWorlds.fit(source,p.box,kotlin.math.abs(p.tilt)+22f))
                    assertTrue(StageWorlds.inside(p.box,crop.image))
                    assertTrue(crop.heads.all { StageWorlds.inside(it,p.box) })
                }
            }
        }
    }
    @Test fun nativeLyricsAndAperturesStayInTheirOwnSpace() {
        for(h in listOf(1080f,900f,800f)) {
            val fit=assertNotNull(StageWorlds.heroFit(source,h,PictureFrame.NONE))
            val cells=assertNotNull(StageWorlds.lyricCells(glyphs,fit.heads,h))
            val type=assertNotNull(StageWorlds.aperture(MonumentRules.Glyph(3.1f,.94f,.23f),h,cells))
            assertTrue(type.x>0f && type.x+type.width<PAGE && type.base+type.size*.23f<cells.minOf { it.base-it.size*1.15f })
            for((n,c) in cells.withIndex()) {
                val g=glyphs[n]; val b=Box(c.x,c.base-c.size*g.ascent,c.x+c.width,c.base+c.size*g.descent)
                assertTrue(StageWorlds.inside(b,StageWorlds.page(h)) && fit.heads.none { b.shared(it)>0f })
            }
            val body=Box(710f,fit.heads.first().bottom-40f,1240f,h)
            val occupied:(Box)->Float={ b->b.shared(body)/b.area }
            val side=assertNotNull(StageWorlds.lyricCells(glyphs,fit.heads,h,true,occupied))
            assertTrue(side.all { c -> occupied(Box(c.x,c.base-c.size*.94f,c.x+c.width,c.base+c.size*.23f))<=.10f })
            assertTrue(assertNotNull(StageWorlds.exposureBand(fit.heads,h,occupied)).top>fit.heads.first().bottom)
        }
        assertNull(StageWorlds.heroFit(StageWorlds.Photo(1600f,900f,listOf(Box(0f,0f,1f,1f))),1080f,PictureFrame.NONE))
        assertNull(StageWorlds.lyricCells(glyphs,listOf(Box(0f,0f,PAGE,1080f)),1080f))
        assertNull(StageWorlds.exposureBand(listOf(Box(0f,600f,1000f,1020f)),1080f) { 1f })
    }
}

