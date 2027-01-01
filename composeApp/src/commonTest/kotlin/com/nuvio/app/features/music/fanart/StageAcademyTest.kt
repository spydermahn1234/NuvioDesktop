package com.nuvio.app.features.music.fanart
import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.FanartShowRules.Word
import kotlin.test.*
class StageAcademyTest {
    private val scenes = List(48) { n ->
        val t = n * 5000L
        Scene(Kind.Line,t,t+4500L,listOf("I","RISE","THROUGH","STATIC").mapIndexed { i,w -> Word(w,t+350+i*800L,t+1150+i*800L) })
    }
    private val base = List(scenes.size) { Act.Poster }
    private val owner = StageCoachOwner("account","profile")
    private val other = owner.copy(profile="other")
    private class Store : StageCoachStore {
        val values = mutableMapOf<StageCoachOwner,String>()
        var writable = true
        override fun load(owner: StageCoachOwner) = values[owner]
        override fun save(owner: StageCoachOwner,value: String): Boolean {
            if (!writable) return false
            values[owner] = value
            return true
        }
    }
    private fun signal(scene: Int, act: Act = Act.TypeArchitecture, rendered: Boolean = true) = StageCoachRules.Evidence(scene,StageCoachRules.Outcome(act,rendered))
    @Test fun evidenceComesFromActualDeliveryAndOnlyQualityVetoes() {
        val b = StageWorldDelivery.schedule(scenes,base,0L,StageWorldDelivery.Book()) { _,_ -> true }
        val slot = b.slots.single(); val t = scenes[slot.scene].inMs
        val ready = b.phase(slot.scene,StageWorldDelivery.Phase.Assets,"private-art")
        val composed = ready.phase(slot.scene,StageWorldDelivery.Phase.Composed,"private-art")
        listOf(b,ready,composed).forEach { assertTrue(StageCoachRules.evidence(it,scenes).isEmpty()) }
        val accepted = composed.rendered(slot.scene,t+1600L,scenes)
        assertEquals(listOf(signal(slot.scene,slot.act)),StageCoachRules.evidence(accepted,scenes))
        val veto = ready.reject(slot.scene,t-500L,StageWorldDelivery.Reason.UnsafeGeometry)
        assertEquals(listOf(signal(slot.scene,slot.act,false)),StageCoachRules.evidence(veto,scenes))
        val actual = composed.reject(slot.scene,t+600L,StageWorldDelivery.Reason.RenderVeto)
        assertEquals(listOf(signal(slot.scene,slot.act,false)),StageCoachRules.evidence(actual,scenes))
        listOf(StageWorldDelivery.Reason.Ownership,StageWorldDelivery.Reason.SeekPassed,StageWorldDelivery.Reason.ManualArt,
            StageWorldDelivery.Reason.AssetsMissed,StageWorldDelivery.Reason.NoVisibleFrame).forEach { reason ->
            assertTrue(StageCoachRules.evidence(ready.reject(slot.scene,t,reason),scenes).isEmpty())
        }
        assertTrue(StageCoachRules.evidence(composed.reject(slot.scene,t,StageWorldDelivery.Reason.UnsafeGeometry),scenes).isEmpty())
        assertEquals(listOf(signal(slot.scene,slot.act)),StageCoachRules.evidence(accepted.reject(slot.scene,t+1800L,StageWorldDelivery.Reason.RenderVeto),scenes))
    }
    @Test fun onlyExactSafeSchedulingTiesUseLocalReliability() {
        val learned = StageCoachRules.History().observe(List(3) { signal(it).outcome })
        assertTrue(learned.rank(Act.TypeArchitecture)>0)
        fun select(permit:(Act,Int)->Boolean) = StageWorldDelivery.schedule(scenes,base,0L,StageWorldDelivery.Book(),preference=learned::rank,permit=permit).slots.single()
        assertEquals(Act.TypeArchitecture,select { _,_ -> true }.act)
        assertEquals(Act.Gallery,select { a,_ -> a!=Act.TypeArchitecture }.act)
        assertEquals(Act.Gallery,select { a,i -> a!=Act.TypeArchitecture || i>=20 }.act)
    }
    @Test fun learningIsBoundedPrivateAndStableAcrossPlaybackReopenAndProfileSwitch() {
        val store = Store(); val r = StageCoachRepository(store)
        assertNull(r.observe(owner,1,"private-song",listOf(signal(1))) { true })
        val frozen = r.forTrack(owner,1,"private-song")
        val first = assertNotNull(r.observe(owner,1,"private-song",listOf(signal(1),signal(2))) { true })
        assertEquals(1,first.observations)
        assertEquals(first,r.observe(owner,1,"private-song",listOf(signal(1))) { true })
        assertEquals(frozen,r.forTrack(owner,1,"private-song"))
        assertEquals(0,r.forTrack(other,1,"private-song").observations)
        assertNull(r.observe(other,1,"private-song",listOf(signal(1))) { false })
        assertEquals(first,r.forTrack(owner,2,"private-song"))
        val failed = (1..20).map { signal(it,Act.Gallery,false) }
        assertEquals(4,assertNotNull(r.observe(owner,2,"private-song",failed) { true }).observations)
        assertFalse(store.values.getValue(owner).contains("private-song"))
        assertEquals(0,r.load(other).observations)
        assertEquals(r.load(owner),StageCoachRepository(store).load(owner))
        assertEquals(0,assertNotNull(r.reset(owner) { true }).observations)
        assertNull(r.observe(owner,2,"private-song",listOf(signal(20))) { true })
        assertEquals(0,r.forTrack(owner,3,"private-song").observations)
    }
    @Test fun oldLessonsMigrateAndUndoDoesNotEraseDeliveryObservations() {
        val old = StageCoachRules.decode("v1|Verse,TopRight,Hold")
        assertEquals(1,old.count)
        assertEquals(0,old.observations)
        val new = old.observe(List(100) { signal(it).outcome })
        assertEquals(StageCoachRules.OUTCOME_LIMIT,new.observations)
        assertEquals(new,StageCoachRules.decode(StageCoachRules.encode(new)))
        assertEquals(new.outcomes,new.undo().outcomes)
        assertEquals(0,StageCoachRules.decode("v2|;Unknown,1").observations)
    }
    @Test fun failedDiskWriteDoesNotLoseEvidenceOrPersistUnapprovedProfile() {
        val store=Store(); val r=StageCoachRepository(store)
        r.forTrack(owner,1,"t"); store.writable=false
        assertNull(r.observe(owner,1,"t",listOf(signal(1))) { true })
        assertEquals(0,r.load(owner).observations)
        store.writable=true
        assertEquals(1,assertNotNull(r.observe(owner,1,"t",listOf(signal(1))) { true }).observations)
    }
}
