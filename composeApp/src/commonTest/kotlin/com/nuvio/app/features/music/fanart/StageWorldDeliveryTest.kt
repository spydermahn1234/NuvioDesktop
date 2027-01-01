package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.FanartShowRules.Word
import kotlin.test.*

class StageWorldDeliveryTest {
    private val scenes=List(48) { n ->
        val t=n*5000L
        Scene(Kind.Line,t,t+4500L,listOf("I","RISE","THROUGH","STATIC").mapIndexed { i,w->Word(w,t+350+i*800L,t+1150+i*800L) })
    }
    private val base=List(scenes.size) { Act.Poster }
    private fun schedule(b:StageWorldDelivery.Book=StageWorldDelivery.Book(),now:Long=0,acts:List<Act> = base)=
        StageWorldDelivery.schedule(scenes,acts,now,b) { _,_->true }

    @Test fun assetsAreNotACompositionAndCompositionIsNotAVisibleFrame() {
        val b=schedule(); val s=b.slots.single(); val line=scenes[s.scene]
        assertEquals(Act.Gallery,s.act)
        val unchanged=schedule(b,line.inMs-4000L)
        assertEquals(s,unchanged.slots.single())
        val assets=b.phase(s.scene,StageWorldDelivery.Phase.Assets,"a")
        assertFalse(StageWorldDelivery.hold(assets.slot(s.scene),scenes,line.inMs))
        assertTrue(assets.rendered(s.scene,line.inMs+1600L,scenes).shown.isEmpty())
        val composed=assets.phase(s.scene,StageWorldDelivery.Phase.Composed,"a")
        assertTrue(StageWorldDelivery.hold(composed.slot(s.scene),scenes,line.inMs-1000L))
        assertEquals(composed,composed.phase(s.scene,StageWorldDelivery.Phase.Assets,"b"))
        assertTrue(composed.rendered(s.scene,line.inMs+5,scenes).shown.isEmpty())
        assertTrue(composed.rendered(s.scene,line.outMs-5,scenes).shown.isEmpty())
        val shown=composed.rendered(s.scene,line.inMs+1600L,scenes)
        assertEquals(mapOf(s.act to line.inMs),shown.shown)
        assertFalse(StageWorldDelivery.hold(shown.slot(s.scene),scenes,line.outMs))
        val next=schedule(shown,line.outMs+10).slots.single()
        assertNotEquals(s.act,next.act)
        assertTrue(scenes[next.scene].inMs-line.inMs>=StageWorldDelivery.WORLD_GAP)
    }

    @Test fun safetyVetoRetriesSameWorldOnNextSafePhraseAndNeverConsumesQuota() {
        val b=schedule(); val s=b.slots.single(); val line=scenes[s.scene]
        val failed=b.phase(s.scene,StageWorldDelivery.Phase.Assets,"a")
            .reject(s.scene,line.inMs-500L,StageWorldDelivery.Reason.UnsafeGeometry)
        val retry=schedule(failed,line.inMs-500L).slots.single()
        assertEquals(s.act,retry.act)
        assertNotEquals(s.scene,retry.scene)
        assertTrue(scenes[retry.scene].inMs>=line.inMs-500L+StageWorldDelivery.RETRY_GAP)
        assertTrue(failed.shown.isEmpty())
        var state=failed
        for(n in 1 until StageWorldDelivery.MAX_TRIES) {
            state=schedule(state,state.misses.last().atMs)
            val p=state.slots.single()
            state=state.reject(p.scene,scenes[p.scene].inMs,StageWorldDelivery.Reason.UnsafeGeometry)
        }
        assertNotEquals(s.act,schedule(state,state.misses.last().atMs).slots.single().act)
    }
    @Test fun metadataSupersessionIsNotAnIntentionalLyricOverrideOrRenderFailure() {
        val b=schedule(); val s=b.slots.single(); val t=scenes[s.scene].inMs
        val loved=base.toMutableList().apply { this[s.scene]=Act.Loved }
        val changed=schedule(b,t-3000L,loved)
        assertEquals(StageWorldDelivery.Reason.PlanSuperseded,changed.misses.single().reason)
        assertFalse(changed.misses.single().reason.counts)
        assertTrue(changed.slots.none { it.scene==s.scene })
        val decisions=loved.map { StageReview.Decision(it,it,"high","ordinary") }
        val r=StageWorldDelivery.review(StageReview.Report(FanartDirector.Show(loved,emptyList(),null),decisions),changed)
        assertEquals(Act.Loved,r.show.acts[s.scene])
    }
    @Test fun earlierTypeIsNotStarvedByLateGallery() {
        val b=StageWorldDelivery.schedule(scenes,base,0L,StageWorldDelivery.Book()) { act,i ->
            when(act) {
                Act.Gallery -> i>=20
                Act.TypeArchitecture -> i>=3
                Act.DoubleExposure -> i>=8
                else -> false
            }
        }
        assertEquals(Act.TypeArchitecture,b.slots.single().act)
        assertEquals(3,b.slots.single().scene)
    }
    @Test fun explicitPictureChoiceAndSeekCannotResurrectOldArt() {
        val b=schedule(); val s=b.slots.single(); val sc=scenes[s.scene]
        val composed=b.phase(s.scene,StageWorldDelivery.Phase.Composed,"rejected-photo")
        val hold=StageWorldDelivery.ArtHold("rejected-photo",sc.inMs-2000,sc.outMs)
        assertTrue(hold.owns(sc.inMs))
        assertFalse(hold.owns(sc.outMs))
        assertFalse(hold.owns(0L))
        val canceled=composed.reject(s.scene,sc.inMs,StageWorldDelivery.Reason.ManualArt)
        assertTrue(canceled.slots.isEmpty())
        assertNotEquals(s.act,schedule(canceled,sc.inMs).slots.single().act)
        assertEquals(StageWorldDelivery.Phase.Reserved,composed.unarm(s.scene).slot(s.scene)!!.phase)
        val seek=schedule(b,sc.outMs+20_000L)
        assertEquals(StageWorldDelivery.Reason.SeekPassed,seek.misses.single().reason)
        assertTrue(seek.shown.isEmpty())
        assertTrue(seek.slots.all { scenes[it.scene].inMs>=sc.outMs+20_000L })
        // A new playback starts with a fresh ledger; no art or quota is carried across tracks.
        assertEquals(b,schedule(StageWorldDelivery.Book()))
    }
}
