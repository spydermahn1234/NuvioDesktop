package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.FanartShowRules.Word
import com.nuvio.app.features.music.fanart.StageCinema.Beat
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongSection
import com.nuvio.app.features.music.visualiser.SongShape
import kotlin.random.Random
import kotlin.test.*

class HybridLyricsTest {
    private fun line(start: Long, ms: Long, vararg text: String): Scene =
        Scene(Kind.Line, start, start + ms * text.size, text.mapIndexed { i, w -> Word(w, start + i * ms, start + (i + 1) * ms) })
    private val fast = line(1000, 160, "Quick", "ticks", "split", "grids", "I", "sprint", "through", "static")
    private val slow = line(5000, 1600, "Quiet", "waves")
    private fun metrics(s: Scene) = s.words.map { HybridLyrics.Metric(100f * it.text.length, 235f, 182f) }
    private fun box(s: HybridLyrics.Slot) = Box(s.x, s.y, s.x + s.width, s.y + s.height)

    @Test fun denseVocalsWinOverOtherStyles() {
        Beat.entries.forEach { assertEquals(HybridLyrics.Style.Rap, HybridLyrics.style(fast, it)) }
        assertEquals(HybridLyrics.Style.Editorial, HybridLyrics.style(slow, Beat.Verse))
        assertEquals(HybridLyrics.Style.Quiet, HybridLyrics.style(slow, Beat.Break))
        assertEquals(HybridLyrics.Style.Build, HybridLyrics.style(slow, Beat.Build))
        assertEquals(HybridLyrics.Style.Monumental, HybridLyrics.style(slow, Beat.Chorus))
    }
    @Test fun oneBarOwnsExactBoundaryAndSeeksAreStateless() {
        val next = fast.copy(inMs = fast.outMs, outMs = fast.outMs + 1000)
        assertTrue(HybridLyrics.owns(fast, fast.outMs - 1))
        assertFalse(HybridLyrics.owns(fast, fast.outMs))
        assertTrue(HybridLyrics.owns(next, fast.outMs))
        val w = fast.words[2]
        assertEquals(HybridLyrics.Emphasis(0f, false), HybridLyrics.emphasis(w, w.fromMs - 1))
        assertEquals(HybridLyrics.Emphasis(0.5f, true), HybridLyrics.emphasis(w, w.fromMs + 80))
        assertEquals(HybridLyrics.Emphasis(1f, false), HybridLyrics.emphasis(w, w.toMs))
        assertEquals(HybridLyrics.Emphasis(0f, false), HybridLyrics.emphasis(w, w.fromMs - 1))
    }
    @Test fun fastBarsDoNotUseLegacyRapidFlyRhymeOrSemanticActs() {
        val scenes = listOf(fast, fast.copy(inMs=3500, outMs=5000), slow, slow.copy(inMs=8500, outMs=11_900), slow.copy(inMs=20_000, outMs=24_000))
        val old = FanartDirector.Show(listOf(Act.Rapid,Act.Rhyme,Act.Heart,Act.Spiral,Act.Window),
            listOf(FanartDirector.Cut(1100,1500,0,true), FanartDirector.Cut(5500,5900,2,true)),null)
        val plan = StageCinema.plan(SongShape(listOf(SongSection(0,30_000,SectionKind.Verse))),30_000)
        val actual = HybridLyrics.direct(scenes,old,plan)
        assertEquals(listOf(Act.Poster,Act.Poster,Act.Heart,Act.Poster,Act.Window),actual.acts)
        assertEquals(listOf(2),actual.cuts.map { it.scene })
        assertFalse(actual.cuts.single().whole)
    }
    @Test fun completeBarWithFixedSlotsAndLargerCadence() {
        val m = metrics(fast)
        val page = assertNotNull(HybridLyrics.layout(m,HybridLyrics.Style.Rap,fast.words.lastIndex,1080f,emptyList()))
        assertEquals(m.indices.toList(),page.slots.map { it.index })
        assertTrue(page.slots.last().scale > page.slots.first().scale)
        assertEquals(page,HybridLyrics.layout(m,HybridLyrics.Style.Rap,fast.words.lastIndex,1080f,emptyList()))
        assertTrue(page.slots.all { it.scale >= .35f })
    }
    @Test fun facesRemainUncoveredWhenThereIsRoom() {
        val face = Box(1100f,180f,1790f,760f)
        val page = assertNotNull(HybridLyrics.layout(metrics(fast),HybridLyrics.Style.Rap,fast.words.lastIndex,1080f,listOf(face)))
        assertTrue(page.faceSafe)
        assertEquals(0f,page.box.shared(face))
        assertTrue(page.slots.all { box(it).shared(face)==0f })
    }
    @Test fun closeupFallsBackToMatteInsteadOfHidingWords() {
        val face = Box(0f,0f,1920f,1080f)
        val page = assertNotNull(HybridLyrics.layout(metrics(fast),HybridLyrics.Style.Rap,fast.words.lastIndex,1080f,listOf(face)))
        assertFalse(page.faceSafe)
        assertTrue(page.box.top >= 1080f*.44f)
        assertEquals(fast.words.size,page.slots.size)
    }
    @Test fun measuredGlyphBoxesNeverOverlapEvenForDenseOrLongWords() {
        val random=Random(46)
        for (style in HybridLyrics.Style.entries) for (tall in listOf(720f,1080f,1440f)) repeat(32) {
            val metrics = List(random.nextInt(1,42)) {
                val h=random.nextFloat()*120f+180f
                HybridLyrics.Metric(random.nextFloat()*1900f+35f,h,h*.72f)
            }
            val face = if(it%2==0) listOf(Box(920f,100f,1640f,tall*.75f)) else emptyList()
            val p=assertNotNull(HybridLyrics.layout(metrics,style,metrics.lastIndex,tall,face))
            assertEquals(metrics.indices.toList(),p.slots.map{it.index})
            p.slots.forEachIndexed { i, slot ->
                assertTrue(slot.scale > 0f && slot.x >= 87.99f && slot.x+slot.width <= 1832.01f && slot.y >= tall*.14f-.01f && slot.y+slot.height <= tall*.84f+.01f)
                assertTrue(p.box.shared(box(slot)) >= box(slot).area-1f)
                p.slots.take(i).forEach { other -> assertTrue(box(slot).shared(box(other)) < .1f) }
                if (p.faceSafe) for (f in face) assertEquals(0f,box(slot).shared(f))
            }
        }
    }
    @Test fun competingLegacyLayersNeverRenderDuringAnActiveBar() {
        assertEquals(emptyList(),HybridLyrics.legacy<String>(true,false,{error("previous measured")},{error("current measured")}))
        assertEquals(listOf("next"),HybridLyrics.legacy(false,true,{error("outgoing hybrid")},{"next"}))
        assertEquals(listOf("old","new"),HybridLyrics.legacy(false,false,{"old"},{"new"}))
    }
    @Test fun genuineHeldWordCanBeAnchorButFastRapKeepsTheCadence() {
        val notes = slow.copy(words=slow.words.mapIndexed { i,w -> w.copy(held=i==0) })
        assertEquals(0,HybridLyrics.anchor(notes,HybridLyrics.Style.Quiet))
        assertEquals(1,HybridLyrics.anchor(notes,HybridLyrics.Style.Rap))
        assertEquals(1,HybridLyrics.anchor(slow,HybridLyrics.Style.Quiet))
    }
    @Test fun badMeasurementsAreRejected() {
        assertNull(HybridLyrics.layout(emptyList(),HybridLyrics.Style.Rap,0,1080f,emptyList()))
        assertNull(HybridLyrics.layout(listOf(HybridLyrics.Metric(Float.NaN,20f,10f)),HybridLyrics.Style.Rap,0,1080f,emptyList()))
    }
}
