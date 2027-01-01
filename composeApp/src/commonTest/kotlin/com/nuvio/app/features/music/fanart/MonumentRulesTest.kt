package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.FanartShowRules.Word
import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongSection
import com.nuvio.app.features.music.visualiser.SongShape
import kotlin.test.*

class MonumentRulesTest {
    private fun line(time:Long, perWord:Long = 750L) = Scene(Kind.Line,time,time+perWord*4,
        listOf("hold","the","morning","close").mapIndexed { i,w -> Word(w,time+i*perWord,time+(i+1)*perWord) })
    private val gs = listOf(1.6f, 1.3f, 3.0f, 2.2f).map { MonumentRules.Glyph(it, .94f, .24f) }
    private val giant = MonumentRules.Glyph(3.6f,.94f,.24f)
    @Test fun eligibleOnlyForReadableSlowBars() {
        assertEquals(2,MonumentRules.keyword(line(0)))
        assertNull(MonumentRules.keyword(line(0,180)))
        assertNull(MonumentRules.keyword(line(0).copy(kind=Kind.Title)))
        val scenes = List(44) { line(1000L+it*4000L) }
        val shape = SongShape(listOf(SongSection(0,190_000,SectionKind.Verse)))
        val good = FanartDirector.plan(scenes,shape,extras=StageExtras(person=true)) { _,_->0 }.acts
        assertTrue(Act.Monument in good, "$good")
        assertTrue(Act.Orbit !in good)
        val score = StageChoreography.Plan(StageChoreography.phrases(scenes,good))
        val m = scenes[good.indexOf(Act.Monument)]
        assertTrue(score.holds(m.inMs+10))
        assertTrue(!score.busy(m.inMs+10,m.inMs+100)) // trivia remains available for smart placement
        assertTrue(Act.Monument !in FanartDirector.plan(scenes,shape,extras=StageExtras(person=false)) { _,_->0 }.acts)
        val rap = List(40) { line(1000L+it*1000L,180L) }
        assertTrue(Act.Monument !in FanartDirector.plan(rap,shape,extras=StageExtras(person=true)) { _,_->0 }.acts)
    }
    @Test fun measuredPortraitCompositionsKeepWordsInside() {
        for (h in listOf(1080f,900f)) for (f in listOf(Box(280f,180f,570f,450f),Box(1320f,180f,1610f,450f),Box(800f,170f,1120f,470f))) {
            val subject = Box(f.left-210f, f.top-50f, f.right+210f,h)
            val plan = assertNotNull(MonumentRules.plan(2,gs,giant,listOf(f),h) { b -> b.shared(subject)/b.area }, "$f / $h")
            assertEquals(gs.size,plan.foreground.size)
            assertTrue(plan.scenery.size>=270f)
            for ((i,c) in plan.foreground.withIndex()) {
                val b=Box(c.x,c.base-c.size*gs[i].ascent,c.x+c.width,c.base+c.size*gs[i].descent)
                assertTrue(b.left>0f && b.right<PAGE && b.top>0f && b.bottom<h)
                assertEquals(0f,b.shared(f))
            }
            val c=plan.scenery
            assertTrue(c.x>0f && c.x+c.width<PAGE && c.base-giant.ascent*c.size>0f && c.base+giant.descent*c.size<h)
        }
    }
    @Test fun noArtificialPortraitOrCompromisedComposition() {
        val f=Box(800f,170f,1120f,470f)
        assertNull(MonumentRules.plan(2,gs,giant,emptyList(),1080f) { .3f })
        assertNull(MonumentRules.plan(2,gs,giant,listOf(f),1080f) { 0f })
        assertNull(MonumentRules.plan(2,gs,giant,listOf(f),1080f) { 1f })
        assertNull(MonumentRules.plan(2,gs,giant,listOf(Box(-50f,0f,1800f,950f)),1080f) { .4f })
    }
}
