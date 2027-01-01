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
        assertTrue(Act.Gallery !in fewer && Act.TypeArchitecture !in fewer && Act.DoubleExposure in fewer)
        val no=FanartDirector.plan(lines,shape,extras=StageExtras(person=true,worldArts=1)) { _,_->0 }.acts
        assertTrue(no.none { it in StageWorlds.acts })
        val rap=List(100) { line(1000L+it*1000L,150L) }
        assertTrue(FanartDirector.plan(rap,shape,extras=StageExtras(person=true,worldArts=4)) { _,_->0 }.acts.none { it in StageWorlds.acts })
        val score=StageChoreography.Plan(StageChoreography.phrases(lines,good))
        for(a in StageWorlds.acts) {
            val s=lines[good.indexOf(a)]
            assertTrue(score.holds(s.inMs+20))
            assertFalse(score.busy(s.inMs+20,s.inMs+100))
        }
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
